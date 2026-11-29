package edu.uiu.aoop.traffic.scenario;

/** Broken-down bus scenario stalling a bus in one lane along Karwan Bazar -> Bangla Motor. */
public final class BrokenDownBusScenario implements Scenario {

    public static final String TARGET_ROAD_ID = "R_MAIN_SB_2";

    @Override
    public ScenarioType getType() {
        return ScenarioType.BROKEN_DOWN_BUS;
    }

    @Override
    public String getDescription() {
        return "Broken-down bus blocking a lane on Karwan Bazar -> Bangla Motor.";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        // Handled by SimulationEngine spawning/stalling a bus on TARGET_ROAD_ID.
    }
}
