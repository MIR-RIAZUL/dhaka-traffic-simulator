package edu.uiu.aoop.traffic.strategy;

/** Strategy modifier controlling Dhaka lane discipline and chaos behaviors (0 = orderly, 100 = full Dhaka chaos). */
public final class ChaosProfile {

    private final int chaosLevel;
    private final double normalized;

    public ChaosProfile(int chaosLevel) {
        this.chaosLevel = Math.max(0, Math.min(100, chaosLevel));
        this.normalized = this.chaosLevel / 100.0;
    }

    public int getChaosLevel() {
        return chaosLevel;
    }

    /** Maximum lateral drift inside/across lane boundaries in meters (0.0m at 0, 0.55m at 100). */
    public double getLateralDriftMeters() {
        return 0.55 * normalized;
    }

    /** Whether motorbikes and rickshaws squeeze between lanes. */
    public boolean allowsGapSqueezing() {
        return chaosLevel >= 35;
    }

    /** Additional overtaking probability added on top of DriverStyleStrategy. */
    public double getOvertakeBonus() {
        return 0.45 * normalized;
    }

    /** Probability of running a red light (reduces DriverStyleStrategy compliance). */
    public double getRedLightRunChance() {
        return 0.22 * normalized;
    }

    /** Probability of creeping into an intersection box even when signals are red. */
    public double getJunctionBlockChance() {
        return 0.15 * normalized;
    }
}
