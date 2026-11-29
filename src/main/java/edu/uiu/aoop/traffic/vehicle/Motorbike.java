package edu.uiu.aoop.traffic.vehicle;

import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import java.util.List;

/** Two-wheeler motorbike (1.90 m length, 55 km/h assumed top speed, 2.5 m/s^2 accel, gap-filtering). */
public final class Motorbike extends Vehicle {

    public Motorbike(String id, DriverStyleStrategy driverStyle, List<String> route, int initialLane) {
        super(id, VehicleType.MOTORBIKE, 1.90, 0.75, 55.0, 2.50, driverStyle, route, initialLane);
    }

    @Override
    public boolean canFilterThroughGaps() {
        return true;
    }
}
