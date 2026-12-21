package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the comparator winner logic. The old rule declared B
 * the winner on any throughput edge, even when B was slower with longer waits.
 */
class ComparatorScoringTest {

    private static MetricsSnapshot metrics(double speedKmh, double waitSeconds, int completed) {
        return new MetricsSnapshot(speedKmh, 100, Map.of(), 50, waitSeconds, Map.of(), completed, 0.0);
    }

    @Test
    void tinyThroughputEdgeDoesNotBeatFasterLowerWaitPlan() {
        MetricsSnapshot a = metrics(10.0, 20.0, 100);
        MetricsSnapshot b = metrics(9.5, 30.0, 101);
        double scoreA = SimulationComparator.compositeScore(a, b);
        double scoreB = SimulationComparator.compositeScore(b, a);
        assertTrue(scoreA > scoreB, "A should outscore B: " + scoreA + " vs " + scoreB);
        assertEquals("A", SimulationComparator.winnerLabel("A", scoreA, "B", scoreB));
    }

    @Test
    void genuinelyBetterPlanWins() {
        MetricsSnapshot a = metrics(9.0, 30.0, 90);
        MetricsSnapshot b = metrics(11.0, 18.0, 110);
        double scoreA = SimulationComparator.compositeScore(a, b);
        double scoreB = SimulationComparator.compositeScore(b, a);
        assertEquals("B", SimulationComparator.winnerLabel("A", scoreA, "B", scoreB));
    }

    @Test
    void identicalMetricsAreATie() {
        MetricsSnapshot a = metrics(10.0, 20.0, 100);
        MetricsSnapshot b = metrics(10.0, 20.0, 100);
        double scoreA = SimulationComparator.compositeScore(a, b);
        double scoreB = SimulationComparator.compositeScore(b, a);
        assertEquals("TIE", SimulationComparator.winnerLabel("A", scoreA, "B", scoreB));
    }
}
