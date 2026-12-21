package edu.uiu.aoop.traffic.factory;

/**
 * Time-of-day demand profile controlling vehicle spawn intensity and baseline
 * speed friction.
 */
public enum TrafficProfile {
    RUSH_HOUR(5.31, 1.00),
    OFF_PEAK(0.75, 1.00),
    TIME_OF_DAY(5.31, 1.00),
    REAL_MATCHED(4.0, 1.00);

    private final double spawnsPerSecond;
    private final double baseSpeedMultiplier;

    TrafficProfile(double spawnsPerSecond, double baseSpeedMultiplier) {
        this.spawnsPerSecond = spawnsPerSecond;
        this.baseSpeedMultiplier = baseSpeedMultiplier;
    }

    public double getSpawnsPerSecond() {
        return spawnsPerSecond;
    }

    public double getBaseSpeedMultiplier() {
        return baseSpeedMultiplier;
    }
}
