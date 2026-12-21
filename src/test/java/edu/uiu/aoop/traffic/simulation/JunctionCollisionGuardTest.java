package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.simulation.JunctionCollisionGuard.Pose;
import org.junit.jupiter.api.Test;

/**
 * Karwan Bazar video regression: bodies must not pass through each other at
 * the roundabout, including stopped buses and crossing (side) conflicts that
 * the old forward-only, moving-only guard missed.
 */
class JunctionCollisionGuardTest {

    private static final double BUS_LEN = 11.0;
    private static final double BUS_WID = 2.5;
    private static final double CAR_LEN = 4.4;
    private static final double CAR_WID = 1.8;

    @Test
    void crossingBodiesOverlapByRealDimensions() {
        // Bus heading east, car heading south through its mid-body.
        Pose bus = new Pose(0, 0, 0, BUS_LEN, BUS_WID);
        Pose car = new Pose(-5.5, -1, Math.PI / 2, CAR_LEN, CAR_WID);
        assertTrue(JunctionCollisionGuard.bodiesOverlap(bus, car));
        // Same car one lane clear to the side: no overlap.
        Pose clearCar = new Pose(-5.5, 8, Math.PI / 2, CAR_LEN, CAR_WID);
        assertFalse(JunctionCollisionGuard.bodiesOverlap(bus, clearCar));
    }

    @Test
    void enteringVehicleYieldsToStoppedCirculatingBus() {
        // Stopped bus circulating (inside), car approaching its side.
        Pose bus = new Pose(0, 0, 0, BUS_LEN, BUS_WID);
        Pose car = new Pose(-5.5, -3.5, Math.PI / 2, CAR_LEN, CAR_WID);
        assertTrue(JunctionCollisionGuard.shouldYield(
                car, 3.0, false, "V2", bus, 0.0, true, "V1"));
        // The circulating bus itself does not yield to the entering car.
        assertFalse(JunctionCollisionGuard.shouldYield(
                bus, 0.0, true, "V1", car, 3.0, false, "V2"));
    }

    @Test
    void insideQueueYieldsOnlyToBodyAhead() {
        Pose ahead = new Pose(14, 0, 0, BUS_LEN, BUS_WID);
        Pose behind = new Pose(2, 0, 0, CAR_LEN, CAR_WID);
        assertTrue(JunctionCollisionGuard.shouldYield(
                behind, 2.0, true, "V2", ahead, 0.5, true, "V1"));
        assertFalse(JunctionCollisionGuard.shouldYield(
                ahead, 0.5, true, "V1", behind, 2.0, true, "V2"));
    }

    @Test
    void parallelLanesDoNotYield() {
        Pose bus = new Pose(0, 0, 0, BUS_LEN, BUS_WID);
        Pose car = new Pose(0, 3.2, 0, CAR_LEN, CAR_WID);
        assertFalse(JunctionCollisionGuard.shouldYield(
                car, 5.0, false, "V2", bus, 5.0, true, "V1"));
    }

    @Test
    void bothStoppedInsideCrossingDoesNotDeadlock() {
        // The stuck-sideways vehicle: two stopped vehicles inside the box
        // on crossing paths must not both yield forever.
        Pose a = new Pose(0, 0, 0, CAR_LEN, CAR_WID);
        Pose b = new Pose(-2.2, -3.4, Math.PI / 2, CAR_LEN, CAR_WID);
        boolean aYields = JunctionCollisionGuard.shouldYield(a, 0, true, "V1", b, 0, true, "V2");
        boolean bYields = JunctionCollisionGuard.shouldYield(b, 0, true, "V2", a, 0, true, "V1");
        assertTrue(aYields != bYields, "exactly one stopped inside vehicle must proceed");
    }

    @Test
    void movingVehicleNeverDrivesIntoStoppedBodyInItsPath() {
        Pose stopped = new Pose(0, 0, 0, BUS_LEN, BUS_WID);
        Pose approaching = new Pose(-5.5, -6, Math.PI / 2, CAR_LEN, CAR_WID);
        assertTrue(JunctionCollisionGuard.shouldYield(
                approaching, 4.0, true, "V1", stopped, 0.0, true, "V2"));
    }

    @Test
    void bothStoppedOutsideDoesNotDeadlock() {
        Pose a = new Pose(0, 0, 0, CAR_LEN, CAR_WID);
        Pose b = new Pose(-2.2, -3.4, Math.PI / 2, CAR_LEN, CAR_WID);
        boolean aYields = JunctionCollisionGuard.shouldYield(a, 0, false, "V1", b, 0, false, "V2");
        boolean bYields = JunctionCollisionGuard.shouldYield(b, 0, false, "V2", a, 0, false, "V1");
        assertTrue(aYields != bYields, "exactly one stopped vehicle must proceed");
    }
}
