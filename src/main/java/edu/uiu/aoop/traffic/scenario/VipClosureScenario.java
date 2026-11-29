package edu.uiu.aoop.traffic.scenario;

/** VIP movement closure freezing a main Kazi Nazrul Islam Ave segment between Farmgate and Karwan Bazar. */
public final class VipClosureScenario implements Scenario {

    private static final String CLOSED_SEGMENT = "R_MAIN_SB_1";

    @Override
    public ScenarioType getType() {
        return ScenarioType.VIP_CLOSURE;
    }

    @Override
    public String getDescription() {
        return "VIP road closure holding southbound main corridor (Farmgate -> Karwan Bazar).";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        modifiers.closeRoad(CLOSED_SEGMENT);
    }
}
