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

    @Override
    public double getTimeHeadwayFactor() {
        return 0.78; // ASSUMPTION: tight Dhaka aggressive headway
    }

    @Override
    public double getGapFactor() {
        return 0.75; // ASSUMPTION
    }

    @Override
    public double getComfortableDecelFactor() {
        return 1.25; // ASSUMPTION: harder late braking
    }

    @Override
    public double getDesiredSpeedFactor() {
        return 1.08; // ASSUMPTION
    }
}
