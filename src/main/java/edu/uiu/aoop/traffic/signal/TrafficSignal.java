package edu.uiu.aoop.traffic.signal;

import edu.uiu.aoop.traffic.model.ControlType;
import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.strategy.SignalStrategy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Per-intersection signal controller supporting multi-approach phases, Strategy switching, and hybrid DMP police overrides. */
public final class TrafficSignal {

    public enum CycleStage {
        MAIN_GREEN,
        MAIN_YELLOW,
        ALL_RED_TO_CROSS,
        CROSS_GREEN,
        CROSS_YELLOW,
        ALL_RED_TO_MAIN
    }

    private final String intersectionId;
    private final String nodeId;
    private final ControlType controlType;
    private final List<String> mainApproachIds;
    private final List<String> crossApproachIds;
    private final Map<String, SignalPhase> approachPhases = new LinkedHashMap<>();

    private SignalStrategy strategy;
    private CycleStage stage;
    private double elapsedInStageSeconds;
    private boolean policeOverrideActive;
    private double policeOverrideRemainingSeconds;
    private boolean policeReleasesMain;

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
            } else if (random.nextDouble() < 0.0015 * dt) {
                // Occasional DMP police hand-control override (8 to 15 seconds)
                policeOverrideActive = true;
                policeOverrideRemainingSeconds = 8.0 + random.nextDouble() * 7.0;
                policeReleasesMain = random.nextDouble() < 0.75;
                applyPoliceOverridePhases();
                return;
            }
        }
        strategy.update(this, dt, queueCountsByApproach);
    }

    public void advanceTimer(double dt) {
        elapsedInStageSeconds += dt;
    }

    public void transitionTo(CycleStage nextStage) {
        this.stage = nextStage;
        this.elapsedInStageSeconds = 0.0;
        applyStagePhases();
    }

    public void setStrategy(SignalStrategy strategy) {
        this.strategy = strategy;
    }

    /** Grants immediate green preemption to an approach when an ambulance is nearby. */
    public void preemptForApproach(String roadId) {
        boolean isMain = mainApproachIds.contains(roadId);
        if (isMain && stage != CycleStage.MAIN_GREEN) {
            transitionTo(CycleStage.MAIN_GREEN);
        } else if (!isMain && crossApproachIds.contains(roadId) && stage != CycleStage.CROSS_GREEN) {
            transitionTo(CycleStage.CROSS_GREEN);
        }
    }

    public SignalPhase getPhaseForApproach(String roadId) {
        return approachPhases.getOrDefault(roadId, SignalPhase.GREEN);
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

    public SignalStrategy getStrategy() {
        return strategy;
    }

    /** Phase currently shown to the main (corridor) approaches. */
    public SignalPhase getMainPhase() {
        if (mainApproachIds.isEmpty()) {
            return SignalPhase.GREEN;
        }
        return getPhaseForApproach(mainApproachIds.get(0));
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

    private void applyStagePhases() {
        SignalPhase mainPhase = switch (stage) {
            case MAIN_GREEN -> SignalPhase.GREEN;
            case MAIN_YELLOW -> SignalPhase.YELLOW;
            default -> SignalPhase.RED;
        };
        SignalPhase crossPhase = switch (stage) {
            case CROSS_GREEN -> SignalPhase.GREEN;
            case CROSS_YELLOW -> SignalPhase.YELLOW;
            default -> SignalPhase.RED;
        };
        for (String id : mainApproachIds) {
            approachPhases.put(id, mainPhase);
        }
        for (String id : crossApproachIds) {
            approachPhases.put(id, crossPhase);
        }
    }

    private void applyPoliceOverridePhases() {
        SignalPhase mainPhase = policeReleasesMain ? SignalPhase.GREEN : SignalPhase.RED;
        SignalPhase crossPhase = policeReleasesMain ? SignalPhase.RED : SignalPhase.GREEN;
        for (String id : mainApproachIds) {
            approachPhases.put(id, mainPhase);
        }
        for (String id : crossApproachIds) {
            approachPhases.put(id, crossPhase);
        }
    }
}
