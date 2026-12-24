package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.signal.TrafficSignal.CycleStage;
import java.util.Map;

/** Adaptive signal strategy that extends green for the busier approach group within min/max bounds. */
public final class AdaptiveStrategy implements SignalStrategy {

    private static final double MIN_GREEN_SEC = 12.0;
    private static final double MAX_GREEN_SEC = 45.0;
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
            case MAIN_GREEN, MAIN2_GREEN, CROSS_GREEN, CROSS2_GREEN -> MAX_GREEN_SEC;
            case MAIN_YELLOW, MAIN2_YELLOW, CROSS_YELLOW, CROSS2_YELLOW -> YELLOW_SEC;
            default -> ALL_RED_SEC;
        };
    }

    @Override
    public void update(TrafficSignal signal, double dt, Map<String, Integer> queueCountsByApproach) {
        signal.advanceTimer(dt);
        double elapsed = signal.getElapsedInStageSeconds();
        int mainQueue = sumQueues(signal.getMainApproachIds(), queueCountsByApproach);
        int crossQueue = sumQueues(signal.getCrossApproachIds(), queueCountsByApproach);

        CycleStage stage = signal.getStage();
        if (stage.isGreen()) {
            boolean mainStage = stage == CycleStage.MAIN_GREEN || stage == CycleStage.MAIN2_GREEN;
            int activeQueue = mainStage ? mainQueue : crossQueue;
            int otherQueue = mainStage ? crossQueue : mainQueue;
            if (elapsed >= MAX_GREEN_SEC || (elapsed >= MIN_GREEN_SEC && otherQueue > activeQueue + 2)) {
                signal.transitionTo(stage.next());
            }
        } else if (elapsed >= (stage.isYellow() ? YELLOW_SEC : ALL_RED_SEC)) {
            signal.transitionTo(stage.next());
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
