package edu.uiu.aoop.traffic.simulation;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.config.CoordinateConverter.LatLon;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.factory.VehicleSpawner;
import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.JunctionConnector;
import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsCollector;
import edu.uiu.aoop.traffic.observer.SimulationListener;
import edu.uiu.aoop.traffic.pedestrian.Pedestrian;
import edu.uiu.aoop.traffic.pedestrian.PedestrianManager;
import edu.uiu.aoop.traffic.scenario.BrokenDownBusScenario;
import edu.uiu.aoop.traffic.scenario.BusStopsScenario;
import edu.uiu.aoop.traffic.scenario.EncroachmentScenario;
import edu.uiu.aoop.traffic.scenario.EncroachmentZone;
import edu.uiu.aoop.traffic.scenario.HartalScenario;
import edu.uiu.aoop.traffic.scenario.NormalScenario;
import edu.uiu.aoop.traffic.scenario.RainScenario;
import edu.uiu.aoop.traffic.scenario.RushHourScenario;
import edu.uiu.aoop.traffic.scenario.Scenario;
import edu.uiu.aoop.traffic.scenario.ScenarioModifiers;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.scenario.VipClosureScenario;
import edu.uiu.aoop.traffic.scenario.WaterloggingScenario;
import edu.uiu.aoop.traffic.signal.SignalPhase;
import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot.PedestrianSnapshot;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot.SignalSnapshot;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot.VehicleSnapshot;
import edu.uiu.aoop.traffic.state.WaitingState;
import edu.uiu.aoop.traffic.strategy.AdaptiveStrategy;
import edu.uiu.aoop.traffic.strategy.ChaosProfile;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.FixedTimeStrategy;
import edu.uiu.aoop.traffic.strategy.IdmModel;
import edu.uiu.aoop.traffic.strategy.JsonTimeOfDayProfile;
import edu.uiu.aoop.traffic.strategy.SignalStrategy;
import edu.uiu.aoop.traffic.strategy.TimeOfDayProfile;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Fixed-timestep (~30 ticks/s) traffic simulation engine coordinating vehicles,
 * signals, scenarios, chaos, and observers.
 */
@Service
public class SimulationEngine {

    public static final double FIXED_DT_SECONDS = 1.0 / 30.0;
    private static final int MAX_VEHICLES = 550;
    private static final int MAX_EVENT_LOG = 15;

    private final RoadNetwork network;
    private final CoordinateConverter coordinateConverter;
    private final VehicleSpawner spawner;
    private final MetricsCollector metricsCollector;
    private final Map<String, TrafficSignal> signalsByRoadId = new HashMap<>();
    private final List<TrafficSignal> signals = new ArrayList<>();
    private final List<Vehicle> vehicles = new ArrayList<>();
    private final List<SimulationListener> listeners = new CopyOnWriteArrayList<>();
    private final Map<String, List<ConnectorConflict>> connectorConflicts = new HashMap<>();

    private record ConnectorConflict(JunctionConnector other, double selfCrossDist, double otherCrossDist) {}
    private final Map<ScenarioType, Scenario> scenarioRegistry = new EnumMap<>(ScenarioType.class);
    private final Set<ScenarioType> activeScenarios = EnumSet.of(ScenarioType.NORMAL);
    private final Deque<String> eventLog = new ArrayDeque<>();
    private final boolean headless;
    private final ScheduledExecutorService executor;
    private final TimeOfDayProfile timeOfDayProfile;
    private final SpatialGrid spatialGrid = new SpatialGrid();
    private final PedestrianManager pedestrianManager;

    private Random random;
    private long randomSeed = 42L;
    private TrafficProfile trafficProfile = TrafficProfile.RUSH_HOUR;
    private DayType dayType = DayType.WEEKDAY;
    private double clockMinutesOfDay = 9 * 60.0;
    private double customBaseSpeedMultiplier = -1.0;
    private double speedScaleMultiplierOverride = 1.0;
    private double headwayMultiplierOverride = 1.0;
    private double pedestrianDemandMultiplierOverride = 1.0;
    private double spawnRateMultiplierOverride = 1.0;
    public enum BlockReason {
        SIGNAL_RED,
        RING_YIELD,
        CONFLICT_RESERVATION,
        BOX_CLEARANCE,
        PEDESTRIAN,
        STOP_LINE_BUFFER,
        LANE_MISMATCH,
        DOWNSTREAM_QUEUE
    }

    private boolean headlessFastMode = false;
    private boolean diagnosisEnabled = false;
    private final Map<String, java.util.EnumMap<BlockReason, Long>> diagBlockTicks = new java.util.HashMap<>();
    private final Map<String, Integer> diagCrossings = new java.util.HashMap<>();
    private final Map<String, Long> diagGreenTicks = new java.util.HashMap<>();
    private final Map<String, Long> diagGreenIdleTicks = new java.util.HashMap<>();
    private final Map<String, Long> diagRedWaitTicks = new java.util.HashMap<>();
    private final Map<String, Double> diagMaxSpillbackMeters = new java.util.HashMap<>();
    private final Map<String, List<Double>> diagStartupLostSec = new java.util.HashMap<>();
    private final Map<String, SignalPhase> diagPrevPhase = new java.util.HashMap<>();
    private final Map<String, Double> diagGreenStartSec = new java.util.HashMap<>();
    private final Map<String, Boolean> diagGreenHadCrossing = new java.util.HashMap<>();
    private final Map<String, Double> diagLastCrossingSec = new java.util.HashMap<>();
    private final Map<String, Double> diagLowSpeedSec = new java.util.HashMap<>();
    private final java.util.Set<String> diagGridlockedVehicles = new java.util.HashSet<>();
    private int teleportCount = 0;
    private volatile boolean startEmpty = false;
    private volatile boolean warmingUp = false;
    private volatile int warmStartProgress = 0;
    private ChaosProfile chaosProfile = new ChaosProfile(60);
    private SignalStrategy signalStrategy = new FixedTimeStrategy();
    private volatile boolean running = false;
    private volatile int speedMultiplier = 1;
    private long tickCount = 0;
    private double simTimeSeconds = 0.0;

    @Autowired
    public SimulationEngine(
            RoadNetwork network,
            CoordinateConverter coordinateConverter,
            TimeOfDayProfile timeOfDayProfile) {
        this(network, coordinateConverter, timeOfDayProfile, 42L, false);
    }

    public SimulationEngine(RoadNetwork network, CoordinateConverter coordinateConverter) {
        this(network, coordinateConverter, new JsonTimeOfDayProfile(), 42L, false);
    }

    private SimulationEngine(
            RoadNetwork network,
            CoordinateConverter coordinateConverter,
            TimeOfDayProfile timeOfDayProfile,
            long seed,
            boolean headless) {
        this.network = network;
        this.coordinateConverter = coordinateConverter;
        this.timeOfDayProfile = timeOfDayProfile != null ? timeOfDayProfile : new JsonTimeOfDayProfile();
        this.randomSeed = seed;
        this.random = new Random(seed);
        this.headless = headless;
        this.spawner = new VehicleSpawner(network, trafficProfile);
        this.pedestrianManager = new PedestrianManager(network);
        this.metricsCollector = new MetricsCollector(network);
        this.listeners.add(this.metricsCollector);
        this.executor = headless ? null : Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "sim-engine-loop");
            thread.setDaemon(true);
            return thread;
        });
        registerScenarios();
        initSignals();
        logEvent("Simulation initialized (seed=" + seed + ")");
    }

    /**
     * Creates an isolated headless engine for fast-forward What-If comparisons and
     * calibration.
     */
    public static SimulationEngine createHeadless(
            RoadNetwork network,
            CoordinateConverter coordinateConverter,
            long seed,
            String strategyName,
            Set<ScenarioType> scenarios) {
        return createHeadless(network, coordinateConverter, seed, strategyName, scenarios, TrafficProfile.RUSH_HOUR);
    }

    /** Creates an isolated headless engine with explicit TrafficProfile. */
    public static SimulationEngine createHeadless(
            RoadNetwork network,
            CoordinateConverter coordinateConverter,
            long seed,
            String strategyName,
            Set<ScenarioType> scenarios,
            TrafficProfile profile) {
        return createHeadless(network, coordinateConverter, null, seed, strategyName, scenarios, profile);
    }

    /**
     * Creates an isolated headless engine with explicit TimeOfDayProfile and
     * TrafficProfile.
     */
    public static SimulationEngine createHeadless(
            RoadNetwork network,
            CoordinateConverter coordinateConverter,
            TimeOfDayProfile timeOfDayProfile,
            long seed,
            String strategyName,
            Set<ScenarioType> scenarios,
            TrafficProfile profile) {
        SimulationEngine engine = new SimulationEngine(network, coordinateConverter, timeOfDayProfile, seed, true);
        engine.setSignalStrategy(strategyName);
        engine.setTrafficProfile(profile);
        if (scenarios != null && !scenarios.isEmpty()) {
            engine.activeScenarios.clear();
            engine.activeScenarios.addAll(scenarios);
        }
        return engine;
    }

    @PostConstruct
    public void init() {
        if (headless) {
            return;
        }
        // Warm up 25s of rush-hour traffic so corridor density is realistic immediately
        // on load.
        for (int i = 0; i < 750; i++) {
            step(FIXED_DT_SECONDS);
        }
        running = true;
        executor.scheduleAtFixedRate(this::runTickSafe, 33, 33, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    public void shutdown() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    public void addListener(SimulationListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public synchronized void start() {
        if (!headless && !startEmpty && tickCount == 0 && !warmingUp) {
            startWarmupThenPlayAsync();
            return;
        }
        running = true;
    }

    private void startWarmupThenPlayAsync() {
        warmingUp = true;
        warmStartProgress = 0;
        Thread t = new Thread(() -> {
            final int totalTicks = 15 * 60 * 30; // 15 simulated minutes to steady state
            final int batch = 450;
            try {
                for (int done = 0; done < totalTicks && warmingUp; done += batch) {
                    int steps = Math.min(batch, totalTicks - done);
                    synchronized (SimulationEngine.this) {
                        if (!warmingUp) {
                            return;
                        }
                        boolean prevFast = headlessFastMode;
                        headlessFastMode = true;
                        for (int i = 0; i < steps; i++) {
                            step(FIXED_DT_SECONDS);
                        }
                        headlessFastMode = prevFast;
                    }
                    warmStartProgress = (int) Math.min(99, Math.round(((done + steps) * 100.0) / totalTicks));
                }
                synchronized (SimulationEngine.this) {
                    if (warmingUp) {
                        warmingUp = false;
                        warmStartProgress = 100;
                        running = true;
                        logEvent("Warm start complete (15m steady-state preloaded)");
                        notifyListeners(buildSnapshot());
                    }
                }
            } catch (Exception ignored) {
                warmingUp = false;
            }
        }, "dhaka-warm-start");
        t.setDaemon(true);
        t.start();
    }

    public void setStartEmpty(boolean startEmpty) {
        this.startEmpty = startEmpty;
    }

    public boolean isStartEmpty() {
        return startEmpty;
    }

    public boolean isWarmingUp() {
        return warmingUp;
    }

    public int getWarmStartProgress() {
        return warmStartProgress;
    }

    public synchronized void pause() {
        warmingUp = false;
        running = false;
    }

    public synchronized void reset() {
        warmingUp = false;
        warmStartProgress = 0;
        running = false;
        vehicles.clear();
        pedestrianManager.reset();
        spatialGrid.rebuild(vehicles);
        spawner.reset();
        metricsCollector.reset();
        signals.clear();
        signalsByRoadId.clear();
        this.random = new Random(randomSeed);
        initSignals();
        tickCount = 0;
        simTimeSeconds = 0.0;
        teleportCount = 0;
        logEvent("Simulation reset (seed=" + randomSeed + ")");
        notifyListeners(buildSnapshot());
    }

    public synchronized void setSpeedMultiplier(int multiplier) {
        if (multiplier == 1 || multiplier == 2 || multiplier == 5) {
            this.speedMultiplier = multiplier;
        }
    }

    public synchronized void setSignalStrategy(String strategyName) {
        if ("ADAPTIVE".equalsIgnoreCase(strategyName)) {
            this.signalStrategy = new AdaptiveStrategy();
        } else {
            this.signalStrategy = new FixedTimeStrategy();
        }
        for (TrafficSignal signal : signals) {
            signal.setStrategy(this.signalStrategy);
        }
        logEvent("Signal strategy set to " + this.signalStrategy.getName());
    }

    public synchronized void setTrafficProfile(TrafficProfile profile) {
        this.trafficProfile = profile;
        this.customBaseSpeedMultiplier = -1.0;
        if (profile == TrafficProfile.RUSH_HOUR) {
            this.dayType = DayType.WEEKDAY;
            this.clockMinutesOfDay = 9 * 60.0;
            spawner.setSpawnRatePerSecond(profile.getSpawnsPerSecond());
        } else if (profile == TrafficProfile.OFF_PEAK) {
            this.dayType = DayType.WEEKDAY;
            this.clockMinutesOfDay = 13 * 60.0;
            spawner.setSpawnRatePerSecond(profile.getSpawnsPerSecond());
        } else if (profile == TrafficProfile.TIME_OF_DAY) {
            applyTimeOfDayRates();
        } else {
            spawner.setSpawnRatePerSecond(profile.getSpawnsPerSecond());
        }
        logEvent("Traffic profile set to " + profile.name());
    }

    public synchronized void setTimeOfDay(DayType dayType, int hour, int minute) {
        this.dayType = dayType == null ? DayType.WEEKDAY : dayType;
        int h = Math.max(0, Math.min(23, hour));
        int m = Math.max(0, Math.min(59, minute));
        this.clockMinutesOfDay = h * 60.0 + m;
        this.trafficProfile = TrafficProfile.TIME_OF_DAY;
        this.customBaseSpeedMultiplier = -1.0;
        applyTimeOfDayRates();
        logEvent(String.format("Clock set to %s %02d:%02d (%s)",
                this.dayType, h, m, timeOfDayProfile.getHourLabel(this.dayType, h)));
    }

    private void applyTimeOfDayRates() {
        int totalMins = (int) Math.floor(clockMinutesOfDay) % 1440;
        int h = totalMins / 60;
        int m = totalMins % 60;
        double spawnRate = timeOfDayProfile.getBaselineRushSpawnPerSecond()
                * timeOfDayProfile.getSpawnMultiplier(dayType, h, m)
                * spawnRateMultiplierOverride;
        spawner.setSpawnRatePerSecond(spawnRate);
    }

    public synchronized void setBaseSpeedMultiplierOverride(double speedMultiplier) {
        this.customBaseSpeedMultiplier = speedMultiplier;
    }

    public synchronized void setClockHourOnly(int hour) {
        int h = Math.max(0, Math.min(23, hour));
        this.clockMinutesOfDay = h * 60.0;
    }

    public synchronized void setSpeedScaleMultiplierOverride(double scale) {
        this.speedScaleMultiplierOverride = scale;
    }

    public synchronized void setHeadwayMultiplierOverride(double scale) {
        this.headwayMultiplierOverride = scale;
    }

    public synchronized void setPedestrianDemandMultiplierOverride(double scale) {
        this.pedestrianDemandMultiplierOverride = scale;
    }

    public synchronized void setSpawnRateMultiplierOverride(double scale) {
        this.spawnRateMultiplierOverride = scale;
        if (trafficProfile == TrafficProfile.TIME_OF_DAY) {
            applyTimeOfDayRates();
        }
    }

    public synchronized void setPedestriansEnabled(boolean enabled) {
        pedestrianManager.setEnabled(enabled);
    }

    public synchronized void setDiagnosisEnabled(boolean enabled) {
        this.diagnosisEnabled = enabled;
        diagBlockTicks.clear();
        diagCrossings.clear();
        diagGreenTicks.clear();
        diagGreenIdleTicks.clear();
        diagRedWaitTicks.clear();
        diagMaxSpillbackMeters.clear();
        diagStartupLostSec.clear();
        diagPrevPhase.clear();
        diagGreenStartSec.clear();
        diagGreenHadCrossing.clear();
        diagLastCrossingSec.clear();
        diagLowSpeedSec.clear();
        diagGridlockedVehicles.clear();
    }

    public synchronized Map<String, java.util.EnumMap<BlockReason, Long>> getDiagBlockTicks() { return diagBlockTicks; }
    public synchronized Map<String, Integer> getDiagCrossings() { return diagCrossings; }
    public synchronized Map<String, Long> getDiagGreenTicks() { return diagGreenTicks; }
    public synchronized Map<String, Long> getDiagGreenIdleTicks() { return diagGreenIdleTicks; }
    public synchronized Map<String, Long> getDiagRedWaitTicks() { return diagRedWaitTicks; }
    public synchronized Map<String, Double> getDiagMaxSpillbackMeters() { return diagMaxSpillbackMeters; }
    public synchronized Map<String, List<Double>> getDiagStartupLostSec() { return diagStartupLostSec; }
    public synchronized int getDiagGridlockedVehicleCount() { return diagGridlockedVehicles.size(); }

    public synchronized int getTeleportCount() {
        return teleportCount;
    }

    public synchronized void setHeadlessFastMode(boolean headlessFastMode) {
        this.headlessFastMode = headlessFastMode;
    }

    public synchronized List<TrafficSignal> getSignals() {
        return List.copyOf(signals);
    }

    public synchronized TrafficSignal getSignalForRoad(String roadId) {
        return signalsByRoadId.get(roadId);
    }

    /**
     * Seeds evenly spaced vehicles onto a specific road for headless validation
     * sweeps.
     */
    public synchronized int seedVehiclesOnRoad(String roadId, List<String> route, int count) {
        Road road = network.getRoad(roadId).orElse(null);
        if (road == null || count <= 0) {
            return 0;
        }
        int lanes = Math.max(1, road.getLanes());
        double usableLen = Math.max(10.0, road.getLengthMeters() - 18.0);
        int perLane = Math.max(1, (int) Math.ceil((double) count / lanes));
        double step = usableLen / perLane;
        int added = 0;
        for (int i = 0; i < count && vehicles.size() < MAX_VEHICLES; i++) {
            int lane = i % lanes;
            int slot = i / lanes;
            double pos = Math.max(4.0, road.getLengthMeters() - 14.0 - slot * step);
            Vehicle v = spawner.spawnSpecificVehicleOnRoad(roadId, route, lane, pos);
            if (v != null) {
                v.ensureLateralInitialized(road);
                if (spatialGrid.hasNoOverlapAtPosition(v)) {
                    updateVehicleCoordinates(v);
                    vehicles.add(v);
                    spatialGrid.addOnRoad(v);
                    added++;
                }
            }
        }
        return added;
    }

    public synchronized void applyRealCalibration(double spawnRate, double speedMultiplier, String message) {
        this.trafficProfile = TrafficProfile.REAL_MATCHED;
        this.customBaseSpeedMultiplier = speedMultiplier;
        spawner.setSpawnRatePerSecond(spawnRate);
        logEvent(message);
    }

    public synchronized void setChaosLevel(int level) {
        this.chaosProfile = new ChaosProfile(level);
    }

    public synchronized void setSpawnRate(double spawnRate) {
        spawner.setSpawnRatePerSecond(spawnRate);
    }

    public synchronized double getSpawnRate() {
        return spawner.getSpawnRatePerSecond();
    }

    public synchronized void setRandomSeed(long seed) {
        this.randomSeed = seed;
    }

    public synchronized long getRandomSeed() {
        return randomSeed;
    }

    public synchronized Set<ScenarioType> getActiveScenarios() {
        return Set.copyOf(activeScenarios);
    }

    public synchronized void setScenarios(Set<ScenarioType> scenarios) {
        activeScenarios.clear();
        if (scenarios == null || scenarios.isEmpty()) {
            activeScenarios.add(ScenarioType.NORMAL);
        } else {
            activeScenarios.addAll(scenarios);
        }
        logEvent("Scenarios loaded: " + activeScenarios);
    }

    public synchronized boolean toggleScenario(ScenarioType type) {
        if (type == ScenarioType.NORMAL) {
            activeScenarios.clear();
            activeScenarios.add(ScenarioType.NORMAL);
            logEvent("Reset to NORMAL scenario");
            return true;
        }
        activeScenarios.remove(ScenarioType.NORMAL);
        boolean enabled;
        if (activeScenarios.contains(type)) {
            activeScenarios.remove(type);
            if (activeScenarios.isEmpty()) {
                activeScenarios.add(ScenarioType.NORMAL);
            }
            enabled = false;
            logEvent("Scenario disabled: " + type);
        } else {
            activeScenarios.add(type);
            enabled = true;
            logEvent("Scenario enabled: " + type);
            if (type == ScenarioType.BROKEN_DOWN_BUS) {
                triggerBrokenDownBus();
            }
        }
        return enabled;
    }

    public synchronized VehicleSnapshot spawnAmbulance() {
        Vehicle ambulance = spawner.spawnAmbulance(random);
        if (ambulance == null) {
            return null;
        }
        updateVehicleCoordinates(ambulance);
        vehicles.add(ambulance);
        logEvent("Emergency Ambulance dispatched (" + ambulance.getId() + ")");
        return toSnapshot(ambulance);
    }

    public synchronized SimulationSnapshot getSnapshot() {
        return buildSnapshot();
    }

    public MetricsCollector getMetricsCollector() {
        return metricsCollector;
    }

    public SpatialGrid getSpatialGrid() {
        return spatialGrid;
    }

    public PedestrianManager getPedestrianManager() {
        return pedestrianManager;
    }

    public synchronized List<Vehicle> getVehiclesSnapshotInternal() {
        return List.copyOf(vehicles);
    }

    /** Executes one simulation step of duration dt seconds. */
    public synchronized void step(double dt) {
        tickCount++;
        simTimeSeconds += dt;
        if (trafficProfile == TrafficProfile.TIME_OF_DAY) {
            clockMinutesOfDay = (clockMinutesOfDay + dt / 60.0) % 1440.0;
            applyTimeOfDayRates();
        }

        ScenarioModifiers modifiers = computeModifiers();

        // 1. Rebuild spatial grid & per-road sorted index
        spatialGrid.rebuild(vehicles);
        Map<String, Integer> queuesByApproach = new HashMap<>();
        List<Vehicle> ambulances = new ArrayList<>();
        for (Vehicle v : vehicles) {
            if (v.getType() == VehicleType.AMBULANCE) {
                ambulances.add(v);
            }
            if (v.getState() == WaitingState.INSTANCE) {
                queuesByApproach.merge(v.getCurrentRoadId(), 1, Integer::sum);
            }
        }

        // 2. Spawn new vehicles if entry envelope has physical space (no overlap)
        List<Vehicle> candidates = spawner.trySpawn(dt, random, vehicles.size(), MAX_VEHICLES, modifiers);
        for (Vehicle v : candidates) {
            Road spawnRoad = network.getRoad(v.getCurrentRoadId()).orElse(null);
            v.ensureLateralInitialized(spawnRoad);
            if (spatialGrid.hasSpawnClearance(v)) {
                updateVehicleCoordinates(v);
                vehicles.add(v);
                spatialGrid.addOnRoad(v);
            }
        }
        if (!candidates.isEmpty()) {
            spatialGrid.rebuild(vehicles);
        }

        // 3. Update traffic signals (logging HYBRID police overrides) & ambulance
        // preemption
        int totalMins = (int) Math.floor(clockMinutesOfDay) % 1440;
        int simHour = totalMins / 60;
        int simMinute = totalMins % 60;
        boolean preDawnLowVol = simHour < 6 && spawner.getSpawnRatePerSecond() < 1.5;
        spawner.setNightPreDawnMode(simHour < 6 && trafficProfile == TrafficProfile.TIME_OF_DAY);
        double signalDt = preDawnLowVol ? dt * 3.0 : dt;
        for (TrafficSignal signal : signals) {
            boolean wasPolice = signal.isPoliceOverrideActive();
            signal.update(signalDt, queuesByApproach, random);
            if (!wasPolice && signal.isPoliceOverrideActive()) {
                logEvent("DMP police override active at " + signal.getIntersectionId());
            }
        }
        for (Vehicle ambulance : ambulances) {
            Road road = network.getRoad(ambulance.getCurrentRoadId()).orElse(null);
            if (road != null && road.getLengthMeters() - ambulance.getPositionAlongRoad() <= 130.0) {
                TrafficSignal signal = signalsByRoadId.get(road.getId());
                if (signal != null) {
                    signal.preemptForApproach(road.getId());
                }
            }
            for (Vehicle other : spatialGrid.queryNearby(ambulance.getX(), ambulance.getY(), 48.0)) {
                if (other != ambulance && other.getCurrentRoadId().equals(ambulance.getCurrentRoadId())
                        && other.getPositionAlongRoad() > ambulance.getPositionAlongRoad()
                        && Math.abs(other.getLateralOffsetMeters() - ambulance.getLateralOffsetMeters()) < 2.2) {
                    Road ambRoad = network.getRoad(other.getCurrentRoadId()).orElse(null);
                    if (ambRoad != null && ambRoad.getLengthMeters() - other.getPositionAlongRoad() >= 32.0) {
                        other.yieldForAmbulance(
                                ambRoad,
                                spatialGrid.getOnRoad(ambRoad.getId()),
                                other.getLane() > 0,
                                other.getLane() < ambRoad.getLanes() - 1,
                                dt);
                    }
                }
            }
        }

        // 4. Update pedestrian agents (hourly demand & rain crossing speed)
        double pedDemandMult = (trafficProfile == TrafficProfile.OFF_PEAK
                ? 0.25
                : timeOfDayProfile.getSpawnMultiplier(dayType, simHour, simMinute))
                * pedestrianDemandMultiplierOverride;
        pedestrianManager.update(dt, pedDemandMult, modifiers.getPedestrianSpeedMultiplier(), chaosProfile, random, signalsByRoadId);

        double baseSpeedMult;
        if (customBaseSpeedMultiplier >= 0.0) {
            baseSpeedMult = customBaseSpeedMultiplier;
        } else if (trafficProfile == TrafficProfile.TIME_OF_DAY) {
            baseSpeedMult = timeOfDayProfile.getSpeedMultiplier(dayType, simHour, simMinute);
        } else {
            baseSpeedMult = trafficProfile.getBaseSpeedMultiplier();
        }
        baseSpeedMult *= speedScaleMultiplierOverride;
        boolean isNight = simHour >= 20 || simHour < 6;
        if (isNight) {
            baseSpeedMult *= IdmModel.NIGHT_SPEED_MULTIPLIER;
        }
        double nightHeadwayMult = isNight ? IdmModel.NIGHT_HEADWAY_MULTIPLIER : 1.0;
        double effectiveHeadwayMult = modifiers.getHeadwayMultiplier() * nightHeadwayMult * headwayMultiplierOverride;

        // 4b. Optional flow-diagnosis green/phase tracking
        if (diagnosisEnabled) {
            for (Intersection inter : network.getIntersections()) {
                for (String roadId : inter.getIncomingRoadIds()) {
                    TrafficSignal sig = signalsByRoadId.get(roadId);
                    if (sig == null) continue;
                    SignalPhase ph = sig.getPhaseForApproach(roadId);
                    SignalPhase prev = diagPrevPhase.put(roadId, ph);
                    if (ph == SignalPhase.GREEN) {
                        if (prev != SignalPhase.GREEN) {
                            diagGreenStartSec.put(roadId, simTimeSeconds);
                            diagGreenHadCrossing.put(roadId, Boolean.FALSE);
                        }
                        diagGreenTicks.merge(roadId, 1L, Long::sum);
                        double lastCross = diagLastCrossingSec.getOrDefault(roadId, -999.0);
                        if (simTimeSeconds - lastCross > 2.0) {
                            diagGreenIdleTicks.merge(roadId, 1L, Long::sum);
                        }
                    }
                }
            }
        }

        // 5. Move vehicles with IDM, continuous lateral filtering, junction rules,
        // stops & pedestrians
        Iterator<Vehicle> iterator = vehicles.iterator();
        while (iterator.hasNext()) {
            Vehicle vehicle = iterator.next();
            Road road = network.getRoad(vehicle.getCurrentRoadId()).orElse(null);
            if (road == null) {
                iterator.remove();
                continue;
            }

            List<Vehicle> sameRoad = spatialGrid.getOnRoad(road.getId());
            TrafficSignal signal = signalsByRoadId.get(road.getId());
            boolean roadClosed = modifiers.getClosedRoadIds().contains(road.getId());
            SignalPhase rawPhase = roadClosed
                    ? SignalPhase.RED
                    : (signal != null ? signal.getPhaseForApproach(road.getId()) : SignalPhase.GREEN);
            SignalPhase phase = rawPhase;

            boolean onRing = "R_I2_RING".equals(road.getId());
            if (onRing || road.isConnector()) {
                phase = SignalPhase.GREEN;
            }
            int nextIdx = vehicle.getRoute().indexOf(road.getId()) + 1;
            String nextRoadId = (nextIdx > 0 && nextIdx < vehicle.getRoute().size())
                    ? vehicle.getRoute().get(nextIdx)
                    : null;
            JunctionConnector nextConn = nextRoadId != null ? network.getConnector(nextRoadId).orElse(null) : null;
            JunctionConnector currConn = road.isConnector() ? network.getConnector(road.getId()).orElse(null) : null;
            Road nextRoadObj = nextRoadId != null ? network.getRoad(nextRoadId).orElse(null) : null;

            boolean needsRingWrap = onRing && nextConn != null
                    && vehicle.getPositionAlongRoad() > nextConn.getFromSetbackMeters() + 6.0;
            double exitThreshold;
            if (onRing && nextConn != null) {
                exitThreshold = needsRingWrap ? road.getLengthMeters() : Math.max(2.0, nextConn.getFromSetbackMeters());
            } else if (nextConn != null) {
                exitThreshold = Math.max(4.0, road.getLengthMeters() - nextConn.getFromSetbackMeters());
            } else {
                exitThreshold = road.getLengthMeters();
            }
            vehicle.setApproachStopLinePos((onRing || road.isConnector()) ? Double.POSITIVE_INFINITY : exitThreshold);

            double entryPosOnNext = (currConn != null && !"R_I2_RING".equals(currConn.getFrom()))
                    ? currConn.getToSetbackMeters()
                    : 0.0;
            boolean downstreamClear = nextRoadObj == null
                    || spatialGrid.hasDownstreamEntryClearance(nextRoadObj, entryPosOnNext, vehicle);
            if (downstreamClear && nextConn != null && nextConn.getLengthMeters() < 25.0) {
                Road exitRoad = network.getRoad(nextConn.getTo()).orElse(null);
                if (exitRoad != null && !spatialGrid.hasDownstreamEntryClearance(exitRoad, nextConn.getToSetbackMeters(), vehicle)) {
                    downstreamClear = false;
                }
            }

            // Conflict & gap-acceptance check right at the stop line (right turns, U-turns, roundabout)
            boolean yieldBlocked = false;
            if (!road.isConnector() && nextConn != null) {
                boolean needYield = nextConn.getMovement() == JunctionConnector.Movement.RIGHT
                        || nextConn.getMovement() == JunctionConnector.Movement.U_TURN
                        || "I2".equals(nextConn.getIntersectionId());
                double distToExit = Math.max(0.0, exitThreshold - vehicle.getPositionAlongRoad());
                if (needYield && distToExit <= 14.0 && phase == SignalPhase.GREEN
                        && hasConflictingConnectorTraffic(nextConn, vehicle, distToExit)) {
                    phase = SignalPhase.RED;
                    yieldBlocked = true;
                }
            }

            // Bus stop dwell check (baseline 35% chance 5-10s; BUS_STOPS scenario intensifies to 100% 8-15s)
            if (vehicle.getType() == VehicleType.BUS && !vehicle.hasStoppedAtBusZone(road.getId())) {
                for (EncroachmentZone stop : EncroachmentZone.BUS_STOP_ZONES) {
                    if (stop.getRoadId().equals(road.getId()) && stop.contains(vehicle.getPositionAlongRoad())) {
                        if (modifiers.isBusStopsEnabled() || random.nextDouble() < 0.35) {
                            double minD = modifiers.isBusStopsEnabled() ? BusStopsScenario.MIN_DWELL_SECONDS : 5.0;
                            double maxD = modifiers.isBusStopsEnabled() ? BusStopsScenario.MAX_DWELL_SECONDS : 10.0;
                            vehicle.triggerBusDwell(road.getId(), minD + random.nextDouble() * (maxD - minD));
                        } else {
                            vehicle.triggerBusDwell(road.getId(), 0.0);
                        }
                        break;
                    }
                }
            }

            // Informal rickshaw/CNG curbside pickup/drop-off friction near hub stands (ASSUMPTION)
            if ((vehicle.getType() == VehicleType.RICKSHAW || vehicle.getType() == VehicleType.CNG)
                    && !vehicle.hasInformalStoppedOnRoad(road.getId())) {
                double pos = vehicle.getPositionAlongRoad();
                if (pos >= 35.0 && pos <= Math.max(40.0, road.getLengthMeters() - 30.0)) {
                    double stopProb = 0.015 + 0.035 * (chaosProfile.getChaosLevel() / 100.0);
                    if (random.nextDouble() < stopProb * dt * 30.0 * 0.05) {
                        vehicle.triggerInformalStop(road.getId(), 2.5 + random.nextDouble() * 2.5);
                    }
                }
            }

            // Curbside encroachment & rickshaw-stand width reduction (baseline 0.9m; ENCROACHMENT 1.4-2.2m)
            double rightCurbReduction = 0.0;
            for (EncroachmentZone zone : EncroachmentZone.ENCROACHMENT_ZONES) {
                if (zone.getRoadId().equals(road.getId()) && zone.contains(vehicle.getPositionAlongRoad())) {
                    double red = modifiers.isEncroachmentEnabled()
                            ? zone.getWidthReductionMeters()
                            : Math.min(0.90, zone.getWidthReductionMeters() * 0.55);
                    rightCurbReduction = Math.max(rightCurbReduction, red);
                }
            }

            boolean turningApproach = nextConn != null
                    && nextConn.getMovement() != JunctionConnector.Movement.THROUGH;
            if (!road.isConnector() && nextConn != null) {
                double distToStop = Math.max(0.0, (road.getLengthMeters() - nextConn.getFromSetbackMeters()) - vehicle.getPositionAlongRoad());
                vehicle.setTurningSpeedCapMps(nextConn.getSpeedLimitKmh() / 3.6);
                if (distToStop <= 65.0) {
                    if (nextConn.getMovement() == JunctionConnector.Movement.LEFT
                            || nextConn.getMovement() == JunctionConnector.Movement.U_TURN) {
                        vehicle.setIndicator("LEFT");
                    } else if (nextConn.getMovement() == JunctionConnector.Movement.RIGHT) {
                        vehicle.setIndicator("RIGHT");
                    } else {
                        vehicle.setIndicator("NONE");
                    }
                } else {
                    vehicle.setIndicator("NONE");
                }
                if (distToStop >= 24.0 && distToStop <= 75.0) {
                    vehicle.prepareTurnLane(road, sameRoad, nextConn.getMovement(), dt);
                }
            } else if (currConn != null) {
                vehicle.setTurningSpeedCapMps(currConn.getSpeedLimitKmh() / 3.6);
                if (currConn.getMovement() == JunctionConnector.Movement.LEFT
                        || currConn.getMovement() == JunctionConnector.Movement.U_TURN) {
                    vehicle.setIndicator("LEFT");
                } else if (currConn.getMovement() == JunctionConnector.Movement.RIGHT) {
                    vehicle.setIndicator("RIGHT");
                } else {
                    vehicle.setIndicator("NONE");
                }
            } else {
                vehicle.setIndicator("NONE");
                vehicle.setTurningSpeedCapMps(Double.POSITIVE_INFINITY);
            }

            double pedDist = pedestrianManager.nearestBlockingDistance(vehicle, road, phase);
            if (diagnosisEnabled) {
                if (vehicle.getSpeed() * 3.6 < 1.0) {
                    double lowSec = diagLowSpeedSec.getOrDefault(vehicle.getId(), 0.0) + dt;
                    diagLowSpeedSec.put(vehicle.getId(), lowSec);
                    if (lowSec > 120.0) {
                        diagGridlockedVehicles.add(vehicle.getId());
                    }
                } else {
                    diagLowSpeedSec.put(vehicle.getId(), 0.0);
                }
                if (!road.isConnector() && nextConn != null) {
                    double dExit = Math.max(0.0, (road.getLengthMeters() - nextConn.getFromSetbackMeters()) - vehicle.getPositionAlongRoad());
                    if (rawPhase == SignalPhase.RED && vehicle.getSpeed() < 1.0 && dExit <= 80.0) {
                        diagRedWaitTicks.merge(road.getId(), 1L, Long::sum);
                    }
                    if (vehicle.getSpeed() < 1.0 && dExit <= 160.0) {
                        diagMaxSpillbackMeters.merge(road.getId(), dExit, Math::max);
                    }
                    if (vehicle.getSpeed() < 1.0 && dExit <= 30.0) {
                        BlockReason br;
                        if (rawPhase == SignalPhase.RED) {
                            br = BlockReason.SIGNAL_RED;
                        } else if (yieldBlocked) {
                            br = "I2".equals(nextConn.getIntersectionId()) ? BlockReason.RING_YIELD : BlockReason.CONFLICT_RESERVATION;
                        } else if (!downstreamClear) {
                            br = BlockReason.BOX_CLEARANCE;
                        } else if (pedDist >= 0.0 && pedDist <= 12.0) {
                            br = BlockReason.PEDESTRIAN;
                        } else if (vehicle.getPositionAlongRoad() >= road.getLengthMeters() - 36.0 && dExit > 1.5) {
                            br = BlockReason.STOP_LINE_BUFFER;
                        } else if ((nextConn.getMovement() == JunctionConnector.Movement.LEFT && vehicle.getLane() > 0)
                                || (nextConn.getMovement() == JunctionConnector.Movement.RIGHT && vehicle.getLane() < road.getLanes() - 1)) {
                            br = BlockReason.LANE_MISMATCH;
                        } else {
                            br = BlockReason.DOWNSTREAM_QUEUE;
                        }
                        diagBlockTicks.computeIfAbsent(road.getId(), k -> new java.util.EnumMap<>(BlockReason.class))
                                .merge(br, 1L, Long::sum);
                    }
                }
            }
            double prevX = vehicle.getX();
            double prevY = vehicle.getY();
            double prevSpeed = vehicle.getSpeed();

            if (nextRoadObj != null && nextRoadObj.getLanes() < road.getLanes()
                    && road.getLengthMeters() - vehicle.getPositionAlongRoad() < 75.0
                    && road.getLengthMeters() - vehicle.getPositionAlongRoad() > 40.0) {
                vehicle.mergeTowardTargetLanes(road, sameRoad, nextRoadObj.getLanes(), dt);
            }

            double roadSpecificMult = modifiers.getRoadSpeedOverrides().getOrDefault(road.getId(), 1.0);
            double effectiveSpeedMult = baseSpeedMult * modifiers.getSpeedMultiplier() * roadSpecificMult;
            double[] crossLeader = findCrossSegmentLeader(vehicle, road, 45.0);
            vehicle.moveWithIdm(
                    dt,
                    road,
                    sameRoad,
                    phase,
                    downstreamClear,
                    pedDist,
                    rightCurbReduction,
                    effectiveSpeedMult,
                    effectiveHeadwayMult,
                    modifiers.getBrakingFactor(),
                    chaosProfile,
                    random,
                    turningApproach,
                    metricsCollector,
                    crossLeader[0],
                    crossLeader[1]);

            if (vehicle.getPositionAlongRoad() >= exitThreshold) {
                if (needsRingWrap) {
                    vehicle.setPositionAlongRoad(vehicle.getPositionAlongRoad() - road.getLengthMeters());
                    updateVehicleCoordinates(vehicle);
                    continue;
                }
                if (nextRoadId == null) {
                    metricsCollector.recordVehicleCompleted(
                            vehicle.getTotalWaitSeconds(), vehicle.getType(), vehicle.getTotalTravelSeconds());
                    iterator.remove();
                    continue;
                }
                Road nextRoad = network.getRoad(nextRoadId).orElse(null);
                if (nextRoad == null) {
                    metricsCollector.recordVehicleCompleted(
                            vehicle.getTotalWaitSeconds(), vehicle.getType(), vehicle.getTotalTravelSeconds());
                    iterator.remove();
                    continue;
                }
                boolean conflictHold = nextConn != null && hasConflictingConnectorTraffic(nextConn, vehicle, 0.0);
                if (!conflictHold && !road.isConnector() && nextConn != null && "I2".equals(nextConn.getIntersectionId())) {
                    conflictHold = hasRoundaboutRingEntryConflict(nextConn, vehicle);
                }
                boolean pedHold = pedestrianManager.nearestBlockingDistance(vehicle, nextRoad, SignalPhase.GREEN) >= 0.0
                        && pedestrianManager.nearestBlockingDistance(vehicle, nextRoad, SignalPhase.GREEN) <= 6.0;
                boolean entryClear = spatialGrid.hasDownstreamEntryClearance(nextRoad, entryPosOnNext, vehicle);
                boolean obbClear = spatialGrid.hasDownstreamOBBClearance(nextRoad, entryPosOnNext, vehicle);
                boolean exitClear = nextConn == null || nextConn.getLengthMeters() >= 25.0 || network.getRoad(nextConn.getTo())
                        .map(er -> spatialGrid.hasDownstreamEntryClearance(er, nextConn.getToSetbackMeters(), vehicle))
                        .orElse(true);
                if (conflictHold || pedHold || !entryClear || !obbClear || !exitClear) {
                    if (diagnosisEnabled && !road.isConnector() && nextConn != null) {
                        BlockReason br = conflictHold
                                ? ("I2".equals(nextConn.getIntersectionId()) ? BlockReason.RING_YIELD : BlockReason.CONFLICT_RESERVATION)
                                : pedHold
                                        ? BlockReason.PEDESTRIAN
                                        : BlockReason.BOX_CLEARANCE;
                        diagBlockTicks.computeIfAbsent(road.getId(), k -> new java.util.EnumMap<>(BlockReason.class))
                                .merge(br, 1L, Long::sum);
                    }
                    // Hold at stop line / exit until entry space & conflict zone clear
                    vehicle.setPositionAlongRoad(exitThreshold);
                    vehicle.moveWithIdm(0.0, road, sameRoad, SignalPhase.RED, false, pedDist,
                            rightCurbReduction, effectiveSpeedMult, effectiveHeadwayMult,
                            modifiers.getBrakingFactor(), chaosProfile, random);
                } else if (!vehicle.advanceToNextRoad(nextRoad, entryPosOnNext)) {
                    metricsCollector.recordVehicleCompleted(
                            vehicle.getTotalWaitSeconds(), vehicle.getType(), vehicle.getTotalTravelSeconds());
                    iterator.remove();
                    continue;
                } else {
                    if (diagnosisEnabled && !road.isConnector() && nextConn != null) {
                        diagCrossings.merge(road.getId(), 1, Integer::sum);
                        diagLastCrossingSec.put(road.getId(), simTimeSeconds);
                        if (!Boolean.TRUE.equals(diagGreenHadCrossing.get(road.getId()))
                                && diagGreenStartSec.containsKey(road.getId())) {
                            diagGreenHadCrossing.put(road.getId(), Boolean.TRUE);
                            double lost = simTimeSeconds - diagGreenStartSec.get(road.getId());
                            if (lost >= 0.0 && lost <= 60.0) {
                                diagStartupLostSec.computeIfAbsent(road.getId(), k -> new ArrayList<>()).add(lost);
                            }
                        }
                    }
                    spatialGrid.addOnRoad(vehicle);
                }
            }
            updateVehicleCoordinates(vehicle);
            if (!headlessFastMode) {
                double stepDist = Math.hypot(vehicle.getX() - prevX, vehicle.getY() - prevY);
                double maxAllowed = Math.max(1.5 * Math.max(prevSpeed, vehicle.getSpeed()) * dt, 1.0);
                if (stepDist > maxAllowed) {
                    teleportCount++;
                }
            }
        }

        spatialGrid.rebuild(vehicles);
        if (tickCount % 15 == 0) {
            metricsCollector.setLatestOverlapCount(spatialGrid.countWorldSpaceOverlaps(0.0, null, 0));
        }
        if (headlessFastMode) {
            if (tickCount % 15 == 0) {
                metricsCollector.onSimulationTickFast(vehicles, pedestrianManager.getPedestrians().size());
            }
        } else {
            notifyListeners(buildSnapshot());
        }
    }

    private void triggerBrokenDownBus() {
        Vehicle bus = spawner.spawnBusOnRoad(
                BrokenDownBusScenario.TARGET_ROAD_ID,
                List.of("R_MAIN_SB_2", "R_MAIN_SB_3", "R_MAIN_SB_4"));
        if (bus != null) {
            bus.triggerBreakdown(25.0);
            updateVehicleCoordinates(bus);
            vehicles.add(bus);
            logEvent("Broken-down bus blocking " + BrokenDownBusScenario.TARGET_ROAD_ID + " for 25s");
        }
    }

    private ScenarioModifiers computeModifiers() {
        ScenarioModifiers modifiers = new ScenarioModifiers();
        for (ScenarioType type : activeScenarios) {
            Scenario scenario = scenarioRegistry.get(type);
            if (scenario != null) {
                scenario.apply(modifiers);
            }
        }
        return modifiers;
    }

    private void registerScenarios() {
        registerScenario(new NormalScenario());
        registerScenario(new RushHourScenario());
        registerScenario(new RainScenario());
        registerScenario(new HartalScenario());
        registerScenario(new VipClosureScenario());
        registerScenario(new BrokenDownBusScenario());
        registerScenario(new WaterloggingScenario());
        registerScenario(new BusStopsScenario());
        registerScenario(new EncroachmentScenario());
    }

    private void registerScenario(Scenario scenario) {
        scenarioRegistry.put(scenario.getType(), scenario);
    }

    private void logEvent(String message) {
        String entry = String.format("[t=%.1fs] %s", simTimeSeconds, message);
        eventLog.addFirst(entry);
        while (eventLog.size() > MAX_EVENT_LOG) {
            eventLog.removeLast();
        }
    }

    private void runTickSafe() {
        try {
            if (!running) {
                return;
            }
            int steps = speedMultiplier;
            for (int i = 0; i < steps; i++) {
                step(FIXED_DT_SECONDS);
            }
        } catch (Exception ignored) {
        }
    }

    private void initSignals() {
        List<Intersection> intersections = network.getIntersections();
        for (int i = 0; i < intersections.size(); i++) {
            Intersection intersection = intersections.get(i);
            double offset = (i * 12.0) % 55.0;
            TrafficSignal signal = new TrafficSignal(intersection, signalStrategy, offset);
            signals.add(signal);
            for (String roadId : intersection.getIncomingRoadIds()) {
                signalsByRoadId.put(roadId, signal);
            }
        }
    }

    private void updateVehicleCoordinates(Vehicle vehicle) {
        Road road = network.getRoad(vehicle.getCurrentRoadId()).orElse(null);
        if (road == null) {
            return;
        }
        Node from = network.getNode(road.getFromNodeId()).orElse(null);
        Node to = network.getNode(road.getToNodeId()).orElse(null);
        if (road.getShapePoints().size() >= 2 || (from != null && to != null)) {
            vehicle.updateSpatialPosition(from, to, road);
        }
    }

    private double[] findCrossSegmentLeader(Vehicle self, Road currentRoad, double lookaheadMeters) {
        double bestGap = Double.POSITIVE_INFINITY;
        double bestSpeed = Double.POSITIVE_INFINITY;
        List<String> route = self.getRoute();
        int idx = route.indexOf(currentRoad.getId());
        if (idx < 0 || idx + 1 >= route.size()) {
            return new double[] { bestGap, bestSpeed };
        }
        if ("R_I2_RING".equals(currentRoad.getId())) {
            double ringLen = currentRoad.getLengthMeters();
            for (Vehicle other : spatialGrid.getOnRoad("R_I2_RING")) {
                if (other == self) {
                    continue;
                }
                double d = (other.getPositionAlongRoad() - other.getLength() - self.getPositionAlongRoad() + ringLen) % ringLen;
                if (d < ringLen * 0.5 && Math.abs(other.getLateralOffsetMeters() - self.getLateralOffsetMeters())
                        < (self.getWidth() + other.getWidth()) * 0.5 + 0.45) {
                    double gap = Math.max(0.05, d);
                    if (gap < bestGap) {
                        bestGap = gap;
                        bestSpeed = other.getSpeed();
                    }
                }
            }
        }
        String firstNextId = route.get(idx + 1);
        JunctionConnector firstNextConn = network.getConnector(firstNextId).orElse(null);
        double exitDist = firstNextConn != null
                ? Math.max(4.0, currentRoad.getLengthMeters() - firstNextConn.getFromSetbackMeters())
                : currentRoad.getLengthMeters();
        double accumDist = Math.max(0.0, exitDist - self.getPositionAlongRoad());
        Road prevRoad = currentRoad;

        for (int i = idx + 1; i < route.size() && accumDist <= lookaheadMeters; i++) {
            String segId = route.get(i);
            Road segRoad = network.getRoad(segId).orElse(null);
            if (segRoad == null) {
                break;
            }
            JunctionConnector prevConn = prevRoad.isConnector() ? network.getConnector(prevRoad.getId()).orElse(null) : null;
            double entryPos = prevConn != null ? prevConn.getToSetbackMeters() : 0.0;
            double halfW = (segRoad.getLanes() * Vehicle.LANE_WIDTH_METERS) / 2.0;
            double maxLat = Math.max(0.0, halfW - self.getWidth() / 2.0 - 0.1);
            double selfLat = Math.max(-maxLat, Math.min(maxLat, self.getLateralOffsetMeters()));

            for (Vehicle other : spatialGrid.getOnRoad(segId)) {
                if (other == self) {
                    continue;
                }
                if (Math.abs(other.getLateralOffsetMeters() - selfLat)
                        < (self.getWidth() + other.getWidth()) * 0.5 + 0.35) {
                    double otherBackFromEntry = (other.getPositionAlongRoad() - other.getLength()) - entryPos;
                    if (otherBackFromEntry >= -other.getLength() - 1.0) {
                        double gap = Math.max(0.05, accumDist + otherBackFromEntry);
                        if (gap < bestGap) {
                            bestGap = gap;
                            bestSpeed = other.getSpeed();
                        }
                    }
                }
            }
            JunctionConnector nextConn = (i + 1 < route.size()) ? network.getConnector(route.get(i + 1)).orElse(null) : null;
            double segEnd = nextConn != null
                    ? Math.max(4.0, segRoad.getLengthMeters() - nextConn.getFromSetbackMeters())
                    : segRoad.getLengthMeters();
            accumDist += Math.max(0.0, segEnd - entryPos);
            prevRoad = segRoad;
        }
        // World-space forward-corridor check when inside a junction or within 12 m of junction entry
        boolean nearExit = exitDist - self.getPositionAlongRoad() <= 12.0;
        if (currentRoad.isConnector() || nearExit) {
            double cosH = Math.cos(self.getHeading());
            double sinH = Math.sin(self.getHeading());
            double halfSelfL = self.getLength() * 0.5;
            double searchRadius = currentRoad.isConnector() ? 16.0 : 12.0;
            for (Vehicle other : spatialGrid.queryNearby(self.getX(), self.getY(), searchRadius)) {
                if (other == self) {
                    continue;
                }
                double headingDot = Math.cos(other.getHeading()) * cosH + Math.sin(other.getHeading()) * sinH;
                String otherRoadId = other.getCurrentRoadId();
                if (otherRoadId.equals(currentRoad.getId()) && headingDot >= 0.3) {
                    continue;
                }
                Road otherRoadObj = network.getRoad(otherRoadId).orElse(null);
                if (currentRoad.isConnector() && otherRoadObj != null && !otherRoadObj.isConnector()
                        && !otherRoadId.equals(firstNextId)) {
                    // Never brake for red-light queues on opposing/unrelated approach roads
                    continue;
                }
                if (!currentRoad.isConnector() && headingDot < 0.5) {
                    continue;
                }
                double dx = other.getX() - self.getX();
                double dy = other.getY() - self.getY();
                double fwd = dx * cosH + dy * sinH;
                double lat = -dx * sinH + dy * cosH;
                double halfOtherL = other.getLength() * 0.5;
                double halfOtherW = other.getWidth() * 0.5;
                double relSin = Math.abs(Math.sin(other.getHeading() - self.getHeading()));
                double relCos = Math.abs(headingDot);
                double otherProjFwd = relCos * halfOtherL + relSin * halfOtherW;
                double otherProjLat = relSin * halfOtherL + relCos * halfOtherW;
                if (currentRoad.isConnector() && otherRoadObj != null && otherRoadObj.isConnector()
                        && !otherRoadId.equals(currentRoad.getId())
                        && self.getSpeed() < 0.2 && other.getSpeed() < 0.2 && headingDot < 0.25
                        && !SpatialGrid.obbIntersects(self, other, 0.65)) {
                    double selfFrac = self.getPositionAlongRoad() / Math.max(1.0, currentRoad.getLengthMeters());
                    double otherFrac = other.getPositionAlongRoad() / Math.max(1.0, otherRoadObj.getLengthMeters());
                    if (selfFrac > otherFrac + 0.02 || (Math.abs(selfFrac - otherFrac) <= 0.02 && self.getId().compareTo(other.getId()) > 0)) {
                        continue;
                    }
                }
                double latBuf = currentRoad.isConnector() ? 0.45 : 0.40;
                // Only treat as a leader if genuinely ahead of our center and not a mutual side-by-side deadlock
                boolean aheadOfSelf = fwd > -otherProjFwd;
                if (aheadOfSelf && Math.abs(lat) < self.getWidth() * 0.5 + otherProjLat + latBuf) {
                    double gap = Math.max(0.05, fwd - halfSelfL - otherProjFwd);
                    if (gap < bestGap) {
                        bestGap = gap;
                        bestSpeed = Math.max(0.0, other.getSpeed() * headingDot);
                    }
                }
            }
        }
        return new double[] { bestGap, bestSpeed };
    }

    private boolean hasRoundaboutRingEntryConflict(JunctionConnector mergeConn, Vehicle self) {
        Road ringRoad = network.getRoad("R_I2_RING").orElse(null);
        if (ringRoad == null) {
            return false;
        }
        double ringLen = ringRoad.getLengthMeters();
        int maxCap = Math.max(8, (int) Math.floor((0.60 * ringLen) / 4.2));
        int ringCount = spatialGrid.getOnRoad("R_I2_RING").size();
        for (JunctionConnector c : network.connectorsAt("I2")) {
            if ("R_I2_RING".equals(c.getTo())) {
                ringCount += spatialGrid.getOnRoad(c.getId()).size();
            }
        }
        if (ringCount >= maxCap) {
            return true;
        }
        double mergePos = mergeConn.getToSetbackMeters();
        if (!spatialGrid.hasDownstreamEntryClearance(ringRoad, mergePos, self)) {
            return true;
        }
        double reqGapSec = (self.getType() == VehicleType.MOTORBIKE || self.getType() == VehicleType.RICKSHAW) ? 1.6 : 2.5;
        double tSelf = mergeConn.getLengthMeters() / Math.max(2.5, mergeConn.getSpeedLimitKmh() / 3.6);
        for (Vehicle other : spatialGrid.getOnRoad("R_I2_RING")) {
            double distBehind = (mergePos - other.getPositionAlongRoad() + ringLen) % ringLen;
            if (distBehind < 8.0) {
                return true;
            }
            double tOther = distBehind / Math.max(other.getSpeed(), 1.5);
            if (tOther < reqGapSec || Math.abs(tOther - tSelf) < reqGapSec) {
                return true;
            }
        }
        return false;
    }

    private boolean hasConflictingConnectorTraffic(JunctionConnector target, Vehicle self, double distToExit) {
        List<ConnectorConflict> conflicts = getConnectorConflicts(target);
        boolean isRoundabout = "I2".equals(target.getIntersectionId());
        boolean isYieldMovement = isRoundabout
                || target.getMovement() == JunctionConnector.Movement.RIGHT
                || target.getMovement() == JunctionConnector.Movement.U_TURN;
        for (ConnectorConflict c : conflicts) {
            for (Vehicle other : spatialGrid.getOnRoad(c.other.getId())) {
                if (other == self) {
                    continue;
                }
                double otherPos = other.getPositionAlongRoad();
                if (otherPos > c.otherCrossDist + other.getLength() + 1.0) {
                    continue;
                }
                if (!isYieldMovement && other.getSpeed() < 0.3) {
                    continue;
                }
                if (otherPos >= c.otherCrossDist - 3.5) {
                    return true;
                }
                if (other.getSpeed() < 0.5) {
                    continue;
                }
                if (!isYieldMovement) {
                    continue;
                }
                double tSelf = (distToExit + c.selfCrossDist) / Math.max(3.5, self.getSpeed());
                double tOther = Math.max(0.0, (c.otherCrossDist - otherPos) / other.getSpeed());
                if (tOther <= Math.min(2.6, tSelf + 0.8)) {
                    return true;
                }
            }
        }
        return false;
    }

    private List<ConnectorConflict> getConnectorConflicts(JunctionConnector target) {
        if (connectorConflicts.isEmpty()) {
            for (Intersection inter : network.getIntersections()) {
                List<JunctionConnector> conns = network.connectorsAt(inter.getId());
                for (JunctionConnector a : conns) {
                    List<ConnectorConflict> list = new ArrayList<>();
                    for (JunctionConnector b : conns) {
                        if (a == b) {
                            continue;
                        }
                        double[] cross = findClosestApproach(a.getPoints(), b.getPoints());
                        if (a.getTo().equals(b.getTo())) {
                            if (cross != null && cross[2] < 4.5) {
                                list.add(new ConnectorConflict(b, cross[0], cross[1]));
                            } else {
                                list.add(new ConnectorConflict(b, a.getLengthMeters(), b.getLengthMeters()));
                            }
                            continue;
                        }
                        if (cross != null && cross[2] < 4.8) {
                            list.add(new ConnectorConflict(b, cross[0], cross[1]));
                        }
                    }
                    connectorConflicts.put(a.getId(), list);
                }
            }
        }
        return connectorConflicts.getOrDefault(target.getId(), List.of());
    }

    private static double[] findClosestApproach(
            List<edu.uiu.aoop.traffic.model.RoadPoint> pa,
            List<edu.uiu.aoop.traffic.model.RoadPoint> pb) {
        if (pa.size() < 2 || pb.size() < 2) {
            return null;
        }
        double minDist = Double.POSITIVE_INFINITY;
        double bestSa = 0.0;
        double bestSb = 0.0;
        double sa = 0.0;
        for (int i = 0; i < pa.size(); i++) {
            if (i > 0) {
                sa += Math.hypot(pa.get(i).x() - pa.get(i - 1).x(), pa.get(i).y() - pa.get(i - 1).y());
            }
            double sb = 0.0;
            for (int j = 0; j < pb.size(); j++) {
                if (j > 0) {
                    sb += Math.hypot(pb.get(j).x() - pb.get(j - 1).x(), pb.get(j).y() - pb.get(j - 1).y());
                }
                double d = Math.hypot(pa.get(i).x() - pb.get(j).x(), pa.get(i).y() - pb.get(j).y());
                if (d < minDist) {
                    minDist = d;
                    bestSa = sa;
                    bestSb = sb;
                }
            }
        }
        return new double[] { bestSa, bestSb, minDist };
    }

    private VehicleSnapshot toSnapshot(Vehicle v) {
        LatLon geo = coordinateConverter.toLatLon(v.getX(), v.getY());
        return new VehicleSnapshot(
                v.getId(),
                v.getType(),
                v.getState().getType(),
                v.getDriverStyle().getName(),
                Math.round(geo.lat() * 1_000_000.0) / 1_000_000.0,
                Math.round(geo.lon() * 1_000_000.0) / 1_000_000.0,
                Math.round(v.getHeading() * 100.0) / 100.0,
                Math.round(v.getSpeed() * 3.6 * 10.0) / 10.0,
                v.getLength(),
                v.getWidth(),
                v.getAcceleration() < -0.5 || v.getState() == WaitingState.INSTANCE,
                v.getCurrentRoadId(),
                v.getLane(),
                Math.round(v.getTotalWaitSeconds() * 10.0) / 10.0,
                v.getIndicator());
    }

    private SimulationSnapshot buildSnapshot() {
        List<VehicleSnapshot> vehicleSnapshots = new ArrayList<>(vehicles.size());
        for (Vehicle v : vehicles) {
            vehicleSnapshots.add(toSnapshot(v));
        }

        List<SignalSnapshot> signalSnapshots = new ArrayList<>(signals.size());
        for (TrafficSignal s : signals) {
            signalSnapshots.add(new SignalSnapshot(
                    s.getIntersectionId(),
                    s.getNodeId(),
                    s.isPoliceOverrideActive(),
                    new LinkedHashMap<>(s.getApproachPhases())));
        }

        List<PedestrianSnapshot> pedSnapshots = new ArrayList<>(pedestrianManager.getPedestrians().size());
        for (Pedestrian p : pedestrianManager.getPedestrians()) {
            LatLon geo = coordinateConverter.toLatLon(p.getX(), p.getY());
            pedSnapshots.add(new PedestrianSnapshot(
                    p.getId(),
                    Math.round(geo.lat() * 1_000_000.0) / 1_000_000.0,
                    Math.round(geo.lon() * 1_000_000.0) / 1_000_000.0,
                    p.isJaywalking()));
        }

        int totalMins = (int) Math.floor(clockMinutesOfDay) % 1440;
        int simHour = totalMins / 60;
        int simMinute = totalMins % 60;
        String simClock = String.format("%02d:%02d", simHour, simMinute);

        return new SimulationSnapshot(
                tickCount,
                Math.round(simTimeSeconds * 10.0) / 10.0,
                running,
                speedMultiplier,
                signalStrategy.getName(),
                trafficProfile,
                dayType,
                simClock,
                simHour,
                chaosProfile.getChaosLevel(),
                Set.copyOf(activeScenarios),
                List.copyOf(eventLog),
                metricsCollector.getLatest(),
                List.copyOf(vehicleSnapshots),
                List.copyOf(signalSnapshots),
                List.copyOf(pedSnapshots));
    }

    private void notifyListeners(SimulationSnapshot snapshot) {
        for (SimulationListener listener : listeners) {
            listener.onSimulationTick(snapshot);
        }
    }
}
