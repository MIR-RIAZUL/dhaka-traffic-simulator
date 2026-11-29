package edu.uiu.aoop.traffic.vehicle;

import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import java.util.List;

/** Non-motorized cycle rickshaw (2.25 m length, 12 km/h top speed, 0.75 m/s^2 accel, gap-filtering). */
public final class Rickshaw extends Vehicle {

    public Rickshaw(String id, DriverStyleStrategy driverStyle, List<String> route, int initialLane) {
        super(id, VehicleType.RICKSHAW, 2.25, 1.10, 12.0, 0.75, driverStyle, route, initialLane);
    }

    @Override
    public boolean canFilterThroughGaps() {
        return true;
    }
}
