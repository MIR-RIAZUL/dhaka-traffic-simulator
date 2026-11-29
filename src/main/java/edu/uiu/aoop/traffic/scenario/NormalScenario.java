package edu.uiu.aoop.traffic.scenario;

/** Baseline Dhaka daytime traffic scenario with nominal modifiers. */
public final class NormalScenario implements Scenario {

    @Override
    public ScenarioType getType() {
        return ScenarioType.NORMAL;
    }

    @Override
    public String getDescription() {
        return "Baseline corridor demand and nominal weather.";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        // No modifications to baseline parameters.
    }
}
