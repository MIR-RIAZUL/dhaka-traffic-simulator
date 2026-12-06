package edu.uiu.aoop.traffic.observer;

import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot.VehicleSnapshot;
import edu.uiu.aoop.traffic.state.VehicleStateType;
import edu.uiu.aoop.traffic.state.WaitingState;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Observer pattern listener computing live corridor speed, jam level, queues, wait times, space utilization, and chaos conflict metrics. */
public final class MetricsCollector implements SimulationListener {

    private final Map<String, String> roadToIntersectionName = new HashMap<>();
    private final Map<String, String> intersectionNames = new LinkedHashMap<>();
    private final Map<String, Double> vehicleWaitSeconds = new HashMap<>();
    private final Map<String, double[]> vehicleDimsByType = new HashMap<>();
    private final double totalRoadAreaSqMeters;
    private final AtomicInteger completedCount = new AtomicInteger(0);
    private final AtomicInteger nearMissCount = new AtomicInteger(0);
    private final AtomicInteger hardBrakingCount = new AtomicInteger(0);
    private final AtomicInteger lateralSqueezeCount = new AtomicInteger(0);
    private final AtomicInteger redLightViolationCount = new AtomicInteger(0);
    private final AtomicInteger blockedJunctionCount = new AtomicInteger(0);

    private double lastAmbulanceTravelSeconds = 0.0;
    private volatile int latestOverlapCount = 0;
    private volatile MetricsSnapshot latest = new MetricsSnapshot(
            0.0, 0, Map.of(), 0, 0.0, Map.of(), 0, 0.0);

    public MetricsCollector(RoadNetwork network) {
        double area = 0.0;
        for (Road r : network.getRoads()) {
            area += r.getLengthMeters() * r.getLanes() * Vehicle.LANE_WIDTH_METERS;
        }
        this.totalRoadAreaSqMeters = Math.max(1.0, area);
        for (Intersection intersection : network.getIntersections()) {
            intersectionNames.put(intersection.getId(), intersection.getName());
            for (String roadId : intersection.getIncomingRoadIds()) {
                roadToIntersectionName.put(roadId, intersection.getName());
            }
        }
    }

    public void recordVehicleCompleted(double waitSeconds, VehicleType type, double travelSeconds) {
        completedCount.incrementAndGet();
        if (type == VehicleType.AMBULANCE && travelSeconds > 0.0) {
            lastAmbulanceTravelSeconds = travelSeconds;
        }
    }

    public void recordNearMiss() {
        nearMissCount.incrementAndGet();
    }

    public void recordHardBraking() {
        hardBrakingCount.incrementAndGet();
    }

    public void recordLateralSqueeze() {
        lateralSqueezeCount.incrementAndGet();
    }

    public void recordRedLightViolation() {
        redLightViolationCount.incrementAndGet();
    }

    public void recordBlockedJunction() {
        blockedJunctionCount.incrementAndGet();
    }

    public void setLatestOverlapCount(int overlapCount) {
        this.latestOverlapCount = Math.max(0, overlapCount);
    }

    public void reset() {
        completedCount.set(0);
        nearMissCount.set(0);
        hardBrakingCount.set(0);
        lateralSqueezeCount.set(0);
        redLightViolationCount.set(0);
        blockedJunctionCount.set(0);
        vehicleWaitSeconds.clear();
        lastAmbulanceTravelSeconds = 0.0;
        latestOverlapCount = 0;
        latest = new MetricsSnapshot(0.0, 0, Map.of(), 0, 0.0, Map.of(), 0, 0.0);
    }

    /** Zero-allocation headless tick update matching onSimulationTick(). */
    public void onSimulationTickFast(List<Vehicle> vehicles, int activePedestrians) {
        double speedSum = 0.0;
        int waitingCount = 0;
        double totalWait = 0.0;
        double footprintArea = 0.0;
        int count = vehicles.size();

        for (int i = 0; i < count; i++) {
            Vehicle v = vehicles.get(i);
            speedSum += v.getSpeed() * 3.6;
            footprintArea += v.getLength() * v.getWidth();
            if (v.getState() == WaitingState.INSTANCE) {
                waitingCount++;
            }
            totalWait += v.getTotalWaitSeconds();
        }

        double avgSpeed = count == 0 ? 0.0 : speedSum / count;
        double avgWait = count == 0 ? 0.0 : totalWait / count;
        double waitSqDiff = 0.0;
        if (count > 0) {
            for (int i = 0; i < count; i++) {
                double diff = vehicles.get(i).getTotalWaitSeconds() - avgWait;
                waitSqDiff += diff * diff;
            }
        }
        double delayVariance = count == 0 ? 0.0 : waitSqDiff / count;
        double waitingRatio = count == 0 ? 0.0 : (double) waitingCount / count;
        double speedDropRatio = count == 0 ? 0.0 : Math.max(0.0, Math.min(1.0, (40.0 - avgSpeed) / 40.0));
        int jamLevel = (int) Math.round(Math.min(100.0, waitingRatio * 55.0 + speedDropRatio * 45.0));
        double spaceUtil = (footprintArea / totalRoadAreaSqMeters) * 100.0;

        latest = new MetricsSnapshot(
                avgSpeed,
                count,
                Map.of(),
                jamLevel,
                avgWait,
                Map.of(),
                completedCount.get(),
                lastAmbulanceTravelSeconds,
                activePedestrians,
                nearMissCount.get(),
                hardBrakingCount.get(),
                lateralSqueezeCount.get(),
                redLightViolationCount.get(),
                blockedJunctionCount.get(),
                delayVariance,
                spaceUtil,
                latestOverlapCount);
    }

    @Override
    public void onSimulationTick(SimulationSnapshot snapshot) {
        Map<VehicleType, Integer> byType = new EnumMap<>(VehicleType.class);
        for (VehicleType vt : VehicleType.values()) {
            byType.put(vt, 0);
        }

        Map<String, Integer> queues = new LinkedHashMap<>();
        for (String name : intersectionNames.values()) {
            queues.put(name, 0);
        }

        double speedSum = 0.0;
        int waitingCount = 0;
        double totalWait = 0.0;
        double footprintArea = 0.0;
        int count = snapshot.vehicles().size();

        for (VehicleSnapshot v : snapshot.vehicles()) {
            byType.merge(v.type(), 1, Integer::sum);
            speedSum += v.speedKmh();
            footprintArea += v.length() * v.width();
            if (v.state() == VehicleStateType.WAITING) {
                waitingCount++;
                vehicleWaitSeconds.merge(v.id(), 1.0 / 30.0, Double::sum);
                String intName = roadToIntersectionName.get(v.roadId());
                if (intName != null) {
                    queues.merge(intName, 1, Integer::sum);
                }
            } else {
                vehicleWaitSeconds.putIfAbsent(v.id(), 0.0);
            }
            totalWait += vehicleWaitSeconds.getOrDefault(v.id(), 0.0);
        }

        double avgSpeed = count == 0 ? 0.0 : speedSum / count;
        double avgWait = count == 0 ? 0.0 : totalWait / count;
        double waitSqDiff = 0.0;
        if (count > 0) {
            for (VehicleSnapshot v : snapshot.vehicles()) {
                double diff = vehicleWaitSeconds.getOrDefault(v.id(), 0.0) - avgWait;
                waitSqDiff += diff * diff;
            }
        }
        double delayVariance = count == 0 ? 0.0 : waitSqDiff / count;

        double waitingRatio = count == 0 ? 0.0 : (double) waitingCount / count;
        double speedDropRatio = count == 0 ? 0.0 : Math.max(0.0, Math.min(1.0, (40.0 - avgSpeed) / 40.0));
        int jamLevel = (int) Math.round(Math.min(100.0, waitingRatio * 55.0 + speedDropRatio * 45.0));
        double spaceUtil = (footprintArea / totalRoadAreaSqMeters) * 100.0;

        latest = new MetricsSnapshot(
                avgSpeed,
                count,
                Map.copyOf(byType),
                jamLevel,
                avgWait,
                Map.copyOf(queues),
                completedCount.get(),
                lastAmbulanceTravelSeconds,
                snapshot.pedestrians() != null ? snapshot.pedestrians().size() : 0,
                nearMissCount.get(),
                hardBrakingCount.get(),
                lateralSqueezeCount.get(),
                redLightViolationCount.get(),
                blockedJunctionCount.get(),
                delayVariance,
                spaceUtil,
                latestOverlapCount);
    }

    public MetricsSnapshot getLatest() {
        return latest;
    }
}
