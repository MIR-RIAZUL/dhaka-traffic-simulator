package edu.uiu.aoop.traffic.scenario;

/** Monsoon rain scenario: reduced speeds, longer braking distances, and fewer motorbikes (sheltering). */
public final class RainScenario implements Scenario {

    // ASSUMPTION: -25% speed, +25% time headway, 30% reduced braking deceleration,
    // 15% slower pedestrian crossing, 35% fewer motorbikes sheltering under overbridges.
    public static final double RAIN_SPEED_MULTIPLIER = 0.75;
    public static final double RAIN_BRAKING_FACTOR = 0.70;
    public static final double RAIN_HEADWAY_MULTIPLIER = 1.25;
    public static final double RAIN_PEDESTRIAN_SPEED_MULTIPLIER = 0.85;
    public static final double MOTORBIKE_SHELTERING_FACTOR = 0.65;

    @Override
    public ScenarioType getType() {
        return ScenarioType.RAIN;
    }

    @Override
    public String getDescription() {
        return "Monsoon rain: -25% speed, +25% headway, longer braking & crossing, fewer motorbikes.";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        modifiers.multiplySpeed(RAIN_SPEED_MULTIPLIER);
        modifiers.multiplyBraking(RAIN_BRAKING_FACTOR);
        modifiers.multiplyHeadway(RAIN_HEADWAY_MULTIPLIER);
        modifiers.multiplyPedestrianSpeed(RAIN_PEDESTRIAN_SPEED_MULTIPLIER);
        modifiers.multiplyMotorbikeWeight(MOTORBIKE_SHELTERING_FACTOR);
    }
}
