package edu.uiu.aoop.traffic.simulation;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.TimeOfDayProfile;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/** Runs headless simulation configurations with identical seed and duration for What-If, 24-hour sweeps, and calibration. */
@Service
public class SimulationComparator {

    private final RoadNetwork network;
    private final CoordinateConverter coordinateConverter;
    private final TimeOfDayProfile timeOfDayProfile;

    public SimulationComparator(
            RoadNetwork network,
            CoordinateConverter coordinateConverter,
            TimeOfDayProfile timeOfDayProfile) {
        this.network = network;
        this.coordinateConverter = coordinateConverter;
        this.timeOfDayProfile = timeOfDayProfile;
    }

    public ComparisonResult compare(
            String labelA,
            String strategyA,
            Set<ScenarioType> scenariosA,
            String labelB,
            String strategyB,
            Set<ScenarioType> scenariosB,
            double durationSeconds,
            long seed) {
        MetricsSnapshot metricsA = runHeadless(strategyA, scenariosA, durationSeconds, seed);
        MetricsSnapshot metricsB = runHeadless(strategyB, scenariosB, durationSeconds, seed);

        String summary = buildSummary(labelA, metricsA, labelB, metricsB);
        return new ComparisonResult(
                labelA, metricsA,
                labelB, metricsB,
                durationSeconds, seed, summary);
    }

    /** Runs a 24-hour headless sweep (one run per hour 00..23) using the same seed. */
    public DailySweepResult run24HourSweep(
            DayType dayType,
            String strategyName,
            Set<ScenarioType> scenarios,
            long seed) {
        DayType effectiveDay = dayType == null ? DayType.WEEKDAY : dayType;
        Set<ScenarioType> effectiveScenarios = (scenarios == null || scenarios.isEmpty())
                ? EnumSet.of(ScenarioType.NORMAL)
                : scenarios;

        List<HourlyPoint> hours = new ArrayList<>(24);
        double sumSpeed = 0.0;
        for (int hour = 0; hour < 24; hour++) {
            MetricsSnapshot metrics = runHeadlessForHour(effectiveDay, hour, strategyName, effectiveScenarios, 120.0, seed);
            double speed = Math.round(metrics.avgSpeedKmh() * 10.0) / 10.0;
            sumSpeed += speed;
            hours.add(new HourlyPoint(
                    hour,
                    String.format("%02d:00", hour),
                    timeOfDayProfile.getHourLabel(effectiveDay, hour),
                    speed,
                    metrics.jamLevel()));
        }
        double overallAvg = Math.round((sumSpeed / 24.0) * 10.0) / 10.0;
        return new DailySweepResult(effectiveDay, seed, overallAvg, List.copyOf(hours));
    }

    /** Runs a single headless simulation for a specific day type and hour, averaging post-warmup metrics. */
    public MetricsSnapshot runHeadlessForHour(
            DayType dayType,
            int hour,
            String strategyName,
            Set<ScenarioType> scenarios,
            double durationSeconds,
            long seed) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, seed, strategyName, scenarios, TrafficProfile.TIME_OF_DAY);
        engine.setTimeOfDay(dayType, hour, 0);
        int totalTicks = Math.max(1, (int) Math.round(durationSeconds / SimulationEngine.FIXED_DT_SECONDS));
        int warmupTicks = Math.min(totalTicks / 2, (int) Math.round(45.0 / SimulationEngine.FIXED_DT_SECONDS));
        double speedSum = 0.0;
        long jamSum = 0;
        int samples = 0;
        for (int i = 0; i < totalTicks; i++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
            if (i >= warmupTicks && (i % 15 == 0 || i == totalTicks - 1)) {
                MetricsSnapshot snap = engine.getMetricsCollector().getLatest();
                speedSum += snap.avgSpeedKmh();
                jamSum += snap.jamLevel();
                samples++;
            }
        }
        MetricsSnapshot last = engine.getMetricsCollector().getLatest();
        if (samples == 0) {
            return last;
        }
        return new MetricsSnapshot(
                speedSum / samples,
                last.vehiclesInSystem(),
                last.vehiclesByType(),
                (int) Math.round((double) jamSum / samples),
                last.avgWaitSeconds(),
                last.queueLengthByIntersection(),
                last.vehiclesCompleted(),
                last.ambulanceTravelSeconds());
    }

    /** Runs a headless simulation with explicit spawn rate and speed multiplier overrides. */
    public MetricsSnapshot runHeadlessWithMultipliers(
            String strategyName,
            Set<ScenarioType> scenarios,
            double spawnRate,
            double speedMultiplier,
            double durationSeconds,
            long seed) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, seed, strategyName, scenarios, TrafficProfile.REAL_MATCHED);
        engine.setSpawnRate(spawnRate);
        engine.setBaseSpeedMultiplierOverride(speedMultiplier);
        int totalTicks = Math.max(1, (int) Math.round(durationSeconds / SimulationEngine.FIXED_DT_SECONDS));
        for (int i = 0; i < totalTicks; i++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        return engine.getMetricsCollector().getLatest();
    }

    private MetricsSnapshot runHeadless(
            String strategy, Set<ScenarioType> scenarios, double durationSeconds, long seed) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, seed, strategy, scenarios, TrafficProfile.RUSH_HOUR);
        int totalTicks = Math.max(1, (int) Math.round(durationSeconds / SimulationEngine.FIXED_DT_SECONDS));
        for (int i = 0; i < totalTicks; i++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        return engine.getMetricsCollector().getLatest();
    }

    private static String buildSummary(
            String labelA, MetricsSnapshot a, String labelB, MetricsSnapshot b) {
        double speedDiff = b.avgSpeedKmh() - a.avgSpeedKmh();
        double waitDiff = a.avgWaitSeconds() - b.avgWaitSeconds();
        int throughputDiff = b.vehiclesCompleted() - a.vehiclesCompleted();

        String winner = (speedDiff > 0.3 || throughputDiff > 0) ? labelB : labelA;
        return String.format(
                "%s outperformed overall: %.1f vs %.1f km/h avg speed (%+.1f km/h), %.1fs vs %.1fs avg wait (%+.1fs saved), %d vs %d vehicles completed.",
                winner,
                b.avgSpeedKmh(), a.avgSpeedKmh(), speedDiff,
                b.avgWaitSeconds(), a.avgWaitSeconds(), waitDiff,
                b.vehiclesCompleted(), a.vehiclesCompleted());
    }

    public record ComparisonResult(
            String labelA,
            MetricsSnapshot metricsA,
            String labelB,
            MetricsSnapshot metricsB,
            double durationSeconds,
            long seed,
            String summary) {
    }

    public record HourlyPoint(
            int hour,
            String clock,
            String label,
            double avgSpeedKmh,
            int jamLevel) {
    }

    public record DailySweepResult(
            DayType dayType,
            long seed,
            double overallAvgSpeedKmh,
            List<HourlyPoint> hours) {
    }
}
