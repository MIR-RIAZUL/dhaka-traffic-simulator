package edu.uiu.aoop.traffic.strategy;

import edu.uiu.aoop.traffic.vehicle.VehicleType;

/**
 * Intelligent Driver Model (IDM) longitudinal car-following equations and
 * Dhaka heterogeneous vehicle-class defaults derived from docs/research/dhaka-corridor-data.md.
 */
public final class IdmModel {

    // Free-flow acceleration exponent (standard IDM delta = 4.0, ASSUMPTION)
    public static final double IDM_DELTA = 4.0;

    // Hard physical deceleration cap (m/s^2, ASSUMPTION)
    public static final double EMERGENCY_DECEL_MPS2 = 7.5;

    // Nighttime (20:00 - 05:59) headway & visibility speed multipliers (ASSUMPTION)
    public static final double NIGHT_HEADWAY_MULTIPLIER = 1.12;
    public static final double NIGHT_SPEED_MULTIPLIER = 0.92;

    private IdmModel() {
    }

    /**
     * Base IDM parameters per Dhaka vehicle class.
     * Speed & max acceleration ranges come from docs/research/dhaka-corridor-data.md (IST / VISSIM Dhaka).
     * Time headway T, minimum gap s0, and comfortable deceleration b are labeled ASSUMPTIONs.
     */
    public static IdmParams baseFor(VehicleType type) {
        return switch (type) {
            case CAR -> new IdmParams(
                    45.0 / 3.6, // Research: 40-50 km/h
                    0.96,       // ASSUMPTION: urban arterial time headway (s, tuned for Dhaka queue compression)
                    1.45,       // ASSUMPTION: minimum bumper gap (m)
                    1.80,       // Research: 1.5-2.5 m/s^2
                    2.40);      // ASSUMPTION: comfortable decel (m/s^2)
            case BUS -> new IdmParams(
                    38.0 / 3.6, // ASSUMPTION: 35-45 km/h
                    1.25,       // ASSUMPTION: heavy vehicle time headway (s, tuned for Dhaka queue compression)
                    1.90,       // ASSUMPTION: minimum gap (m)
                    1.30,       // Research: 0.8-1.5 m/s^2
                    1.80);      // ASSUMPTION: comfortable decel (m/s^2)
            case CNG -> new IdmParams(
                    42.0 / 3.6, // ASSUMPTION: 40-45 km/h
                    0.85,       // ASSUMPTION: agile 3-wheeler headway (s, tuned for Dhaka queue compression)
                    1.00,       // ASSUMPTION: minimum gap (m)
                    1.65,       // Research: 1.2-2.0 m/s^2
                    2.50);      // ASSUMPTION: comfortable decel (m/s^2)
            case RICKSHAW -> new IdmParams(
                    11.0 / 3.6, // Research: 8-12 km/h operational speed
                    0.82,       // ASSUMPTION: slow NMT headway (s)
                    0.80,       // ASSUMPTION: minimum gap (m)
                    0.90,       // Research: 0.5-1.0 m/s^2
                    1.50);      // ASSUMPTION: comfortable decel (m/s^2)
            case MOTORBIKE -> new IdmParams(
                    52.0 / 3.6, // ASSUMPTION: 50-60 km/h
                    0.72,       // ASSUMPTION: filtering 2-wheeler headway (s)
                    0.70,       // ASSUMPTION: minimum gap (m)
                    2.40,       // Research: 2.0-3.0 m/s^2
                    3.00);      // ASSUMPTION: comfortable decel (m/s^2)
            case AMBULANCE -> new IdmParams(
                    68.0 / 3.6, // ASSUMPTION: urgent speed when the road is clear
                    0.70,       // ASSUMPTION: headway (s)
                    1.00,       // ASSUMPTION: minimum gap (m)
                    3.00,       // ASSUMPTION: max accel (m/s^2)
                    3.20);      // ASSUMPTION: comfortable decel (m/s^2)
        };
    }

    /** Applies DriverStyleStrategy, ChaosProfile, road speed limit, and environmental multipliers. */
    public static IdmParams effectiveParams(
            VehicleType type,
            DriverStyleStrategy style,
            ChaosProfile chaos,
            double roadLimitMps,
            double speedMult,
            double headwayMult,
            double brakingFactor) {
        IdmParams base = baseFor(type);
        // Ambulance in a hurry only when clear: higher desired speed and
        // not capped by the normal limit, but IDM leader following below
        // still queues it behind a jam -- no ghosting through bodies.
        double v0 = type == VehicleType.AMBULANCE
                ? Math.min(base.desiredSpeedMps() * Math.max(speedMult, 0.92) * style.getDesiredSpeedFactor(),
                        Math.max(roadLimitMps, 65.0 / 3.6))
                : Math.min(base.desiredSpeedMps() * speedMult * style.getDesiredSpeedFactor(), roadLimitMps);
        v0 = Math.max(0.5, v0);

        // High chaos compresses time headway and minimum bumper gap (ASSUMPTION: up to -22% at chaos=100)
        double chaosNorm = chaos != null ? chaos.getChaosLevel() / 100.0 : 0.5;
        double chaosHeadwayFactor = 1.0 - 0.22 * chaosNorm;
        double chaosGapFactor = 1.0 - 0.20 * chaosNorm;

        double tHeadway = Math.max(0.45, base.timeHeadwaySeconds() * style.getTimeHeadwayFactor() * chaosHeadwayFactor * headwayMult);
        double s0 = Math.max(0.40, base.minGapMeters() * style.getGapFactor() * chaosGapFactor);
        double a = Math.max(0.35, base.maxAccelMps2() * style.getAccelerationFactor());
        double b = Math.max(0.80, base.comfortDecelMps2() * style.getComfortableDecelFactor() * Math.max(0.5, brakingFactor));

        return new IdmParams(v0, tHeadway, s0, a, b);
    }

    /**
     * Computes IDM longitudinal acceleration (m/s^2).
     *
     * @param speed current vehicle speed (m/s)
     * @param approachingSpeedDelta (v - v_leader) in m/s (positive when closing in)
     * @param netGapMeters bumper-to-bumper net gap s (m)
     * @param p effective IDM parameters
     */
    public static double computeAcceleration(
            double speed,
            double approachingSpeedDelta,
            double netGapMeters,
            IdmParams p) {
        double v = Math.max(0.0, speed);
        double freeTerm = 1.0 - Math.pow(v / Math.max(0.5, p.desiredSpeedMps()), IDM_DELTA);
        if (!Double.isFinite(netGapMeters) || netGapMeters > 250.0) {
            return Math.max(-EMERGENCY_DECEL_MPS2, Math.min(p.maxAccelMps2(), p.maxAccelMps2() * freeTerm));
        }

        double s = Math.max(0.05, netGapMeters);
        double sqrtAb = Math.sqrt(Math.max(0.01, p.maxAccelMps2() * p.comfortDecelMps2()));
        double desiredGap = p.minGapMeters()
                + Math.max(0.0, v * p.timeHeadwaySeconds() + (v * approachingSpeedDelta) / (2.0 * sqrtAb));
        double interaction = (desiredGap / s);
        double accel = p.maxAccelMps2() * (freeTerm - interaction * interaction);
        return Math.max(-EMERGENCY_DECEL_MPS2, Math.min(p.maxAccelMps2(), accel));
    }
}
