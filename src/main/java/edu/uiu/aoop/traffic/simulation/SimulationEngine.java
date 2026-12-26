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
import edu.uiu.aoop.traffic.strategy.RecommendedSignalStrategy;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Fixed-timestep (~30 ticks/s) traffic simulation engine coordinating vehicles,
 * signals, scenarios, chaos, and observers.
 */
@Service
public class SimulationEngine {

    private static final Logger log = LoggerFactory.getLogger(SimulationEngine.class);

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
    /** Anchored glide arc mapping per junction path: [dStop, arcStop, dNode, arcNode]. */
    private final Map<String, double[]> glideAnchorCache = new HashMap<>();
    private final Map<String, double[]> lastGlidePoses = new HashMap<>(); // [rx, ry, rh, len, wid]
    /** Seconds each vehicle has been stopped inside a junction (deadlock escape). */
    private final Map<String, Vehicle> vehicleById = new HashMap<>();
    /** Vehicle currently granted a one-at-a-time escape from a junction deadlock. */
    private String escapeVehicleId = null;
    private long escapeUntilTick = -1;
    /** Seconds each vehicle has been guard-held while its signal is green / inside. */
    private final Map<String, Double> guardHeldSeconds = new HashMap<>();
    /** Vehicles currently in a counted blocked-junction event (once per event, not per tick). */
    private final java.util.Set<String> blockedJunctionVehicleIds = new java.util.HashSet<>();
    /** Per-tick cache of projected glide poses (guard was recomputing per pair). */
    private final Map<String, JunctionCollisionGuard.Pose> projectedPoseCache = new HashMap<>();
    /** Last-tick blocker trace per ambulance id, for proving why it held/moved. */
    private final Map<String, String> ambulanceBlockerReasons = new HashMap<>();

    /** Diagnostic: every flag that held or released each ambulance last tick. */
    public synchronized Map<String, String> getAmbulanceBlockerReasons() {
        return Map.copyOf(ambulanceBlockerReasons);
    }

    private record GlideEntry(String pathId, double entryLatOffset) {}
    private volatile boolean warmingUp = false;
    private volatile int warmupGeneration = 0;
    private volatile int warmStartProgress = 0;
    private ChaosProfile chaosProfile = new ChaosProfile(60);
    private SignalStrategy signalStrategy = new FixedTimeStrategy();
    /** Last Green Light plan applied, so RECOMMENDED can be restored (demo). */
    private Map<String, RecommendedSignalStrategy.Timing> lastRecommendedPlan = null;
    private volatile boolean running = false;
    private volatile int speedMultiplier = 1;
    /** Last engine-loop failure, surfaced in snapshots instead of freezing silently. */
    private volatile String lastError = null;
    /** Id of the scenario broken-down bus, if currently spawned. */
    private String brokenBusId = null;
    /** True while the broken-down bus is waiting for a clear spawn slot. */
    private boolean pendingBrokenBus = false;
    private int pendingAmbulanceDispatches = 0;
    /** Demand whose entry was blocked; retried each tick, never discarded. */
    private final Deque<Vehicle> pendingSpawns = new ArrayDeque<>();
    private static final int MAX_PENDING_SPAWNS = 300;
    /** True once the bus has spawned for the current scenario activation (one-shot). */
    private boolean brokenBusSpawnedForActivation = false;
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
            // Via setScenarios (not direct field access) so scenario side
            // effects such as the broken-down bus actually happen headlessly.
            engine.setScenarios(scenarios);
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
        try {
            for (int i = 0; i < 750; i++) {
                step(FIXED_DT_SECONDS);
            }
        } catch (RuntimeException e) {
            recordError("Initial warm-up failed", e);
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
        if (warmingUp) {
            return; // second Start during warm-up must not run live ticks
        }
        if (!headless && !startEmpty && tickCount == 0) {
            startWarmupThenPlayAsync();
            return;
        }
        running = true;
    }

    private void startWarmupThenPlayAsync() {
        warmingUp = true;
        int generation = ++warmupGeneration;
        warmStartProgress = 0;
        Thread t = new Thread(() -> {
            final int totalTicks = 15 * 60 * 30; // 15 simulated minutes to steady state
            final int batch = 450;
            try {
                for (int done = 0; done < totalTicks && warmingUp && generation == warmupGeneration; done += batch) {
                    int steps = Math.min(batch, totalTicks - done);
                    synchronized (SimulationEngine.this) {
                        if (!warmingUp || generation != warmupGeneration) {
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
                    if (warmingUp && generation == warmupGeneration) {
                        warmingUp = false;
                        warmStartProgress = 100;
                        running = true;
                        logEvent("Warm start complete (15m steady-state preloaded)");
                        notifyListeners(buildSnapshot());
                    }
                }
            } catch (Exception e) {
                if (generation == warmupGeneration) {
                    warmingUp = false;
                }
                recordError("Warm start failed", e);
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
        warmupGeneration++;
        warmingUp = false;
        running = false;
    }

    public synchronized void reset() {
        warmupGeneration++;
        warmingUp = false;
        warmStartProgress = 0;
        running = false;
        lastError = null;
        brokenBusId = null;
        pendingBrokenBus = false;
        pendingAmbulanceDispatches = 0;
        pendingSpawns.clear();
        brokenBusSpawnedForActivation = false;
        vehicles.clear();
        glideEntries.clear();
        lastGlidePoses.clear();
        guardHeldSeconds.clear();
        blockedJunctionVehicleIds.clear();
        escapeVehicleId = null;
        escapeUntilTick = -1;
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
        // A reset must not silently drop an active broken-down-bus scenario
        // (config load does setScenarios(...) then reset()).
        if (activeScenarios.contains(ScenarioType.BROKEN_DOWN_BUS)) {
            triggerBrokenDownBus();
        }
        notifyListeners(buildSnapshot());
    }

    public synchronized void setSpeedMultiplier(int multiplier) {
        if (multiplier != 1 && multiplier != 2 && multiplier != 5) {
            throw new IllegalArgumentException("Speed multiplier must be 1, 2 or 5, got " + multiplier);
        }
        this.speedMultiplier = multiplier;
    }

    public int getSpeedMultiplier() {
        return speedMultiplier;
    }

    public boolean isRunning() {
        return running;
    }

    public String getLastError() {
        return lastError;
    }

    public synchronized void setSignalStrategy(String strategyName) {
        if (strategyName == null) {
            throw new IllegalArgumentException("Signal strategy is required (FIXED or ADAPTIVE)");
        }
        switch (strategyName.trim().toUpperCase()) {
            case "ADAPTIVE" -> this.signalStrategy = new AdaptiveStrategy();
            case "FIXED" -> this.signalStrategy = new FixedTimeStrategy();
            case "RECOMMENDED" -> {
                // Restore the last applied Green Light plan (demo stop must
                // put RECOMMENDED back, not silently fall back to FIXED).
                if (lastRecommendedPlan == null || lastRecommendedPlan.isEmpty()) {
                    throw new IllegalArgumentException(
                            "RECOMMENDED needs a timing plan; use POST /api/simulation/apply-recommendation");
                }
                this.signalStrategy = new RecommendedSignalStrategy(lastRecommendedPlan);
            }
            default -> throw new IllegalArgumentException(
                    "Unknown signal strategy '" + strategyName + "' (expected FIXED or ADAPTIVE)");
        }
        for (TrafficSignal signal : signals) {
            signal.setStrategy(this.signalStrategy);
            if (this.signalStrategy instanceof RecommendedSignalStrategy recommended) {
                RecommendedSignalStrategy.Timing timing =
                        recommended.getTimings().get(signal.getIntersectionId());
                if (timing != null) {
                    applyGreenWaveOffset(signal, timing, tickCount > 0);
                }
            }
        }
        logEvent("Signal strategy set to " + this.signalStrategy.getName());
    }

    public synchronized String getStrategyName() {
        return signalStrategy.getName();
    }

    public synchronized SignalStrategy getSignalStrategy() {
        return signalStrategy;
    }

    /**
     * Installs a Green Light recommended plan: per-intersection greens plus
     * green-wave offsets. Offset semantics: this intersection's main green
     * starts {@code offsetSeconds} after the reference (first) junction's, so
     * a platoon travelling at the predicted speed arrives on green. Exact
     * only when cycle lengths match; otherwise it is the standard approximate
     * coordination used in practice.
     */
    public synchronized void applyRecommendedPlan(Map<String, RecommendedSignalStrategy.Timing> plan) {
        RecommendedSignalStrategy strategy = new RecommendedSignalStrategy(plan);
        for (String intersectionId : plan.keySet()) {
            if (network.getIntersection(intersectionId).isEmpty()) {
                throw new IllegalArgumentException("Unknown intersectionId '" + intersectionId + "'");
            }
        }
        this.signalStrategy = strategy;
        this.lastRecommendedPlan = Map.copyOf(plan);
        for (TrafficSignal signal : signals) {
            signal.setStrategy(strategy);
            RecommendedSignalStrategy.Timing timing = plan.get(signal.getIntersectionId());
            if (timing != null) {
                applyGreenWaveOffset(signal, timing, tickCount > 0);
            }
        }
        logEvent("Recommended signal plan applied to " + plan.size() + " intersection(s)");
        notifyListeners(buildSnapshot());
    }

    private void applyGreenWaveOffset(TrafficSignal signal, RecommendedSignalStrategy.Timing timing) {
        applyGreenWaveOffset(signal, timing, false);
    }

    private void applyGreenWaveOffset(
            TrafficSignal signal, RecommendedSignalStrategy.Timing timing, boolean live) {
        double main = timing.mainGreenSeconds() / 2.0;
        double cross = timing.crossGreenSeconds() / 2.0;
        // 12 stages: each direction green split, 2s yellow + 1s all-red each.
        double cycle = 2.0 * (main + cross) + 12.0;
        double position = (cycle - (timing.offsetSeconds() % cycle)) % cycle;
        TrafficSignal.CycleStage[] stages = TrafficSignal.CycleStage.values();
        for (TrafficSignal.CycleStage stage : stages) {
            double duration = stage.isGreen()
                    ? (stage.name().startsWith("MAIN") ? main : cross)
                    : stage.isYellow() ? 2.0 : 1.0;
            if (position < duration) {
                if (live) {
                    signal.requestStageElapsed(stage, position);
                } else {
                    signal.setStageElapsed(stage, position);
                }
                return;
            }
            position -= duration;
        }
        if (live) {
            signal.requestStageElapsed(TrafficSignal.CycleStage.MAIN_GREEN, 0.0);
        } else {
            signal.setStageElapsed(TrafficSignal.CycleStage.MAIN_GREEN, 0.0);
        }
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
        if (dayType == null) {
            throw new IllegalArgumentException("dayType is required (WEEKDAY, FRIDAY or WEEKEND)");
        }
        if (hour < 0 || hour > 23) {
            throw new IllegalArgumentException("hour must be 0-23, got " + hour);
        }
        if (minute < 0 || minute > 59) {
            throw new IllegalArgumentException("minute must be 0-59, got " + minute);
        }
        this.dayType = dayType;
        int h = hour;
        int m = minute;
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
        if (hour < 0 || hour > 23) {
            throw new IllegalArgumentException("hour must be 0-23, got " + hour);
        }
        this.clockMinutesOfDay = hour * 60.0;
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
        if (level < 0 || level > 100) {
            throw new IllegalArgumentException("Chaos level must be 0-100, got " + level);
        }
        this.chaosProfile = new ChaosProfile(level);
    }

    public synchronized int getChaosLevel() {
        return chaosProfile.getChaosLevel();
    }

    public synchronized TrafficProfile getTrafficProfile() {
        return trafficProfile;
    }

    public synchronized DayType getDayType() {
        return dayType;
    }

    public synchronized double getClockMinutesOfDay() {
        return clockMinutesOfDay;
    }

    public synchronized void setSpawnRate(double spawnRate) {
        if (!Double.isFinite(spawnRate) || spawnRate < 0.0 || spawnRate > 30.0) {
            throw new IllegalArgumentException("Spawn rate must be between 0 and 30 vehicles/s, got " + spawnRate);
        }
        spawner.setSpawnRatePerSecond(spawnRate);
    }

    /** Traffic-mix override for spawning (null clears back to per-arm demand.json mix). */
    public synchronized void setTrafficMix(Map<VehicleType, Double> mix) {
        spawner.setTrafficMixOverride(mix);
    }

    public synchronized Map<VehicleType, Double> getTrafficMix() {
        return spawner.getEffectiveTrafficMix();
    }

    public synchronized boolean hasTrafficMixOverride() {
        return spawner.getTrafficMixOverride() != null;
    }

    /** Driver-style mix override (null clears back to the 35/40/25 default). */
    public synchronized void setDriverMix(Map<String, Double> mix) {
        spawner.setDriverMixOverride(mix);
    }

    public synchronized Map<String, Double> getDriverMix() {
        return spawner.getEffectiveDriverMix();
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
        boolean wasBrokenBus = activeScenarios.contains(ScenarioType.BROKEN_DOWN_BUS);
        activeScenarios.clear();
        if (scenarios == null || scenarios.isEmpty()) {
            activeScenarios.add(ScenarioType.NORMAL);
        } else {
            activeScenarios.addAll(scenarios);
        }
        reconcileBrokenDownBus(wasBrokenBus);
        logEvent("Scenarios loaded: " + activeScenarios);
    }

    /**
     * Keeps the broken-down bus vehicle in sync with the scenario flag on
     * every path that changes scenarios (toggle, config load, headless
     * setup): spawn on activation, remove on deactivation.
     */
    private void reconcileBrokenDownBus(boolean wasActive) {
        boolean isActive = activeScenarios.contains(ScenarioType.BROKEN_DOWN_BUS);
        if (isActive && !wasActive) {
            brokenBusSpawnedForActivation = false;
            triggerBrokenDownBus();
        } else if (!isActive && wasActive) {
            removeBrokenDownBus();
        }
    }

    private void removeBrokenDownBus() {
        pendingBrokenBus = false;
        pendingAmbulanceDispatches = 0;
        brokenBusSpawnedForActivation = false;
        if (brokenBusId != null) {
            vehicles.removeIf(v -> v.getId().equals(brokenBusId));
            glideEntries.remove(brokenBusId);
            lastGlidePoses.remove(brokenBusId);
            logEvent("Broken-down bus removed (" + brokenBusId + ")");
            brokenBusId = null;
            spatialGrid.rebuild(vehicles);
        }
    }

    public synchronized boolean toggleScenario(ScenarioType type) {
        if (type == null) {
            throw new IllegalArgumentException("Scenario type is required");
        }
        boolean wasBrokenBus = activeScenarios.contains(ScenarioType.BROKEN_DOWN_BUS);
        if (type == ScenarioType.NORMAL) {
            activeScenarios.clear();
            activeScenarios.add(ScenarioType.NORMAL);
            reconcileBrokenDownBus(wasBrokenBus);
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
        }
        reconcileBrokenDownBus(wasBrokenBus);
        return enabled;
    }

    /** Result of an ambulance dispatch request: dispatched now, or queued for auto-retry. */
    public record AmbulanceDispatch(String status, String message, VehicleSnapshot ambulance) {}

    /**
     * Dispatches an ambulance into the clearest entry lane (both through
     * entries, every lane). If every entry is blocked by a queue right now,
     * the dispatch is queued and retried every tick until a lane clears --
     * it never fails with a conflict and never spawns overlapped into a
     * queue. In a jam the ambulance then queues behind traffic as usual.
     */
    public synchronized AmbulanceDispatch spawnAmbulance() {
        VehicleSnapshot ambulance = trySpawnAmbulance();
        if (ambulance != null) {
            return new AmbulanceDispatch("DISPATCHED", "Ambulance dispatched.", ambulance);
        }
        if (pendingAmbulanceDispatches >= 3) {
            return new AmbulanceDispatch("QUEUED",
                    "Ambulances already queued: entry lanes are jammed, they will enter as soon as a lane clears.",
                    null);
        }
        pendingAmbulanceDispatches++;
        logEvent("Ambulance dispatch queued: entry lanes blocked, auto-retrying");
        return new AmbulanceDispatch("QUEUED",
                "Entry lanes are jammed right now; ambulance queued and will enter automatically as soon as a lane clears.",
                null);
    }

    public synchronized int getPendingAmbulanceDispatches() {
        return pendingAmbulanceDispatches;
    }

    /** Vehicles whose spawn entry is blocked and waiting for clearance. */
    public synchronized int getPendingSpawnCount() {
        return pendingSpawns.size();
    }

    private VehicleSnapshot trySpawnAmbulance() {
        spatialGrid.rebuild(vehicles);
        for (List<String> route : spawner.ambulanceRoutes()) {
            Road entryRoad = network.getRoad(route.get(0)).orElse(null);
            if (entryRoad == null) {
                continue;
            }
            int preferredLane = Math.max(0, entryRoad.getLanes() - 1);
            for (int attempt = 0; attempt < entryRoad.getLanes(); attempt++) {
                int lane = (preferredLane + attempt) % entryRoad.getLanes();
                Vehicle ambulance = spawner.spawnAmbulanceOnRoute(route, lane);
                if (ambulance == null) {
                    continue;
                }
                ambulance.ensureLateralInitialized(entryRoad);
                if (spatialGrid.hasSpawnClearance(ambulance)) {
                    updateVehicleCoordinates(ambulance);
                    vehicles.add(ambulance);
                    spatialGrid.addOnRoad(ambulance);
                    logEvent("Emergency Ambulance dispatched (" + ambulance.getId() + ")");
                    return toSnapshot(ambulance);
                }
            }
        }
        return null;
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
        if (Thread.currentThread().isInterrupted()) {
            // Job cancel/timeout interrupts the worker; headless loops
            // (compare, sweep, calibration, recommendation) must stop
            // instead of running to completion on a cancelled job.
            throw new java.util.concurrent.CancellationException(
                    "Simulation step interrupted (job cancelled or timed out)");
        }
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

        // 1a. Queued ambulance dispatch retries each tick until an entry clears.
        while (pendingAmbulanceDispatches > 0 && trySpawnAmbulance() != null) {
            pendingAmbulanceDispatches--;
        }

        // 1b. Broken-down bus waiting for a clear slot retries each tick.
        if (pendingBrokenBus && activeScenarios.contains(ScenarioType.BROKEN_DOWN_BUS)) {
            triggerBrokenDownBus();
        }

        // 2. Spawn new vehicles if entry envelope has physical space (no
        // overlap). Blocked demand waits in a queue and retries next tick
        // instead of being discarded, which skewed congested comparisons.
        List<Vehicle> candidates = spawner.trySpawn(
                dt, random, vehicles.size() + pendingSpawns.size(), MAX_VEHICLES, modifiers);
        for (Vehicle v : candidates) {
            if (pendingSpawns.size() < MAX_PENDING_SPAWNS) {
                pendingSpawns.addLast(v);
            }
        }
        boolean spawnedAny = false;
        Iterator<Vehicle> pendingIt = pendingSpawns.iterator();
        while (pendingIt.hasNext() && vehicles.size() < MAX_VEHICLES) {
            Vehicle v = pendingIt.next();
            Road spawnRoad = network.getRoad(v.getCurrentRoadId()).orElse(null);
            v.ensureLateralInitialized(spawnRoad);
            if (spatialGrid.hasSpawnClearance(v)) {
                updateVehicleCoordinates(v);
                vehicles.add(v);
                spatialGrid.addOnRoad(v);
                pendingIt.remove();
                spawnedAny = true;
            }
        }
        if (spawnedAny) {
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
            if (road != null && road.getLengthMeters() - ambulance.getPositionAlongRoad() <= 190.0) {
                TrafficSignal signal = signalsByRoadId.get(road.getId());
                if (signal != null) {
                    signal.preemptForApproach(road.getId());
                }
            }
            // Conditional yield: vehicles ahead on this road (and just past
            // the junction on the ambulance's exit road) move aside only
            // where a real gap exists; in a jam they keep creeping and the
            // ambulance queues behind -- it never ghosts through bodies.
            String ambNextRoad = ambulance.getRouteIndex() + 1 < ambulance.getRoute().size()
                    ? ambulance.getRoute().get(ambulance.getRouteIndex() + 1) : null;
            for (Vehicle other : spatialGrid.queryNearby(ambulance.getX(), ambulance.getY(), 70.0)) {
                if (other == ambulance || other.getType() == VehicleType.AMBULANCE) {
                    continue;
                }
                boolean aheadSameRoad = other.getCurrentRoadId().equals(ambulance.getCurrentRoadId())
                        && other.getPositionAlongRoad() > ambulance.getPositionAlongRoad()
                        && other.getPositionAlongRoad() - ambulance.getPositionAlongRoad() <= 65.0;
                boolean aheadExitRoad = ambNextRoad != null
                        && other.getCurrentRoadId().equals(ambNextRoad)
                        && other.getPositionAlongRoad() <= 55.0;
                if ((aheadSameRoad || aheadExitRoad)
                        && Math.abs(other.getLateralOffsetMeters() - ambulance.getLateralOffsetMeters()) < 3.6) {
                    Road ambRoad = network.getRoad(other.getCurrentRoadId()).orElse(null);
                    if (ambRoad != null) {
                        other.yieldForAmbulance(
                                ambRoad,
                                spatialGrid.getOnRoad(ambRoad.getId()),
                                ambulance.getLateralOffsetMeters());
                    }
                }
            }
        }

        // 4. Update pedestrian agents (hourly demand & rain crossing speed)
        double pedDemandMult = (trafficProfile == TrafficProfile.OFF_PEAK
                ? 0.25
                : timeOfDayProfile.getSpawnMultiplier(dayType, simHour, simMinute))
                * pedestrianDemandMultiplierOverride;
        pedestrianManager.update(dt, pedDemandMult, modifiers.getPedestrianSpeedMultiplier(), chaosProfile, random, signalsByRoadId, vehicles, lastGlidePoses);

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

        // Network node id is N_KB (the old "N_KARWAN_BAZAR" lookup always
        // returned null, so roundabout entry yielding never ran).
        Node kbNode = network.getNode("N_KB")
                .or(() -> network.getNode("N_KARWAN_BAZAR"))
                .orElse(null);

        // 5. Move vehicles with IDM, continuous lateral filtering, junction rules,
        // stops & pedestrians
        // Refresh every junction-space pose first, so the collision guard
        // sees current positions for all vehicles, not a mix of this tick's
        // and last tick's poses depending on processing order.
        vehicleById.clear();
        projectedPoseCache.clear();
        for (Vehicle v : vehicles) {
            vehicleById.put(v.getId(), v);
            double[] g = computeGlidedRenderPose(v);
            if (g != null) {
                lastGlidePoses.put(v.getId(), new double[] {
                        g[0], g[1], g[2], v.getLength(), v.getWidth(),
                        g.length > 3 && g[3] > 0.5 ? 1.0 : 0.0, v.getSpeed()
                });
            } else {
                lastGlidePoses.remove(v.getId());
            }
        }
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

            // Karwan Bazar roundabout entry yielding when not under police
            // override. Ambulances are exempt: with a preempted green and a
            // clear ring they must not sit at the zebra; the collision
            // guard below still holds them on any actual body conflict.
            if (phase == SignalPhase.GREEN && kbNode != null && signal != null
                    && vehicle.getType() != VehicleType.AMBULANCE
                    && "I2".equals(signal.getIntersectionId())
                    && !signal.isPoliceOverrideActive()
                    && road.getLengthMeters() - vehicle.getPositionAlongRoad() <= 30.0) {
                List<Vehicle> nearKb = spatialGrid.queryNearby(kbNode.getX(), kbNode.getY(), 42.0);
                boolean circulating = false;
                for (Vehicle other : nearKb) {
                    if (other != vehicle && !other.getCurrentRoadId().equals(road.getId())) {
                        Road otherRoad = network.getRoad(other.getCurrentRoadId()).orElse(null);
                        // Circulating = already past its stop line or on an exit
                        // arm; stopped circulating vehicles count too, otherwise
                        // entries drive into a queued bus on the ring.
                        boolean otherEntering = otherRoad != null
                                && otherRoad.getToNodeId().equals(kbNode.getId());
                        // Circulating means on an exit arm near the ring, or
                        // already past its stop line and moving into the ring.
                        // A stopped queue waiting at another arm's stop line is
                        // NOT circulating: counting it made every arm yield to
                        // every other arm forever, freezing the roundabout
                        // empty with queues on all approaches.
                        if (otherRoad != null && (otherEntering
                                        ? other.getSpeed() > 0.5
                                                && otherRoad.getLengthMeters() - other.getPositionAlongRoad()
                                                        < 3.0
                                        : other.getPositionAlongRoad() <= 24.0)) {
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
                    && !"I2".equals(signal.getIntersectionId())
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
                                    && other.getSpeed() > 2.5) {
                                Road otherRoad = network.getRoad(other.getCurrentRoadId()).orElse(null);
                                if (otherRoad != null && otherRoad.getToNodeId().equals(road.getToNodeId())
                                        && otherRoad.getLengthMeters() - other.getPositionAlongRoad() <= 18.0) {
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
            // Measured exit clearance before the collision guard overwrites
            // downstreamClear with its own yield verdict. The ambulance
            // red-pass gate must judge the exit by this measured value:
            // using the guard-polluted flag meant a guard yield converted
            // to a stop-line hold blocked the red pass forever, even with
            // the roundabout and exit completely clear (Karwan Bazar pic).
            boolean measuredDownstreamClear = downstreamClear;
            // Cross-road oriented-body collision guard inside junctions and
            // the roundabout. Unlike the old forward-only check it tests the
            // full body (length x width, so buses block properly) against
            // every conflicting vehicle -- stopped or moving, ahead or
            // crossing -- with speed-based lookahead and junction priority
            // (see JunctionCollisionGuard). Independent of the glide flag:
            // glide poses are the true junction-space positions either way.
            double[] myGlide = computeGlidedRenderPose(vehicle);
            boolean myInside = myGlide != null && myGlide.length > 3 && myGlide[3] > 0.5;
            if (myGlide != null) {
                lastGlidePoses.put(vehicle.getId(), new double[] {
                        myGlide[0], myGlide[1], myGlide[2], vehicle.getLength(), vehicle.getWidth(),
                        myInside ? 1.0 : 0.0, vehicle.getSpeed()
                });
            } else {
                lastGlidePoses.remove(vehicle.getId());
            }
            // Guard only vehicles approaching/entering a junction (glide
            // window or near the road end). Vehicles that just exited onto
            // a stretch must clear away under IDM following, not be
            // guard-held by entering traffic behind them.
            boolean nearJunction = myGlide != null
                    || road.getLengthMeters() - vehicle.getPositionAlongRoad() <= 45.0
                    || vehicle.getPositionAlongRoad() <= 25.0;
            boolean guardHold = false;
            boolean guardYieldSameRoad = false;
            boolean guardActualOverlap = false;
            boolean guardConvertedToStopLine = false;
            String guardBlockerId = null;
            // Deadlock escape bookkeeping: a vehicle stopped inside a
            // junction for >10s is granted priority over the guard (one at
            // a time, longest-stuck first) so it can clear the box instead
            // of blocking it sideways forever. IDM leader following still
            // applies, so it cannot drive through a same-road queue.
            // No drive-through escape for a stopped vehicle in the box:
            // guard priority is antisymmetric (exactly one of a conflicting
            // pair yields), so it is waiting on a queue/signal and forcing
            // it forward only creates overlap. Escape is decided below by
            // guardHeldSeconds (held stopped >8s), not a separate counter.
            if (!(myInside && vehicle.getSpeed() < 0.15)
                    && vehicle.getId().equals(escapeVehicleId) && vehicle.getSpeed() > 1.0) {
                escapeVehicleId = null;
            }
            boolean escaping = vehicle.getId().equals(escapeVehicleId) && tickCount <= escapeUntilTick;
            if (nearJunction) {
                JunctionCollisionGuard.Pose myPose = new JunctionCollisionGuard.Pose(
                        myGlide != null ? myGlide[0] : vehicle.getX(),
                        myGlide != null ? myGlide[1] : vehicle.getY(),
                        myGlide != null ? myGlide[2] : vehicle.getHeading(),
                        vehicle.getLength(), vehicle.getWidth());
                double myLook = Math.max(vehicle.getSpeed() < 0.15 ? 0.5 : 6.0, Math.min(20.0, vehicle.getSpeed() * 1.6));
                double[] myProjGlide = computeGlidedRenderPoseAt(vehicle, myLook);
                JunctionCollisionGuard.Pose myProj = myProjGlide != null
                        ? new JunctionCollisionGuard.Pose(myProjGlide[0], myProjGlide[1], myProjGlide[2],
                                vehicle.getLength(), vehicle.getWidth())
                        : myPose.projected(myLook);
                // Swept path: sample my glide arc through the junction so
                // entry is reserved against the whole turning path, not
                // just one projected endpoint (merge/exit conflicts at
                // Bangla Motor slipped between endpoint checks).
                java.util.List<JunctionCollisionGuard.Pose> mySweep = new java.util.ArrayList<>();
                mySweep.add(myProj);
                if (myGlide != null && !myInside) {
                    double distToEnd = Math.max(0.0, road.getLengthMeters() - vehicle.getPositionAlongRoad());
                    double[] deltas = {myLook * 0.5, distToEnd + 8.0, distToEnd + 18.0};
                    for (double d : deltas) {
                        if (d <= 1.0 || d > 55.0) continue;
                        double[] gp = computeGlidedRenderPoseAt(vehicle, d);
                        if (gp != null) {
                            mySweep.add(new JunctionCollisionGuard.Pose(gp[0], gp[1], gp[2],
                                    vehicle.getLength(), vehicle.getWidth()));
                        }
                    }
                }
                java.util.Set<String> checked = new java.util.HashSet<>();
                // All vehicles in junction space, same road included: glide
                // paths of same-approach vehicles turning different ways
                // converge, and IDM road-frame following cannot see that.
                for (Map.Entry<String, double[]> e : lastGlidePoses.entrySet()) {
                    String oid = e.getKey();
                    if (oid.equals(vehicle.getId()) || !checked.add(oid)) {
                        continue;
                    }
                    double[] og = e.getValue();
                    if (Math.hypot(og[0] - myPose.frontX(), og[1] - myPose.frontY()) > 55.0) {
                        continue;
                    }
                    JunctionCollisionGuard.Pose otherPose = new JunctionCollisionGuard.Pose(
                            og[0], og[1], og[2], og[3], og[4]);
                    boolean otherInside = og.length > 5 && og[5] > 0.5;
                    double otherSpeed = og.length > 6 ? og[6] : 0.0;
                    Vehicle otherVeh = vehicleById.get(oid);
                    JunctionCollisionGuard.Pose otherProj = projectedPoseCache.get(oid);
                    if (otherProj == null && otherVeh != null) {
                        double oLook = Math.max(0.0, Math.min(10.0, otherSpeed * 0.8));
                        double[] ogProj = computeGlidedRenderPoseAt(otherVeh, oLook);
                        otherProj = ogProj != null
                                ? new JunctionCollisionGuard.Pose(ogProj[0], ogProj[1], ogProj[2], og[3], og[4])
                                : otherPose.projected(oLook);
                        projectedPoseCache.put(oid, otherProj);
                    }
                    // Same-road, same-direction neighbours: guard with zero
                    // clearance only. Adjacent-lane buses sit inside the
                    // 0.8m cross-traffic clearance of each other, so the
                    // full clearance serialised every lane and stopped
                    // queues discharging side by side; actual body overlap
                    // (filtering into a bus) is still held.
                    double guardClearance = otherVeh != null
                            && otherVeh.getCurrentRoadId().equals(road.getId())
                            && Math.cos(myPose.heading() - otherPose.heading()) > 0.85
                            ? 0.0 : JunctionCollisionGuard.CLEARANCE_METERS;
                    boolean yield = false;
                    boolean iAmAmbulance = vehicle.getType() == VehicleType.AMBULANCE;
                    boolean otherAmbulance = otherVeh != null
                            && otherVeh.getType() == VehicleType.AMBULANCE;
                    for (int si = 0; si < mySweep.size(); si++) {
                        if (si > 0 && !otherInside) continue;
                        JunctionCollisionGuard.Pose sweepPose = mySweep.get(si);
                        // Ambulance priority, conditional: cross traffic
                        // yields before entering its path; the ambulance
                        // itself is held only by an actual body in the way
                        // (jam), never ghosting through it. That includes a
                        // body in its PROJECTED turning path (diagonal /
                        // cross traffic): checking only the current pose
                        // let it drive diagonally into a red car and brake
                        // only on contact, bodies already overlapping.
                        // Same-road queues stay IDM's job (clearance 0).
                        boolean conflict = iAmAmbulance
                                ? ambulanceGuardConflict(vehicle, road, otherVeh,
                                        myPose, sweepPose, otherPose, guardClearance)
                                : escaping
                                ? JunctionCollisionGuard.bodiesOverlap(myPose, otherPose, 0.0)
                                : JunctionCollisionGuard.shouldYieldProjected(myPose, sweepPose, vehicle.getSpeed(),
                                        myInside, vehicle.getId(), otherPose, otherProj, otherSpeed, otherInside, oid,
                                        guardClearance)
                                        || (otherAmbulance && !myInside
                                                && JunctionCollisionGuard.bodiesOverlap(
                                                        sweepPose, otherProj != null ? otherProj : otherPose,
                                                        JunctionCollisionGuard.CLEARANCE_METERS));
                        if (conflict) {
                            yield = true;
                            break;
                        }
                    }
                    if (yield) {
                        guardHold = true;
                        guardBlockerId = oid + "@" + (otherVeh != null ? otherVeh.getCurrentRoadId() : "?");
                        guardYieldSameRoad = guardClearance <= 0.0;
                        guardActualOverlap = escaping;
                        downstreamClear = false;
                        phase = SignalPhase.RED;
                        break;
                    }
                }
                if (!guardHold) {
                    for (Vehicle other : spatialGrid.queryNearby(myPose.frontX(), myPose.frontY(), 50.0)) {
                        if (other == vehicle || checked.contains(other.getId())
                                || lastGlidePoses.containsKey(other.getId())) {
                            continue;
                        }
                        // Same-road pairs near a junction are guarded too:
                        // filtering motorbikes/rickshaws squeezing alongside
                        // a bus on the approach overlapped it before the
                        // glide window even started.
                        double guardClearance = other.getCurrentRoadId().equals(road.getId())
                                && Math.cos(vehicle.getHeading() - other.getHeading()) > 0.85
                                ? 0.0 : JunctionCollisionGuard.CLEARANCE_METERS;
                        JunctionCollisionGuard.Pose otherPose = new JunctionCollisionGuard.Pose(
                                other.getX(), other.getY(), other.getHeading(),
                                other.getLength(), other.getWidth());
                        boolean iAmAmbulance = vehicle.getType() == VehicleType.AMBULANCE;
                        boolean otherAmbulance = other.getType() == VehicleType.AMBULANCE;
                        if (iAmAmbulance
                                ? ambulanceGuardConflict(vehicle, road, other,
                                        myPose, myProj, otherPose, guardClearance)
                                : escaping
                                ? JunctionCollisionGuard.bodiesOverlap(myPose, otherPose, 0.0)
                                : JunctionCollisionGuard.shouldYieldProjected(myPose, myProj, vehicle.getSpeed(),
                                        myInside, vehicle.getId(), otherPose, null, other.getSpeed(), false,
                                        other.getId(), guardClearance)
                                        || (otherAmbulance && !myInside
                                                && JunctionCollisionGuard.bodiesOverlap(myProj, otherPose,
                                                        JunctionCollisionGuard.CLEARANCE_METERS))) {
                            guardHold = true;
                            guardBlockerId = other.getId() + "@" + other.getCurrentRoadId();
                            guardYieldSameRoad = guardClearance <= 0.0;
                            guardActualOverlap = escaping;
                            downstreamClear = false;
                            phase = SignalPhase.RED;
                            break;
                        }
                    }
                }
            }
            // Stop-line discipline: a cross-traffic guard yield BEFORE the
            // stop line must not freeze the vehicle wherever it happens to
            // be on the road. Convert it to a signal stop: IDM creeps the
            // front bumper to the painted stop line (before the zebra) and
            // queues there; when the conflict clears it discharges at once.
            double distToStopLine = (road.getLengthMeters() - road.getStopLineBufferMeters())
                    - vehicle.getPositionAlongRoad();
            if (guardHold && !myInside && !guardYieldSameRoad && !guardActualOverlap && distToStopLine > 0.2) {
                guardHold = false;
                guardConvertedToStopLine = true;
                phase = SignalPhase.RED;
                downstreamClear = false;
            }
            // Deadlock escape: multi-vehicle guard cycles (A yields B, B
            // yields C, C yields A) cannot be resolved pairwise. A vehicle
            // stopped in the box / on the zebra, or held at the stop line on
            // green, for >8s is granted a one-at-a-time escape so traffic
            // always eventually moves; actual body overlap still holds it
            // (no driving through another vehicle), IDM following applies.
            boolean signalGreenNow = signal != null
                    && signal.getPhaseForApproach(road.getId()) == SignalPhase.GREEN;
            // Right-turn yield / guard / pedestrian holds can starve a
            // vehicle at the stop line through whole green phases while
            // oncoming flow never gaps. Stopped at the line on green with
            // a forced red for >12s also earns the escape.
            boolean greenStarved = signalGreenNow && (phase == SignalPhase.RED || !downstreamClear)
                    && distToStopLine >= -2.0 && distToStopLine <= 3.0;
            boolean heldStopped = (guardHold || guardConvertedToStopLine || greenStarved)
                    && vehicle.getSpeed() < 0.15;
            if (heldStopped) {
                // One blocked-junction count per blocking event: record on
                // entry into the held state, re-arm only after it clears.
                if ((myInside || distToStopLine < 0.0)
                        && blockedJunctionVehicleIds.add(vehicle.getId())) {
                    metricsCollector.recordBlockedJunction();
                }
                double held = guardHeldSeconds.merge(vehicle.getId(), dt, Double::sum);
                boolean signalGreen = signal != null
                        && signal.getPhaseForApproach(road.getId()) == SignalPhase.GREEN;
                if (held > (greenStarved && !guardHold ? 6.0 : 8.0)
                        && (myInside || distToStopLine < 0.0 || signalGreen)
                        && (escapeVehicleId == null || tickCount > escapeUntilTick)) {
                    escapeVehicleId = vehicle.getId();
                    escapeUntilTick = tickCount + 150;
                    guardHeldSeconds.remove(vehicle.getId());
                }
            } else if (!guardHold && !guardConvertedToStopLine && !greenStarved) {
                guardHeldSeconds.remove(vehicle.getId());
                blockedJunctionVehicleIds.remove(vehicle.getId());
            }
            if (vehicle.getId().equals(escapeVehicleId) && tickCount <= escapeUntilTick
                    && !guardActualOverlap) {
                guardHold = false;
                guardConvertedToStopLine = false;
                boolean signalGreen = signal != null
                        && signal.getPhaseForApproach(road.getId()) == SignalPhase.GREEN;
                if (phase == SignalPhase.RED && signalGreen) {
                    // Clear the box even if the phase turned red while stuck
                    // in it; entering traffic still guard-yields to this body.
                    phase = SignalPhase.GREEN;
                    // Re-measure downstream: the guard forced it false, and
                    // keeping that forced value froze the escaping vehicle
                    // on green even with a clear exit. Measured clearance
                    // still stops it entering a genuinely blocked exit.
                    downstreamClear = nextRoadObj == null
                            || spatialGrid.hasDownstreamEntryClearance(nextRoadObj, vehicle);
                }
            }
            if (downstreamClear && phase == SignalPhase.RED
                    && vehicle.getType() != VehicleType.AMBULANCE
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
            if (vehicle.getType() == VehicleType.BUS && vehicle.getLane() == 0
                    && road.getLengthMeters() - vehicle.getPositionAlongRoad() > 70.0
                    && !vehicle.hasStoppedAtBusZone(road.getId())) {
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
                if (vehicle.getLane() == 0 && pos >= 35.0
                        && pos <= Math.max(40.0, road.getLengthMeters() - 80.0)) {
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
            if (nextRoadObj != null) {
                double pedNext = pedestrianManager.nearestBlockingDistanceAhead(
                        vehicle, nextRoadObj, road.getLengthMeters() - vehicle.getPositionAlongRoad());
                pedDist = Math.min(pedDist, pedNext);
            }
            // Ambulance priority is highest -- above signal, police and
            // normal vehicles -- but never through a body: on red it
            // searches for a clear side lane and passes slowly only when
            // that lane, the exit, the zebra and the conflicting flow are
            // all genuinely clear. No space: it queues like everyone else.
            String redPassBlocker = vehicle.getType() == VehicleType.AMBULANCE
                    ? ambulanceRedPassBlocker(vehicle, road, nextRoadObj, sameRoad,
                            measuredDownstreamClear, pedDist)
                    : null;
            boolean ambulanceRedPass = vehicle.getType() == VehicleType.AMBULANCE
                    && phase == SignalPhase.RED && !roadClosed && !guardHold
                    && redPassBlocker == null;
            if (vehicle.getType() == VehicleType.AMBULANCE) {
                ambulanceBlockerReasons.put(vehicle.getId(),
                        "road=" + road.getId()
                        + " pos=" + Math.round(vehicle.getPositionAlongRoad() * 10.0) / 10.0
                        + " speed=" + Math.round(vehicle.getSpeed() * 100.0) / 100.0
                        + " phase=" + phase
                        + " guardHold=" + guardHold
                        + " guardConverted=" + guardConvertedToStopLine
                        + " guardBlocker=" + guardBlockerId
                        + " downstreamMeasured=" + measuredDownstreamClear
                        + " downstream=" + downstreamClear
                        + " pedDist=" + (Double.isInfinite(pedDist) ? "inf"
                                : String.valueOf(Math.round(pedDist * 10.0) / 10.0))
                        + " distToStop=" + Math.round(distToStopLine * 10.0) / 10.0
                        + " redPass=" + ambulanceRedPass
                        + " redPassBlocker=" + redPassBlocker
                        + " escaping=" + escaping);
            }
            if (ambulanceRedPass) {
                phase = SignalPhase.GREEN;
                // Restore the measured exit clearance for IDM: keeping the
                // guard-forced false made moveWithIdm stop at the line on
                // the very green the red pass had just granted.
                downstreamClear = true;
                vehicle.setEmergencySpeedCapMps(4.0); // slow, careful crossing
            } else {
                vehicle.setEmergencySpeedCapMps(Double.POSITIVE_INFINITY);
            }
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
                    metricsCollector,
                    guardHold);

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
                    // Hold at exit until entry space clears (prevents cross-road
                    // overlap). Clamp position and zero speed: a dt=0 IDM call
                    // kept the old speed, so the vehicle crept past the road
                    // length on the next tick.
                    vehicle.holdAtRoadEnd(road.getLengthMeters());
                } else if (!vehicle.advanceToNextRoad(nextRoad)) {
                    metricsCollector.recordVehicleCompleted(
                            vehicle.getTotalWaitSeconds(), vehicle.getType(), vehicle.getTotalTravelSeconds());
                    iterator.remove();
                    continue;
                } else {
                    spatialGrid.addOnRoad(vehicle);
                }
            }
            // Always refresh planar coordinates: the collision guard and
            // spatial grid read x/y, and stale coordinates on non-whitelisted
            // roads made same-road approach overlaps invisible to the guard.
            updateVehicleCoordinates(vehicle);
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

    /**
     * Safe red-signal ambulance pass: clear lane to the stop line, clear
     * exit, nobody on/near the zebra ahead, and no conflicting traffic
     * body in or entering the junction. Stopped cross queues at their own
     * stop line do not block (they yield); moving conflicting flow does.
     */
    private String ambulanceRedPassBlocker(Vehicle ambulance, Road road, Road nextRoad,
            List<Vehicle> sameRoad, boolean downstreamClear, double pedDist) {
        if (nextRoad == null) {
            return "no-next-road";
        }
        if (!downstreamClear) {
            return "exit-blocked:" + nextRoad.getId();
        }
        double stopLinePos = road.getLengthMeters() - road.getStopLineBufferMeters();
        double distToStop = stopLinePos - ambulance.getPositionAlongRoad();
        if (distToStop > 70.0) {
            return "far-from-stop-line"; // approach normally; preemption works meanwhile
        }
        if (pedDist >= 0.0 && pedDist <= Math.max(0.0, distToStop) + 14.0) {
            return "pedestrian-ahead:" + Math.round(pedDist * 10.0) / 10.0;
        }
        if (!ambulance.hasClearLaneToStopLine(sameRoad, road)) {
            return "no-clear-lane-to-stop-line";
        }
        boolean turning = road.getId().startsWith("R_MAIN_") != nextRoad.getId().startsWith("R_MAIN_");
        boolean mainAxis = road.getId().startsWith("R_MAIN_");
        // Ambulance swept path through the junction/roundabout arc, sampled
        // along its actual glide route. A body blocks the pass only when it
        // is really in that path. The old blanket rule (any vehicle flagged
        // inside on any arm entering this node) let a stopped queue head
        // just past another arm's stop line block the ambulance forever,
        // even with the ring completely clear in front of it.
        java.util.List<JunctionCollisionGuard.Pose> sweptPath = new java.util.ArrayList<>();
        double distToRoadEnd = Math.max(0.0, road.getLengthMeters() - ambulance.getPositionAlongRoad());
        for (double d = 0.0; d <= distToRoadEnd + 20.0; d += 4.0) {
            double[] gp = computeGlidedRenderPoseAt(ambulance, d);
            if (gp != null) {
                sweptPath.add(new JunctionCollisionGuard.Pose(
                        gp[0], gp[1], gp[2], ambulance.getLength(), ambulance.getWidth()));
            }
        }
        for (Vehicle other : vehicles) {
            if (other == ambulance || other.getCurrentRoadId().equals(road.getId())) {
                continue;
            }
            double[] glide = lastGlidePoses.get(other.getId());
            if (glide != null && !sweptPath.isEmpty()) {
                JunctionCollisionGuard.Pose otherPose = new JunctionCollisionGuard.Pose(
                        glide[0], glide[1], glide[2], glide[3], glide[4]);
                if (bodyInSweptPath(sweptPath, otherPose)) {
                    // a body is really in the ambulance path; queue, never ghost
                    return "body-in-path:" + other.getId() + "@" + other.getCurrentRoadId();
                }
            }
            if (other.getCurrentRoadId().equals(nextRoad.getId())) {
                continue; // exit queue: measured downstream clearance already judged it
            }
            Road otherRoad = network.getRoad(other.getCurrentRoadId()).orElse(null);
            if (otherRoad == null) {
                continue;
            }
            boolean enteringSameNode = otherRoad.getToNodeId().equals(road.getToNodeId());
            if (!enteringSameNode || other.getSpeed() <= 1.0) {
                continue;
            }
            boolean conflictingAxis = turning
                    || otherRoad.getId().startsWith("R_MAIN_") != mainAxis;
            double otherDistToStop = (otherRoad.getLengthMeters()
                    - otherRoad.getStopLineBufferMeters()) - other.getPositionAlongRoad();
            TrafficSignal otherSignal = signalsByRoadId.get(otherRoad.getId());
            SignalPhase otherPhase = otherSignal != null
                    ? otherSignal.getPhaseForApproach(otherRoad.getId()) : SignalPhase.GREEN;
            // Moving conflicting flow blocks only when it may legally enter
            // (green/yellow) or is already past its stop line. A vehicle
            // still approaching its own red must stop and yield to the
            // ambulance; counting it froze the red pass in rush hour, where
            // some vehicle is always moving within 30 m of a stop line.
            if (conflictingAxis && otherDistToStop <= 30.0
                    && (otherPhase != SignalPhase.RED || otherDistToStop < 0.0)) {
                return "conflicting-flow:" + other.getId() + "@" + other.getCurrentRoadId();
            }
        }
        return null; // clear
    }

    /**
     * Ambulance guard conflict: held only by a body really in its way.
     * A same-road vehicle beside/behind it (filtering neighbour whose body
     * already overlaps sideways) must NOT hard-hold it: at Karwan Bazar the
     * ambulance lane-changed past the queue, ended beside V180 with bodies
     * touching, and guardHold froze it at the clear roundabout forever
     * (escape could not help, red pass requires !guardHold). Moving
     * forward separates them; IDM leader following + the no-overlap
     * invariant still stop it driving into a same-road leader ahead.
     * Cross-road bodies in the current/projected path still hold it.
     */
    static boolean ambulanceGuardConflict(Vehicle ambulance, Road road, Vehicle other,
            JunctionCollisionGuard.Pose myPose, JunctionCollisionGuard.Pose sweepPose,
            JunctionCollisionGuard.Pose otherPose, double guardClearance) {
        boolean sameRoad = other != null && other.getCurrentRoadId().equals(road.getId())
                && guardClearance <= 0.0;
        if (sameRoad) {
            boolean otherAhead = other.getPositionAlongRoad() - other.getLength()
                    > ambulance.getPositionAlongRoad() - 0.5;
            return otherAhead && JunctionCollisionGuard.bodiesOverlap(myPose, otherPose, 0.0);
        }
        return JunctionCollisionGuard.bodiesOverlap(myPose, otherPose, 0.0)
                || JunctionCollisionGuard.bodiesOverlap(sweepPose, otherPose, 0.2);
    }

    /** True when another body overlaps any sampled pose of the ambulance path. */
    static boolean bodyInSweptPath(java.util.List<JunctionCollisionGuard.Pose> sweptPath,
            JunctionCollisionGuard.Pose otherPose) {
        for (JunctionCollisionGuard.Pose pose : sweptPath) {
            if (JunctionCollisionGuard.bodiesOverlap(pose, otherPose, 0.2)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasSpawnClearance(Map<String, List<Vehicle>> byRoadLane, Vehicle candidate) {
        List<Vehicle> existing = byRoadLane.get(candidate.getCurrentRoadId() + "#" + candidate.getLane());
        if (existing == null || existing.isEmpty()) {
            return true;
        }
        Vehicle rearmost = existing.get(0);
        return (rearmost.getPositionAlongRoad() - rearmost.getLength()) > 2.2;
    }

    /**
     * Spawns the stalled bus mid-segment with a real clearance check. If every
     * candidate slot is occupied it stays pending and retries each tick
     * (never spawns overlapped). One-shot per activation: after its 25s
     * breakdown it drives off and is not respawned until re-enabled.
     */
    private void triggerBrokenDownBus() {
        if (brokenBusSpawnedForActivation) {
            pendingBrokenBus = false;
            return;
        }
        Road road = network.getRoad(BrokenDownBusScenario.TARGET_ROAD_ID).orElse(null);
        if (road == null) {
            log.warn("Broken-down bus target road {} not in network", BrokenDownBusScenario.TARGET_ROAD_ID);
            return;
        }
        spatialGrid.rebuild(vehicles);
        double basePos = Math.max(25.0, Math.min(road.getLengthMeters() - 25.0, road.getLengthMeters() * 0.45));
        double[] positions = {basePos, basePos + 30.0, basePos - 30.0, basePos + 60.0, basePos - 60.0};
        for (double pos : positions) {
            if (pos < 15.0 || pos > road.getLengthMeters() - 15.0) {
                continue;
            }
            for (int lane = 0; lane < Math.max(1, road.getLanes()); lane++) {
                Vehicle bus = spawner.spawnBusOnRoad(
                        BrokenDownBusScenario.TARGET_ROAD_ID,
                        List.of("R_MAIN_SB_2", "R_MAIN_SB_3", "R_MAIN_SB_4"));
                if (bus == null) {
                    return;
                }
                // spawnBusOnRoad always uses lane 0; lateral position follows
                // the lane, so set position then check overlap in road frame.
                bus.setPositionAlongRoad(pos);
                bus.ensureLateralInitialized(road);
                if (lane > 0) {
                    double laneCenter = (lane - (road.getLanes() - 1) / 2.0) * Vehicle.LANE_WIDTH_METERS;
                    bus.setLane(lane);
                    bus.setLateralOffsetMeters(laneCenter);
                }
                if (spatialGrid.hasNoOverlapAtPosition(bus)) {
                    bus.triggerBreakdown(25.0);
                    updateVehicleCoordinates(bus);
                    vehicles.add(bus);
                    spatialGrid.addOnRoad(bus);
                    brokenBusId = bus.getId();
                    brokenBusSpawnedForActivation = true;
                    pendingBrokenBus = false;
                    logEvent("Broken-down bus blocking " + BrokenDownBusScenario.TARGET_ROAD_ID + " for 25s");
                    return;
                }
            }
        }
        if (!pendingBrokenBus) {
            logEvent("Broken-down bus waiting for a clear slot on " + BrokenDownBusScenario.TARGET_ROAD_ID);
        }
        pendingBrokenBus = true;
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
        } catch (Exception e) {
            // Never freeze silently: log, surface in snapshot/event log, and
            // pause so the failure is visible instead of repeating every tick.
            running = false;
            recordError("Simulation paused after engine error", e);
            try {
                notifyListeners(buildSnapshot());
            } catch (Exception notifyFailure) {
                log.error("Failed to broadcast error state", notifyFailure);
            }
        }
    }

    private void recordError(String context, Throwable e) {
        log.error(context, e);
        lastError = context + ": " + e;
        logEvent("ERROR: " + context + " (" + e.getMessage() + ")");
    }

    private void initSignals() {
        List<Intersection> intersections = network.getIntersections();
        for (int i = 0; i < intersections.size(); i++) {
            Intersection intersection = intersections.get(i);
            double offset = (i * 12.0) % 55.0;
            TrafficSignal signal = new TrafficSignal(intersection, signalStrategy, offset);
            if (signalStrategy instanceof RecommendedSignalStrategy recommended) {
                RecommendedSignalStrategy.Timing timing = recommended.getTimings().get(intersection.getId());
                if (timing != null) {
                    applyGreenWaveOffset(signal, timing);
                }
            }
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
                Math.round(v.getTotalWaitSeconds() * 10.0) / 10.0,
                indicatorFor(v));
    }

    /**
     * Turn indicator derived from the vehicle's actual route: within 45 m of
     * the junction where its route turns, LEFT/RIGHT by turn geometry
     * (local frame is +x east, +y south, so positive cross product is a
     * right turn). Straight-on or far from the junction: NONE. Never faked.
     */
    private String indicatorFor(Vehicle v) {
        List<String> route = v.getRoute();
        int idx = v.getRouteIndex();
        if (idx + 1 >= route.size()) {
            return "NONE";
        }
        Road road = network.getRoad(v.getCurrentRoadId()).orElse(null);
        Road nextRoad = network.getRoad(route.get(idx + 1)).orElse(null);
        if (road == null || nextRoad == null) {
            return "NONE";
        }
        if (road.getLengthMeters() - v.getPositionAlongRoad() > 45.0) {
            return "NONE";
        }
        Node from = network.getNode(road.getFromNodeId()).orElse(null);
        Node to = network.getNode(road.getToNodeId()).orElse(null);
        Node nextTo = network.getNode(nextRoad.getToNodeId()).orElse(null);
        if (from == null || to == null || nextTo == null) {
            return "NONE";
        }
        double dx1 = to.getX() - from.getX();
        double dy1 = to.getY() - from.getY();
        double dx2 = nextTo.getX() - to.getX();
        double dy2 = nextTo.getY() - to.getY();
        double l1 = Math.hypot(dx1, dy1);
        double l2 = Math.hypot(dx2, dy2);
        if (l1 < 1e-3 || l2 < 1e-3) {
            return "NONE";
        }
        double cross = (dx1 * dy2 - dy1 * dx2) / (l1 * l2);
        if (cross > 0.35) {
            return "RIGHT";
        }
        if (cross < -0.35) {
            return "LEFT";
        }
        return "NONE";
    }

    public boolean isVisualJunctionGlide() {
        return visualJunctionGlide;
    }

    public void setVisualJunctionGlide(boolean visualJunctionGlide) {
        this.visualJunctionGlide = visualJunctionGlide;
    }

    /**
     * Junction-space pose {frontX, frontY, heading, insideJunctionFlag}.
     * The front bumper follows the junction path by arc length; heading is
     * the front-to-rear chord along the path, so a long bus yaws gradually
     * like a real turning bus instead of snapping to each segment tangent
     * and appearing to slide sideways across the median.
     */
    private double[] computeGlidedRenderPose(Vehicle v) {
        return computeGlidedRenderPoseAt(v, 0.0);
    }

    /** Glide pose if the vehicle were {@code deltaMeters} further along its route. */
    private double[] computeGlidedRenderPoseAt(Vehicle v, double deltaMeters) {
        List<String> route = v.getRoute();
        int idx = v.getRouteIndex();
        String curRoadId = v.getCurrentRoadId();
        Road curRoad = network.getRoad(curRoadId).orElse(null);
        if (curRoad == null || route.isEmpty()) {
            return null;
        }
        double pos = v.getPositionAlongRoad() + deltaMeters;
        if (pos >= curRoad.getLengthMeters() && idx + 1 < route.size()) {
            // Projected across the junction boundary onto the next road.
            double overflow = pos - curRoad.getLengthMeters();
            Road nextRoad = network.getRoad(route.get(idx + 1)).orElse(null);
            if (nextRoad != null) {
                JunctionPath jpNext = network.getJunctionPath(curRoadId, route.get(idx + 1)).orElse(null);
                if (jpNext != null && overflow < jpNext.exitWindowMeters()) {
                    double w = jpNext.windowHalfMeters() + jpNext.exitWindowMeters();
                    double dIn = jpNext.windowHalfMeters() + overflow;
                    double u = Math.max(0.0, Math.min(1.0, dIn / Math.max(1e-6, w)));
                    double targetArc = anchoredGlideArc(jpNext, curRoad, dIn);
                    double[] front = pointAtArc(jpNext.points(), targetArc);
                    double[] rear = pointAtArc(jpNext.points(),
                            Math.max(0.0, targetArc - v.getLength() * 0.85));
                    double heading = Math.hypot(front[0] - rear[0], front[1] - rear[1]) > 0.5
                            ? Math.atan2(front[1] - rear[1], front[0] - rear[0]) : front[2];
                    double lat = v.getEffectiveLateralOffset();
                    if (jpNext.id().startsWith("JP_I2_")) {
                        lat *= 1.0 - 0.62 * Math.sin(Math.PI * u);
                    }
                    return new double[] {front[0] + Math.sin(heading) * lat,
                            front[1] - Math.cos(heading) * lat, heading, 1.0};
                }
            }
            pos = curRoad.getLengthMeters();
        }
        JunctionPath jp = null;
        double dInWindow = 0.0;
        boolean inside = false;

        if (idx + 1 < route.size()) {
            String nextRoadId = route.get(idx + 1);
            JunctionPath candidate = network.getJunctionPath(curRoadId, nextRoadId).orElse(null);
            if (candidate != null) {
                double h = candidate.windowHalfMeters();
                double distToEnd = Math.max(0.0, curRoad.getLengthMeters() - pos);
                if (distToEnd < h) {
                    jp = candidate;
                    dInWindow = Math.max(0.0, h - distToEnd);
                    inside = distToEnd < curRoad.getStopLineBufferMeters();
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
                    inside = true;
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
            // Taper toward the circulating ring centreline mid-arc instead of
            // hard-clamping: entry lane offset is kept at both ends (no jump
            // at glide start), while the body stays on the ring and off the
            // central island / median while circulating.
            latOffset *= 1.0 - 0.62 * Math.sin(Math.PI * u);
        }

        Road inRoad = network.getRoad(jp.fromRoadId()).orElse(curRoad);
        double targetArc = anchoredGlideArc(jp, inRoad, dInWindow);
        double[] front = pointAtArc(jp.points(), targetArc);
        double rearArc = Math.max(0.0, targetArc - v.getLength() * 0.85);
        double[] rear = pointAtArc(jp.points(), rearArc);
        double heading;
        if (Math.hypot(front[0] - rear[0], front[1] - rear[1]) > 0.5) {
            heading = Math.atan2(front[1] - rear[1], front[0] - rear[0]);
        } else {
            heading = front[2];
        }
        double nx = Math.sin(heading);
        double ny = -Math.cos(heading);
        return new double[] {
            front[0] + nx * latOffset, front[1] + ny * latOffset, heading, inside ? 1.0 : 0.0
        };
    }

    /**
     * Maps longitudinal window distance to junction-path arc length through
     * anchors at the painted stop line and the junction node. The old
     * proportional mapping (u * pathLength) rendered the front bumper up to
     * ~21 m ahead of the backend position when a path (e.g. a roundabout
     * arc) was far longer than its window, so a bus stopped correctly at
     * the backend stop line appeared diagonal on the zebra. Anchoring makes
     * rendered front = backend front at the stop line and at the node.
     */
    private double anchoredGlideArc(JunctionPath jp, Road inRoad, double dInWindow) {
        double w = jp.windowHalfMeters() + jp.exitWindowMeters();
        double d = Math.max(0.0, Math.min(w, dInWindow));
        double[] a = glideAnchorCache.computeIfAbsent(jp.id(), id -> {
            double dStop = Math.max(0.0, jp.windowHalfMeters() - inRoad.getStopLineBufferMeters());
            double arcStop = nearestArc(jp.points(),
                    roadPointAt(inRoad, inRoad.getLengthMeters() - inRoad.getStopLineBufferMeters()));
            Node node = network.getNode(inRoad.getToNodeId()).orElse(null);
            double arcNode = node != null
                    ? nearestArc(jp.points(), new double[] {node.getX(), node.getY()})
                    : jp.length() * 0.5;
            arcStop = Math.max(0.0, Math.min(jp.length(), arcStop));
            arcNode = Math.max(arcStop, Math.min(jp.length(), arcNode));
            return new double[] {dStop, arcStop, jp.windowHalfMeters(), arcNode};
        });
        double[][] anchors = {{0.0, 0.0}, {a[0], a[1]}, {a[2], a[3]}, {w, jp.length()}};
        for (int i = 1; i < anchors.length; i++) {
            if (d <= anchors[i][0] || i == anchors.length - 1) {
                double d0 = anchors[i - 1][0];
                double d1 = anchors[i][0];
                double t = d1 - d0 > 1e-6 ? Math.max(0.0, Math.min(1.0, (d - d0) / (d1 - d0))) : 1.0;
                return anchors[i - 1][1] + t * (anchors[i][1] - anchors[i - 1][1]);
            }
        }
        return jp.length();
    }

    private double[] roadPointAt(Road road, double distAlong) {
        var pts = road.getShapePoints();
        if (pts.size() < 2) {
            Node to = network.getNode(road.getToNodeId()).orElse(null);
            return to != null ? new double[] {to.getX(), to.getY()} : new double[] {0.0, 0.0};
        }
        double target = Math.max(0.0, Math.min(road.getLengthMeters(), distAlong));
        double walked = 0.0;
        for (int i = 0; i < pts.size() - 1; i++) {
            double seg = Math.hypot(pts.get(i + 1).x() - pts.get(i).x(), pts.get(i + 1).y() - pts.get(i).y());
            if (walked + seg >= target || i == pts.size() - 2) {
                double t = seg > 1e-6 ? Math.max(0.0, Math.min(1.0, (target - walked) / seg)) : 0.0;
                return new double[] {
                    pts.get(i).x() + (pts.get(i + 1).x() - pts.get(i).x()) * t,
                    pts.get(i).y() + (pts.get(i + 1).y() - pts.get(i).y()) * t};
            }
            walked += seg;
        }
        var last = pts.get(pts.size() - 1);
        return new double[] {last.x(), last.y()};
    }

    private static double nearestArc(List<RoadPoint> pts, double[] target) {
        double bestD = Double.POSITIVE_INFINITY;
        double bestArc = 0.0;
        double walked = 0.0;
        for (int i = 0; i < pts.size() - 1; i++) {
            double ax = pts.get(i).x();
            double ay = pts.get(i).y();
            double dx = pts.get(i + 1).x() - ax;
            double dy = pts.get(i + 1).y() - ay;
            double seg2 = dx * dx + dy * dy;
            double t = seg2 > 1e-9
                    ? Math.max(0.0, Math.min(1.0, ((target[0] - ax) * dx + (target[1] - ay) * dy) / seg2))
                    : 0.0;
            double d = Math.hypot(target[0] - (ax + dx * t), target[1] - (ay + dy * t));
            if (d < bestD) {
                bestD = d;
                bestArc = walked + t * Math.sqrt(seg2);
            }
            walked += Math.sqrt(seg2);
        }
        return bestArc;
    }

    /** Point {x, y, segmentHeading} at an arc-length distance along a polyline. */
    private static double[] pointAtArc(List<RoadPoint> pts, double targetArc) {
        double walked = 0.0;
        for (int i = 0; i < pts.size() - 1; i++) {
            RoadPoint a = pts.get(i);
            RoadPoint b = pts.get(i + 1);
            double dx = b.x() - a.x();
            double dy = b.y() - a.y();
            double segLen = Math.hypot(dx, dy);
            if (walked + segLen >= targetArc || i == pts.size() - 2) {
                double ratio = segLen > 1e-6
                        ? Math.max(0.0, Math.min(1.0, (targetArc - walked) / segLen))
                        : 0.0;
                return new double[] {a.x() + dx * ratio, a.y() + dy * ratio, Math.atan2(dy, dx)};
            }
            walked += segLen;
        }
        RoadPoint last = pts.get(pts.size() - 1);
        return new double[] {last.x(), last.y(), 0.0};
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
                    new LinkedHashMap<>(s.getApproachPhases()),
                    s.getMainPhase(),
                    Math.round(s.getRemainingSeconds() * 10.0) / 10.0,
                    new LinkedHashMap<>(s.getPedestrianPhases()),
                    s.isAmbulancePreemptActive()));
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
                List.copyOf(pedSnapshots),
                lastError);
    }

    private void notifyListeners(SimulationSnapshot snapshot) {
        // Listener isolation: one failing observer must not break the engine
        // or starve the remaining observers. (The WebSocket broadcaster only
        // enqueues here; sending happens on its own thread.)
        for (SimulationListener listener : listeners) {
            try {
                listener.onSimulationTick(snapshot);
            } catch (RuntimeException e) {
                log.warn("Simulation listener {} failed", listener.getClass().getSimpleName(), e);
            }
        }
    }
}
