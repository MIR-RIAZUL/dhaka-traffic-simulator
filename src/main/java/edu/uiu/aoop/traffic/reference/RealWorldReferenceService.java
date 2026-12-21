package edu.uiu.aoop.traffic.reference;

import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationComparator;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.strategy.DayType;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Manages H2-persisted real-world speed observations, compares them against
 * headless hour-matched simulations, and auto-matches simulation parameters.
 */
@Service
public class RealWorldReferenceService {

    private static final long CALIBRATION_SEED = 42L;

    private final RealWorldObservationRepository repository;
    private final SimulationComparator comparator;
    private final SimulationEngine liveEngine;
    private final Map<String, Double> simSpeedCache = new ConcurrentHashMap<>();

    public RealWorldReferenceService(
            RealWorldObservationRepository repository,
            SimulationComparator comparator,
            SimulationEngine liveEngine) {
        this.repository = repository;
        this.comparator = comparator;
        this.liveEngine = liveEngine;
    }

    public List<ComparisonRow> listWithComparison() {
        List<RealWorldObservation> all = repository.findAllByOrderByDayTypeAscHourOfDayAsc();
        List<ComparisonRow> rows = new ArrayList<>(all.size());
        for (RealWorldObservation obs : all) {
            double simSpeed = getSimulatedSpeedForHour(obs.getDayType(), obs.getHourOfDay());
            double obsSpeed = Math.max(0.1, obs.getObservedSpeedKmh());
            double diffPct = Math.round(((simSpeed - obsSpeed) / obsSpeed) * 1000.0) / 10.0;
            String indicator = computeIndicator(Math.abs(diffPct));
            rows.add(new ComparisonRow(
                    obs.getId(),
                    obs.getDayType(),
                    obs.getHourOfDay(),
                    String.format("%02d:00", obs.getHourOfDay()),
                    Math.round(obs.getObservedSpeedKmh() * 10.0) / 10.0,
                    simSpeed,
                    diffPct,
                    indicator,
                    obs.getNote(),
                    obs.getSource()));
        }
        return rows;
    }

    public ComparisonRow addObservation(
            DayType dayType,
            int hourOfDay,
            double observedSpeedKmh,
            String note,
            String source) {
        if (dayType == null) {
            throw new IllegalArgumentException("dayType is required (WEEKDAY, FRIDAY or WEEKEND)");
        }
        if (hourOfDay < 0 || hourOfDay > 23) {
            throw new IllegalArgumentException("hourOfDay must be 0-23, got " + hourOfDay);
        }
        if (!Double.isFinite(observedSpeedKmh) || observedSpeedKmh <= 0 || observedSpeedKmh > 120) {
            throw new IllegalArgumentException("Observed speed must be between 0.1 and 120 km/h");
        }
        RealWorldObservation saved = repository.save(
                new RealWorldObservation(dayType, hourOfDay, observedSpeedKmh, note, source));
        double simSpeed = getSimulatedSpeedForHour(saved.getDayType(), saved.getHourOfDay());
        double diffPct = Math.round(((simSpeed - saved.getObservedSpeedKmh()) / saved.getObservedSpeedKmh()) * 1000.0) / 10.0;
        return new ComparisonRow(
                saved.getId(),
                saved.getDayType(),
                saved.getHourOfDay(),
                String.format("%02d:00", saved.getHourOfDay()),
                Math.round(saved.getObservedSpeedKmh() * 10.0) / 10.0,
                simSpeed,
                diffPct,
                computeIndicator(Math.abs(diffPct)),
                saved.getNote(),
                saved.getSource());
    }

    public void deleteObservation(Long id) {
        if (!repository.existsById(id)) {
            throw new java.util.NoSuchElementException("Observation not found: " + id);
        }
        repository.deleteById(id);
    }

    /**
     * Runs fast headless simulations via SimulationComparator (same seed) to find
     * spawn & speed multipliers that best match the entered real-world observations,
     * and applies them as REAL_MATCHED.
     */
    public AutoMatchResult autoMatch() {
        List<RealWorldObservation> observations = repository.findAllByOrderByDayTypeAscHourOfDayAsc();
        if (observations.isEmpty()) {
            return new AutoMatchResult(
                    false,
                    "Add at least one real-world observation before running Auto-match.",
                    0, 0, 0, 0, 0, false);
        }

        double targetAvg = observations.stream()
                .mapToDouble(RealWorldObservation::getObservedSpeedKmh)
                .average()
                .orElse(10.0);

        double[] spawnRates = {1.4, 3.0, 5.0, 7.0, 8.5, 10.0};
        double[] speedMults = {0.45, 0.60, 0.72, 0.85, 0.98, 1.10};

        double bestSpawn = 8.5;
        double bestSpeedMult = 0.68;
        double bestSimSpeed = 0.0;
        double bestErrPct = Double.MAX_VALUE;

        for (double spawnRate : spawnRates) {
            for (double speedMult : speedMults) {
                MetricsSnapshot metrics = comparator.runHeadlessWithMultipliers(
                        "FIXED",
                        EnumSet.of(ScenarioType.NORMAL),
                        spawnRate,
                        speedMult,
                        45.0,
                        CALIBRATION_SEED);
                double simSpeed = metrics.avgSpeedKmh();
                double errPct = Math.abs(simSpeed - targetAvg) / Math.max(0.1, targetAvg) * 100.0;
                if (errPct < bestErrPct) {
                    bestErrPct = errPct;
                    bestSpawn = spawnRate;
                    bestSpeedMult = speedMult;
                    bestSimSpeed = simSpeed;
                }
            }
        }

        double roundedSim = Math.round(bestSimSpeed * 10.0) / 10.0;
        double roundedTarget = Math.round(targetAvg * 10.0) / 10.0;
        double roundedErrPct = Math.round(bestErrPct * 10.0) / 10.0;
        boolean withinTenPct = bestErrPct <= 10.0;

        String message = String.format(
                "REAL_MATCHED applied: sim %.1f km/h vs real avg %.1f km/h (diff %.1f%%, spawn=%.1f/s, speedMult=%.2fx)",
                roundedSim, roundedTarget, roundedErrPct, bestSpawn, bestSpeedMult);
        liveEngine.applyRealCalibration(bestSpawn, bestSpeedMult, message);

        return new AutoMatchResult(
                true,
                message,
                roundedTarget,
                roundedSim,
                roundedErrPct,
                bestSpawn,
                bestSpeedMult,
                withinTenPct);
    }

    private double getSimulatedSpeedForHour(DayType dayType, int hour) {
        String key = dayType.name() + ":" + hour;
        return simSpeedCache.computeIfAbsent(key, k -> {
            MetricsSnapshot m = comparator.runHeadlessForHour(
                    dayType, hour, "FIXED", EnumSet.of(ScenarioType.NORMAL), 120.0, CALIBRATION_SEED);
            return Math.round(m.avgSpeedKmh() * 10.0) / 10.0;
        });
    }

    private static String computeIndicator(double absDiffPct) {
        if (absDiffPct <= 10.0) {
            return "GREEN";
        }
        if (absDiffPct <= 25.0) {
            return "YELLOW";
        }
        return "RED";
    }

    public record ComparisonRow(
            Long id,
            DayType dayType,
            int hourOfDay,
            String clock,
            double observedSpeedKmh,
            double simulatedSpeedKmh,
            double diffPct,
            String indicator,
            String note,
            String source) {
    }

    public record AutoMatchResult(
            boolean success,
            String message,
            double targetAvgSpeedKmh,
            double matchedSimSpeedKmh,
            double errorPct,
            double matchedSpawnRate,
            double matchedSpeedMultiplier,
            boolean withinTenPercent) {
    }
}
