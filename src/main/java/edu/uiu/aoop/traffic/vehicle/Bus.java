package edu.uiu.aoop.traffic.vehicle;

import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import java.util.List;

/**
 * Public bus (10.0 m length, 40 km/h assumed top speed, 1.1 m/s^2 accel).
 *
 * <p>Bus-specific behaviour (curbside dwell at stop zones, breakdown stalls)
 * is implemented in the engine / {@link Vehicle#moveWithIdm} path, which is
 * the only movement path the engine calls. An earlier {@code move(...)}
 * override here was dead code (the engine never called it), so it was
 * removed rather than left to mislead readers about where dwell happens.
 */
public final class Bus extends Vehicle {

    public Bus(String id, DriverStyleStrategy driverStyle, List<String> route, int initialLane) {
        super(id, VehicleType.BUS, 10.0, 2.45, 40.0, 1.10, driverStyle, route, initialLane);
    }
}
