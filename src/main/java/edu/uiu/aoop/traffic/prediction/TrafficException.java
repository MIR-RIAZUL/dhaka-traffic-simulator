package edu.uiu.aoop.traffic.prediction;

import java.util.EnumSet;
import java.util.Set;

/**
 * Exceptional conditions a prediction/recommendation can be adjusted for.
 *
 * <p>The multipliers are <b>engineering assumptions</b> for a university
 * project, chosen from the qualitative Dhaka literature and the scenario
 * modifiers already in this simulator (rain, waterlogging, hartal, VIP
 * closure). They are NOT measured effect sizes and are labelled as
 * assumptions wherever they are used. {@code speedFactor} multiplies
 * predicted average speed; {@code demandFactor} multiplies predicted demand.
 */
public enum TrafficException {
    // Wet roads, slower rickshaws/bikes, cautious driving. Assumption.
    RAIN(0.88, 0.95, "Rain slows mixed traffic and reduces rickshaw/motorbike speeds (assumption)"),
    // Standing water on low-lying stretches (e.g. near Karwan Bazar) removes
    // effective lane width. Strongest routine disruption. Assumption.
    WATERLOGGING(0.70, 0.85, "Waterlogging removes effective lane width on low-lying stretches (assumption)"),
    // Hartal: far fewer vehicles, but blockades/picketing create local
    // disruption, so speed rises less than demand falls. Assumption.
    HARTAL(1.25, 0.45, "Hartal sharply reduces demand; remaining traffic moves faster despite local blockades (assumption)"),
    // VIP movement closes/diverts part of the corridor. Assumption.
    VIP_CLOSURE(0.75, 0.90, "VIP closure diverts traffic and blocks part of the corridor (assumption)"),
    // A crash blocks lanes until cleared; queues spill back. Assumption.
    ACCIDENT(0.72, 0.95, "Accident blocks lanes and queues spill back upstream (assumption)"),
    // Lane narrowed/closed for works, often long-running in Dhaka. Assumption.
    ROADWORK(0.82, 0.95, "Roadwork narrows the carriageway and adds friction (assumption)");

    private final double speedFactor;
    private final double demandFactor;
    private final String reasoning;

    TrafficException(double speedFactor, double demandFactor, String reasoning) {
        this.speedFactor = speedFactor;
        this.demandFactor = demandFactor;
        this.reasoning = reasoning;
    }

    public double speedFactor() {
        return speedFactor;
    }

    public double demandFactor() {
        return demandFactor;
    }

    public String reasoning() {
        return reasoning;
    }

    /** Parses the comma-separated {@code exceptions} query parameter; unknown values are a 400. */
    public static Set<TrafficException> parse(String text) {
        Set<TrafficException> result = EnumSet.noneOf(TrafficException.class);
        if (text == null || text.isBlank()) {
            return result;
        }
        for (String part : text.split(",")) {
            String name = part.trim().toUpperCase();
            if (name.isEmpty()) {
                continue;
            }
            try {
                result.add(TrafficException.valueOf(name));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "Unknown exception '" + part.trim()
                                + "' (expected RAIN, WATERLOGGING, HARTAL, VIP_CLOSURE, ACCIDENT, ROADWORK)");
            }
        }
        return result;
    }
}
