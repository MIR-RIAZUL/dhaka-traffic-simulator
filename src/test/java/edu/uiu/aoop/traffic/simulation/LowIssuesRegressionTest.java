package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.strategy.RuleFollowingDriverStrategy;
import edu.uiu.aoop.traffic.vehicle.Car;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Regression tests for the LOW issues found in review (2026-12-26). */
@SpringBootTest
class LowIssuesRegressionTest {

    @Autowired
    private SimulationComparator comparator;

    @Test
    void heldAtRoadEndClampsPositionAndStops() {
        Car car = new Car("T1", new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), 0);
        car.setPositionAlongRoad(105.0);
        car.holdAtRoadEnd(100.0);
        assertEquals(100.0, car.getPositionAlongRoad(), 1e-9,
                "held vehicle must not sit past the road length");
        assertEquals(0.0, car.getSpeed(), 1e-9,
                "held vehicle must not keep speed and creep past the end");
    }

    @Test
    void compareHonoursLiveChaosAndTrafficMix() {
        var result = comparator.compare(
                "Fixed Signals", "FIXED", Set.of(ScenarioType.NORMAL),
                "Adaptive Signals", "ADAPTIVE", Set.of(ScenarioType.NORMAL),
                10.0, 42L,
                new SimulationComparator.LiveSettings(0, Map.of(VehicleType.CAR, 100.0)));
        for (var metrics : List.of(result.metricsA(), result.metricsB())) {
            assertTrue(metrics.vehiclesInSystem() > 0, "compare run should spawn vehicles");
            metrics.vehiclesByType().forEach((type, count) ->
                    assertTrue(type == VehicleType.CAR || count == 0,
                            "live CAR-only mix ignored, spawned " + type + "=" + count));
        }
    }
}
