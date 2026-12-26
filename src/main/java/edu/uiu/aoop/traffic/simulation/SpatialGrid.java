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
                    < (candidate.getWidth() + other.getWidth()) * 0.5 + 0.15) {
                if ((other.getPositionAlongRoad() - other.getLength()) <= 2.2) {
                    return false;
                }
            }
        }
        return true;
    }

    public boolean hasDownstreamEntryClearance(String nextRoadId, Vehicle candidate) {
        return hasDownstreamEntryClearance(nextRoadId, 0, candidate);
    }

    public boolean hasDownstreamEntryClearance(Road nextRoad, Vehicle candidate) {
        return hasDownstreamEntryClearance(nextRoad.getId(), nextRoad.getLanes(), candidate);
    }

    private boolean hasDownstreamEntryClearance(String nextRoadId, int nextLanes, Vehicle candidate) {
        return !Double.isNaN(clearDownstreamLateral(nextRoadId, nextLanes, candidate));
    }

    /**
     * Lateral offset of an exit lane with room to clear the box, or NaN if
     * every exit lane is blocked. Lane choice matters: a bus dwelling at a
     * Farmgate/Karwan exit bay froze the whole green approach behind it
     * even with neighbouring exit lanes completely clear, because entry
     * was only ever tested in the candidate's current lateral line.
     * Prefers the candidate's own line, then the nearest clear lane centre.
     */
    public double clearDownstreamLateral(Road nextRoad, Vehicle candidate) {
        return clearDownstreamLateral(nextRoad.getId(), nextRoad.getLanes(), candidate);
    }

    private double clearDownstreamLateral(String nextRoadId, int nextLanes, Vehicle candidate) {
        List<Vehicle> onNext = byRoad.get(nextRoadId);
        double targetLat = candidate.getLateralOffsetMeters();
        if (nextLanes > 0) {
            double nextHalfW = (nextLanes * Vehicle.LANE_WIDTH_METERS) / 2.0;
            double maxLat = Math.max(0.0, nextHalfW - candidate.getWidth() / 2.0 - 0.1);
            targetLat = Math.max(-maxLat, Math.min(maxLat, targetLat));
        }
        if (onNext == null || onNext.isEmpty()) {
            return targetLat;
        }
        // Room to clear the node/zebra and join the exit queue with a
        // real body gap behind the tail. length+3 (PR18) let vehicles
        // enter on top of the exit queue: rendered bodies overlapped
        // all over the map (cross 349->1555, same 1449->3071 sampled).
        // Lane choice below keeps discharge: a blocked lane no longer
        // freezes the approach when a neighbouring lane has this room.
        double needed = candidate.getLength()
                + (candidate.getType() == edu.uiu.aoop.traffic.vehicle.VehicleType.AMBULANCE ? 6.0 : 8.0);
        java.util.List<Double> options = new java.util.ArrayList<>();
        options.add(targetLat);
        if (nextLanes > 1) {
            for (int lane = 0; lane < nextLanes; lane++) {
                double centre = (lane - (nextLanes - 1) / 2.0) * Vehicle.LANE_WIDTH_METERS;
                double nextHalfW = (nextLanes * Vehicle.LANE_WIDTH_METERS) / 2.0;
                double maxLat = Math.max(0.0, nextHalfW - candidate.getWidth() / 2.0 - 0.1);
                centre = Math.max(-maxLat, Math.min(maxLat, centre));
                if (Math.abs(centre - targetLat) > 0.4) {
                    options.add(centre);
                }
            }
            double preferredLat = targetLat;
            options.sort(java.util.Comparator.comparingDouble(o -> Math.abs(o - preferredLat)));
        }
        for (double lat : options) {
            boolean blocked = false;
            for (Vehicle other : onNext) {
                boolean laneOverlap = Math.abs(other.getLateralOffsetMeters() - lat)
                        < (candidate.getWidth() + other.getWidth()) * 0.5 + 0.4;
                if (laneOverlap
                        && (other.getPositionAlongRoad() - other.getLength()) < needed
                        && other.getSpeed() < 3.0) {
                    blocked = true;
                    break;
                }
            }
            if (!blocked) {
                return lat;
            }
        }
        return Double.NaN;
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

    /** Counts any same-road pairs whose road-frame bounding boxes intersect. */
    public int countOverlaps() {
        int overlaps = 0;
        for (List<Vehicle> list : byRoad.values()) {
            for (int i = 0; i < list.size(); i++) {
                Vehicle a = list.get(i);
                double aBack = a.getPositionAlongRoad() - a.getLength();
                double aFront = a.getPositionAlongRoad();
                for (int j = i + 1; j < list.size(); j++) {
                    Vehicle b = list.get(j);
                    double bBack = b.getPositionAlongRoad() - b.getLength();
                    if (bBack >= aFront - 1e-4) {
                        break; // sorted by positionAlongRoad
                    }
                    double bFront = b.getPositionAlongRoad();
                    boolean lonOverlap = aFront > bBack + 1e-4 && bFront > aBack + 1e-4;
                    boolean latOverlap = Math.abs(a.getLateralOffsetMeters() - b.getLateralOffsetMeters())
                            < (a.getWidth() + b.getWidth()) * 0.5 - 1e-4;
                    if (lonOverlap && latOverlap) {
                        overlaps++;
                    }
                }
            }
        }
        return overlaps;
    }

    private static long cellKey(double x, double y) {
        return pack((int) Math.floor(x / CELL_SIZE_METERS), (int) Math.floor(y / CELL_SIZE_METERS));
    }

    private static long pack(int cx, int cy) {
        return (((long) cx) << 32) ^ (cy & 0xffffffffL);
    }
}
