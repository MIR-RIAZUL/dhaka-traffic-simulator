package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.signal.TrafficSignal.CycleStage;
import java.util.Map;

/**
 * Dhaka-realistic fixed-time plan, one approach direction at a time (safe
 * against right-turning buses crossing oncoming flow): main 22s per
 * direction, cross 14s per direction, 2s yellow, 1s all-red.
 * Full cycle 84s (was 142s), so every approach gets vehicle green at
 * least every ~62-70s instead of waiting 110-125s.
 */
public final class FixedTimeStrategy implements SignalStrategy {

    public static final double MAIN_GREEN_SEC = 44.0; // total, split 22s per direction
    public static final double CROSS_GREEN_SEC = 28.0; // total, split 14s per direction
    public static final double YELLOW_SEC = 2.0;
    public static final double ALL_RED_SEC = 1.0;

    @Override
    public String getName() {
        return "FIXED";
    }

    @Override
    public double stageDurationSeconds(TrafficSignal signal) {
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
        if (elapsed >= stageDurationSeconds(signal)) {
            signal.transitionTo(stage.next());
        }
    }
}
