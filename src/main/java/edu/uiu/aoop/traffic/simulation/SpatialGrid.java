package edu.uiu.aoop.traffic.simulation;

import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Spatial grid (10 m x 10 m cells) and per-road sorted vehicle index for O(1)/O(k)
 * neighbour lookups and no-overlap bounding-box invariant verification at 30 Hz.
 */
public final class SpatialGrid {

    private static final double CELL_SIZE_METERS = 10.0;

    private final Map<Long, List<Vehicle>> cells = new HashMap<>();
    private final Map<String, List<Vehicle>> byRoad = new HashMap<>();

    public void rebuild(List<Vehicle> vehicles) {
        for (List<Vehicle> list : cells.values()) {
            list.clear();
        }
        for (List<Vehicle> list : byRoad.values()) {
            list.clear();
        }
        for (Vehicle v : vehicles) {
            byRoad.computeIfAbsent(v.getCurrentRoadId(), k -> new ArrayList<>(16)).add(v);
            long key = cellKey(v.getX(), v.getY());
            cells.computeIfAbsent(key, k -> new ArrayList<>(8)).add(v);
        }
        for (List<Vehicle> list : byRoad.values()) {
            if (list.size() > 1) {
                list.sort(Comparator.comparingDouble(Vehicle::getPositionAlongRoad));
            }
        }
    }

    public List<Vehicle> getOnRoad(String roadId) {
        return byRoad.getOrDefault(roadId, List.of());
    }

    public void addOnRoad(Vehicle v) {
        byRoad.computeIfAbsent(v.getCurrentRoadId(), k -> new ArrayList<>()).add(v);
    }

    public List<Vehicle> queryNearby(double x, double y, double radiusMeters) {
        int minCx = (int) Math.floor((x - radiusMeters) / CELL_SIZE_METERS);
        int maxCx = (int) Math.floor((x + radiusMeters) / CELL_SIZE_METERS);
        int minCy = (int) Math.floor((y - radiusMeters) / CELL_SIZE_METERS);
        int maxCy = (int) Math.floor((y + radiusMeters) / CELL_SIZE_METERS);
        List<Vehicle> result = new ArrayList<>();
        double rSq = radiusMeters * radiusMeters;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cy = minCy; cy <= maxCy; cy++) {
                List<Vehicle> bucket = cells.get(pack(cx, cy));
                if (bucket == null) {
                    continue;
                }
                for (Vehicle v : bucket) {
                    double dx = v.getX() - x;
                    double dy = v.getY() - y;
                    if (dx * dx + dy * dy <= rSq) {
                        result.add(v);
                    }
                }
            }
        }
        return result;
    }

    public boolean hasSpawnClearance(Vehicle candidate) {
        List<Vehicle> onRoad = byRoad.get(candidate.getCurrentRoadId());
        if (onRoad == null || onRoad.isEmpty()) {
            return true;
        }
        for (Vehicle other : onRoad) {
            if (Math.abs(other.getLateralOffsetMeters() - candidate.getLateralOffsetMeters())
                    < (candidate.getWidth() + other.getWidth()) * 0.5 + 0.30) {
                if ((other.getPositionAlongRoad() - other.getLength()) <= 2.4) {
                    return false;
                }
            }
        }
        return true;
    }

    public boolean hasDownstreamEntryClearance(String nextRoadId, Vehicle candidate) {
        return hasDownstreamEntryClearance(nextRoadId, 0, 0.0, candidate);
    }

    public boolean hasDownstreamEntryClearance(Road nextRoad, Vehicle candidate) {
        return hasDownstreamEntryClearance(nextRoad, 0.0, candidate);
    }

    public boolean hasDownstreamEntryClearance(Road nextRoad, double entryPosMeters, Vehicle candidate) {
        return hasDownstreamEntryClearance(
                nextRoad.getId(), nextRoad.getLanes(), nextRoad.getLengthMeters(), entryPosMeters, candidate);
    }

    private boolean hasDownstreamEntryClearance(
            String nextRoadId, int nextLanes, double nextLengthMeters, double entryPosMeters, Vehicle candidate) {
        List<Vehicle> onNext = byRoad.get(nextRoadId);
        if (onNext == null || onNext.isEmpty()) {
            return true;
        }
        double targetLat = candidate.getLateralOffsetMeters();
        if (nextLanes > 0) {
            double nextHalfW = (nextLanes * Vehicle.LANE_WIDTH_METERS) / 2.0;
            double maxLat = Math.max(0.0, nextHalfW - candidate.getWidth() / 2.0 - 0.1);
            targetLat = Math.max(-maxLat, Math.min(maxLat, targetLat));
        }
        double entryFront = entryPosMeters + candidate.getLength() + 1.8;
        double entryBack = entryPosMeters - candidate.getLength() - 0.55;
        boolean isRing = "R_I2_RING".equals(nextRoadId);
        double ringLen = Math.max(10.0, nextLengthMeters);
        for (Vehicle other : onNext) {
            if (Math.abs(other.getLateralOffsetMeters() - targetLat)
                    < (candidate.getWidth() + other.getWidth()) * 0.5 + 0.55) {
                double otherBack = other.getPositionAlongRoad() - other.getLength();
                double otherFront = other.getPositionAlongRoad();
                if (otherBack < entryFront && otherFront > entryBack) {
                    return false;
                }
                if (isRing) {
                    double d1 = Math.abs((otherFront - entryPosMeters + ringLen) % ringLen);
                    double d2 = Math.abs((entryPosMeters - otherFront + ringLen) % ringLen);
                    if (Math.min(d1, d2) < candidate.getLength() + other.getLength() + 2.0) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** World-space OBB clearance check at the entry of nextRoad against all nearby vehicles across all segments. */
    public boolean hasDownstreamOBBClearance(Road nextRoad, double entryPosMeters, Vehicle candidate) {
        if (nextRoad == null || nextRoad.getShapePoints().size() < 2) {
            return true;
        }
        var pts = nextRoad.getShapePoints();
        double targetDist = Math.min(nextRoad.getLengthMeters(), entryPosMeters - candidate.getLength() * 0.5);
        int segIdx = 0;
        double ratio = 0.0;
        if (targetDist < 0.0) {
            double firstLen = Math.hypot(pts.get(1).x() - pts.get(0).x(), pts.get(1).y() - pts.get(0).y());
            ratio = firstLen > 1e-6 ? targetDist / firstLen : 0.0;
        } else {
            double walked = 0.0;
            for (int i = 0; i < pts.size() - 1; i++) {
                double segLen = Math.hypot(pts.get(i + 1).x() - pts.get(i).x(), pts.get(i + 1).y() - pts.get(i).y());
                if (walked + segLen >= targetDist || i == pts.size() - 2) {
                    segIdx = i;
                    ratio = segLen > 1e-6 ? Math.max(0.0, Math.min(1.0, (targetDist - walked) / segLen)) : 0.0;
                    break;
                }
                walked += segLen;
            }
        }
        double dx = pts.get(segIdx + 1).x() - pts.get(segIdx).x();
        double dy = pts.get(segIdx + 1).y() - pts.get(segIdx).y();
        double len = Math.max(1e-6, Math.hypot(dx, dy));
        double ux = dx / len;
        double uy = dy / len;
        double nextHalfW = (nextRoad.getLanes() * Vehicle.LANE_WIDTH_METERS) / 2.0;
        double maxLat = Math.max(0.0, nextHalfW - candidate.getWidth() / 2.0 - 0.1);
        double lat = Math.max(-maxLat, Math.min(maxLat, candidate.getLateralOffsetMeters()));
        double cx = pts.get(segIdx).x() + dx * ratio + uy * lat;
        double cy = pts.get(segIdx).y() + dy * ratio - ux * lat;
        double ch = Math.atan2(uy, ux);
        double aCos = Math.cos(ch);
        double aSin = Math.sin(ch);
        double aHl = candidate.getLength() * 0.5 + 0.45;
        double aHw = candidate.getWidth() * 0.5 + 0.45;

        for (Vehicle other : queryNearby(cx, cy, candidate.getLength() + 12.0)) {
            if (other == candidate
                    || (other.getCurrentRoadId().equals(candidate.getCurrentRoadId())
                            && other.getPositionAlongRoad() <= candidate.getPositionAlongRoad())) {
                continue;
            }
            double odx = other.getX() - cx;
            double ody = other.getY() - cy;
            double maxR = aHl + other.getLength() * 0.5 + 0.45;
            if (odx * odx + ody * ody > maxR * maxR) {
                continue;
            }
            double bCos = Math.cos(other.getHeading());
            double bSin = Math.sin(other.getHeading());
            double bHl = other.getLength() * 0.5 + 0.45;
            double bHw = other.getWidth() * 0.5 + 0.45;
            if (!separatedOnAxis(odx, ody, aCos, aSin, aHl, aHw, bCos, bSin, bHl, bHw, aCos, aSin)
                    && !separatedOnAxis(odx, ody, aCos, aSin, aHl, aHw, bCos, bSin, bHl, bHw, -aSin, aCos)
                    && !separatedOnAxis(odx, ody, aCos, aSin, aHl, aHw, bCos, bSin, bHl, bHw, bCos, bSin)
                    && !separatedOnAxis(odx, ody, aCos, aSin, aHl, aHw, bCos, bSin, bHl, bHw, -bSin, bCos)) {
                return false;
            }
        }
        return true;
    }

    public boolean hasNoOverlapAtPosition(Vehicle candidate) {
        List<Vehicle> onRoad = byRoad.get(candidate.getCurrentRoadId());
        if (onRoad == null || onRoad.isEmpty()) {
            return true;
        }
        for (Vehicle other : onRoad) {
            if (Math.abs(other.getLateralOffsetMeters() - candidate.getLateralOffsetMeters())
                    < (candidate.getWidth() + other.getWidth()) * 0.5 + 0.15) {
                boolean lonOverlap = (candidate.getPositionAlongRoad() + 0.8 > other.getPositionAlongRoad() - other.getLength())
                        && (other.getPositionAlongRoad() + 0.8 > candidate.getPositionAlongRoad() - candidate.getLength());
                if (lonOverlap) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Counts any vehicle pairs in nearby grid cells whose world-space oriented bounding boxes intersect. */
    public int countOverlaps() {
        return countWorldSpaceOverlaps(0.0, null, 0);
    }

    /** Counts any vehicle pairs in nearby grid cells whose world-space OBBs overlap within marginMeters. */
    public int countOverlapsWithMargin(double marginMeters) {
        return countWorldSpaceOverlaps(marginMeters, null, 0);
    }

    /**
     * World-space Separating Axis Theorem (SAT) overlap check over all vehicle pairs in nearby grid cells,
     * independent of road, connector, or ring id. Optionally logs up to maxLog overlapping pairs.
     */
    public int countWorldSpaceOverlaps(double marginMeters, List<String> outLog, int maxLog) {
        int overlaps = 0;
        for (Map.Entry<Long, List<Vehicle>> entry : cells.entrySet()) {
            List<Vehicle> bucket = entry.getValue();
            if (bucket.isEmpty()) {
                continue;
            }
            for (Vehicle a : bucket) {
                int cx = (int) Math.floor(a.getX() / CELL_SIZE_METERS);
                int cy = (int) Math.floor(a.getY() / CELL_SIZE_METERS);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        List<Vehicle> neighbors = cells.get(pack(cx + dx, cy + dy));
                        if (neighbors == null || neighbors.isEmpty()) {
                            continue;
                        }
                        for (Vehicle b : neighbors) {
                            if (a == b || a.getId().compareTo(b.getId()) >= 0) {
                                continue;
                            }
                            if (obbIntersects(a, b, marginMeters)) {
                                overlaps++;
                                if (outLog != null && outLog.size() < maxLog) {
                                    outLog.add(String.format(
                                            "%s[%s pos=%.2f (%.2f,%.2f) h=%.2f %.2fx%.2f] <-> %s[%s pos=%.2f (%.2f,%.2f) h=%.2f %.2fx%.2f]",
                                            a.getId(), a.getCurrentRoadId(), a.getPositionAlongRoad(),
                                            a.getX(), a.getY(), a.getHeading(), a.getLength(), a.getWidth(),
                                            b.getId(), b.getCurrentRoadId(), b.getPositionAlongRoad(),
                                            b.getX(), b.getY(), b.getHeading(), b.getLength(), b.getWidth()));
                                }
                            }
                        }
                    }
                }
            }
        }
        return overlaps;
    }

    public static boolean obbIntersects(Vehicle a, Vehicle b, double margin) {
        double dx = b.getX() - a.getX();
        double dy = b.getY() - a.getY();
        double maxR = 0.5 * (a.getLength() + b.getLength()) + margin;
        if (dx * dx + dy * dy > maxR * maxR) {
            return false;
        }
        double aCos = Math.cos(a.getHeading());
        double aSin = Math.sin(a.getHeading());
        double bCos = Math.cos(b.getHeading());
        double bSin = Math.sin(b.getHeading());

        double aHl = a.getLength() * 0.5 + margin * 0.5;
        double aHw = a.getWidth() * 0.5 + margin * 0.5;
        double bHl = b.getLength() * 0.5 + margin * 0.5;
        double bHw = b.getWidth() * 0.5 + margin * 0.5;

        // 4 separating axes: a's forward/left and b's forward/left
        if (separatedOnAxis(dx, dy, aCos, aSin, aHl, aHw, bCos, bSin, bHl, bHw, aCos, aSin)) return false;
        if (separatedOnAxis(dx, dy, aCos, aSin, aHl, aHw, bCos, bSin, bHl, bHw, -aSin, aCos)) return false;
        if (separatedOnAxis(dx, dy, aCos, aSin, aHl, aHw, bCos, bSin, bHl, bHw, bCos, bSin)) return false;
        if (separatedOnAxis(dx, dy, aCos, aSin, aHl, aHw, bCos, bSin, bHl, bHw, -bSin, bCos)) return false;
        return true;
    }

    private static boolean separatedOnAxis(
            double dx, double dy,
            double aCos, double aSin, double aHl, double aHw,
            double bCos, double bSin, double bHl, double bHw,
            double ax, double ay) {
        double dist = Math.abs(dx * ax + dy * ay);
        double projA = aHl * Math.abs(aCos * ax + aSin * ay) + aHw * Math.abs(-aSin * ax + aCos * ay);
        double projB = bHl * Math.abs(bCos * ax + bSin * ay) + bHw * Math.abs(-bSin * ax + bCos * ay);
        return dist >= projA + projB - 1e-4;
    }

    private static long cellKey(double x, double y) {
        return pack((int) Math.floor(x / CELL_SIZE_METERS), (int) Math.floor(y / CELL_SIZE_METERS));
    }

    private static long pack(int cx, int cy) {
        return (((long) cx) << 32) ^ (cy & 0xffffffffL);
    }
}
