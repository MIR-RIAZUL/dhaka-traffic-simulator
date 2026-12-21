package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.signal.TrafficSignal;
import java.util.Map;

/** Strategy pattern interface for controlling intersection signal phase transitions. */
public interface SignalStrategy {

    String getName();

    void update(TrafficSignal signal, double dt, Map<String, Integer> queueCountsByApproach);

    /**
     * Planned duration of the signal's current stage in seconds, used for the
     * live countdown ({@code remainingSeconds}) in snapshots. Fixed-time
     * strategies return exact durations. Queue-adaptive strategies return the
     * forced-transition bound (the stage may end earlier if queues dictate),
     * so the countdown is an upper bound, never a fabricated exact value.
     * Returns a negative value when the duration is unknown.
     */
    default double stageDurationSeconds(TrafficSignal signal) {
        return -1.0;
    }

    /** Configured main-approach green seconds for an intersection (for reporting/optimisation). */
    default double mainGreenSeconds(String intersectionId) {
        return 55.0;
    }

    /** Configured cross-approach green seconds for an intersection (for reporting/optimisation). */
    default double crossGreenSeconds(String intersectionId) {
        return 35.0;
    }
}
