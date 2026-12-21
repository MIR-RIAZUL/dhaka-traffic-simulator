package edu.uiu.aoop.traffic.validation;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.TimeOfDayProfile;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/**
 * Unified headless experiment runner enforcing the standard measurement protocol:
 * start empty -> warm up until corridor vehicle count stabilizes (<5% change over 5 sim min, min 15 min)
 * -> measure for 20 sim min across 10 seeds in parallel.
 */
public final class ExperimentRunner {

    public static final double MIN_WARMUP_MINUTES = 15.0;
    public static final double MAX_WARMUP_MINUTES = 30.0;
    public static final double STABILITY_WINDOW_MINUTES = 5.0;
    public static final double STABILITY_TOLERANCE = 0.05;
    public static final double MEASURE_MINUTES = 20.0;
    public static final int DEFAULT_SEEDS = 10;
    public static final long BASE_SEED = 42L;

    public record RunResult(
            long seed,
            double warmupMinutes,
            double avgSpeedKmh,
            double avgWaitSec,
            double delayVarianceSec2,
            double throughputPer10Min,
            double meanActivePeds,
            int peakActivePeds,
            double spaceUtilizationPercent,
            double nearMissCount,
            double hardBrakingCount,
            double lateralSqueezeCount,
            double redLightViolationCount,
            double blockedJunctionCount,
            double ambulanceAvgSpeedKmh) {}

    private final RoadNetwork network;
    private final CoordinateConverter coordinateConverter;
    private final TimeOfDayProfile timeOfDayProfile;
    private final ExecutorService pool;

    public ExperimentRunner(
            RoadNetwork network,
            CoordinateConverter coordinateConverter,
            TimeOfDayProfile timeOfDayProfile) {
        this.network = network;
        this.coordinateConverter = coordinateConverter;
        this.timeOfDayProfile = timeOfDayProfile;
        int threads = Math.max(2, Math.min(16, Runtime.getRuntime().availableProcessors()));
        this.pool = Executors.newFixedThreadPool(threads);
    }

    public List<RunResult> runSeeds(
            int seedCount,
            EnumSet<ScenarioType> scenarios,
            TrafficProfile profile,
            Consumer<SimulationEngine> configurator,
            boolean injectAmbulanceAfterWarmup) {
        List<Callable<RunResult>> tasks = new ArrayList<>(seedCount);
        for (int i = 0; i < seedCount; i++) {
            final long seed = BASE_SEED + i;
            tasks.add(() -> runSingle(seed, scenarios, profile, configurator, injectAmbulanceAfterWarmup));
        }
        try {
            List<Future<RunResult>> futures = pool.invokeAll(tasks);
            List<RunResult> results = new ArrayList<>(seedCount);
            for (Future<RunResult> f : futures) {
                results.add(f.get());
            }
            return results;
        } catch (Exception e) {
            throw new IllegalStateException("ExperimentRunner failed", e);
        }
    }

    public RunResult runSingle(
            long seed,
            EnumSet<ScenarioType> scenarios,
            TrafficProfile profile,
            Consumer<SimulationEngine> configurator,
            boolean injectAmbulanceAfterWarmup) {
        SimulationEngine eng = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, seed, "FIXED", scenarios, profile);
        eng.setHeadlessFastMode(true);
        if (configurator != null) {
            configurator.accept(eng);
        }

        // 1. Warmup: min 15 min, check every 1 min until 2.5m vs preceding 2.5m moving avg changes < 5%
        int ticksPerMin = (int) Math.round(60.0 / SimulationEngine.FIXED_DT_SECONDS); // 1800
        int minWarmupMins = (int) Math.round(MIN_WARMUP_MINUTES);
        int maxWarmupMins = (int) Math.round(MAX_WARMUP_MINUTES);
        List<Double> perMinuteMeanVehicles = new ArrayList<>();
        int warmupMinutesRun = 0;
        for (int m = 1; m <= maxWarmupMins; m++) {
            double vehSum = 0.0;
            int samples = 0;
            for (int t = 0; t < ticksPerMin; t++) {
                eng.step(SimulationEngine.FIXED_DT_SECONDS);
                if ((t + 1) % 30 == 0) {
                    vehSum += eng.getMetricsCollector().getLatest().vehiclesInSystem();
                    samples++;
                }
            }
            perMinuteMeanVehicles.add(vehSum / Math.max(1, samples));
            warmupMinutesRun = m;
            if (m >= minWarmupMins && perMinuteMeanVehicles.size() >= 5) {
                int sz = perMinuteMeanVehicles.size();
                double prevAvg = (perMinuteMeanVehicles.get(sz - 5)
                        + perMinuteMeanVehicles.get(sz - 4)
                        + perMinuteMeanVehicles.get(sz - 3) * 0.5) / 2.5;
                double recentAvg = (perMinuteMeanVehicles.get(sz - 3) * 0.5
                        + perMinuteMeanVehicles.get(sz - 2)
                        + perMinuteMeanVehicles.get(sz - 1)) / 2.5;
                double relChange = Math.abs(recentAvg - prevAvg) / Math.max(1.0, prevAvg);
                if (relChange < STABILITY_TOLERANCE) {
                    break;
                }
            }
        }

        // Snapshot counters at start of 20-minute measurement window
        MetricsSnapshot startSnap = eng.getMetricsCollector().getLatest();
        if (injectAmbulanceAfterWarmup) {
            eng.spawnAmbulance();
        }

        int measureTicks = (int) Math.round((MEASURE_MINUTES * 60.0) / SimulationEngine.FIXED_DT_SECONDS);
        double spdSum = 0.0;
        double waitSum = 0.0;
        double varSum = 0.0;
        double pedSum = 0.0;
        double spaceSum = 0.0;
        double ambSpdSum = 0.0;
        int ambSamples = 0;
        int peakPeds = 0;
        int samples = 0;

        for (int t = 0; t < measureTicks; t++) {
            eng.step(SimulationEngine.FIXED_DT_SECONDS);
            if ((t + 1) % 15 == 0) {
                MetricsSnapshot m = eng.getMetricsCollector().getLatest();
                spdSum += m.avgSpeedKmh();
                waitSum += m.avgWaitSeconds();
                varSum += m.delayVarianceSec2();
                pedSum += m.activePedestrians();
                spaceSum += m.spaceUtilizationPercent();
                peakPeds = Math.max(peakPeds, m.activePedestrians());
                samples++;
                if (injectAmbulanceAfterWarmup) {
                    boolean foundAmb = false;
                    for (Vehicle v : eng.getVehiclesSnapshotInternal()) {
                        if (v.getType() == VehicleType.AMBULANCE) {
                            ambSpdSum += v.getSpeed() * 3.6;
                            ambSamples++;
                            foundAmb = true;
                        }
                    }
                    if (!foundAmb && t < measureTicks - 300) {
                        eng.spawnAmbulance();
                    }
                }
            }
        }

        MetricsSnapshot endSnap = eng.getMetricsCollector().getLatest();
        double completedDelta = Math.max(0, endSnap.vehiclesCompleted() - startSnap.vehiclesCompleted());
        double throughputPer10Min = completedDelta / (MEASURE_MINUTES / 10.0);

        return new RunResult(
                seed,
                warmupMinutesRun,
                spdSum / Math.max(1, samples),
                waitSum / Math.max(1, samples),
                varSum / Math.max(1, samples),
                throughputPer10Min,
                pedSum / Math.max(1, samples),
                peakPeds,
                spaceSum / Math.max(1, samples),
                Math.max(0, endSnap.nearMissCount() - startSnap.nearMissCount()),
                Math.max(0, endSnap.hardBrakingCount() - startSnap.hardBrakingCount()),
                Math.max(0, endSnap.lateralSqueezeCount() - startSnap.lateralSqueezeCount()),
                Math.max(0, endSnap.redLightViolationCount() - startSnap.redLightViolationCount()),
                Math.max(0, endSnap.blockedJunctionCount() - startSnap.blockedJunctionCount()),
                ambSamples > 0 ? ambSpdSum / ambSamples : 0.0);
    }

    public void shutdown() {
        pool.shutdown();
    }
}
