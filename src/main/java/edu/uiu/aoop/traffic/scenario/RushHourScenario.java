package edu.uiu.aoop.traffic.scenario;

/** Peak-hour Dhaka demand scenario increasing spawn intensity and frictional slowdown. */
public final class RushHourScenario implements Scenario {

    // ASSUMPTION: 1.6x spawn rate and 0.90x free-flow speed during peak office hours.
    private static final double SPAWN_MULTIPLIER = 1.60;
    private static final double SPEED_MULTIPLIER = 0.90;

    @Override
    public ScenarioType getType() {
        return ScenarioType.RUSH_HOUR;
    }

    @Override
    public String getDescription() {
        return "Peak commute demand (+60% spawn rate, 10% frictional slowdown).";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        modifiers.multiplySpawnRate(SPAWN_MULTIPLIER);
        modifiers.multiplySpeed(SPEED_MULTIPLIER);
    }
}
