package edu.uiu.aoop.traffic.vehicle;

import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import java.util.List;

/** Three-wheeler CNG auto-rickshaw (2.80 m length, 42 km/h assumed top speed, 1.6 m/s^2 accel). */
public final class CNG extends Vehicle {

    public CNG(String id, DriverStyleStrategy driverStyle, List<String> route, int initialLane) {
        super(id, VehicleType.CNG, 2.80, 1.35, 42.0, 1.60, driverStyle, route, initialLane);
    }
}
