package edu.uiu.aoop.traffic.strategy;

/** Strategy pattern interface defining driver behavior parameters in Dhaka mixed traffic. */
public interface DriverStyleStrategy {

    String getName();

    double getFollowingDistanceMeters();

    double getAccelerationFactor();

    double getOvertakeProbability();

    double getRedLightComplianceProbability();

    /** Multiplier on base IDM time headway T (ASSUMPTION). */
    default double getTimeHeadwayFactor() {
        return 1.0;
    }

    /** Multiplier on base IDM minimum bumper gap s0 (ASSUMPTION). */
    default double getGapFactor() {
        return 1.0;
    }

    /** Multiplier on base IDM comfortable deceleration b (ASSUMPTION). */
    default double getComfortableDecelFactor() {
        return 1.0;
    }

    /** Multiplier on desired speed v0 (ASSUMPTION). */
    default double getDesiredSpeedFactor() {
        return 1.0;
    }
}
