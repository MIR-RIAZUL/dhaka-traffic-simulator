package edu.uiu.aoop.traffic.vehicle;

import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import java.util.List;

/** Private passenger car (4.40 m length, 45 km/h free-flow speed, 2.0 m/s^2 accel). */
public final class Car extends Vehicle {

    public Car(String id, DriverStyleStrategy driverStyle, List<String> route, int initialLane) {
        super(id, VehicleType.CAR, 4.40, 1.75, 45.0, 2.00, driverStyle, route, initialLane);
    }
}
