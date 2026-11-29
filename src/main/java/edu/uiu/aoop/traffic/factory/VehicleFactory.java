package edu.uiu.aoop.traffic.factory;

import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import edu.uiu.aoop.traffic.vehicle.Ambulance;
import edu.uiu.aoop.traffic.vehicle.Bus;
import edu.uiu.aoop.traffic.vehicle.CNG;
import edu.uiu.aoop.traffic.vehicle.Car;
import edu.uiu.aoop.traffic.vehicle.Motorbike;
import edu.uiu.aoop.traffic.vehicle.Rickshaw;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.List;

/** Factory pattern creating concrete Vehicle subclasses by VehicleType. */
public final class VehicleFactory {

    public Vehicle create(
            String id,
            VehicleType type,
            DriverStyleStrategy driverStyle,
            List<String> route,
            int initialLane) {
        return switch (type) {
            case RICKSHAW -> new Rickshaw(id, driverStyle, route, initialLane);
            case CNG -> new CNG(id, driverStyle, route, initialLane);
            case BUS -> new Bus(id, driverStyle, route, initialLane);
            case CAR -> new Car(id, driverStyle, route, initialLane);
            case MOTORBIKE -> new Motorbike(id, driverStyle, route, initialLane);
            case AMBULANCE -> new Ambulance(id, driverStyle, route, initialLane);
        };
    }
}
