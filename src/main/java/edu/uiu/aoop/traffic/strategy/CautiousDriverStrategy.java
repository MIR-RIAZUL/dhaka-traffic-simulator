package edu.uiu.aoop.traffic.strategy;

/** Cautious driver: larger safety gap, gentle acceleration, rare overtaking, strict red-light compliance. */
public final class CautiousDriverStrategy implements DriverStyleStrategy {

    @Override
    public String getName() {
        return "CAUTIOUS";
    }

    @Override
    public double getFollowingDistanceMeters() {
        return 3.5;
    }

    @Override
    public double getAccelerationFactor() {
        return 0.80;
    }

    @Override
    public double getOvertakeProbability() {
        return 0.15;
    }

    @Override
    public double getRedLightComplianceProbability() {
        return 1.0;
    }
}
