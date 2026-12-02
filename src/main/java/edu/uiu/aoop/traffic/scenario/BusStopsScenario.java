package edu.uiu.aoop.traffic.scenario;

/** Toggleable scenario enabling Dhaka bus stops with 8-15 s curbside dwell times (ASSUMPTION). */
public final class BusStopsScenario implements Scenario {

    // ASSUMPTION: 8-15 s dwell time at Farmgate, Karwan Bazar, and Shahbag stops.
    public static final double MIN_DWELL_SECONDS = 8.0;
    public static final double MAX_DWELL_SECONDS = 15.0;

    @Override
    public ScenarioType getType() {
        return ScenarioType.BUS_STOPS;
    }

    @Override
    public String getDescription() {
        return "Bus stops enabled: buses dwell 8-15 s at Farmgate, Karwan Bazar, and Shahbag bays.";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        modifiers.setBusStopsEnabled(true);
    }
}
