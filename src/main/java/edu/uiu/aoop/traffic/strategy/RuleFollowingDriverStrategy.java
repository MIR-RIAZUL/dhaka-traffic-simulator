package edu.uiu.aoop.traffic.strategy;

/** Rule-following driver: standard urban following distance, nominal acceleration, moderate lane changes. */
public final class RuleFollowingDriverStrategy implements DriverStyleStrategy {

    @Override
    public String getName() {
        return "RULE_FOLLOWING";
    }

    @Override
    public double getFollowingDistanceMeters() {
        return 2.2;
    }

    @Override
    public double getAccelerationFactor() {
        return 1.0;
    }

    @Override
    public double getOvertakeProbability() {
        return 0.35;
    }

    @Override
    public double getRedLightComplianceProbability() {
        return 0.98;
    }
}
