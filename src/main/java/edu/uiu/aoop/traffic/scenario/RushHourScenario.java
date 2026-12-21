package edu.uiu.aoop.traffic.scenario;

/** Peak-hour Dhaka demand scenario increasing spawn intensity and frictional slowdown. */
public final class RushHourScenario implements Scenario {

    // ASSUMPTION: 1.30x spawn rate during peak office hours; speed emerges from demand & friction (no global slowdown).
    private static final double SPAWN_MULTIPLIER = 1.30;
    private static final double SPEED_MULTIPLIER = 1.00;

    @Override
    public ScenarioType getType() {
        return ScenarioType.RUSH_HOUR;
    }

    @Override
    public String getDescription() {
        return "Peak commute demand (+30% spawn rate; speed falls from demand and friction, no artificial slowdown).";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        modifiers.multiplySpawnRate(SPAWN_MULTIPLIER);
        modifiers.multiplySpeed(SPEED_MULTIPLIER);
    }
}
