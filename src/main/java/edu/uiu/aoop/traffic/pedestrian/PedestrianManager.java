package edu.uiu.aoop.traffic.pedestrian;

import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.model.RoadPoint;
import edu.uiu.aoop.traffic.signal.SignalPhase;
import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.strategy.ChaosProfile;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Manages pedestrian zebra-crossing and mid-block jaywalking agents along the corridor.
 * Peak hourly volumes per intersection use published BUET/ResearchGate counts for Karwan Bazar
 * (7,404 ped/h) and Shahbag (7,140 ped/h), and documented ASSUMPTIONs for Farmgate (6,500 ped/h)
 * and Bangla Motor (3,800 ped/h).
 */
public final class PedestrianManager {

    // ASSUMPTION: crossing speed 1.2 - 1.4 m/s (standard urban pedestrian speed)
    public static final double MIN_CROSS_SPEED_MPS = 1.2;
    public static final double MAX_CROSS_SPEED_MPS = 1.4;
    // Published / assumed peak hourly crossing volumes per intersection (ped/h)
    public static final double KARWAN_BAZAR_PEAK_PED_PER_HOUR = 7404.0; // BUET/ResearchGate (HIGH)
    public static final double SHAHBAG_PEAK_PED_PER_HOUR = 7140.0;      // BUET (HIGH)
    public static final double FARMGATE_PEAK_PED_PER_HOUR = 6500.0;     // ASSUMPTION within BUET 3k-7k+ range (MEDIUM)
    public static final double BANGLA_MOTOR_PEAK_PED_PER_HOUR = 3800.0; // ASSUMPTION (LOW)
    public static final double BASELINE_PEDESTRIANS_PER_SEC =
            (KARWAN_BAZAR_PEAK_PED_PER_HOUR + SHAHBAG_PEAK_PED_PER_HOUR
                    + FARMGATE_PEAK_PED_PER_HOUR + BANGLA_MOTOR_PEAK_PED_PER_HOUR) / 3600.0;
    // ASSUMPTION: 12% baseline jaywalking rate (increases slightly with Chaos)
    public static final double BASE_JAYWALK_PROBABILITY = 0.12;
    private static final int MAX_PEDESTRIANS = 220;

    private record ApproachSpawn(String roadId, double weight) {}

    private final RoadNetwork network;
    private final List<ApproachSpawn> weightedApproaches = new ArrayList<>();
    private final double totalApproachWeight;
    private final List<Pedestrian> pedestrians = new ArrayList<>();
    private final Map<String, List<Pedestrian>> byRoad = new HashMap<>();
    private boolean enabled = true;
    private int nextId = 1;
    private double spawnAccumulator = 0.0;

    public PedestrianManager(RoadNetwork network) {
        this.network = network;
        double sumW = 0.0;
        for (Intersection inter : network.getIntersections()) {
            double interRate = switch (inter.getId()) {
                case "N_KARWAN_BAZAR" -> KARWAN_BAZAR_PEAK_PED_PER_HOUR;
                case "N_SHAHBAG" -> SHAHBAG_PEAK_PED_PER_HOUR;
                case "N_FARMGATE" -> FARMGATE_PEAK_PED_PER_HOUR;
                case "N_BANGLA_MOTOR" -> BANGLA_MOTOR_PEAK_PED_PER_HOUR;
                default -> 3500.0;
            };
            int arms = Math.max(1, inter.getIncomingRoadIds().size());
            double perArmWeight = interRate / arms;
            for (String roadId : inter.getIncomingRoadIds()) {
                weightedApproaches.add(new ApproachSpawn(roadId, perArmWeight));
                sumW += perArmWeight;
            }
        }
        this.totalApproachWeight = sumW;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            pedestrians.clear();
            byRoad.clear();
            spawnAccumulator = 0.0;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void reset() {
        pedestrians.clear();
        byRoad.clear();
        nextId = 1;
        spawnAccumulator = 0.0;
    }

    public void update(
            double dt,
            double hourlyDemandMultiplier,
            double pedSpeedMultiplier,
            ChaosProfile chaos,
            Random random) {
        update(dt, hourlyDemandMultiplier, pedSpeedMultiplier, chaos, random, null);
    }

    public void update(
            double dt,
            double hourlyDemandMultiplier,
            double pedSpeedMultiplier,
            ChaosProfile chaos,
            Random random,
            Map<String, TrafficSignal> signalsByRoadId) {
        if (!enabled) {
            return;
        }
        double rate = BASELINE_PEDESTRIANS_PER_SEC * Math.max(0.05, hourlyDemandMultiplier);
        spawnAccumulator += rate * dt;

        while (spawnAccumulator >= 1.0 && pedestrians.size() < MAX_PEDESTRIANS && !weightedApproaches.isEmpty()) {
            spawnAccumulator -= 1.0;
            String roadId = pickWeightedApproach(random);
            Road road = network.getRoad(roadId).orElse(null);
            if (road == null || road.getLengthMeters() < 30.0) {
                continue;
            }
            double jaywalkProb = BASE_JAYWALK_PROBABILITY + 0.10 * (chaos.getChaosLevel() / 100.0);
            boolean jaywalk = random.nextDouble() < jaywalkProb;
            double pos = jaywalk
                    ? 25.0 + random.nextDouble() * Math.max(10.0, road.getLengthMeters() - 50.0)
                    : Math.max(5.0, road.getLengthMeters() - 9.5 + (random.nextDouble() - 0.5) * 2.2);
            double halfW = (road.getLanes() * Vehicle.LANE_WIDTH_METERS) / 2.0;
            double dir = random.nextBoolean() ? 1.0 : -1.0;
            double initLat = -dir * (halfW + 0.4);
            double speed = MIN_CROSS_SPEED_MPS + random.nextDouble() * (MAX_CROSS_SPEED_MPS - MIN_CROSS_SPEED_MPS);
            Pedestrian p = new Pedestrian("P-" + (nextId++), roadId, pos, initLat, dir, speed, jaywalk);
            updateCoords(p, road);
            pedestrians.add(p);
        }

        byRoad.clear();
        Iterator<Pedestrian> it = pedestrians.iterator();
        while (it.hasNext()) {
            Pedestrian p = it.next();
            Road road = network.getRoad(p.getRoadId()).orElse(null);
            if (road == null) {
                it.remove();
                continue;
            }
            double halfW = (road.getLanes() * Vehicle.LANE_WIDTH_METERS) / 2.0;
            p.step(dt, pedSpeedMultiplier);
            if (p.hasCrossed(halfW)) {
                it.remove();
                continue;
            }
            updateCoords(p, road);
            byRoad.computeIfAbsent(p.getRoadId(), k -> new ArrayList<>()).add(p);
        }
    }

    private String pickWeightedApproach(Random random) {
        double target = random.nextDouble() * totalApproachWeight;
        double acc = 0.0;
        for (ApproachSpawn a : weightedApproaches) {
            acc += a.weight();
            if (acc >= target) {
                return a.roadId();
            }
        }
        return weightedApproaches.get(weightedApproaches.size() - 1).roadId();
    }

    /** Returns distance ahead along road to nearest pedestrian blocking vehicle's lateral path, or +Infinity. */
    public double nearestBlockingDistance(Vehicle v, Road road) {
        return nearestBlockingDistance(v, road, SignalPhase.RED);
    }

    /** Returns distance ahead along road to nearest pedestrian blocking vehicle's lateral path, respecting signalized zebra crossings. */
    public double nearestBlockingDistance(Vehicle v, Road road, SignalPhase phase) {
        if (!enabled) {
            return Double.POSITIVE_INFINITY;
        }
        List<Pedestrian> list = byRoad.get(road.getId());
        if (list == null || list.isEmpty()) {
            return Double.POSITIVE_INFINITY;
        }
        double best = Double.POSITIVE_INFINITY;
        double halfBand = v.getWidth() * 0.5 + 0.85;
        double halfW = (road.getLanes() * Vehicle.LANE_WIDTH_METERS) / 2.0;
        for (Pedestrian p : list) {
            if (phase == SignalPhase.GREEN && !p.isJaywalking()) {
                continue;
            }
            if (Math.abs(p.getLateralOffsetMeters()) > halfW + 0.35) {
                continue;
            }
            double dist = p.getPositionAlongRoad() - v.getPositionAlongRoad();
            if (dist > 0.0 && dist <= 14.0 && Math.abs(p.getLateralOffsetMeters() - v.getLateralOffsetMeters()) <= halfBand) {
                if (dist < best) {
                    best = dist;
                }
            }
        }
        return best;
    }

    public List<Pedestrian> getPedestrians() {
        return pedestrians;
    }

    private void updateCoords(Pedestrian p, Road road) {
        Node from = network.getNode(road.getFromNodeId()).orElse(null);
        Node to = network.getNode(road.getToNodeId()).orElse(null);
        List<RoadPoint> pts = road.getShapePoints();
        if (pts.size() < 2 && from != null && to != null) {
            pts = List.of(
                    new RoadPoint(from.getX(), from.getY(), from.getLat(), from.getLon()),
                    new RoadPoint(to.getX(), to.getY(), to.getLat(), to.getLon()));
        }
        if (pts.size() < 2) {
            return;
        }
        double targetDist = Math.max(0.0, Math.min(road.getLengthMeters(), p.getPositionAlongRoad()));
        double walked = 0.0;
        double ax = pts.get(0).x();
        double ay = pts.get(0).y();
        double bx = pts.get(pts.size() - 1).x();
        double by = pts.get(pts.size() - 1).y();
        double ratio = 0.0;
        for (int i = 0; i < pts.size() - 1; i++) {
            double x1 = pts.get(i).x();
            double y1 = pts.get(i).y();
            double x2 = pts.get(i + 1).x();
            double y2 = pts.get(i + 1).y();
            double segLen = Math.hypot(x2 - x1, y2 - y1);
            if (walked + segLen >= targetDist || i == pts.size() - 2) {
                ax = x1;
                ay = y1;
                bx = x2;
                by = y2;
                ratio = segLen > 1e-6 ? Math.max(0.0, Math.min(1.0, (targetDist - walked) / segLen)) : 0.0;
                break;
            }
            walked += segLen;
        }
        double dx = bx - ax;
        double dy = by - ay;
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) {
            p.setPlanarCoords(ax, ay);
            return;
        }
        double nx = dy / len;
        double ny = -dx / len;
        p.setPlanarCoords(ax + dx * ratio + nx * p.getLateralOffsetMeters(),
                ay + dy * ratio + ny * p.getLateralOffsetMeters());
    }
}
