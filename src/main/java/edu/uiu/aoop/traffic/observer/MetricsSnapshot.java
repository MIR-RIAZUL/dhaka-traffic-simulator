package edu.uiu.aoop.traffic.observer;

import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.Map;

/** Aggregated live traffic telemetry computed by MetricsCollector. */
public record MetricsSnapshot(
        double avgSpeedKmh,
        int vehiclesInSystem,
        Map<VehicleType, Integer> vehiclesByType,
        int jamLevel,
        double avgWaitSeconds,
        Map<String, Integer> queueLengthByIntersection,
        int vehiclesCompleted,
        double ambulanceTravelSeconds,
        int activePedestrians) {

    public MetricsSnapshot(
            double avgSpeedKmh,
            int vehiclesInSystem,
            Map<VehicleType, Integer> vehiclesByType,
            int jamLevel,
            double avgWaitSeconds,
            Map<String, Integer> queueLengthByIntersection,
            int vehiclesCompleted,
            double ambulanceTravelSeconds) {
        this(avgSpeedKmh, vehiclesInSystem, vehiclesByType, jamLevel, avgWaitSeconds,
                queueLengthByIntersection, vehiclesCompleted, ambulanceTravelSeconds, 0);
    }
}
