package edu.uiu.aoop.traffic.strategy;

/**
 * Immutable Intelligent Driver Model (IDM) parameter set for a vehicle class,
 * adjusted by DriverStyleStrategy, ChaosProfile, and environmental multipliers.
 */
public record IdmParams(
        double desiredSpeedMps,
        double timeHeadwaySeconds,
        double minGapMeters,
        double maxAccelMps2,
        double comfortDecelMps2) {
}
