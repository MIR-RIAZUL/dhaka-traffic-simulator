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

    @Test
    void stuckAmbulanceDoesNotRepeatGreenTimerOrStarveOtherDirections() {
        // Video regression: ambulance queued within range preempts every
        // tick; the hold used to renew forever, so the same approach got
        // green again and again, the timer repeated 10..0, and no other
        // direction was ever served.
        TrafficSignal signal = new TrafficSignal(
                new Intersection("I2", "Karwan Bazar", "N_KB", true,
                        List.of("R_MAIN_SB_1", "R_MAIN_NB_2", "R_KB_E_IN", "R_KB_W_IN")),
                new FixedTimeStrategy(), 0.0);
        Random random = new Random(7);
        java.util.Set<String> greenServed = new java.util.HashSet<>();
        String prevStage = null;
        double prevRemaining = -1.0;
        int timerRepeats = 0;
        for (int i = 0; i < 30 * 300; i++) {
            signal.preemptForApproach("R_KB_E_IN");
            signal.update(1.0 / 30.0, Map.of(), random);
            String stage = signal.getStage().name();
            double remaining = signal.getRemainingSeconds();
            if (stage.equals(prevStage) && prevRemaining >= 0.0
                    && remaining > prevRemaining + 0.05) {
                timerRepeats++;
            }
            signal.getApproachPhases().forEach((id, ph) -> {
                if (ph == SignalPhase.GREEN) greenServed.add(id);
            });
            prevStage = stage;
            prevRemaining = remaining;
        }
        assertEquals(0, timerRepeats, "green countdown must not repeat within a stage");
        assertEquals(4, greenServed.size(),
                "every direction must be served despite stuck ambulance: " + greenServed);
    }

    @Test
    void pairedAxisGreensNeverConflict() {
        TrafficSignal signal = new TrafficSignal(
                new Intersection("I4", "Shahbag", "N_SB", true,
                        List.of("R_MAIN_SB_3", "R_MAIN_NB_4", "R_SB_E_IN", "R_SB_W_IN")),
                new FixedTimeStrategy(), 0.0);
        Random random = new Random(7);
        java.util.Set<String> activeSeen = new java.util.HashSet<>();
        for (int i = 0; i < 30 * 220; i++) {
            signal.update(1.0 / 30.0, Map.of(), random);
            // Dhaka paired greens: both main OR both cross, never both axes.
            boolean mainActive = signal.getPhaseForApproach("R_MAIN_SB_3") != SignalPhase.RED
                    || signal.getPhaseForApproach("R_MAIN_NB_4") != SignalPhase.RED;
            boolean crossActive = signal.getPhaseForApproach("R_SB_E_IN") != SignalPhase.RED
                    || signal.getPhaseForApproach("R_SB_W_IN") != SignalPhase.RED;
            assertTrue(!(mainActive && crossActive),
                    "conflicting axes active: " + signal.getApproachPhases());
            signal.getApproachPhases().forEach((id, ph) -> {
                if (ph == SignalPhase.GREEN) activeSeen.add(id);
            });
        }
        assertEquals(4, activeSeen.size(), "every direction must get green");
        assertEquals(SignalPhase.RED, signal.getPhaseForApproach("R_UNKNOWN"));
    }

    @Test
    void ambulancePreemptionServesKarwanEastPromptlyFromAnyStage() {
        // Video regression: ambulance front of Karwan Bazar east queue sat
        // at red with the roundabout empty. From any cycle stage its green
        // must arrive within seconds (yellow + all-red clearance only),
        // with no conflicting approach active and east ped red on east green.
        for (TrafficSignal.CycleStage start : TrafficSignal.CycleStage.values()) {
            TrafficSignal signal = new TrafficSignal(
                    new Intersection("I2", "Karwan Bazar", "N_KB", true,
                            List.of("R_MAIN_SB_1", "R_MAIN_NB_2", "R_KB_E_IN", "R_KB_W_IN")),
                    new FixedTimeStrategy(), 0.0);
            signal.setStageElapsed(start, 0.0);
            Random random = new Random(3);
            double waited = -1.0;
            for (int i = 0; i < 30 * 30; i++) {
                signal.preemptForApproach("R_KB_E_IN");
                signal.update(1.0 / 30.0, Map.of(), random);
                boolean mainActive = signal.getPhaseForApproach("R_MAIN_SB_1") != SignalPhase.RED
                        || signal.getPhaseForApproach("R_MAIN_NB_2") != SignalPhase.RED;
                boolean crossActive = signal.getPhaseForApproach("R_KB_E_IN") != SignalPhase.RED
                        || signal.getPhaseForApproach("R_KB_W_IN") != SignalPhase.RED;
                assertTrue(!(mainActive && crossActive), "conflicting axes from " + start);
                if (signal.getPhaseForApproach("R_KB_E_IN") == SignalPhase.GREEN) {
                    waited = i / 30.0;
                    break;
                }
            }
            assertTrue(waited >= 0.0 && waited <= 6.0,
                    "ambulance green from " + start + " waited " + waited + "s");
            assertEquals(SignalPhase.RED, signal.getPedestrianPhaseForApproach("R_KB_E_IN"));
        }
    }

    @Test
    void everyApproachGetsGreenQuicklyAndPedGreenNeverConflicts() {
        TrafficSignal signal = new TrafficSignal(
                new Intersection("I4", "Shahbag", "N_SB", true,
                        List.of("R_MAIN_SB_3", "R_MAIN_NB_4", "R_SB_E_IN", "R_SB_W_IN")),
                new FixedTimeStrategy(), 0.0);
        Random random = new Random(7);
        java.util.Map<String, Double> sinceGreen = new java.util.HashMap<>();
        java.util.Map<String, Double> maxWait = new java.util.HashMap<>();
        for (int i = 0; i < 30 * 300; i++) {
            signal.update(1.0 / 30.0, Map.of(), random);
            for (var e : signal.getApproachPhases().entrySet()) {
                if (e.getValue() == SignalPhase.GREEN) {
                    maxWait.merge(e.getKey(), sinceGreen.getOrDefault(e.getKey(), 0.0), Math::max);
                    sinceGreen.put(e.getKey(), 0.0);
                } else {
                    sinceGreen.merge(e.getKey(), 1.0 / 30.0, Double::sum);
                }
            }
            // Pedestrian green only on arms whose vehicle phase is red,
            // and at most the two parallel arms at once.
            long pedGreens = signal.getPedestrianPhases().entrySet().stream()
                    .filter(e -> e.getValue() == SignalPhase.GREEN)
                    .peek(e -> assertEquals(SignalPhase.RED, signal.getPhaseForApproach(e.getKey()),
                            "ped green conflicts with vehicle phase on " + e.getKey()))
                    .count();
            assertTrue(pedGreens <= 2, "too many ped greens: " + signal.getPedestrianPhases());
        }
        assertEquals(4, maxWait.size(), "every approach must be served");
        maxWait.forEach((id, wait) -> assertTrue(wait <= 90.0,
                id + " waited " + wait + "s for green (Dhaka cycle must stay short)"));
    }
}
