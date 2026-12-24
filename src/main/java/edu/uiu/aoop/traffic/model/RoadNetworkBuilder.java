package edu.uiu.aoop.traffic.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fluent builder for RoadNetwork that enforces unique ids, valid node/road references, and computed road lengths. */
public final class RoadNetworkBuilder {

    private final Map<String, Node> nodes = new LinkedHashMap<>();
    private final Map<String, RoadSpec> roads = new LinkedHashMap<>();
    private final Map<String, IntersectionSpec> intersections = new LinkedHashMap<>();
    private RoundaboutRing roundaboutRing;

    public RoadNetworkBuilder setRoundaboutRing(RoundaboutRing roundaboutRing) {
        this.roundaboutRing = roundaboutRing;
        return this;
    }

    public RoadNetworkBuilder addNode(Node node) {
        if (node == null) {
            throw new IllegalArgumentException("Node must not be null");
        }
        if (nodes.containsKey(node.getId())) {
            throw new IllegalArgumentException("Duplicate node id: " + node.getId());
        }
        nodes.put(node.getId(), node);
        return this;
    }

    public RoadNetworkBuilder addNode(String id, String name, double x, double y) {
        return addNode(new Node(id, name, x, y));
    }

    public RoadNetworkBuilder addRoad(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            int speedLimitKmh,
            boolean oneWay) {
        return addRoad(id, name, fromNodeId, toNodeId, lanes, speedLimitKmh, oneWay, false);
    }

    public RoadNetworkBuilder addRoad(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            int speedLimitKmh,
            boolean oneWay,
            boolean assumed) {
        return addRoad(id, name, fromNodeId, toNodeId, lanes, speedLimitKmh, oneWay, assumed, List.of());
    }

    public RoadNetworkBuilder addRoad(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            int speedLimitKmh,
            boolean oneWay,
            boolean assumed,
            List<RoadPoint> shapePoints) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Road id must not be blank");
        }
        if (roads.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate road id: " + id);
        }
        if (name == null) {
            throw new IllegalArgumentException("Road name must not be null");
        }
        if (fromNodeId == null || fromNodeId.isBlank() || toNodeId == null || toNodeId.isBlank()) {
            throw new IllegalArgumentException("Road endpoint node ids must not be blank");
        }
        if (lanes <= 0) {
            throw new IllegalArgumentException("Road lanes must be positive: " + lanes);
        }
        if (speedLimitKmh <= 0) {
            throw new IllegalArgumentException("Road speedLimitKmh must be positive: " + speedLimitKmh);
        }
        List<RoadPoint> shapeCopy = shapePoints == null ? List.of() : List.copyOf(shapePoints);
        roads.put(id, new RoadSpec(id, name, fromNodeId, toNodeId, lanes, speedLimitKmh, oneWay, assumed, shapeCopy));
        return this;
    }

    public RoadNetworkBuilder addRoad(Road road) {
        if (road == null) {
            throw new IllegalArgumentException("Road must not be null");
        }
        return addRoad(
                road.getId(),
                road.getName(),
                road.getFromNodeId(),
                road.getToNodeId(),
                road.getLanes(),
                road.getSpeedLimitKmh(),
                road.isOneWay(),
                road.isAssumed());
    }

    public RoadNetworkBuilder addIntersection(
            String id,
            String name,
            String nodeId,
            boolean hasSignal,
            List<String> incomingRoadIds) {
        return addIntersection(id, name, nodeId, hasSignal, ControlType.SIGNAL, DataConfidence.MEDIUM, incomingRoadIds);
    }

    public RoadNetworkBuilder addIntersection(
            String id,
            String name,
            String nodeId,
            boolean hasSignal,
            ControlType controlType,
            DataConfidence dataConfidence,
            List<String> incomingRoadIds) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Intersection id must not be blank");
        }
        if (intersections.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate intersection id: " + id);
        }
        if (name == null) {
            throw new IllegalArgumentException("Intersection name must not be null");
        }
        if (nodeId == null || nodeId.isBlank()) {
            throw new IllegalArgumentException("Intersection nodeId must not be blank");
        }
        ControlType effectiveControl = controlType == null ? ControlType.SIGNAL : controlType;
        DataConfidence effectiveConfidence = dataConfidence == null ? DataConfidence.MEDIUM : dataConfidence;
        List<String> incomingCopy = incomingRoadIds == null ? null : List.copyOf(incomingRoadIds);
        intersections.put(id, new IntersectionSpec(
                id, name, nodeId, hasSignal, effectiveControl, effectiveConfidence, incomingCopy));
        return this;
    }

    public RoadNetworkBuilder addIntersection(String id, String name, String nodeId, boolean hasSignal) {
        return addIntersection(id, name, nodeId, hasSignal, ControlType.SIGNAL, DataConfidence.MEDIUM, null);
    }

    public RoadNetworkBuilder addIntersection(Intersection intersection) {
        if (intersection == null) {
            throw new IllegalArgumentException("Intersection must not be null");
        }
        return addIntersection(
                intersection.getId(),
                intersection.getName(),
                intersection.getNodeId(),
                intersection.isHasSignal(),
                intersection.getControlType(),
                intersection.getDataConfidence(),
                intersection.getIncomingRoadIds());
    }

    public RoadNetwork build() {
        String roundaboutNodeId = null;
        double roundaboutStopBuffer = Road.DEFAULT_STOP_LINE_BUFFER_METERS;
        if (roundaboutRing != null && roundaboutRing.getPoints().size() >= 3) {
            IntersectionSpec rInter = intersections.get(roundaboutRing.getIntersectionId());
            if (rInter != null) {
                roundaboutNodeId = rInter.nodeId;
                roundaboutStopBuffer = computeRoundaboutStopBuffer(roundaboutRing.getPoints());
            }
        }

        // Stop-line buffer per incoming road, from junction-box geometry.
        // OSM carriageway endpoints overshoot into (or stop short of) the
        // junction box by 13-70 m, so a fixed 12 m buffer put some stop
        // lines and zebra bands inside the box (Bangla Motor west arm).
        // Scan back from the geometry end until the stop point is clear of
        // every crossing carriageway by zebra length + gap.
        Map<String, List<RoadPoint>> pointsByRoadId = new LinkedHashMap<>();
        for (RoadSpec spec : roads.values()) {
            Node fromNode = nodes.get(spec.fromNodeId);
            Node toNode = nodes.get(spec.toNodeId);
            if (fromNode != null && toNode != null) {
                pointsByRoadId.put(spec.id, spec.shapePoints.size() >= 2
                        ? spec.shapePoints
                        : List.of(
                                new RoadPoint(fromNode.getX(), fromNode.getY(), fromNode.getLat(), fromNode.getLon()),
                                new RoadPoint(toNode.getX(), toNode.getY(), toNode.getLat(), toNode.getLon())));
            }
        }
        Map<String, Double> stopBufferByRoadId = new LinkedHashMap<>();
        for (IntersectionSpec inter : intersections.values()) {
            if (inter.nodeId.equals(roundaboutNodeId)) {
                continue;
            }
            List<RoadSpec> touching = roads.values().stream()
                    .filter(r -> inter.nodeId.equals(r.fromNodeId) || inter.nodeId.equals(r.toNodeId))
                    .toList();
            for (RoadSpec in : touching) {
                if (!inter.nodeId.equals(in.toNodeId)) {
                    continue;
                }
                List<RoadPoint> inPts = pointsByRoadId.get(in.id);
                if (inPts == null || inPts.size() < 2) {
                    continue;
                }
                double[] inDir = directionNear(inPts, true);
                List<RoadSpec> cross = new ArrayList<>();
                for (RoadSpec other : touching) {
                    if (other.id.equals(in.id)) {
                        continue;
                    }
                    List<RoadPoint> otherPts = pointsByRoadId.get(other.id);
                    if (otherPts == null || otherPts.size() < 2) {
                        continue;
                    }
                    double[] otherDir = directionNear(otherPts, inter.nodeId.equals(other.toNodeId));
                    if (Math.abs(inDir[0] * otherDir[0] + inDir[1] * otherDir[1]) < 0.65) {
                        cross.add(other);
                    }
                }
                if (!cross.isEmpty()) {
                    stopBufferByRoadId.put(in.id, computeStopBuffer(inPts, cross, pointsByRoadId));
                }
            }
        }

        List<Road> builtRoads = new ArrayList<>(roads.size());
        for (RoadSpec spec : roads.values()) {
            Node fromNode = nodes.get(spec.fromNodeId);
            if (fromNode == null) {
                throw new IllegalArgumentException(
                        "Road '" + spec.id + "' references missing fromNodeId: " + spec.fromNodeId);
            }
            Node toNode = nodes.get(spec.toNodeId);
            if (toNode == null) {
                throw new IllegalArgumentException(
                        "Road '" + spec.id + "' references missing toNodeId: " + spec.toNodeId);
            }
            if (spec.fromNodeId.equals(spec.toNodeId)) {
                throw new IllegalArgumentException(
                        "Road '" + spec.id + "' cannot start and end at the same node: " + spec.fromNodeId);
            }
            List<RoadPoint> points = spec.shapePoints.size() >= 2
                    ? spec.shapePoints
                    : List.of(
                            new RoadPoint(fromNode.getX(), fromNode.getY(), fromNode.getLat(), fromNode.getLon()),
                            new RoadPoint(toNode.getX(), toNode.getY(), toNode.getLat(), toNode.getLon()));
            double lengthMeters = computePolylineLength(points);
            double stopBuffer = (roundaboutNodeId != null && spec.toNodeId.equals(roundaboutNodeId))
                    ? Math.min(roundaboutStopBuffer, lengthMeters * 0.60)
                    : Math.min(stopBufferByRoadId.getOrDefault(
                            spec.id, Road.DEFAULT_STOP_LINE_BUFFER_METERS), lengthMeters * 0.60);
            builtRoads.add(new Road(
                    spec.id,
                    spec.name,
                    spec.fromNodeId,
                    spec.toNodeId,
                    spec.lanes,
                    lengthMeters,
                    spec.speedLimitKmh,
                    spec.oneWay,
                    spec.assumed,
                    stopBuffer,
                    points));
        }

        List<Intersection> builtIntersections = new ArrayList<>(intersections.size());
        for (IntersectionSpec spec : intersections.values()) {
            if (!nodes.containsKey(spec.nodeId)) {
                throw new IllegalArgumentException(
                        "Intersection '" + spec.id + "' references missing nodeId: " + spec.nodeId);
            }
            List<String> incoming;
            if (spec.incomingRoadIds == null) {
                incoming = builtRoads.stream()
                        .filter(road -> road.getToNodeId().equals(spec.nodeId))
                        .map(Road::getId)
                        .toList();
            } else {
                for (String roadId : spec.incomingRoadIds) {
                    if (!roads.containsKey(roadId)) {
                        throw new IllegalArgumentException(
                                "Intersection '" + spec.id + "' references missing incoming roadId: " + roadId);
                    }
                }
                incoming = spec.incomingRoadIds;
            }
            builtIntersections.add(new Intersection(
                    spec.id,
                    spec.name,
                    spec.nodeId,
                    spec.hasSignal,
                    spec.controlType,
                    spec.dataConfidence,
                    incoming));
        }

        List<Node> builtNodes = List.copyOf(nodes.values());
        List<JunctionPath> junctionPaths = JunctionPathBuilder.build(
                builtNodes, builtRoads, builtIntersections, roundaboutRing);
        return new RoadNetwork(builtNodes, builtRoads, builtIntersections, junctionPaths);
    }

    /** Zebra band (3.6 m) + gap to crossing carriageway edge + margin. */
    private static final double STOP_CLEARANCE_METERS = 5.3;
    private static final double LANE_WIDTH_METERS = 3.05;
    private static final double SHOULDER_METERS = 0.6;

    private static double computeStopBuffer(
            List<RoadPoint> inPts, List<RoadSpec> cross, Map<String, List<RoadPoint>> pointsByRoadId) {
        double length = computePolylineLength(inPts);
        for (double back = 8.0; back <= 45.0; back += 0.5) {
            RoadPoint stop = sampleAt(inPts, length - back);
            double clearance = Double.POSITIVE_INFINITY;
            for (RoadSpec other : cross) {
                double halfWidth = other.lanes * LANE_WIDTH_METERS / 2.0 + SHOULDER_METERS;
                clearance = Math.min(clearance,
                        distanceToPolyline(stop, pointsByRoadId.get(other.id)) - halfWidth);
            }
            if (clearance >= STOP_CLEARANCE_METERS) {
                return back;
            }
        }
        return 45.0;
    }

    private static double[] directionNear(List<RoadPoint> pts, boolean atEnd) {
        RoadPoint a = atEnd ? pts.get(pts.size() - 2) : pts.get(0);
        RoadPoint b = atEnd ? pts.get(pts.size() - 1) : pts.get(1);
        double dx = b.x() - a.x();
        double dy = b.y() - a.y();
        double len = Math.max(1e-6, Math.hypot(dx, dy));
        return new double[] {dx / len, dy / len};
    }

    private static RoadPoint sampleAt(List<RoadPoint> pts, double distAlong) {
        double walked = 0.0;
        for (int i = 0; i < pts.size() - 1; i++) {
            RoadPoint a = pts.get(i);
            RoadPoint b = pts.get(i + 1);
            double seg = Math.hypot(b.x() - a.x(), b.y() - a.y());
            if (walked + seg >= distAlong || i == pts.size() - 2) {
                double t = seg > 1e-6
                        ? Math.max(0.0, Math.min(1.0, (distAlong - walked) / seg)) : 0.0;
                return new RoadPoint(
                        a.x() + (b.x() - a.x()) * t, a.y() + (b.y() - a.y()) * t,
                        a.lat() + (b.lat() - a.lat()) * t, a.lon() + (b.lon() - a.lon()) * t);
            }
            walked += seg;
        }
        return pts.get(pts.size() - 1);
    }

    private static double distanceToPolyline(RoadPoint p, List<RoadPoint> pts) {
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < pts.size() - 1; i++) {
            RoadPoint a = pts.get(i);
            RoadPoint b = pts.get(i + 1);
            double dx = b.x() - a.x();
            double dy = b.y() - a.y();
            double len2 = dx * dx + dy * dy;
            double t = len2 > 1e-9
                    ? Math.max(0.0, Math.min(1.0, ((p.x() - a.x()) * dx + (p.y() - a.y()) * dy) / len2))
                    : 0.0;
            best = Math.min(best, Math.hypot(p.x() - (a.x() + t * dx), p.y() - (a.y() + t * dy)));
        }
        return best;
    }

    private static double computeRoundaboutStopBuffer(List<RoadPoint> pts) {
        double cx = 0.0;
        double cy = 0.0;
        for (RoadPoint p : pts) {
            cx += p.x();
            cy += p.y();
        }
        cx /= pts.size();
        cy /= pts.size();
        double rSum = 0.0;
        for (RoadPoint p : pts) {
            rSum += Math.hypot(p.x() - cx, p.y() - cy);
        }
        return (rSum / pts.size()) + 1.5;
    }

    private static double computePolylineLength(List<RoadPoint> points) {
        double total = 0.0;
        for (int i = 0; i < points.size() - 1; i++) {
            RoadPoint a = points.get(i);
            RoadPoint b = points.get(i + 1);
            total += Math.hypot(b.x() - a.x(), b.y() - a.y());
        }
        return total;
    }

    private record RoadSpec(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            int speedLimitKmh,
            boolean oneWay,
            boolean assumed,
            List<RoadPoint> shapePoints) {
    }

    private record IntersectionSpec(
            String id,
            String name,
            String nodeId,
            boolean hasSignal,
            ControlType controlType,
            DataConfidence dataConfidence,
            List<String> incomingRoadIds) {
    }
}
