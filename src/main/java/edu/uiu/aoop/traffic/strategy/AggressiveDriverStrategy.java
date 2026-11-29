package edu.uiu.aoop.traffic.strategy;

/** Aggressive Dhaka driver: tight gaps, brisk acceleration, frequent overtaking, occasional red-light creep. */
public final class AggressiveDriverStrategy implements DriverStyleStrategy {

    @Override
    public String getName() {
        return "AGGRESSIVE";
    }

    @Override
    public double getFollowingDistanceMeters() {
        return 1.2;
    }

    @Override
    public double getAccelerationFactor() {
        return 1.25;
    }

    @Override
    public double getOvertakeProbability() {
        return 0.65;
    }

    @Override
    public double getRedLightComplianceProbability() {
        return 0.85;
    }
}
