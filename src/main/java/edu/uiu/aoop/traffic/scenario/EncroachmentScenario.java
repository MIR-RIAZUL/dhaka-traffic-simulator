package edu.uiu.aoop.traffic.scenario;

/** Toggleable scenario enabling rickshaw standing zones, on-street parking, and footpath encroachment. */
public final class EncroachmentScenario implements Scenario {

    @Override
    public ScenarioType getType() {
        return ScenarioType.ENCROACHMENT;
    }

    @Override
    public String getDescription() {
        return "Curb encroachment: rickshaw stands, parking & footpath spillover narrow effective road width.";
    }

    @Override
    public void apply(ScenarioModifiers modifiers) {
        modifiers.setEncroachmentEnabled(true);
    }
}
