package edu.uiu.aoop.traffic.strategy;

/** Strategy interface providing time-of-day demand and speed multipliers by day type and clock time. */
public interface TimeOfDayProfile {

    double getSpawnMultiplier(DayType dayType, int hour, int minute);

    double getSpeedMultiplier(DayType dayType, int hour, int minute);

    double getBaselineRushSpawnPerSecond();

    String getHourLabel(DayType dayType, int hour);

    /** Provenance/assumption label for the profile data, for honest reporting. */
    default String getSource() {
        return "time-of-day profile";
    }
}
