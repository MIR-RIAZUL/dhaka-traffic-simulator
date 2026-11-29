package edu.uiu.aoop.traffic.scenario;

/** Political strike (hartal) scenario: sharp drop in cars/buses, higher rickshaw share, and localized blockades. */
public final class HartalScenario implements Scenario {

    // ASSUMPTION: -65% cars, -75% buses, +50% rickshaw share, -45% overall spawn rate.
    private static final double CAR_WEIGHT_FACTOR = 0.35;
    private static final double BUS_WEIGHT_FACTOR = 0.25;
    private static final double RICKSHAW_WEIGHT_FACTOR = 1.50;
    private static final double SPAWN_MULTIPLIER = 0.55;

    @Override
    public ScenarioType getType() {
        return ScenarioType.HARTAL;
    }

    @Override
    public String getDescription() {
        return "Hartal: sharp drop in cars/buses, rickshaw-dominated streets, side-road blocks.";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        modifiers.multiplyCarWeight(CAR_WEIGHT_FACTOR);
        modifiers.multiplyBusWeight(BUS_WEIGHT_FACTOR);
        modifiers.multiplyRickshawWeight(RICKSHAW_WEIGHT_FACTOR);
        modifiers.multiplySpawnRate(SPAWN_MULTIPLIER);
        modifiers.closeRoad("R_KB_W_IN");
    }
}
