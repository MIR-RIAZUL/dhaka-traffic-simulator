package edu.uiu.aoop.traffic.vehicle;

import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import java.util.List;
import java.util.Random;

/** Emergency ambulance (5.20 m length, 55 km/h assumed top speed, 2.2 m/s^2 accel) with signal priority when clear. */
public final class Ambulance extends Vehicle {

    public Ambulance(String id, DriverStyleStrategy driverStyle, List<String> route, int initialLane) {
        super(id, VehicleType.AMBULANCE, 5.20, 1.95, 55.0, 2.20, driverStyle, route, initialLane);
    }

    @Override
    public void move(double dt, Road currentRoad, Vehicle ahead, boolean signalRed, Random random) {
        // Emergency vehicle proceeds past red signals when the approach ahead is clear.
        super.move(dt, currentRoad, ahead, false, random);
    }
}
