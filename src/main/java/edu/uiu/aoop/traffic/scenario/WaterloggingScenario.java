package edu.uiu.aoop.traffic.scenario;

/** Chronic Karwan Bazar waterlogging scenario slowing traffic on that segment by 60%. */
public final class WaterloggingScenario implements Scenario {

    // ASSUMPTION: 0.40x speed on flooded Karwan Bazar links & approaches.
    public static final double WATERLOGGING_SPEED_FACTOR = 0.40;

    @Override
    public ScenarioType getType() {
        return ScenarioType.WATERLOGGING;
    }

    @Override
    public String getDescription() {
        return "Karwan Bazar waterlogging slowing adjacent main & cross approaches to 40% speed.";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        modifiers.slowRoad("R_MAIN_SB_1", WATERLOGGING_SPEED_FACTOR);
        modifiers.slowRoad("R_MAIN_NB_1", WATERLOGGING_SPEED_FACTOR);
        modifiers.slowRoad("R_MAIN_SB_2", WATERLOGGING_SPEED_FACTOR);
        modifiers.slowRoad("R_MAIN_NB_2", WATERLOGGING_SPEED_FACTOR);
        modifiers.slowRoad("R_KB_E_IN", WATERLOGGING_SPEED_FACTOR);
        modifiers.slowRoad("R_KB_E_OUT", WATERLOGGING_SPEED_FACTOR);
        modifiers.slowRoad("R_KB_W_IN", WATERLOGGING_SPEED_FACTOR);
        modifiers.slowRoad("R_KB_W_OUT", WATERLOGGING_SPEED_FACTOR);
    }
}
