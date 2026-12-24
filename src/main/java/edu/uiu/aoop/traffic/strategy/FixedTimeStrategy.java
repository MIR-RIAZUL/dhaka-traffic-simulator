package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.signal.TrafficSignal.CycleStage;
import java.util.Map;

/** Fixed-time signal strategy using the documented Dhaka assumption (80s main green split 40s per direction, 50s cross green split 25s per direction, 3s yellow, 2s all-red). */
public final class FixedTimeStrategy implements SignalStrategy {

    public static final double MAIN_GREEN_SEC = 80.0; // total, split 40s per direction
    public static final double CROSS_GREEN_SEC = 50.0; // total, split 25s per direction
    public static final double YELLOW_SEC = 3.0;
    public static final double ALL_RED_SEC = 2.0;

    @Override
    public String getName() {
        return "FIXED";
    }

    @Override
    public double stageDurationSeconds(TrafficSignal signal) {
        // Main/cross totals are split between the two opposite approaches,
        // which now run one direction at a time.
        return switch (signal.getStage()) {
            case MAIN_GREEN, MAIN2_GREEN -> MAIN_GREEN_SEC / 2.0;
            case CROSS_GREEN, CROSS2_GREEN -> CROSS_GREEN_SEC / 2.0;
            case MAIN_YELLOW, MAIN2_YELLOW, CROSS_YELLOW, CROSS2_YELLOW -> YELLOW_SEC;
            default -> ALL_RED_SEC;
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

        double duration = stageDurationSeconds(signal);
        if (elapsed >= duration) {
            signal.transitionTo(stage.next());
        }
    }
}
