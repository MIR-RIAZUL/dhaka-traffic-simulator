package edu.uiu.aoop.traffic.strategy;

/** Strategy pattern interface defining driver behavior parameters in Dhaka mixed traffic. */
public interface DriverStyleStrategy {

    String getName();

    double getFollowingDistanceMeters();

    double getAccelerationFactor();

    double getOvertakeProbability();

    double getRedLightComplianceProbability();
}
