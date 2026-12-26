package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.signal.SignalPhase;
import edu.uiu.aoop.traffic.strategy.ChaosProfile;
import edu.uiu.aoop.traffic.strategy.RuleFollowingDriverStrategy;
import edu.uiu.aoop.traffic.vehicle.Ambulance;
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
}
