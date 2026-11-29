package edu.uiu.aoop.traffic.vehicle;

import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.state.MovingState;
import edu.uiu.aoop.traffic.state.ParkedState;
import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import java.util.List;
import java.util.Random;

/** Public bus (10.0 m length, 40 km/h assumed top speed, 1.1 m/s^2 accel) with brief random curbside dwell stops. */
public final class Bus extends Vehicle {

    public Bus(String id, DriverStyleStrategy driverStyle, List<String> route, int initialLane) {
        super(id, VehicleType.BUS, 10.0, 2.45, 40.0, 1.10, driverStyle, route, initialLane);
    }

    @Override
    public void move(double dt, Road currentRoad, Vehicle ahead, boolean signalRed, Random random) {
        if (getState() == MovingState.INSTANCE
                && getPositionAlongRoad() > 30.0
                && getPositionAlongRoad() < currentRoad.getLengthMeters() - 35.0
                && random.nextDouble() < 0.004 * dt * 30.0) {
            startTimedStop(ParkedState.INSTANCE, 2.0 + random.nextDouble() * 2.0);
            return;
        }
        super.move(dt, currentRoad, ahead, signalRed, random);
    }
}
