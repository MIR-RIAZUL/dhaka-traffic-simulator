package edu.uiu.aoop.traffic.scenario;

/** Strategy pattern interface for modifying simulation conditions under a Dhaka traffic scenario. */
public interface Scenario {

    ScenarioType getType();

    String getDescription();

    void apply(ScenarioModifiers modifiers);
}
