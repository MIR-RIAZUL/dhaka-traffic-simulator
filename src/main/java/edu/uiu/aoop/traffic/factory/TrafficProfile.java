package edu.uiu.aoop.traffic.factory;

/** Time-of-day demand profile controlling vehicle spawn intensity and baseline speed friction. */
public enum TrafficProfile {
    RUSH_HOUR(8.5, 0.74),
    OFF_PEAK(0.75, 1.28),
    TIME_OF_DAY(8.5, 0.68),
    REAL_MATCHED(4.0, 0.85);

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
