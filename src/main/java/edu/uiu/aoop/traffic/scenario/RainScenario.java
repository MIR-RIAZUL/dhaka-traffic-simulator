package edu.uiu.aoop.traffic.scenario;

/** Monsoon rain scenario: reduced speeds, longer braking distances, and fewer motorbikes (sheltering). */
public final class RainScenario implements Scenario {

    // ASSUMPTION: -25% speed, 30% reduced braking deceleration, 35% fewer motorbikes sheltering under overbridges.
    private static final double RAIN_SPEED_MULTIPLIER = 0.75;
    private static final double RAIN_BRAKING_FACTOR = 0.70;
    private static final double MOTORBIKE_SHELTERING_FACTOR = 0.65;

    @Override
    public ScenarioType getType() {
        return ScenarioType.RAIN;
    }

    @Override
    public String getDescription() {
        return "Monsoon rain: -25% speed, longer braking, fewer motorbikes (sheltering).";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        modifiers.multiplySpeed(RAIN_SPEED_MULTIPLIER);
        modifiers.multiplyBraking(RAIN_BRAKING_FACTOR);
        modifiers.multiplyMotorbikeWeight(MOTORBIKE_SHELTERING_FACTOR);
    }
}
