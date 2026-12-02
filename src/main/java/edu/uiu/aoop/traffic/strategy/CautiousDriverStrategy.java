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

    @Override
    public double getTimeHeadwayFactor() {
        return 1.30; // ASSUMPTION: larger safety headway
    }

    @Override
    public double getGapFactor() {
        return 1.35; // ASSUMPTION
    }

    @Override
    public double getComfortableDecelFactor() {
        return 0.85; // ASSUMPTION: gentler braking
    }

    @Override
    public double getDesiredSpeedFactor() {
        return 0.90; // ASSUMPTION
    }
}
