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
        List<PedestrianSnapshot> pedestrians) {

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
                vehicles, signals, List.of());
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
        public VehicleSnapshot(
                String id, VehicleType type, VehicleStateType state, String driverStyle,
                double lat, double lon, double heading, double speedKmh,
                double length, double width, boolean braking, String roadId,
                int lane, double waitSeconds) {
            this(id, type, state, driverStyle, lat, lon, heading, speedKmh,
                    length, width, braking, roadId, lane, waitSeconds, "NONE");
        }
    }

    /** Per-intersection signal state with approach phases and police override status. */
    public record SignalSnapshot(
            String intersectionId,
            String nodeId,
            boolean policeOverride,
            Map<String, SignalPhase> approachPhases) {
    }

    /** Compact pedestrian state in geographic coordinates. */
    public record PedestrianSnapshot(
            String id,
            double lat,
            double lon,
            boolean jaywalking) {
    }
}
