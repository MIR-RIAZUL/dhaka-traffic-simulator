package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.signal.TrafficSignal.CycleStage;
import java.util.Map;

/** Fixed-time signal strategy using the documented Dhaka assumption (55s main green, 35s cross green, 3s yellow, 2s all-red). */
public final class FixedTimeStrategy implements SignalStrategy {

    public static final double MAIN_GREEN_SEC = 55.0;
    public static final double CROSS_GREEN_SEC = 35.0;
    public static final double YELLOW_SEC = 3.0;
    public static final double ALL_RED_SEC = 2.0;

    @Override
    public String getName() {
        return "FIXED";
    }

    @Override
    public double stageDurationSeconds(TrafficSignal signal) {
        return switch (signal.getStage()) {
            case MAIN_GREEN -> MAIN_GREEN_SEC;
            case CROSS_GREEN -> CROSS_GREEN_SEC;
            case MAIN_YELLOW, CROSS_YELLOW -> YELLOW_SEC;
            case ALL_RED_TO_CROSS, ALL_RED_TO_MAIN -> ALL_RED_SEC;
        };
    }

    @Override
    public double mainGreenSeconds(String intersectionId) {
        return MAIN_GREEN_SEC;
    }

    @Override
    public double crossGreenSeconds(String intersectionId) {
        return CROSS_GREEN_SEC;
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
