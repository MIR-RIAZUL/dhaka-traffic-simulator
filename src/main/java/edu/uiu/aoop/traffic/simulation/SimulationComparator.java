package edu.uiu.aoop.traffic.simulation;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.RecommendedSignalStrategy;
import edu.uiu.aoop.traffic.strategy.TimeOfDayProfile;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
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

    /** Live settings a comparison must honour instead of headless defaults.
     *  trafficMix is the user's override, or null for the per-arm demand mix. */
    public record LiveSettings(int chaosLevel, Map<VehicleType, Double> trafficMix) {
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
        return compare(labelA, strategyA, scenariosA, labelB, strategyB, scenariosB,
                durationSeconds, seed, null);
    }

    public ComparisonResult compare(
            String labelA,
            String strategyA,
            Set<ScenarioType> scenariosA,
            String labelB,
            String strategyB,
            Set<ScenarioType> scenariosB,
            double durationSeconds,
            long seed,
            LiveSettings live) {
        MetricsSnapshot metricsA = runHeadless(strategyA, scenariosA, durationSeconds, seed, live);
        MetricsSnapshot metricsB = runHeadless(strategyB, scenariosB, durationSeconds, seed, live);

        double scoreA = compositeScore(metricsA, metricsB);
        double scoreB = compositeScore(metricsB, metricsA);
        String winner = winnerLabel(labelA, scoreA, labelB, scoreB);
        String summary = buildSummary(labelA, metricsA, labelB, metricsB, winner);
        return new ComparisonResult(
                labelA, metricsA,
                labelB, metricsB,
                durationSeconds, seed, summary, winner, scoreA, scoreB);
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
        // Calibration must warm up before measuring (45 s excluded, then
        // the 120 s measurement window): scoring from an empty corridor
        // made every candidate look faster than steady state and skewed
        // the auto-match toward too much demand.
        return runMeasured(engine, 45.0, durationSeconds);
    }

    private MetricsSnapshot runHeadless(
            String strategy, Set<ScenarioType> scenarios, double durationSeconds, long seed,
            LiveSettings live) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, seed, strategy, scenarios, TrafficProfile.RUSH_HOUR);
        if (live != null) {
            // Same chaos and traffic mix the user sees live, both sides.
            engine.setChaosLevel(live.chaosLevel());
            if (live.trafficMix() != null) {
                engine.setTrafficMix(live.trafficMix());
            }
        }
        // Warmup (excluded from measurement) so the corridor reaches a
        // representative density instead of scoring the empty-road start.
        double warmupSeconds = Math.min(60.0, Math.max(0.0, durationSeconds * 0.5));
        return runMeasured(engine, warmupSeconds, durationSeconds);
    }

    /**
     * Runs an engine through warmup, resets cumulative counters, then samples
     * speed/wait/jam over the measurement window. Throughput and conflict
     * counts therefore describe the measurement window only.
     */
    static MetricsSnapshot runMeasured(SimulationEngine engine, double warmupSeconds, double durationSeconds) {
        int warmupTicks = Math.max(0, (int) Math.round(warmupSeconds / SimulationEngine.FIXED_DT_SECONDS));
        for (int i = 0; i < warmupTicks; i++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        engine.getMetricsCollector().reset();
        int totalTicks = Math.max(1, (int) Math.round(durationSeconds / SimulationEngine.FIXED_DT_SECONDS));
        double speedSum = 0.0;
        double waitSum = 0.0;
        long jamSum = 0;
        int samples = 0;
        for (int i = 0; i < totalTicks; i++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
            if (i % 15 == 0 || i == totalTicks - 1) {
                MetricsSnapshot snap = engine.getMetricsCollector().getLatest();
                speedSum += snap.avgSpeedKmh();
                waitSum += snap.avgWaitSeconds();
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
                waitSum / samples,
                last.queueLengthByIntersection(),
                last.vehiclesCompleted(),
                last.ambulanceTravelSeconds(),
                last.activePedestrians(),
                last.nearMissCount(),
                last.hardBrakingCount(),
                last.lateralSqueezeCount(),
                last.redLightViolationCount(),
                last.blockedJunctionCount(),
                last.delayVarianceSec2(),
                last.spaceUtilizationPercent());
    }

    /**
     * Headless run for the Green Light optimiser: time-of-day demand for a
     * specific clock time, optional recommended plan, optional demand-factor
     * override (predicted demand relative to the profile), fast mode for
     * candidate throughput. Deterministic for a given seed. A factor (not an
     * absolute spawn rate) is used because TIME_OF_DAY recomputes the spawn
     * rate from the clock every tick.
     */
    public MetricsSnapshot runHeadlessPlan(
            DayType dayType,
            int hour,
            int minute,
            String strategyName,
            java.util.Map<String, RecommendedSignalStrategy.Timing> plan,
            Set<ScenarioType> scenarios,
            double demandFactorOverride,
            double warmupSeconds,
            double durationSeconds,
            long seed) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, seed,
                plan != null ? "FIXED" : strategyName, scenarios, TrafficProfile.TIME_OF_DAY);
        engine.setTimeOfDay(dayType, hour, minute);
        if (plan != null) {
            engine.applyRecommendedPlan(plan);
        }
        if (demandFactorOverride > 0.0) {
            engine.setSpawnRateMultiplierOverride(demandFactorOverride);
        }
        engine.setHeadlessFastMode(true);
        return runMeasured(engine, warmupSeconds, durationSeconds);
    }

    /**
     * Composite score of {@code self} relative to {@code other}: weighted
     * normalised advantages in average speed (50%), throughput (30%) and
     * average wait (20%). Positive means self is better overall. This
     * replaces the old rule where B won on any throughput edge regardless of
     * speed/wait regression.
     */
    static double compositeScore(MetricsSnapshot self, MetricsSnapshot other) {
        double speedAdv = relativeAdvantage(self.avgSpeedKmh(), other.avgSpeedKmh());
        double throughputAdv = relativeAdvantage(self.vehiclesCompleted(), other.vehiclesCompleted());
        double waitAdv = relativeAdvantage(other.avgWaitSeconds(), self.avgWaitSeconds());
        return 0.50 * speedAdv + 0.30 * throughputAdv + 0.20 * waitAdv;
    }

    private static double relativeAdvantage(double betterWhenHigher, double reference) {
        double scale = Math.max(1.0, Math.max(Math.abs(betterWhenHigher), Math.abs(reference)));
        return (betterWhenHigher - reference) / scale;
    }

    /** Winner by composite score; within 1% composite difference is a tie. */
    static String winnerLabel(String labelA, double scoreA, String labelB, double scoreB) {
        if (Math.abs(scoreA - scoreB) < 0.01) {
            return "TIE";
        }
        return scoreB > scoreA ? labelB : labelA;
    }

    private static String buildSummary(
            String labelA, MetricsSnapshot a, String labelB, MetricsSnapshot b, String winner) {
        double speedDiff = b.avgSpeedKmh() - a.avgSpeedKmh();
        double waitDiff = a.avgWaitSeconds() - b.avgWaitSeconds();
        String verdict = "TIE".equals(winner)
                ? "No clear winner (composite scores within 1%)"
                : winner + " outperformed overall";
        return String.format(
                "%s: %s %.1f vs %s %.1f km/h avg speed (%+.1f km/h for %s), %.1fs vs %.1fs avg wait (%+.1fs saved), %d vs %d vehicles completed. "
                        + "Winner by composite score (50%% speed, 30%% throughput, 20%% wait) after warmup-excluded measurement.",
                verdict,
                labelB, b.avgSpeedKmh(), labelA, a.avgSpeedKmh(), speedDiff, labelB,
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
            String summary,
            String winner,
            double scoreA,
            double scoreB) {

        /** Backward-compatible constructor. */
        public ComparisonResult(
                String labelA, MetricsSnapshot metricsA, String labelB, MetricsSnapshot metricsB,
                double durationSeconds, long seed, String summary) {
            this(labelA, metricsA, labelB, metricsB, durationSeconds, seed, summary, null, 0.0, 0.0);
        }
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
