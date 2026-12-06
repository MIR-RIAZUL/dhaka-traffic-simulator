package edu.uiu.aoop.traffic.observer;

import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.Map;

/** Aggregated live traffic telemetry and chaos conflict metrics computed by MetricsCollector. */
public record MetricsSnapshot(
        double avgSpeedKmh,
        int vehiclesInSystem,
        Map<VehicleType, Integer> vehiclesByType,
        int jamLevel,
        double avgWaitSeconds,
        Map<String, Integer> queueLengthByIntersection,
        int vehiclesCompleted,
        double ambulanceTravelSeconds,
        int activePedestrians,
        int nearMissCount,
        int hardBrakingCount,
        int lateralSqueezeCount,
        int redLightViolationCount,
        int blockedJunctionCount,
        double delayVarianceSec2,
        double spaceUtilizationPercent,
        int overlapCount) {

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
                queueLengthByIntersection, vehiclesCompleted, ambulanceTravelSeconds, 0,
                0, 0, 0, 0, 0, 0.0, 0.0, 0);
    }

    public MetricsSnapshot(
            double avgSpeedKmh,
            int vehiclesInSystem,
            Map<VehicleType, Integer> vehiclesByType,
            int jamLevel,
            double avgWaitSeconds,
            Map<String, Integer> queueLengthByIntersection,
            int vehiclesCompleted,
            double ambulanceTravelSeconds,
            int activePedestrians) {
        this(avgSpeedKmh, vehiclesInSystem, vehiclesByType, jamLevel, avgWaitSeconds,
                queueLengthByIntersection, vehiclesCompleted, ambulanceTravelSeconds, activePedestrians,
                0, 0, 0, 0, 0, 0.0, 0.0, 0);
    }
}
