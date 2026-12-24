package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.signal.TrafficSignal.CycleStage;
import java.util.Map;

/** Adaptive signal strategy that extends green for the busier approach group within min/max bounds. */
public final class AdaptiveStrategy implements SignalStrategy {

    private static final double MIN_GREEN_SEC = 8.0;
    private static final double MAX_MAIN_GREEN_SEC = 28.0;
    private static final double MAX_CROSS_GREEN_SEC = 20.0;
    private static final double YELLOW_SEC = 2.0;
    private static final double ALL_RED_SEC = 1.0;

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
            case MAIN_GREEN, MAIN2_GREEN -> MAX_MAIN_GREEN_SEC;
            case CROSS_GREEN, CROSS2_GREEN -> MAX_CROSS_GREEN_SEC;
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
            String active = signal.activeApproachId();
            int activeQueue = active == null ? 0 : queueCountsByApproach.getOrDefault(active, 0);
            int otherQueue = (mainQueue + crossQueue) - activeQueue;
            double maxGreen = mainStage ? MAX_MAIN_GREEN_SEC : MAX_CROSS_GREEN_SEC;
            if (elapsed >= maxGreen
                    || (elapsed >= MIN_GREEN_SEC && activeQueue == 0 && otherQueue > 0)
                    || (elapsed >= MIN_GREEN_SEC + 4.0 && otherQueue > activeQueue + 4)) {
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
