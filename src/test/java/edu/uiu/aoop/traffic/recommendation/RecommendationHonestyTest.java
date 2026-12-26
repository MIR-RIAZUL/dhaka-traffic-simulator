package edu.uiu.aoop.traffic.recommendation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.prediction.TrafficException;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.strategy.FixedTimeStrategy;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Green Light-style recommendation honesty: fixed baseline, proxies, scoring. */
class RecommendationHonestyTest {

    @Test
    void fixedBaselineIsTheCurrentPlan() {
        assertEquals(44.0, FixedTimeStrategy.MAIN_GREEN_SEC, 1e-9);
        assertEquals(28.0, FixedTimeStrategy.CROSS_GREEN_SEC, 1e-9);
    }

    @Test
    void exceptionsMapToScenariosWithLabelledProxies() {
        assertEquals(Set.of(ScenarioType.NORMAL), RecommendationService.scenariosFor(Set.of()));
        assertTrue(RecommendationService.scenariosFor(Set.of(TrafficException.RAIN))
                .contains(ScenarioType.RAIN));
        assertTrue(RecommendationService.scenariosFor(Set.of(TrafficException.ACCIDENT))
                .contains(ScenarioType.BROKEN_DOWN_BUS));
    }

    @Test
    void fasterLowerWaitPlanScoresHigher() {
        var slow = new MetricsSnapshot(8.0, 400, Map.of(), 80, 120.0, Map.of(), 10, 0.0);
        var fast = new MetricsSnapshot(14.0, 300, Map.of(), 50, 60.0, Map.of(), 20, 0.0);
        assertTrue(RecommendationService.score(fast) > RecommendationService.score(slow));
    }
}
