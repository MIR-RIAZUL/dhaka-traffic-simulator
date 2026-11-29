package edu.uiu.aoop.traffic.factory;

/** Time-of-day demand profile controlling vehicle spawn intensity. */
public enum TrafficProfile {
    RUSH_HOUR(2.4),
    OFF_PEAK(1.1);

    private final double spawnsPerSecond;

    TrafficProfile(double spawnsPerSecond) {
        this.spawnsPerSecond = spawnsPerSecond;
    }

    public double getSpawnsPerSecond() {
        return spawnsPerSecond;
    }
}
