package edu.uiu.aoop.traffic.pedestrian;

import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.model.RoadPoint;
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
 * Hourly demand, jaywalking ratio (12% baseline), and crossing speed (1.2-1.4 m/s) are documented
 * ASSUMPTIONs where empirical Dhaka pedestrian counts are unavailable.
 */
public final class PedestrianManager {

    // ASSUMPTION: crossing speed 1.2 - 1.4 m/s (standard urban pedestrian speed)
    public static final double MIN_CROSS_SPEED_MPS = 1.2;
    public static final double MAX_CROSS_SPEED_MPS = 1.4;
    // ASSUMPTION: baseline hourly spawn rate at peak (pedestrians/sec across corridor)
    public static final double BASELINE_PEDESTRIANS_PER_SEC = 0.55;
    // ASSUMPTION: 12% baseline jaywalking rate (increases slightly with Chaos)
    public static final double BASE_JAYWALK_PROBABILITY = 0.12;
    private static final int MAX_PEDESTRIANS = 45;

    private final RoadNetwork network;
    private final List<String> zebraApproachIds = new ArrayList<>();
    private final List<Pedestrian> pedestrians = new ArrayList<>();
    private final Map<String, List<Pedestrian>> byRoad = new HashMap<>();
    private int nextId = 1;
    private double spawnAccumulator = 0.0;

    public PedestrianManager(RoadNetwork network) {
        this.network = network;
        for (Intersection inter : network.getIntersections()) {
            zebraApproachIds.addAll(inter.getIncomingRoadIds());
        }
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
        double rate = BASELINE_PEDESTRIANS_PER_SEC * Math.max(0.10, hourlyDemandMultiplier);
        spawnAccumulator += rate * dt;

        while (spawnAccumulator >= 1.0 && pedestrians.size() < MAX_PEDESTRIANS && !zebraApproachIds.isEmpty()) {
            spawnAccumulator -= 1.0;
            String roadId = zebraApproachIds.get(random.nextInt(zebraApproachIds.size()));
            Road road = network.getRoad(roadId).orElse(null);
            if (road == null || road.getLengthMeters() < 30.0) {
                continue;
            }
            double jaywalkProb = BASE_JAYWALK_PROBABILITY + 0.10 * (chaos.getChaosLevel() / 100.0);
            boolean jaywalk = random.nextDouble() < jaywalkProb;
            double pos = jaywalk
                    ? 25.0 + random.nextDouble() * Math.max(10.0, road.getLengthMeters() - 50.0)
                    : Math.max(5.0, road.getLengthMeters() - 9.5); // right in front of 12m stop line
            double halfW = (road.getLanes() * Vehicle.LANE_WIDTH_METERS) / 2.0;
            double dir = random.nextBoolean() ? 1.0 : -1.0;
            double initLat = -dir * (halfW + 0.5);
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
            p.step(dt, pedSpeedMultiplier);
            double halfW = (road.getLanes() * Vehicle.LANE_WIDTH_METERS) / 2.0;
            if (p.hasCrossed(halfW)) {
                it.remove();
                continue;
            }
            updateCoords(p, road);
            byRoad.computeIfAbsent(p.getRoadId(), k -> new ArrayList<>()).add(p);
        }
    }

    /** Returns distance ahead along road to nearest pedestrian blocking vehicle's lateral path, or +Infinity. */
    public double nearestBlockingDistance(Vehicle v, Road road) {
        List<Pedestrian> list = byRoad.get(road.getId());
        if (list == null || list.isEmpty()) {
            return Double.POSITIVE_INFINITY;
        }
        double best = Double.POSITIVE_INFINITY;
        double halfBand = v.getWidth() * 0.5 + 0.9;
        for (Pedestrian p : list) {
            double dist = p.getPositionAlongRoad() - v.getPositionAlongRoad();
            if (dist > 0.0 && dist <= 18.0 && Math.abs(p.getLateralOffsetMeters() - v.getLateralOffsetMeters()) <= halfBand) {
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
