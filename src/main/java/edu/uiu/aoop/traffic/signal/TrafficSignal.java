package edu.uiu.aoop.traffic.signal;

import edu.uiu.aoop.traffic.model.ControlType;
import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.strategy.SignalStrategy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Per-intersection signal controller supporting multi-approach phases, Strategy switching, and hybrid DMP police overrides. */
public final class TrafficSignal {

    // Dhaka paired greens: both main approaches together, then both cross
    // approaches together. One-direction-at-a-time halved capacity, so
    // queues spilled back, blocked exits, and froze whole green phases
    // across the map. Right-turners yield to oncoming flow (engine) and
    // the collision guard holds actual conflicts. MAIN2/CROSS2 stages are
    // retained only for snapshot/back-compat and are never entered.
    public enum CycleStage {
        MAIN_GREEN,
        MAIN_YELLOW,
        ALL_RED_TO_CROSS,
        CROSS_GREEN,
        CROSS_YELLOW,
        ALL_RED_TO_MAIN2,
        MAIN2_GREEN,
        MAIN2_YELLOW,
        ALL_RED_TO_CROSS2,
        CROSS2_GREEN,
        CROSS2_YELLOW,
        ALL_RED_TO_MAIN;

        public CycleStage next() {
            return switch (this) {
                case MAIN_GREEN -> MAIN_YELLOW;
                case MAIN_YELLOW -> ALL_RED_TO_CROSS;
                case ALL_RED_TO_CROSS -> CROSS_GREEN;
                case CROSS_GREEN -> CROSS_YELLOW;
                case CROSS_YELLOW -> ALL_RED_TO_MAIN;
                default -> MAIN_GREEN;
            };
        }

        public boolean isGreen() {
            return name().endsWith("_GREEN");
        }

        public boolean isYellow() {
            return name().endsWith("_YELLOW");
        }
    }

    private final String intersectionId;
    private final String nodeId;
    private final ControlType controlType;
    private final List<String> mainApproachIds;
    private final List<String> crossApproachIds;
    private final Map<String, SignalPhase> approachPhases = new LinkedHashMap<>();
    private final Map<String, SignalPhase> pedestrianPhases = new LinkedHashMap<>();

    private SignalStrategy strategy;
    private CycleStage stage;
    private double elapsedInStageSeconds;
    private boolean policeOverrideActive;
    private double policeOverrideRemainingSeconds;
    private boolean policeReleasesMain;
    /** Approach group an ambulance asked to preempt to, served via yellow/all-red. */
    private CycleStage pendingPreemptStage;
    /** Seconds the preempted green is held before normal timing resumes. */
    private double preemptHoldSeconds;
    /**
     * Approach whose ambulance hold was last served. The same approach may
     * not preempt again until every other direction has had its green:
     * an ambulance stuck in a queue within range calls preempt every tick,
     * and without this the hold renewed forever — same approach green
     * again and again, countdown repeating 10..0, other directions never
     * served. A different approach (another ambulance) may still preempt.
     */
    private CycleStage lastPreemptServedStage;
    private final EnumSet<CycleStage> greenStagesServedSincePreempt =
            EnumSet.noneOf(CycleStage.class);

    public TrafficSignal(Intersection intersection, SignalStrategy initialStrategy, double initialOffsetSeconds) {
        this.intersectionId = intersection.getId();
        this.nodeId = intersection.getNodeId();
        this.controlType = intersection.getControlType();
        this.strategy = initialStrategy;

        List<String> main = new ArrayList<>();
        List<String> cross = new ArrayList<>();
        for (String roadId : intersection.getIncomingRoadIds()) {
            if (roadId.startsWith("R_MAIN_")) {
                main.add(roadId);
            } else {
                cross.add(roadId);
            }
        }
        this.mainApproachIds = List.copyOf(main);
        this.crossApproachIds = List.copyOf(cross);
        this.stage = CycleStage.MAIN_GREEN;
        this.elapsedInStageSeconds = initialOffsetSeconds;
        applyStagePhases();
    }

    public void update(double dt, Map<String, Integer> queueCountsByApproach, Random random) {
        if (controlType == ControlType.HYBRID) {
            if (policeOverrideActive) {
                policeOverrideRemainingSeconds -= dt;
                if (policeOverrideRemainingSeconds <= 0) {
                    policeOverrideActive = false;
                    applyStagePhases();
                } else {
                    applyPoliceOverridePhases();
                    return;
                }
            } else if (pendingPreemptStage == null && preemptHoldSeconds <= 0.0
                    && random.nextDouble() < 0.0015 * dt) {
                // Occasional DMP police hand-control override (8 to 15 seconds)
                policeOverrideActive = true;
                policeOverrideRemainingSeconds = 8.0 + random.nextDouble() * 7.0;
                policeReleasesMain = random.nextDouble() < 0.75;
                applyPoliceOverridePhases();
                return;
            }
        }
        if (preemptHoldSeconds > 0.0) {
            // Hold the preempted green briefly; the stage timer keeps
            // counting so the displayed countdown stays truthful, but the
            // strategy may not cut the ambulance green short.
            preemptHoldSeconds -= dt;
            advanceTimer(dt);
            if (preemptHoldSeconds > 0.0) {
                return;
            }
            // Hold finished: mark this approach served so repeat preempt
            // calls from a still-queued ambulance cannot renew the hold
            // (that repeated the green timer 10..0 forever and starved
            // every other direction). Fall through to the strategy so
            // the green ends / countdown continues in the same tick.
            lastPreemptServedStage = stage;
            greenStagesServedSincePreempt.clear();
            greenStagesServedSincePreempt.add(stage);
        }
        if (pendingPreemptStage != null) {
            if (stage == pendingPreemptStage) {
                pendingPreemptStage = null;
                preemptHoldSeconds = 10.0;
                advanceTimer(dt);
                return;
            }
            // Serve directly: current green (min 2s) -> its yellow -> all-red
            // -> target green, skipping intermediate approach greens. The
            // old stage-by-stage walk gave every other direction a 3s green
            // first, so an ambulance at Karwan Bazar east could sit at red
            // ~20s with the roundabout empty. Conflicting traffic still
            // gets yellow + all-red clearance, never a straight flip.
            advanceTimer(dt);
            double limit = stage.isGreen() || stage.isYellow() ? 2.0 : 1.0;
            if (elapsedInStageSeconds >= limit) {
                boolean allRed = !stage.isGreen() && !stage.isYellow();
                if (allRed) {
                    // Start the hold at the transition moment: leaving
                    // pending set for one tick showed remaining=2s on the
                    // new green, then jumped to the planned countdown.
                    CycleStage target = pendingPreemptStage;
                    pendingPreemptStage = null;
                    preemptHoldSeconds = 10.0;
                    transitionTo(target);
                } else {
                    transitionTo(stage.next());
                }
            }
            return;
        }
        strategy.update(this, dt, queueCountsByApproach);
    }

    public void advanceTimer(double dt) {
        elapsedInStageSeconds += dt;
    }

    public void transitionTo(CycleStage nextStage) {
        this.stage = nextStage;
        this.elapsedInStageSeconds = 0.0;
        if (nextStage.isGreen()) {
            greenStagesServedSincePreempt.add(nextStage);
        }
        applyStagePhases();
    }

    public void setStrategy(SignalStrategy strategy) {
        this.strategy = strategy;
    }

    /**
     * Requests green preemption for an approach when an ambulance is nearby.
     * Idempotent and rate-limited: the engine calls this every tick while an
     * ambulance is within range, so repeat calls must not reset the stage
     * timer (that froze the countdown at full green and stopped the cycle
     * whenever ambulances queued on both approach groups).
     */
    public void preemptForApproach(String roadId) {
        CycleStage target = greenStageForApproach(roadId);
        if (target == null) {
            return;
        }
        // An ambulance outranks DMP police hand-control: end the override
        // so its approach can be served instead of waiting it out at red.
        if (policeOverrideActive) {
            policeOverrideActive = false;
            policeOverrideRemainingSeconds = 0.0;
            applyStagePhases();
        }
        if (pendingPreemptStage != null || preemptHoldSeconds > 0.0) {
            return;
        }
        if (target == lastPreemptServedStage) {
            // Same approach already got its ambulance green: rotate through
            // every other direction first. Its normal green comes round in
            // the rotation anyway, so a queued ambulance is not abandoned.
            if (greenStagesServedSincePreempt.size() >= 2) {
                lastPreemptServedStage = null;
                greenStagesServedSincePreempt.clear();
            } else {
                return;
            }
        }
        boolean alreadyGreen = stage == target;
        if (alreadyGreen) {
            // Hold the green the ambulance is approaching on so it does not
            // turn red just before arrival (green corridor).
            preemptHoldSeconds = 10.0;
            return;
        }
        // No blanket cooldown gate: it made a second ambulance wait out a
        // full red cycle even with the way clear. Only the same approach
        // is blocked from repeating until rotation serves the others.
        pendingPreemptStage = target;
    }

    public SignalPhase getPhaseForApproach(String roadId) {
        return approachPhases.getOrDefault(roadId, SignalPhase.RED);
    }

    public boolean isRedForApproach(String roadId) {
        SignalPhase phase = getPhaseForApproach(roadId);
        return phase == SignalPhase.RED || phase == SignalPhase.YELLOW;
    }

    public String getIntersectionId() {
        return intersectionId;
    }

    public String getNodeId() {
        return nodeId;
    }

    public CycleStage getStage() {
        return stage;
    }

    public double getElapsedInStageSeconds() {
        return elapsedInStageSeconds;
    }

    public boolean isPoliceOverrideActive() {
        return policeOverrideActive;
    }

    /** True while an ambulance preemption is pending or holding green. */
    public boolean isAmbulancePreemptActive() {
        return pendingPreemptStage != null || preemptHoldSeconds > 0.0;
    }

    public SignalStrategy getStrategy() {
        return strategy;
    }

    /** Phase of the currently active approach (RED during all-red). */
    public SignalPhase getMainPhase() {
        String active = activeApproachId();
        return active == null ? SignalPhase.RED : getPhaseForApproach(active);
    }

    /** The single approach currently shown green/yellow, or null in all-red. */
    public String activeApproachId() {
        if (policeOverrideActive) {
            return policeReleasesMain ? firstOrNull(mainApproachIds) : firstOrNull(crossApproachIds);
        }
        return switch (stage) {
            case MAIN_GREEN, MAIN_YELLOW -> firstOrNull(mainApproachIds);
            case MAIN2_GREEN, MAIN2_YELLOW -> secondOrNull(mainApproachIds);
            case CROSS_GREEN, CROSS_YELLOW -> firstOrNull(crossApproachIds);
            case CROSS2_GREEN, CROSS2_YELLOW -> secondOrNull(crossApproachIds);
            default -> null;
        };
    }

    private CycleStage greenStageForApproach(String roadId) {
        if (mainApproachIds.contains(roadId)) return CycleStage.MAIN_GREEN;
        if (crossApproachIds.contains(roadId)) return CycleStage.CROSS_GREEN;
        return null;
    }

    private static String firstOrNull(List<String> ids) {
        return ids.isEmpty() ? null : ids.get(0);
    }

    private static String secondOrNull(List<String> ids) {
        return ids.size() < 2 ? null : ids.get(1);
    }

    /**
     * Seconds until the current stage changes, from the real state machine:
     * planned stage duration minus elapsed time in stage. During a DMP police
     * override this is the override's own remaining time (the stage timer is
     * paused while police control the junction). For queue-adaptive green it
     * is the upper bound until forced transition (see SignalStrategy).
     */
    public double getRemainingSeconds() {
        if (policeOverrideActive) {
            return Math.max(0.0, policeOverrideRemainingSeconds);
        }
        if (preemptHoldSeconds > 0.0) {
            // Truthful monotonic countdown during an ambulance hold: the
            // later of hold end and planned stage end. Returning the hold
            // alone made the timer jump back up when the hold expired
            // before the planned green ended (10..0, then 10 again).
            double duration = strategy.stageDurationSeconds(this);
            double planned = duration < 0.0 ? 0.0
                    : Math.max(0.0, duration - elapsedInStageSeconds);
            return Math.max(planned, preemptHoldSeconds);
        }
        if (pendingPreemptStage != null) {
            double stageLimit = stage.isGreen() || stage.isYellow() ? 2.0 : 1.0;
            return Math.max(0.0, stageLimit - elapsedInStageSeconds);
        }
        double duration = strategy.stageDurationSeconds(this);
        if (duration < 0.0) {
            return 0.0;
        }
        return Math.max(0.0, duration - elapsedInStageSeconds);
    }

    /** Re-phases this signal so its cycle starts {@code offsetSeconds} into main green (green-wave offset). */
    public void applyOffset(double offsetSeconds) {
        this.stage = CycleStage.MAIN_GREEN;
        this.elapsedInStageSeconds = Math.max(0.0, offsetSeconds);
        applyStagePhases();
    }

    /** Sets an explicit cycle stage and elapsed time within it (green-wave offset application). */
    public void setStageElapsed(CycleStage stage, double elapsedSeconds) {
        this.stage = stage;
        this.elapsedInStageSeconds = Math.max(0.0, elapsedSeconds);
        applyStagePhases();
    }

    public List<String> getMainApproachIds() {
        return mainApproachIds;
    }

    public List<String> getCrossApproachIds() {
        return crossApproachIds;
    }

    public Map<String, SignalPhase> getApproachPhases() {
        return Map.copyOf(approachPhases);
    }

    /**
     * Pedestrian phase per arm. Dhaka-parallel logic: people cross the arms
     * parallel to the moving traffic (cross arms during a main green, main
     * arms during a cross green), so a pedestrian green never faces a vehicle
     * green across the same zebra. Yellow/all-red/police: all ped red
     * (clearance). Turning vehicles still yield to people on the zebra.
     */
    public Map<String, SignalPhase> getPedestrianPhases() {
        return Map.copyOf(pedestrianPhases);
    }

    public SignalPhase getPedestrianPhaseForApproach(String roadId) {
        return pedestrianPhases.getOrDefault(roadId, SignalPhase.RED);
    }

    private void applyPedestrianPhases() {
        boolean mainGreen = stage == CycleStage.MAIN_GREEN || stage == CycleStage.MAIN2_GREEN;
        boolean crossGreen = stage == CycleStage.CROSS_GREEN || stage == CycleStage.CROSS2_GREEN;
        for (String id : mainApproachIds) {
            pedestrianPhases.put(id, crossGreen && !policeOverrideActive ? SignalPhase.GREEN : SignalPhase.RED);
        }
        for (String id : crossApproachIds) {
            pedestrianPhases.put(id, mainGreen && !policeOverrideActive ? SignalPhase.GREEN : SignalPhase.RED);
        }
    }

    private void applyStagePhases() {
        boolean mainActive = stage == CycleStage.MAIN_GREEN || stage == CycleStage.MAIN_YELLOW
                || stage == CycleStage.MAIN2_GREEN || stage == CycleStage.MAIN2_YELLOW;
        boolean crossActive = stage == CycleStage.CROSS_GREEN || stage == CycleStage.CROSS_YELLOW
                || stage == CycleStage.CROSS2_GREEN || stage == CycleStage.CROSS2_YELLOW;
        SignalPhase activePhase = stage.isYellow() ? SignalPhase.YELLOW : SignalPhase.GREEN;
        for (String id : mainApproachIds) {
            approachPhases.put(id, mainActive ? activePhase : SignalPhase.RED);
        }
        for (String id : crossApproachIds) {
            approachPhases.put(id, crossActive ? activePhase : SignalPhase.RED);
        }
        applyPedestrianPhases();
    }

    private void applyPoliceOverridePhases() {
        // Police release one axis (both directions); conflicting axis red.
        for (String id : mainApproachIds) {
            approachPhases.put(id, policeReleasesMain ? SignalPhase.GREEN : SignalPhase.RED);
        }
        for (String id : crossApproachIds) {
            approachPhases.put(id, policeReleasesMain ? SignalPhase.RED : SignalPhase.GREEN);
        }
        applyPedestrianPhases();
    }
}
