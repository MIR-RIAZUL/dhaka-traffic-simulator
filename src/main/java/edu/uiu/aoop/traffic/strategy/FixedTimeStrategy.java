package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.signal.TrafficSignal.CycleStage;
import java.util.Map;

/** Fixed-time signal strategy using the documented Dhaka assumption (55s main green, 35s cross green, 3s yellow, 2s all-red). */
public final class FixedTimeStrategy implements SignalStrategy {

    private static final double MAIN_GREEN_SEC = 55.0;
    private static final double CROSS_GREEN_SEC = 35.0;
    private static final double YELLOW_SEC = 3.0;
    private static final double ALL_RED_SEC = 2.0;

    @Override
    public String getName() {
        return "FIXED";
    }

    @Override
    public void update(TrafficSignal signal, double dt, Map<String, Integer> queueCountsByApproach) {
        signal.advanceTimer(dt);
        double elapsed = signal.getElapsedInStageSeconds();
        CycleStage stage = signal.getStage();

        switch (stage) {
            case MAIN_GREEN -> {
                if (elapsed >= MAIN_GREEN_SEC) {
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
                if (elapsed >= CROSS_GREEN_SEC) {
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
}
