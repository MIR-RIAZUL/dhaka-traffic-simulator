package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.signal.SignalPhase;
import edu.uiu.aoop.traffic.state.BrokenDownState;
import edu.uiu.aoop.traffic.state.ParkedState;
import edu.uiu.aoop.traffic.state.WaitingState;
import edu.uiu.aoop.traffic.strategy.ChaosProfile;
import edu.uiu.aoop.traffic.strategy.RuleFollowingDriverStrategy;
import edu.uiu.aoop.traffic.vehicle.Bus;
import edu.uiu.aoop.traffic.vehicle.Car;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Remaining Claude-review items: WAITING vehicles shuffle aside for an
 * ambulance; only PARKED / BROKEN_DOWN bodies stay put. */
class RemainingIssuesRegressionTest {

    private Road road() {
        return new Road("R_MAIN_SB_1", "test", "N1", "N2", 3, 300.0, 40, true);
    }

    private Vehicle placed(Vehicle v, double pos) {
        v.setPositionAlongRoad(pos);
        v.ensureLateralInitialized(road());
        return v;
    }

    @Test
    void waitingVehicleMovesAsideForAmbulance() {
        Car car = (Car) placed(new Car("C1", new RuleFollowingDriverStrategy(),
                List.of("R_MAIN_SB_1"), 1), 280.0);
        // Stop at the red signal so the car enters WAITING.
        for (int tick = 0; tick < 300 && car.getState() != WaitingState.INSTANCE; tick++) {
            car.moveWithIdm(1.0 / 30.0, road(), List.of(car), SignalPhase.RED,
                    true, Double.POSITIVE_INFINITY, 0.0, 1.0, 1.0, 1.0,
                    new ChaosProfile(50), new Random(42L));
        }
        assertEquals(WaitingState.INSTANCE, car.getState(), "car queued at red must be WAITING");
        double before = car.getLateralOffsetMeters();
        car.yieldForAmbulance(road(), List.of(car), before);
        assertNotEquals(before, car.getLateralOffsetMeters(),
                "WAITING vehicle must shuffle aside for an ambulance");
    }

    @Test
    void parkedAndBrokenDownDoNotMoveAside() {
        Bus bus = (Bus) placed(new Bus("B1", new RuleFollowingDriverStrategy(),
                List.of("R_MAIN_SB_1"), 1), 150.0);
        bus.triggerBusDwell("R_MAIN_SB_1", 5.0);
        assertEquals(ParkedState.INSTANCE, bus.getState());
        double busBefore = bus.getLateralOffsetMeters();
        bus.yieldForAmbulance(road(), List.of(bus), busBefore);
        assertEquals(busBefore, bus.getLateralOffsetMeters(),
                "PARKED bus must not move aside");

        Car car = (Car) placed(new Car("C2", new RuleFollowingDriverStrategy(),
                List.of("R_MAIN_SB_1"), 1), 150.0);
        car.triggerBreakdown(5.0);
        assertEquals(BrokenDownState.INSTANCE, car.getState());
        double carBefore = car.getLateralOffsetMeters();
        car.yieldForAmbulance(road(), List.of(car), carBefore);
        assertEquals(carBefore, car.getLateralOffsetMeters(),
                "BROKEN_DOWN car must not move aside");
    }
}
