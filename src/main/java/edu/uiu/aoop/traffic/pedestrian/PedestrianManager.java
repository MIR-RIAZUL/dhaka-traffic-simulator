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
    private static final int MAX_PEDESTRIANS = 140;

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
            // Real intersection ids are I1-I4 (corridor.json); the old
            // N_* node-style ids never matched, so every junction fell
            // back to the 3500 default and Karwan/Shahbag published
            // volumes were never used.
            double interRate = peakPedPerHour(inter.getId());
            int arms = Math.max(1, inter.getIncomingRoadIds().size());
            double perArmWeight = interRate / arms;
            for (String roadId : inter.getIncomingRoadIds()) {
                weightedApproaches.add(new ApproachSpawn(roadId, perArmWeight));
                sumW += perArmWeight;
            }
        }
        this.totalApproachWeight = sumW;
    }

    /** Peak ped/h for a real intersection id (I1 Farmgate, I2 Karwan Bazar, I3 Bangla Motor, I4 Shahbag). */
    public static double peakPedPerHour(String intersectionId) {
        return switch (intersectionId == null ? "" : intersectionId) {
            case "I2" -> KARWAN_BAZAR_PEAK_PED_PER_HOUR;
            case "I4" -> SHAHBAG_PEAK_PED_PER_HOUR;
            case "I1" -> FARMGATE_PEAK_PED_PER_HOUR;
            case "I3" -> BANGLA_MOTOR_PEAK_PED_PER_HOUR;
            default -> 3500.0;
        };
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
        update(dt, hourlyDemandMultiplier, pedSpeedMultiplier, chaos, random, signalsByRoadId, List.of(), Map.of());
    }

    public void update(
            double dt,
            double hourlyDemandMultiplier,
            double pedSpeedMultiplier,
            ChaosProfile chaos,
            Random random,
            Map<String, TrafficSignal> signalsByRoadId,
            List<Vehicle> vehicles,
            Map<String, double[]> glidePoses) {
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
            // Zebra centre = stop line + 3.0 m downstream (painted stripes
            // run 1.2-4.8 m past the stop bar), so people cross on the
            // painted zebra at every junction, including Karwan Bazar
            // whose stop-line setback is much larger than the default.
            double zebraPos = road.getLengthMeters() - road.getStopLineBufferMeters() + 3.0;
            double pos = jaywalk
                    ? 25.0 + random.nextDouble() * Math.max(10.0, road.getLengthMeters() - 50.0)
                    : Math.max(5.0, zebraPos + (random.nextDouble() - 0.5) * 1.6);
            double halfW = (road.getLanes() * Vehicle.LANE_WIDTH_METERS) / 2.0;
            double dir = random.nextBoolean() ? 1.0 : -1.0;
            double initLat = -dir * (halfW + 0.4);
            double speed = MIN_CROSS_SPEED_MPS + random.nextDouble() * (MAX_CROSS_SPEED_MPS - MIN_CROSS_SPEED_MPS);
            boolean crossingOccupied = false;
            for (Vehicle v : vehicles) {
                if (v.getCurrentRoadId().equals(roadId)
                        && v.getPositionAlongRoad() >= pos - 0.6
                        && v.getPositionAlongRoad() - v.getLength() <= pos + 0.6) {
                    crossingOccupied = true;
                    break;
                }
            }
            if (crossingOccupied) {
                continue; // do not spawn people into an occupied crossing
            }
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
            stepAvoidingVehicles(p, road, halfW, dt, pedSpeedMultiplier, signalsByRoadId, vehicles, glidePoses);
            if (p.getWaitSeconds() > 75.0) {
                it.remove(); // gave up waiting at the kerb; avoids accumulation
                continue;
            }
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

    /**
     * Distance to nearest pedestrian in this vehicle's path. Zebra
     * pedestrians are yielded to on every phase (the old code ignored them
     * on green, so vehicles drove through people on the crossing), and
     * jaywalkers likewise. Lookahead is speed-scaled so a moving vehicle
     * brakes in time and a stopped one resumes once the person clears.
     */
    public double nearestBlockingDistance(Vehicle v, Road road, SignalPhase phase) {
        return nearestBlockingDistanceAhead(v, road, 0.0, v.getPositionAlongRoad());
    }

    /** As above for pedestrians on the next road (exit zebra), offset metres ahead of the junction. */
    public double nearestBlockingDistanceAhead(Vehicle v, Road nextRoad, double offsetMeters) {
        return nearestBlockingDistanceAhead(v, nextRoad, offsetMeters, 0.0);
    }

    private double nearestBlockingDistanceAhead(Vehicle v, Road road, double offsetMeters, double vehiclePos) {
        if (!enabled) {
            return Double.POSITIVE_INFINITY;
        }
        List<Pedestrian> list = byRoad.get(road.getId());
        if (list == null || list.isEmpty()) {
            return Double.POSITIVE_INFINITY;
        }
        double best = Double.POSITIVE_INFINITY;
        double halfBand = v.getWidth() * 0.5 + 0.65;
        double halfW = (road.getLanes() * Vehicle.LANE_WIDTH_METERS) / 2.0;
        double lookahead = Math.max(16.0, Math.min(34.0, v.getSpeed() * 3.0 + 10.0));
        for (Pedestrian p : list) {
            if (Math.abs(p.getLateralOffsetMeters()) > halfW - 0.15) { // kerb-waiting people do not stop traffic
                continue;
            }
            double dist = offsetMeters + p.getPositionAlongRoad() - vehiclePos;
            double latDiff = Math.abs(p.getLateralOffsetMeters() - v.getLateralOffsetMeters());
            // Person beside the body (in its path) also holds the vehicle:
            // queue creep must not drive the body through someone waiting
            // between queued vehicles; they detour/retreat and it resumes.
            if (dist > -0.5 && dist <= lookahead && latDiff <= halfBand) {
                best = Math.min(best, Math.max(0.1, dist));
            }
        }
        return best;
    }

    /**
     * One pedestrian step that never ghosts through a vehicle body: wait
     * beside a moving vehicle, detour around the front/rear of a stopped
     * one, wait at the kerb for a fast approaching vehicle on green, and
     * hurry out if a vehicle body already covers the crossing point.
     */
    private void stepAvoidingVehicles(
            Pedestrian p, Road road, double halfW, double dt, double speedMult,
            Map<String, TrafficSignal> signalsByRoadId,
            List<Vehicle> vehicles, Map<String, double[]> glidePoses) {
        double candidateLat = p.candidateLateral(dt, speedMult);
        double[] candidate = coordsFor(road, p.getPositionAlongRoad(), candidateLat);
        double[] current = coordsFor(road, p.getPositionAlongRoad(), p.getLateralOffsetMeters());
        Vehicle blocker = null;
        Vehicle insideVehicle = null;
        for (Vehicle v : vehicles) {
            double[] pose = bodyPose(v, glidePoses);
            if (Math.hypot(pose[0] - candidate[0], pose[1] - candidate[1]) > v.getLength() + 4.0) {
                continue;
            }
            if (pointInBody(current[0], current[1], pose, v, 0.10)) {
                insideVehicle = v;
            }
            // 0.35 m body margin: people wait/detour clear of the body
            // instead of stepping into its edge (rush ped-overlap 297->109).
            if (pointInBody(candidate[0], candidate[1], pose, v, 0.35)) {
                blocker = v;
                break;
            }
        }
        if (insideVehicle != null) {
            if (Math.abs(p.getLateralOffsetMeters()) >= halfW - 0.10) {
                // Turning body covering the kerb waiting point: stay put
                // (outside the carriageway) until it clears.
                p.addWait(dt);
                return;
            }
            p.clearWait();
            // A vehicle stopped/moved onto the crossing point: exit the
            // body toward its nearest side fast, not blindly across.
            double exitDir = insideVehicle.getCurrentRoadId().equals(road.getId())
                    && Math.abs(p.getLateralOffsetMeters() - insideVehicle.getLateralOffsetMeters()) > 0.2
                    ? Math.signum(p.getLateralOffsetMeters() - insideVehicle.getLateralOffsetMeters())
                    : p.getDirection();
            p.setLateralOffsetMeters(p.getLateralOffsetMeters()
                    + exitDir * p.getCrossingSpeedMps() * speedMult * 1.7 * dt);
            return;
        }
        if (blocker != null) {
            if (blocker.getSpeed() < 0.5 && blocker.getCurrentRoadId().equals(road.getId())) {
                // Go around the nearer end of the stopped vehicle, like a
                // real person weaving through a Dhaka queue.
                // Go BEHIND the stopped vehicle, never to its front
                // bumper: a person detouring to the front of a vehicle
                // waiting at the stop line then holds it there forever.
                double rear = blocker.getPositionAlongRoad() - blocker.getLength() - 0.55;
                double target = rear > 2.0 ? rear : blocker.getPositionAlongRoad() + 0.55;
                double delta = target - p.getPositionAlongRoad();
                double step = Math.signum(delta) * Math.min(Math.abs(delta), 1.25 * dt);
                if (Math.abs(step) > 1e-4) {
                    double[] detour = coordsFor(road, p.getPositionAlongRoad() + step,
                            p.getLateralOffsetMeters());
                    boolean detourBlocked = false;
                    for (Vehicle v : vehicles) {
                        if (v != blocker && pointInBody(detour[0], detour[1], bodyPose(v, glidePoses), v, 0.15)) {
                            detourBlocked = true;
                            break;
                        }
                    }
                    if (!detourBlocked) {
                        p.shiftAlongRoad(step);
                        return;
                    }
                }
            }
            // Retreat toward the entry kerb rather than stand in a lane
            // where a queue is about to creep forward.
            double retreatLat = p.getLateralOffsetMeters()
                    - p.getDirection() * p.getCrossingSpeedMps() * dt;
            if (Math.abs(retreatLat) <= halfW + 0.45) {
                double[] retreat = coordsFor(road, p.getPositionAlongRoad(), retreatLat);
                boolean retreatBlocked = false;
                for (Vehicle v : vehicles) {
                    if (pointInBody(retreat[0], retreat[1], bodyPose(v, glidePoses), v, 0.15)) {
                        retreatBlocked = true;
                        break;
                    }
                }
                if (!retreatBlocked && Math.abs(p.getLateralOffsetMeters()) < halfW - 0.3) {
                    p.setLateralOffsetMeters(retreatLat);
                    p.addWait(dt);
                    return;
                }
            }
            p.addWait(dt);
            if (p.getWaitSeconds() > 15.0 && blocker.getSpeed() < 0.5) {
                // Long-blocked by a stopped body on another arm: shift the
                // crossing point along the road until clear of it.
                p.shiftAlongRoad((p.getPositionAlongRoad() < road.getLengthMeters() - 16.0 ? 1.0 : -1.0) * 1.25 * dt);
            }
            return; // wait beside the vehicle; it yields / clears, then cross
        }
        // Kerb wait: do not step in front of a fast vehicle that cannot
        // stop in time. On red (or slow/stopped traffic) cross normally;
        // vehicles yield to anyone already on the crossing.
        boolean atKerb = Math.abs(p.getLateralOffsetMeters()) >= halfW - 0.10
                && (!p.isJaywalking() || p.getWaitSeconds() < 20.0);
        if (atKerb) {
            // Never step into a carriageway already occupied at the
            // crossing line (stopped queue on the zebra): wait at kerb
            // for a gap instead of weaving through vehicle bodies.
            for (Vehicle v : vehicles) {
                if (v.getCurrentRoadId().equals(road.getId())
                        && v.getPositionAlongRoad() >= p.getPositionAlongRoad() - 0.6
                        && v.getPositionAlongRoad() - v.getLength() <= p.getPositionAlongRoad() + 0.6
                        && Math.abs(v.getLateralOffsetMeters()) < halfW) {
                    p.addWait(dt);
                    return;
                }
            }
            TrafficSignal signal = signalsByRoadId == null ? null : signalsByRoadId.get(road.getId());
            boolean green = signal != null
                    && signal.getPhaseForApproach(road.getId()) == SignalPhase.GREEN;
            // Coordinated pedestrian signal: zebra users start crossing on
            // their green (parallel traffic moving, this arm red). After a
            // long wait Dhaka-style gap crossing is allowed, still subject
            // to the vehicle-gap checks below.
            if (!p.isJaywalking() && signal != null
                    && signal.getPedestrianPhaseForApproach(road.getId()) != SignalPhase.GREEN
                    && p.getWaitSeconds() < 30.0) {
                p.addWait(dt);
                return;
            }
            for (Vehicle v : vehicles) {
                // Zebra platoon discipline: on green, do not keep stepping
                // in front of a vehicle waiting/approaching at the crossing
                // (continuous pedestrian stream starved it through whole
                // greens). Cross on red, or in a real gap on green.
                if (!p.isJaywalking() && green && v.getCurrentRoadId().equals(road.getId())) {
                    double d = p.getPositionAlongRoad() - v.getPositionAlongRoad();
                    if (d > -5.0 && d < 25.0) {
                        p.addWait(dt);
                        return;
                    }
                }
                if (v.getSpeed() < 2.0) {
                    continue;
                }
                double dist;
                if (v.getCurrentRoadId().equals(road.getId())) {
                    dist = p.getPositionAlongRoad() - v.getPositionAlongRoad();
                } else if (v.getRouteIndex() + 1 < v.getRoute().size()
                        && v.getRoute().get(v.getRouteIndex() + 1).equals(road.getId())) {
                    // Vehicle about to turn onto this exit zebra.
                    Road vRoad = network.getRoad(v.getCurrentRoadId()).orElse(null);
                    if (vRoad == null) continue;
                    dist = (vRoad.getLengthMeters() - v.getPositionAlongRoad()) + p.getPositionAlongRoad();
                } else {
                    continue;
                }
                double braking = v.getSpeed() * v.getSpeed() / (2.0 * 2.2) + v.getSpeed() * 0.8;
                if (dist > 0.0 && dist < Math.max(p.isJaywalking() ? 20.0 : 28.0, braking) && (green || p.isJaywalking())) {
                    p.addWait(dt);
                    return;
                }
            }
        }
        p.clearWait();
        p.setLateralOffsetMeters(candidateLat);
    }

    private static double[] bodyPose(Vehicle v, Map<String, double[]> glidePoses) {
        double[] g = glidePoses == null ? null : glidePoses.get(v.getId());
        return g != null
                ? new double[] {g[0], g[1], g[2]}
                : new double[] {v.getX(), v.getY(), v.getHeading()};
    }

    /** Point in oriented vehicle body (front-bumper pose), expanded by margin. */
    static boolean pointInBody(double px, double py, double[] pose, Vehicle v, double margin) {
        double dx = px - pose[0];
        double dy = py - pose[1];
        double cos = Math.cos(pose[2]);
        double sin = Math.sin(pose[2]);
        double alongBehindFront = -(dx * cos + dy * sin);
        double lateral = Math.abs(-dx * sin + dy * cos);
        return alongBehindFront >= -margin
                && alongBehindFront <= v.getLength() + margin
                && lateral <= v.getWidth() * 0.5 + margin;
    }

    public List<Pedestrian> getPedestrians() {
        return pedestrians;
    }

    private void updateCoords(Pedestrian p, Road road) {
        double[] xy = coordsFor(road, p.getPositionAlongRoad(), p.getLateralOffsetMeters());
        p.setPlanarCoords(xy[0], xy[1]);
    }

    private double[] coordsFor(Road road, double positionAlongRoad, double lateralOffsetMeters) {
        Node from = network.getNode(road.getFromNodeId()).orElse(null);
        Node to = network.getNode(road.getToNodeId()).orElse(null);
        List<RoadPoint> pts = road.getShapePoints();
        if (pts.size() < 2 && from != null && to != null) {
            pts = List.of(
                    new RoadPoint(from.getX(), from.getY(), from.getLat(), from.getLon()),
                    new RoadPoint(to.getX(), to.getY(), to.getLat(), to.getLon()));
        }
        if (pts.size() < 2) {
            return new double[] {0.0, 0.0};
        }
        double targetDist = Math.max(0.0, Math.min(road.getLengthMeters(), positionAlongRoad));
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
            return new double[] {ax, ay};
        }
        double nx = dy / len;
        double ny = -dx / len;
        return new double[] {
            ax + dx * ratio + nx * lateralOffsetMeters,
            ay + dy * ratio + ny * lateralOffsetMeters
        };
    }
}
