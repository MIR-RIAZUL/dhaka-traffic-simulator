package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.signal.TrafficSignal.CycleStage;
import java.util.Map;

/**
 * Green Light-style recommended fixed-time plan: per-intersection main/cross
 * green durations (and green-wave offsets, applied to the signals themselves
 * when the plan is installed) produced by the recommendation optimiser.
 *
 * <p>Intersections missing from the plan fall back to the documented fixed
 * timings (55s main / 35s cross), so a partial plan is still safe. Yellow
 * (3s) and all-red (2s) are never shortened: they are safety intervals, not
 * optimisation variables.
 */
public final class RecommendedSignalStrategy implements SignalStrategy {

    /** One intersection's recommended timings. Greens are validated to 10-90s by callers. */
    public record Timing(double mainGreenSeconds, double crossGreenSeconds, double offsetSeconds) {
        public Timing {
            if (!(mainGreenSeconds >= 10.0 && mainGreenSeconds <= 90.0)
                    || !(crossGreenSeconds >= 10.0 && crossGreenSeconds <= 90.0)) {
                throw new IllegalArgumentException("Green times must be between 10 and 90 seconds");
            }
            if (!(offsetSeconds >= 0.0 && offsetSeconds <= 300.0)) {
                throw new IllegalArgumentException("Offset must be between 0 and 300 seconds");
            }
        }
    }

    private final Map<String, Timing> timingsByIntersection;

    public RecommendedSignalStrategy(Map<String, Timing> timingsByIntersection) {
        if (timingsByIntersection == null || timingsByIntersection.isEmpty()) {
            throw new IllegalArgumentException("Recommended plan must contain at least one intersection");
        }
        this.timingsByIntersection = Map.copyOf(timingsByIntersection);
    }

    public Map<String, Timing> getTimings() {
        return timingsByIntersection;
    }

    @Override
    public String getName() {
        return "RECOMMENDED";
    }

    @Override
    public double mainGreenSeconds(String intersectionId) {
        Timing timing = timingsByIntersection.get(intersectionId);
        return timing != null ? timing.mainGreenSeconds() : FixedTimeStrategy.MAIN_GREEN_SEC;
    }

    @Override
    public double crossGreenSeconds(String intersectionId) {
        Timing timing = timingsByIntersection.get(intersectionId);
        return timing != null ? timing.crossGreenSeconds() : FixedTimeStrategy.CROSS_GREEN_SEC;
    }

    @Override
    public double stageDurationSeconds(TrafficSignal signal) {
        return switch (signal.getStage()) {
            case MAIN_GREEN -> mainGreenSeconds(signal.getIntersectionId());
            case CROSS_GREEN -> crossGreenSeconds(signal.getIntersectionId());
            case MAIN_YELLOW, CROSS_YELLOW -> FixedTimeStrategy.YELLOW_SEC;
            case ALL_RED_TO_CROSS, ALL_RED_TO_MAIN -> FixedTimeStrategy.ALL_RED_SEC;
        };
    }

    @Override
    public void update(TrafficSignal signal, double dt, Map<String, Integer> queueCountsByApproach) {
        signal.advanceTimer(dt);
        if (signal.getElapsedInStageSeconds() >= stageDurationSeconds(signal)) {
            signal.transitionTo(nextStage(signal.getStage()));
        }
    }

    private static CycleStage nextStage(CycleStage stage) {
        return switch (stage) {
            case MAIN_GREEN -> CycleStage.MAIN_YELLOW;
            case MAIN_YELLOW -> CycleStage.ALL_RED_TO_CROSS;
            case ALL_RED_TO_CROSS -> CycleStage.CROSS_GREEN;
            case CROSS_GREEN -> CycleStage.CROSS_YELLOW;
            case CROSS_YELLOW -> CycleStage.ALL_RED_TO_MAIN;
            case ALL_RED_TO_MAIN -> CycleStage.MAIN_GREEN;
        };
    }
}
