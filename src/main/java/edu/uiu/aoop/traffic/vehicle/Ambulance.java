package edu.uiu.aoop.traffic.vehicle;

import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import java.util.List;

/**
 * Emergency ambulance (5.20 m length, 55 km/h assumed top speed, 2.2 m/s^2 accel).
 *
 * <p>Emergency priority is implemented in the engine / IDM path, which is the
 * only movement path the engine calls: signal preemption for its approach,
 * other vehicles yielding laterally, and gap-filtering in
 * {@link Vehicle#moveWithIdm}. An earlier {@code move(...)} override here
 * (proceed past red) was dead code and was removed; note the ambulance
 * therefore still respects a red light if preemption has not cleared it,
 * apart from its aggressive driver style's red-light compliance probability.
 */
public final class Ambulance extends Vehicle {

    public Ambulance(String id, DriverStyleStrategy driverStyle, List<String> route, int initialLane) {
        super(id, VehicleType.AMBULANCE, 5.20, 1.95, 68.0, 3.00, driverStyle, route, initialLane);
    }
}
