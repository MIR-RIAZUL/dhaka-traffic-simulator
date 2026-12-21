package edu.uiu.aoop.traffic.signal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.strategy.FixedTimeStrategy;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Regression: repeated ambulance preemption must not freeze/reset the countdown. */
class TrafficSignalTimerTest {

    @Test
    void timerCountsDownAndCycleAdvancesUnderRepeatedPreemption() {
        TrafficSignal signal = new TrafficSignal(
                new Intersection("I1", "Test", "N1", true, List.of("R_MAIN_NB_0", "R_X_W_IN")),
                new FixedTimeStrategy(), 0.0);
        Random random = new Random(42);
        double firstRemaining = signal.getRemainingSeconds();
        for (int i = 0; i < 30; i++) {
            signal.preemptForApproach("R_X_W_IN");
            signal.update(1.0 / 30.0, Map.of(), random);
        }
        assertTrue(signal.getRemainingSeconds() < firstRemaining,
                "countdown must decrease, not reset to full every tick");
        // Cross green is eventually served through yellow/all-red, then cycle continues.
        boolean sawCrossGreen = false;
        boolean sawMainGreenAgain = false;
        for (int i = 0; i < 30 * 140; i++) {
            signal.preemptForApproach(i % 2 == 0 ? "R_X_W_IN" : "R_MAIN_NB_0");
            signal.update(1.0 / 30.0, Map.of(), random);
            if (signal.getStage() == TrafficSignal.CycleStage.CROSS_GREEN) sawCrossGreen = true;
            if (sawCrossGreen && signal.getStage() == TrafficSignal.CycleStage.MAIN_GREEN) {
                sawMainGreenAgain = true;
                break;
            }
        }
        assertTrue(sawCrossGreen, "preempted cross green must be served");
        assertTrue(sawMainGreenAgain, "cycle must return to main green");
        assertEquals(SignalPhase.GREEN, signal.getPhaseForApproach("R_MAIN_NB_0"));
    }
}
