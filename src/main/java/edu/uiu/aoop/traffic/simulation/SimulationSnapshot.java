package edu.uiu.aoop.traffic.simulation;

import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.signal.SignalPhase;
import edu.uiu.aoop.traffic.state.VehicleStateType;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Immutable snapshot of simulation state broadcast to observers and REST/WebSocket clients. */
public record SimulationSnapshot(
        long tickCount,
        double simTimeSeconds,
        boolean running,
        int speedMultiplier,
        String strategyName,
        TrafficProfile trafficProfile,
        DayType dayType,
        String simClock,
        int simHour,
        int chaosLevel,
        Set<ScenarioType> activeScenarios,
        List<String> eventLog,
        MetricsSnapshot metrics,
        List<VehicleSnapshot> vehicles,
        List<SignalSnapshot> signals,
        List<PedestrianSnapshot> pedestrians,
        String lastError) {

    public SimulationSnapshot(
            long tickCount,
            double simTimeSeconds,
            boolean running,
            int speedMultiplier,
            String strategyName,
            TrafficProfile trafficProfile,
            DayType dayType,
            String simClock,
            int simHour,
            int chaosLevel,
            Set<ScenarioType> activeScenarios,
            List<String> eventLog,
            MetricsSnapshot metrics,
            List<VehicleSnapshot> vehicles,
            List<SignalSnapshot> signals) {
        this(tickCount, simTimeSeconds, running, speedMultiplier, strategyName, trafficProfile,
                dayType, simClock, simHour, chaosLevel, activeScenarios, eventLog, metrics,
                vehicles, signals, List.of(), null);
    }

    /** Backward-compatible constructor without the error field. */
    public SimulationSnapshot(
            long tickCount,
            double simTimeSeconds,
            boolean running,
            int speedMultiplier,
            String strategyName,
            TrafficProfile trafficProfile,
            DayType dayType,
            String simClock,
            int simHour,
            int chaosLevel,
            Set<ScenarioType> activeScenarios,
            List<String> eventLog,
            MetricsSnapshot metrics,
            List<VehicleSnapshot> vehicles,
            List<SignalSnapshot> signals,
            List<PedestrianSnapshot> pedestrians) {
        this(tickCount, simTimeSeconds, running, speedMultiplier, strategyName, trafficProfile,
                dayType, simClock, simHour, chaosLevel, activeScenarios, eventLog, metrics,
                vehicles, signals, pedestrians, null);
    }

    /** Compact per-vehicle state in geographic and road coordinates. */
    public record VehicleSnapshot(
            String id,
            VehicleType type,
            VehicleStateType state,
            String driverStyle,
            double lat,
            double lon,
            double heading,
            double speedKmh,
            double length,
            double width,
            boolean braking,
            String roadId,
            int lane,
            double waitSeconds,
            String indicator) {

        /** Backward-compatible constructor; indicator defaults to NONE. */
        public VehicleSnapshot(
                String id, VehicleType type, VehicleStateType state, String driverStyle,
                double lat, double lon, double heading, double speedKmh, double length,
                double width, boolean braking, String roadId, int lane, double waitSeconds) {
            this(id, type, state, driverStyle, lat, lon, heading, speedKmh, length, width,
                    braking, roadId, lane, waitSeconds, "NONE");
        }
    }

    /** Per-intersection signal state with approach phases and police override status. */
    /**
     * @param phase phase shown to the main (corridor) approaches
     * @param remainingSeconds seconds until the current stage changes, from the
     *        signal state machine (police-override remaining time while an
     *        override is active; an upper bound for queue-adaptive green)
     */
    public record SignalSnapshot(
            String intersectionId,
            String nodeId,
            boolean policeOverride,
            Map<String, SignalPhase> approachPhases,
            SignalPhase phase,
            double remainingSeconds,
            Map<String, SignalPhase> pedestrianPhases,
            boolean ambulancePreempt) {

        /** Backward-compatible constructor without ambulance preempt flag. */
        public SignalSnapshot(
                String intersectionId,
                String nodeId,
                boolean policeOverride,
                Map<String, SignalPhase> approachPhases,
                SignalPhase phase,
                double remainingSeconds,
                Map<String, SignalPhase> pedestrianPhases) {
            this(intersectionId, nodeId, policeOverride, approachPhases, phase, remainingSeconds,
                    pedestrianPhases, false);
        }

        /** Backward-compatible constructor without pedestrian phases. */
        public SignalSnapshot(
                String intersectionId,
                String nodeId,
                boolean policeOverride,
                Map<String, SignalPhase> approachPhases,
                SignalPhase phase,
                double remainingSeconds) {
            this(intersectionId, nodeId, policeOverride, approachPhases, phase, remainingSeconds, Map.of());
        }

        /** Backward-compatible constructor without phase/countdown. */
        public SignalSnapshot(
                String intersectionId,
                String nodeId,
                boolean policeOverride,
                Map<String, SignalPhase> approachPhases) {
            this(intersectionId, nodeId, policeOverride, approachPhases, SignalPhase.GREEN, 0.0, Map.of());
        }
    }

    /** Compact pedestrian state in geographic coordinates. */
    public record PedestrianSnapshot(
            String id,
            double lat,
            double lon,
            boolean jaywalking) {
    }
}
