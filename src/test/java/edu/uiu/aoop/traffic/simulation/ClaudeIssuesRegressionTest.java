package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.pedestrian.PedestrianManager;
import edu.uiu.aoop.traffic.strategy.RecommendedSignalStrategy;
import edu.uiu.aoop.traffic.strategy.RuleFollowingDriverStrategy;
import edu.uiu.aoop.traffic.vehicle.Ambulance;
import edu.uiu.aoop.traffic.vehicle.Car;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Regression tests for the second Claude review round (2026-12-27). */
class ClaudeIssuesRegressionTest {

    @Test
    void pedestrianRatesUseRealIntersectionIds() {
        // Real ids are I1-I4; N_* ids never matched and every junction
        // silently used the 3500 default.
        assertEquals(6500.0, PedestrianManager.peakPedPerHour("I1"));
        assertEquals(7404.0, PedestrianManager.peakPedPerHour("I2"));
        assertEquals(3800.0, PedestrianManager.peakPedPerHour("I3"));
        assertEquals(7140.0, PedestrianManager.peakPedPerHour("I4"));
        assertEquals(3500.0, PedestrianManager.peakPedPerHour("N_KARWAN_BAZAR"));
    }

    @Test
    void ambulanceBesideSameRoadBodyIsNotGuardFrozen() {
        // Karwan video: ambulance past the stop line, ring clear, but a
        // same-road neighbour beside it overlapped sideways and guardHold
        // froze it forever. Beside/behind must not hold; a leader ahead
        // and a cross-road body in the path still must.
        Road road = new Road("R_KB_W_IN", "test", "N1", "N2", 2, 186.0, 40, true);
        Ambulance ambulance = new Ambulance(
                "A1", new RuleFollowingDriverStrategy(), List.of("R_KB_W_IN"), 1);
        ambulance.setPositionAlongRoad(165.0);
        JunctionCollisionGuard.Pose myPose =
                new JunctionCollisionGuard.Pose(0.0, 0.0, 0.0, 5.2, 1.95);

        Vehicle beside = new Car("C1", new RuleFollowingDriverStrategy(),
                List.of("R_KB_W_IN"), 0);
        beside.setPositionAlongRoad(166.0);
        JunctionCollisionGuard.Pose besidePose =
                new JunctionCollisionGuard.Pose(1.0, 1.2, 0.0, 4.4, 1.8);
        assertTrue(JunctionCollisionGuard.bodiesOverlap(myPose, besidePose, 0.0),
                "setup: bodies really overlap sideways");
        assertFalse(SimulationEngine.ambulanceGuardConflict(
                        ambulance, road, beside, myPose, myPose, besidePose, 0.0),
                "beside neighbour must not freeze the ambulance");

        Vehicle leader = new Car("C2", new RuleFollowingDriverStrategy(),
                List.of("R_KB_W_IN"), 1);
        leader.setPositionAlongRoad(172.0);
        JunctionCollisionGuard.Pose leaderPose =
                new JunctionCollisionGuard.Pose(4.0, 0.0, 0.0, 4.4, 1.8);
        assertTrue(SimulationEngine.ambulanceGuardConflict(
                        ambulance, road, leader, myPose, myPose, leaderPose, 0.0),
                "same-road leader ahead in the body path still holds (jam)");

        Vehicle cross = new Car("C3", new RuleFollowingDriverStrategy(),
                List.of("R_MAIN_SB_1"), 0);
        JunctionCollisionGuard.Pose crossPose =
                new JunctionCollisionGuard.Pose(-1.0, 2.0, Math.PI / 2, 4.4, 1.8);
        assertTrue(SimulationEngine.ambulanceGuardConflict(
                        ambulance, road, cross, myPose, myPose, crossPose,
                        JunctionCollisionGuard.CLEARANCE_METERS),
                "cross-road body in the path still holds (never ghost)");
    }

    @Test
    void recommendedPlanRestoresAfterFixed() {
        RoadNetwork network = RoadNetwork.builder()
                .addNode("N1", "a", 0, 0)
                .addNode("N2", "b", 200, 0)
                .addNode("N3", "c", 400, 0)
                .addRoad("R1", "r1", "N1", "N2", 2, 40, true)
                .addRoad("R2", "r2", "N2", "N3", 2, 40, true)
                .addIntersection("I1", "test", "N2", true, List.of("R1"))
                .build();
        SimulationEngine engine = SimulationEngine.createHeadless(
                network, new CoordinateConverter(23.75, 90.39), 42L, "FIXED", Set.of());
        // No plan yet: RECOMMENDED must refuse, not invent timings.
        assertThrows(IllegalArgumentException.class,
                () -> engine.setSignalStrategy("RECOMMENDED"));
        engine.applyRecommendedPlan(Map.of("I1",
                new RecommendedSignalStrategy.Timing(30.0, 20.0, 0.0)));
        assertEquals("RECOMMENDED", engine.getStrategyName());
        engine.setSignalStrategy("FIXED");
        assertEquals("FIXED", engine.getStrategyName());
        // Demo restore path: RECOMMENDED comes back with its plan.
        engine.setSignalStrategy("RECOMMENDED");
        assertEquals("RECOMMENDED", engine.getStrategyName());
    }
}
