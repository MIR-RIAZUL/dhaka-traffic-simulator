package edu.uiu.aoop.traffic.simulation;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.config.CoordinateConverter.LatLon;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.factory.VehicleSpawner;
import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.JunctionPath;
import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.model.RoadPoint;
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
import java.util.Comparator;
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
    private boolean headlessFastMode = false;
    private volatile boolean startEmpty = false;
    private volatile boolean visualJunctionGlide = true;
    private final Map<String, GlideEntry> glideEntries = new HashMap<>();
    private final Map<String, double[]> lastGlidePoses = new HashMap<>(); // [rx, ry, rh, len, wid]

    private record GlideEntry(String pathId, double entryLatOffset) {}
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
        glideEntries.clear();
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
                    if (ambRoad != null) {
                        other.yieldForAmbulance(
                                ambRoad,
                                spatialGrid.getOnRoad(ambRoad.getId()),
                                other.getLane() > 0,
                                other.getLane() < ambRoad.getLanes() - 1);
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
        // Gentle 12% base speed reduction during daytime/peak for calmer motion (keep off-peak/free-flow in [20, 35])
        boolean isNight = simHour >= 20 || simHour < 6;
        if (!isNight && trafficProfile != TrafficProfile.OFF_PEAK) {
            baseSpeedMult *= 0.88;
        }
        baseSpeedMult *= speedScaleMultiplierOverride;
        if (isNight) {
            baseSpeedMult *= IdmModel.NIGHT_SPEED_MULTIPLIER;
        }
        double nightHeadwayMult = isNight ? IdmModel.NIGHT_HEADWAY_MULTIPLIER : 1.0;
        double effectiveHeadwayMult = modifiers.getHeadwayMultiplier() * nightHeadwayMult * headwayMultiplierOverride;

        Node kbNode = network.getNode("N_KARWAN_BAZAR").orElse(null);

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
            SignalPhase phase = roadClosed
                    ? SignalPhase.RED
                    : (signal != null ? signal.getPhaseForApproach(road.getId()) : SignalPhase.GREEN);

            // Karwan Bazar roundabout entry yielding when not under police override
            if (phase == SignalPhase.GREEN && kbNode != null && signal != null
                    && ("I2".equals(signal.getIntersectionId()) || "I_KARWAN_BAZAR".equals(signal.getIntersectionId()))
                    && !signal.isPoliceOverrideActive()
                    && road.getLengthMeters() - vehicle.getPositionAlongRoad() <= 28.0) {
                List<Vehicle> nearKb = spatialGrid.queryNearby(kbNode.getX(), kbNode.getY(), 28.0);
                boolean circulating = false;
                for (Vehicle other : nearKb) {
                    if (other != vehicle && !other.getCurrentRoadId().equals(road.getId()) && other.getSpeed() > 1.2) {
                        Road otherRoad = network.getRoad(other.getCurrentRoadId()).orElse(null);
                        if (otherRoad != null && (otherRoad.getLengthMeters() - other.getPositionAlongRoad() <= 22.0
                                || other.getPositionAlongRoad() <= 22.0)) {
                            circulating = true;
                            break;
                        }
                    }
                }
                if (circulating) {
                    phase = SignalPhase.RED;
                }
            }

            int nextIdx = vehicle.getRoute().indexOf(road.getId()) + 1;
            String nextRoadId = (nextIdx > 0 && nextIdx < vehicle.getRoute().size())
                    ? vehicle.getRoute().get(nextIdx)
                    : null;
            Road nextRoadObj = nextRoadId != null ? network.getRoad(nextRoadId).orElse(null) : null;
            // Right-turn oncoming-flow yield in LHT at signalized junctions (I1, I3, I4)
            if (phase == SignalPhase.GREEN && nextRoadObj != null && signal != null
                    && !"I2".equals(signal.getIntersectionId())
                    && !"I_KARWAN_BAZAR".equals(signal.getIntersectionId())
                    && !signal.isPoliceOverrideActive()
                    && road.getLengthMeters() - vehicle.getPositionAlongRoad() <= 20.0) {
                Node fromN = network.getNode(road.getFromNodeId()).orElse(null);
                Node toN = network.getNode(road.getToNodeId()).orElse(null);
                Node nextToN = network.getNode(nextRoadObj.getToNodeId()).orElse(null);
                if (fromN != null && toN != null && nextToN != null) {
                    double dx1 = toN.getX() - fromN.getX();
                    double dy1 = toN.getY() - fromN.getY();
                    double dx2 = nextToN.getX() - toN.getX();
                    double dy2 = nextToN.getY() - toN.getY();
                    double l1 = Math.hypot(dx1, dy1);
                    double l2 = Math.hypot(dx2, dy2);
                    double cross = (l1 > 1e-3 && l2 > 1e-3) ? (dx1 * dy2 - dy1 * dx2) / (l1 * l2) : 0.0;
                    if (cross > 0.35) {
                        for (Vehicle other : spatialGrid.queryNearby(toN.getX(), toN.getY(), 26.0)) {
                            if (other != vehicle
                                    && !other.getCurrentRoadId().equals(road.getId())
                                    && !other.getCurrentRoadId().equals(nextRoadId)
                                    && other.getSpeed() > 1.5) {
                                Road otherRoad = network.getRoad(other.getCurrentRoadId()).orElse(null);
                                if (otherRoad != null && otherRoad.getToNodeId().equals(road.getToNodeId())
                                        && otherRoad.getLengthMeters() - other.getPositionAlongRoad() <= 25.0) {
                                    phase = SignalPhase.RED;
                                    break;
                                }
                            }
                        }
                    }
                }
            }
            boolean downstreamClear = nextRoadObj == null
                    || spatialGrid.hasDownstreamEntryClearance(nextRoadObj, vehicle);
            // Cross-road & glided-space collision guard inside junctions and roundabout (independent of visualJunctionGlide flag)
            double[] myGlide = computeGlidedRenderPose(vehicle);
            if (myGlide != null) {
                lastGlidePoses.put(vehicle.getId(), new double[] {
                        myGlide[0], myGlide[1], myGlide[2], vehicle.getLength(), vehicle.getWidth()
                });
            } else {
                lastGlidePoses.remove(vehicle.getId());
            }
            if (downstreamClear && phase == SignalPhase.GREEN
                    && (road.getLengthMeters() - vehicle.getPositionAlongRoad() <= 18.0
                        || vehicle.getPositionAlongRoad() <= 18.0)) {
                double vx = myGlide != null ? myGlide[0] : vehicle.getX();
                double vy = myGlide != null ? myGlide[1] : vehicle.getY();
                double vh = myGlide != null ? myGlide[2] : vehicle.getHeading();
                double cosH = Math.cos(vh);
                double sinH = Math.sin(vh);
                double checkRange = vehicle.getLength() + 5.0;
                for (Vehicle other : spatialGrid.queryNearby(vehicle.getX(), vehicle.getY(), checkRange)) {
                    if (other == vehicle || other.getCurrentRoadId().equals(road.getId()) || other.getSpeed() <= 1.2) {
                        continue;
                    }
                    double[] og = lastGlidePoses.get(other.getId());
                    double ox = og != null ? og[0] : other.getX();
                    double oy = og != null ? og[1] : other.getY();
                    double dx = ox - vx;
                    double dy = oy - vy;
                    double fwd = dx * cosH + dy * sinH;
                    double lat = Math.abs(-dx * sinH + dy * cosH);
                    double minLatSep = (vehicle.getWidth() + other.getWidth()) * 0.5 + 0.40;
                    if (fwd > 0.2 && fwd < other.getLength() + 2.2 && lat < minLatSep
                            && other.getId().compareTo(vehicle.getId()) < 0) {
                        downstreamClear = false;
                        phase = SignalPhase.RED;
                        break;
                    }
                }
                if (downstreamClear) {
                    for (Map.Entry<String, double[]> e : lastGlidePoses.entrySet()) {
                        String oid = e.getKey();
                        if (oid.equals(vehicle.getId())) {
                            continue;
                        }
                        double[] og = e.getValue();
                        if (myGlide == null && og == null) {
                            continue;
                        }
                        double dx = og[0] - vx;
                        double dy = og[1] - vy;
                        double fwd = dx * cosH + dy * sinH;
                        double lat = Math.abs(-dx * sinH + dy * cosH);
                        double minLatSep = (vehicle.getWidth() + og[4]) * 0.5 + 0.45;
                        if (fwd > 0.2 && fwd < og[3] + 2.2 && lat < minLatSep
                                && (myGlide == null || oid.compareTo(vehicle.getId()) < 0)) {
                            downstreamClear = false;
                            phase = SignalPhase.RED;
                            break;
                        }
                    }
                }
            }
            if (downstreamClear && phase == SignalPhase.RED
                    && road.getLengthMeters() - vehicle.getPositionAlongRoad() <= 20.0) {
                Node toNode = network.getNode(road.getToNodeId()).orElse(null);
                if (toNode != null) {
                    for (Vehicle other : spatialGrid.queryNearby(toNode.getX(), toNode.getY(), 14.0)) {
                        if (other != vehicle && !other.getCurrentRoadId().equals(road.getId())) {
                            downstreamClear = false;
                            break;
                        }
                    }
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

            boolean turningApproach = nextRoadId != null
                    && (road.getId().startsWith("R_MAIN_") != nextRoadId.startsWith("R_MAIN_"));

            double pedDist = pedestrianManager.nearestBlockingDistance(vehicle, road, phase);
            double roadSpecificMult = modifiers.getRoadSpeedOverrides().getOrDefault(road.getId(), 1.0);
            double effectiveSpeedMult = baseSpeedMult * modifiers.getSpeedMultiplier() * roadSpecificMult;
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
                    metricsCollector);

            if (vehicle.getPositionAlongRoad() >= road.getLengthMeters()) {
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
                if (!spatialGrid.hasDownstreamEntryClearance(nextRoad, vehicle)) {
                    // Hold at exit until entry space clears (prevents cross-road overlap)
                    vehicle.moveWithIdm(0.0, road, sameRoad, SignalPhase.RED, false, pedDist,
                            rightCurbReduction, effectiveSpeedMult, effectiveHeadwayMult,
                            modifiers.getBrakingFactor(), chaosProfile, random);
                } else if (!vehicle.advanceToNextRoad(nextRoad)) {
                    metricsCollector.recordVehicleCompleted(
                            vehicle.getTotalWaitSeconds(), vehicle.getType(), vehicle.getTotalTravelSeconds());
                    iterator.remove();
                    continue;
                } else {
                    spatialGrid.addOnRoad(vehicle);
                }
            }
            if (!headlessFastMode || !ambulances.isEmpty() || "R_MAIN_SB_1".equals(vehicle.getCurrentRoadId())
                    || "R_MAIN_NB_2".equals(vehicle.getCurrentRoadId())
                    || "R_KB_W_IN".equals(vehicle.getCurrentRoadId())
                    || "R_KB_E_IN".equals(vehicle.getCurrentRoadId())) {
                updateVehicleCoordinates(vehicle);
            }
        }

        spatialGrid.rebuild(vehicles);
        if (headlessFastMode) {
            if (tickCount % 15 == 0) {
                metricsCollector.onSimulationTickFast(vehicles, pedestrianManager.getPedestrians().size());
            }
        } else {
            notifyListeners(buildSnapshot());
        }
    }

    private static boolean hasSpawnClearance(Map<String, List<Vehicle>> byRoadLane, Vehicle candidate) {
        List<Vehicle> existing = byRoadLane.get(candidate.getCurrentRoadId() + "#" + candidate.getLane());
        if (existing == null || existing.isEmpty()) {
            return true;
        }
        Vehicle rearmost = existing.get(0);
        return (rearmost.getPositionAlongRoad() - rearmost.getLength()) > 2.2;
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
        if (from != null && to != null) {
            vehicle.updateSpatialPosition(from, to, road);
        }
    }

    private static Vehicle findVehicleAhead(Vehicle self, List<Vehicle> sortedLaneVehicles) {
        for (int i = 0; i < sortedLaneVehicles.size(); i++) {
            if (sortedLaneVehicles.get(i) == self) {
                return (i + 1 < sortedLaneVehicles.size()) ? sortedLaneVehicles.get(i + 1) : null;
            }
        }
        return null;
    }

    private static boolean isLaneClear(
            Map<String, List<Vehicle>> byRoadLane, String roadId, int targetLane, Vehicle self) {
        if (targetLane < 0) {
            return false;
        }
        List<Vehicle> targetVehicles = byRoadLane.get(roadId + "#" + targetLane);
        if (targetVehicles == null) {
            return true;
        }
        double clearance = self.getLength() + 3.0;
        for (Vehicle other : targetVehicles) {
            if (Math.abs(other.getPositionAlongRoad() - self.getPositionAlongRoad()) < clearance) {
                return false;
            }
        }
        return true;
    }

    private VehicleSnapshot toSnapshot(Vehicle v) {
        double renderX = v.getX();
        double renderY = v.getY();
        double renderHeading = v.getHeading();
        if (visualJunctionGlide) {
            double[] glided = lastGlidePoses.get(v.getId());
            if (glided != null) {
                renderX = glided[0];
                renderY = glided[1];
                renderHeading = glided[2];
            }
        }
        LatLon geo = coordinateConverter.toLatLon(renderX, renderY);
        return new VehicleSnapshot(
                v.getId(),
                v.getType(),
                v.getState().getType(),
                v.getDriverStyle().getName(),
                Math.round(geo.lat() * 10_000_000.0) / 10_000_000.0,
                Math.round(geo.lon() * 10_000_000.0) / 10_000_000.0,
                Math.round(renderHeading * 1_000.0) / 1_000.0,
                Math.round(v.getSpeed() * 3.6 * 10.0) / 10.0,
                v.getLength(),
                v.getWidth(),
                v.getAcceleration() < -0.5 || v.getState() == WaitingState.INSTANCE,
                v.getCurrentRoadId(),
                v.getLane(),
                Math.round(v.getTotalWaitSeconds() * 10.0) / 10.0);
    }

    public boolean isVisualJunctionGlide() {
        return visualJunctionGlide;
    }

    public void setVisualJunctionGlide(boolean visualJunctionGlide) {
        this.visualJunctionGlide = visualJunctionGlide;
    }

    private double[] computeGlidedRenderPose(Vehicle v) {
        List<String> route = v.getRoute();
        int idx = v.getRouteIndex();
        String curRoadId = v.getCurrentRoadId();
        Road curRoad = network.getRoad(curRoadId).orElse(null);
        if (curRoad == null || route.isEmpty()) {
            return null;
        }
        double pos = v.getPositionAlongRoad();
        JunctionPath jp = null;
        double dInWindow = 0.0;

        if (idx + 1 < route.size()) {
            String nextRoadId = route.get(idx + 1);
            JunctionPath candidate = network.getJunctionPath(curRoadId, nextRoadId).orElse(null);
            if (candidate != null) {
                double h = candidate.windowHalfMeters();
                double distToEnd = Math.max(0.0, curRoad.getLengthMeters() - pos);
                if (distToEnd < h) {
                    jp = candidate;
                    dInWindow = Math.max(0.0, h - distToEnd);
                }
            }
        }
        if (jp == null && idx > 0) {
            String prevRoadId = route.get(idx - 1);
            JunctionPath candidate = network.getJunctionPath(prevRoadId, curRoadId).orElse(null);
            if (candidate != null) {
                double bOut = candidate.exitWindowMeters();
                if (pos < bOut) {
                    jp = candidate;
                    dInWindow = candidate.windowHalfMeters() + Math.max(0.0, pos);
                }
            }
        }
        if (jp == null || jp.points().size() < 2) {
            glideEntries.remove(v.getId());
            return null;
        }

        double w = jp.windowHalfMeters() + jp.exitWindowMeters();
        double u = w > 1e-6 ? Math.max(0.0, Math.min(1.0, dInWindow / w)) : 0.0;
        double curLat = v.getEffectiveLateralOffset();
        GlideEntry prevEntry = glideEntries.get(v.getId());
        if (prevEntry == null || !prevEntry.pathId().equals(jp.id())) {
            prevEntry = new GlideEntry(jp.id(), curLat);
            glideEntries.put(v.getId(), prevEntry);
        }
        double latOffset = (1.0 - u) * prevEntry.entryLatOffset() + u * curLat;
        if (jp.id().startsWith("JP_I2_")) {
            latOffset = Math.max(-3.1, Math.min(3.1, latOffset));
        }

        double targetArc = u * jp.length();
        List<RoadPoint> pts = jp.points();
        double walked = 0.0;
        for (int i = 0; i < pts.size() - 1; i++) {
            RoadPoint a = pts.get(i);
            RoadPoint b = pts.get(i + 1);
            double dx = b.x() - a.x();
            double dy = b.y() - a.y();
            double segLen = Math.hypot(dx, dy);
            if (walked + segLen >= targetArc || i == pts.size() - 2) {
                double ratio = segLen > 1e-6 ? Math.max(0.0, Math.min(1.0, (targetArc - walked) / segLen)) : 0.0;
                double cx = a.x() + dx * ratio;
                double cy = a.y() + dy * ratio;
                double hCur = Math.atan2(dy, dx);
                double heading = hCur;
                if (i + 1 < pts.size() - 1) {
                    RoadPoint c = pts.get(i + 2);
                    double hNext = Math.atan2(c.y() - b.y(), c.x() - b.x());
                    double dH = hNext - hCur;
                    while (dH > Math.PI) dH -= 2.0 * Math.PI;
                    while (dH < -Math.PI) dH += 2.0 * Math.PI;
                    heading = hCur + dH * Math.max(0.0, ratio - 0.5);
                }
                double nx = Math.sin(heading);
                double ny = -Math.cos(heading);
                return new double[] {cx + nx * latOffset, cy + ny * latOffset, heading};
            }
            walked += segLen;
        }
        return null;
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
