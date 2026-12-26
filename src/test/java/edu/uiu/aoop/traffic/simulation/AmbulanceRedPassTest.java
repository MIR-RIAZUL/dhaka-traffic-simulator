package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.signal.SignalPhase;
import edu.uiu.aoop.traffic.strategy.ChaosProfile;
import edu.uiu.aoop.traffic.strategy.RuleFollowingDriverStrategy;
import edu.uiu.aoop.traffic.vehicle.Ambulance;
import edu.uiu.aoop.traffic.vehicle.Bus;
import edu.uiu.aoop.traffic.vehicle.Car;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Ambulance priority is highest (signal/police/normal vehicles), but it
 * never ghosts through a body: on red it searches for a clear side lane
 * and passes slowly; with every lane jammed it queues.
 */
class AmbulanceRedPassTest {

    private Road road() {
        return new Road("R_MAIN_SB_1", "test", "N1", "N2", 3, 200.0, 40, true);
    }

    private Car queuedCar(String id, int lane, double pos) {
        Car car = new Car(id, new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), lane);
        car.setPositionAlongRoad(pos);
        car.ensureLateralInitialized(road());
        return car;
    }

    @Test
    void clearSideLaneFoundBesideQueue() {
        Ambulance ambulance = new Ambulance(
                "A1", new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), 1);
        ambulance.setPositionAlongRoad(150.0);
        ambulance.ensureLateralInitialized(road());
        // Queue blocks the ambulance's own lane up to the stop line (188 m);
        // the side lanes are clear, so a side-lane pass is possible.
        List<Vehicle> sameRoad = List.of(ambulance, queuedCar("C1", 1, 180.0));
        assertTrue(ambulance.hasClearLaneToStopLine(sameRoad, road()),
                "clear side lane beside the queue must be found");
    }

    @Test
    void fullJamEveryLaneBlocked() {
        Ambulance ambulance = new Ambulance(
                "A1", new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), 1);
        ambulance.setPositionAlongRoad(150.0);
        ambulance.ensureLateralInitialized(road());
        List<Vehicle> sameRoad = List.of(ambulance,
                queuedCar("C1", 0, 180.0), queuedCar("C2", 1, 180.0), queuedCar("C3", 2, 180.0));
        assertFalse(ambulance.hasClearLaneToStopLine(sameRoad, road()),
                "every lane jammed: ambulance must queue, never ghost through");
    }

    private Road longRoad() {
        return new Road("R_MAIN_SB_1", "test", "N1", "N2", 3, 300.0, 40, true);
    }

    private Vehicle placed(Vehicle v, double pos) {
        v.setPositionAlongRoad(pos);
        v.ensureLateralInitialized(longRoad());
        return v;
    }

    private void drive(Ambulance ambulance, List<Vehicle> sameRoad, SignalPhase phase) {
        for (int tick = 0; tick < 900; tick++) {
            ambulance.moveWithIdm(1.0 / 30.0, longRoad(), sameRoad, phase,
                    true, Double.POSITIVE_INFINITY, 0.0, 1.0, 1.0, 1.0,
                    new ChaosProfile(50), new Random(42L));
            for (Vehicle other : sameRoad) {
                if (other == ambulance) {
                    continue;
                }
                boolean latOverlap = Math.abs(other.getLateralOffsetMeters()
                        - ambulance.getLateralOffsetMeters())
                        < (ambulance.getWidth() + other.getWidth()) / 2.0;
                boolean lonOverlap = ambulance.getPositionAlongRoad()
                        > other.getPositionAlongRoad() - other.getLength()
                        && other.getPositionAlongRoad()
                        > ambulance.getPositionAlongRoad() - ambulance.getLength();
                assertFalse(latOverlap && lonOverlap,
                        "ambulance body overlapped " + other.getId());
            }
        }
    }

    @Test
    void sideGapUsedEvenWhenLaneNotClearToStopLine() {
        // Video defect: stuck behind a bus because no side lane was clear
        // all the way to the stop line, although a usable gap existed
        // beside the bus. It must seek that gap early and pass the bus.
        Ambulance ambulance = (Ambulance) placed(new Ambulance(
                "A1", new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), 1), 100.0);
        Vehicle bus = placed(new Bus(
                "B1", new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), 1), 130.0);
        List<Vehicle> sameRoad = List.of(ambulance, bus,
                placed(new Car("C1", new RuleFollowingDriverStrategy(),
                        List.of("R_MAIN_SB_1"), 0), 168.0),
                placed(new Car("C2", new RuleFollowingDriverStrategy(),
                        List.of("R_MAIN_SB_1"), 2), 175.0));
        drive(ambulance, sameRoad, SignalPhase.GREEN);
        assertTrue(ambulance.getPositionAlongRoad() > bus.getPositionAlongRoad(),
                "ambulance must pass the stopped bus through the side gap, pos="
                        + ambulance.getPositionAlongRoad());
    }

    @Test
    void fullJamBesideBusStaysQueued() {
        Ambulance ambulance = (Ambulance) placed(new Ambulance(
                "A1", new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), 1), 100.0);
        List<Vehicle> sameRoad = List.of(ambulance,
                placed(new Bus("B1", new RuleFollowingDriverStrategy(),
                        List.of("R_MAIN_SB_1"), 1), 118.0),
                placed(new Car("C1", new RuleFollowingDriverStrategy(),
                        List.of("R_MAIN_SB_1"), 0), 112.0),
                placed(new Car("C2", new RuleFollowingDriverStrategy(),
                        List.of("R_MAIN_SB_1"), 2), 112.0),
                placed(new Car("C3", new RuleFollowingDriverStrategy(),
                        List.of("R_MAIN_SB_1"), 0), 130.0),
                placed(new Car("C4", new RuleFollowingDriverStrategy(),
                        List.of("R_MAIN_SB_1"), 2), 130.0));
        drive(ambulance, sameRoad, SignalPhase.GREEN);
        assertTrue(Math.abs(ambulance.getLateralOffsetMeters()) < 0.1,
                "no space: ambulance must stay in its lane, lat="
                        + ambulance.getLateralOffsetMeters());
        assertTrue(ambulance.getPositionAlongRoad() < 108.0,
                "no space: ambulance queues behind the bus, pos="
                        + ambulance.getPositionAlongRoad());
    }

    @Test
    void redSideGapReachesStopLineBesideBus() {
        Ambulance ambulance = (Ambulance) placed(new Ambulance(
                "A1", new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), 1), 230.0);
        Vehicle bus = placed(new Bus(
                "B1", new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), 1), 258.0);
        List<Vehicle> sameRoad = List.of(ambulance, bus,
                placed(new Car("C1", new RuleFollowingDriverStrategy(),
                        List.of("R_MAIN_SB_1"), 0), 282.0),
                placed(new Car("C2", new RuleFollowingDriverStrategy(),
                        List.of("R_MAIN_SB_1"), 2), 282.0));
        drive(ambulance, sameRoad, SignalPhase.RED);
        assertTrue(ambulance.getPositionAlongRoad() > bus.getPositionAlongRoad(),
                "on red it must still seek the side gap past the bus, pos="
                        + ambulance.getPositionAlongRoad());
        assertTrue(ambulance.getPositionAlongRoad() <= 288.2,
                "but stop at the stop line (288) on red, pos="
                        + ambulance.getPositionAlongRoad());
    }

    @Test
    void redPassSpeedCapIsSlowAndCareful() {
        Ambulance ambulance = new Ambulance(
                "A1", new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), 1);
        ambulance.setPositionAlongRoad(150.0);
        ambulance.ensureLateralInitialized(road());
        ambulance.setEmergencySpeedCapMps(4.0);
        for (int tick = 0; tick < 300; tick++) {
            ambulance.moveWithIdm(1.0 / 30.0, road(), List.of(ambulance), SignalPhase.GREEN,
                    true, Double.POSITIVE_INFINITY, 0.0, 1.0, 1.0, 1.0,
                    new ChaosProfile(50), new Random(42L));
            assertTrue(ambulance.getSpeed() <= 4.0 + 1e-9,
                    "red pass must stay slow, speed=" + ambulance.getSpeed());
        }
        assertTrue(ambulance.getPositionAlongRoad() > 170.0,
                "ambulance should keep moving through the clear gap");
    }

    @Test
    void stoppedQueueOnOtherArmDoesNotBlockClearRoundabout() {
        // Karwan Bazar pic: ambulance at the west stop line, ring clear
        // ahead, but a stopped queue head sat just past the north arm's
        // stop line. The old blanket inside-flag rule blocked the red
        // pass forever. Only a body really in the swept path may block.
        List<JunctionCollisionGuard.Pose> sweptPath = List.of(
                new JunctionCollisionGuard.Pose(0.0, 0.0, 0.0, 5.2, 1.95),
                new JunctionCollisionGuard.Pose(12.0, 2.0, 0.3, 5.2, 1.95),
                new JunctionCollisionGuard.Pose(22.0, 8.0, 0.8, 5.2, 1.95));
        JunctionCollisionGuard.Pose northQueueHead =
                new JunctionCollisionGuard.Pose(18.0, -28.0, Math.PI / 2, 4.4, 1.8);
        assertFalse(SimulationEngine.bodyInSweptPath(sweptPath, northQueueHead),
                "stopped queue on another arm must not block a clear ring");
        JunctionCollisionGuard.Pose bodyInRing =
                new JunctionCollisionGuard.Pose(13.0, 2.5, 0.3, 4.4, 1.8);
        assertTrue(SimulationEngine.bodyInSweptPath(sweptPath, bodyInRing),
                "a body really in the ambulance path must still block (jam: queue)");
    }
}
