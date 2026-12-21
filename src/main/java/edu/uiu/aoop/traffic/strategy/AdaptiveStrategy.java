package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.signal.TrafficSignal.CycleStage;
import java.util.Map;

/** Adaptive signal strategy that extends green for the busier approach group within min/max bounds. */
public final class AdaptiveStrategy implements SignalStrategy {

    private static final double MIN_GREEN_SEC = 15.0;
    private static final double MAX_GREEN_SEC = 60.0;
    private static final double YELLOW_SEC = 3.0;
    private static final double ALL_RED_SEC = 2.0;

    @Override
    public String getName() {
        return "ADAPTIVE";
    }

    /**
     * Green stages end early when the opposing queue dominates, so this is the
     * maximum (forced-transition) remaining time, not an exact countdown.
     * Yellow/all-red stages are exact.
     */
    @Override
    public double stageDurationSeconds(TrafficSignal signal) {
        return switch (signal.getStage()) {
            case MAIN_GREEN, CROSS_GREEN -> MAX_GREEN_SEC;
            case MAIN_YELLOW, CROSS_YELLOW -> YELLOW_SEC;
            case ALL_RED_TO_CROSS, ALL_RED_TO_MAIN -> ALL_RED_SEC;
        };
    }

    @Override
    public void update(TrafficSignal signal, double dt, Map<String, Integer> queueCountsByApproach) {
        signal.advanceTimer(dt);
        double elapsed = signal.getElapsedInStageSeconds();
        int mainQueue = sumQueues(signal.getMainApproachIds(), queueCountsByApproach);
        int crossQueue = sumQueues(signal.getCrossApproachIds(), queueCountsByApproach);

        switch (signal.getStage()) {
            case MAIN_GREEN -> {
                if (elapsed >= MAX_GREEN_SEC || (elapsed >= MIN_GREEN_SEC && crossQueue > mainQueue + 2)) {
                    signal.transitionTo(CycleStage.MAIN_YELLOW);
                }
            }
            case MAIN_YELLOW -> {
                if (elapsed >= YELLOW_SEC) {
                    signal.transitionTo(CycleStage.ALL_RED_TO_CROSS);
                }
            }
            case ALL_RED_TO_CROSS -> {
                if (elapsed >= ALL_RED_SEC) {
                    signal.transitionTo(CycleStage.CROSS_GREEN);
                }
            }
            case CROSS_GREEN -> {
                if (elapsed >= MAX_GREEN_SEC || (elapsed >= MIN_GREEN_SEC && mainQueue > crossQueue + 2)) {
                    signal.transitionTo(CycleStage.CROSS_YELLOW);
                }
            }
            case CROSS_YELLOW -> {
                if (elapsed >= YELLOW_SEC) {
                    signal.transitionTo(CycleStage.ALL_RED_TO_MAIN);
                }
            }
            case ALL_RED_TO_MAIN -> {
                if (elapsed >= ALL_RED_SEC) {
                    signal.transitionTo(CycleStage.MAIN_GREEN);
                }
            }
        }
    }

    private static int sumQueues(Iterable<String> roadIds, Map<String, Integer> queues) {
        int total = 0;
        for (String roadId : roadIds) {
            total += queues.getOrDefault(roadId, 0);
        }
        return total;
    }
}
