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

        List<JunctionConnector> builtConnectors = buildConnectors(builtRoads, builtIntersections, roundaboutRing);
        return new RoadNetwork(
                List.copyOf(nodes.values()),
                builtRoads,
                builtIntersections,
                builtConnectors,
                roundaboutRing);
    }

    private static List<JunctionConnector> buildConnectors(
            List<Road> roads,
            List<Intersection> intersections,
            RoundaboutRing ring) {
        List<JunctionConnector> result = new ArrayList<>();
        Map<String, Road> byId = new LinkedHashMap<>();
        Map<String, List<Road>> fromNode = new LinkedHashMap<>();
        for (Road r : roads) {
            byId.put(r.getId(), r);
            fromNode.computeIfAbsent(r.getFromNodeId(), k -> new ArrayList<>()).add(r);
        }
        for (Intersection inter : intersections) {
            boolean isRoundabout = ring != null && inter.getId().equals(ring.getIntersectionId());
            List<Road> outgoing = fromNode.getOrDefault(inter.getNodeId(), List.of());
            for (String inId : inter.getIncomingRoadIds()) {
                Road inRoad = byId.get(inId);
                if (inRoad == null) {
                    continue;
                }
                for (Road outRoad : outgoing) {
                    if (inRoad.getId().equals(outRoad.getId())) {
                        continue;
                    }
                    boolean sameOppositeArm = inRoad.getFromNodeId().equals(outRoad.getToNodeId());
                    double inSetback = Math.min(isRoundabout ? 24.0 : 14.0, inRoad.getLengthMeters() * 0.35);
                    double outSetback = Math.min(isRoundabout ? 24.0 : 14.0, outRoad.getLengthMeters() * 0.35);
                    SampledPoint start = sampleRoad(inRoad, Math.max(0.0, inRoad.getLengthMeters() - inSetback));
                    SampledPoint end = sampleRoad(outRoad, Math.min(outRoad.getLengthMeters(), outSetback));

                    double turnAngle = normalizeAngle(Math.atan2(end.dy, end.dx) - Math.atan2(start.dy, start.dx));
                    JunctionConnector.Movement movement;
                    if (sameOppositeArm || Math.abs(turnAngle) > 2.45) {
                        movement = JunctionConnector.Movement.U_TURN;
                    } else if (Math.abs(turnAngle) < 0.48) {
                        movement = JunctionConnector.Movement.THROUGH;
                    } else if (turnAngle > 0) {
                        movement = JunctionConnector.Movement.LEFT;
                    } else {
                        movement = JunctionConnector.Movement.RIGHT;
                    }

                    // U-turns are only allowed at Karwan Bazar roundabout (I2), not at signalized medians
                    if (movement == JunctionConnector.Movement.U_TURN && !isRoundabout) {
                        continue;
                    }

                    List<RoadPoint> curve = isRoundabout
                            ? buildRoundaboutArc(start, end, ring)
                            : buildBezierCurve(start, end);
                    double len = Math.max(4.0, computePolylineLength(curve));
                    int lanes = Math.max(1, Math.min(inRoad.getLanes(), outRoad.getLanes()));
                    int minLimit = Math.min(inRoad.getSpeedLimitKmh(), outRoad.getSpeedLimitKmh());
                    int speedLimitKmh;
                    if (movement == JunctionConnector.Movement.THROUGH) {
                        speedLimitKmh = Math.min(30, minLimit);
                    } else {
                        double rEff = len / Math.max(0.35, Math.abs(turnAngle));
                        double vMps = Math.sqrt(0.25 * 9.81 * rEff);
                        speedLimitKmh = Math.max(12, Math.min(16, (int) Math.round(vMps * 3.6)));
                    }

                    String cid = "C_" + inter.getId() + "_" + inRoad.getId() + "_" + outRoad.getId();
                    result.add(new JunctionConnector(
                            cid,
                            inRoad.getId(),
                            outRoad.getId(),
                            inter.getId(),
                            movement,
                            inSetback,
                            outSetback,
                            len,
                            lanes,
                            speedLimitKmh,
                            curve));
                }
            }
        }
        return result;
    }

    private record SampledPoint(RoadPoint pt, double dx, double dy) {}

    private static SampledPoint sampleRoad(Road road, double distAlong) {
        List<RoadPoint> pts = road.getShapePoints();
        if (pts.size() < 2) {
            return new SampledPoint(new RoadPoint(0, 0, 0, 0), 1, 0);
        }
        double target = Math.max(0.0, Math.min(road.getLengthMeters(), distAlong));
        double walked = 0.0;
        int segIdx = Math.max(0, pts.size() - 2);
        double ratio = 1.0;
        for (int i = 0; i < pts.size() - 1; i++) {
            RoadPoint a = pts.get(i);
            RoadPoint b = pts.get(i + 1);
            double segLen = Math.hypot(b.x() - a.x(), b.y() - a.y());
            if (walked + segLen >= target || i == pts.size() - 2) {
                segIdx = i;
                ratio = segLen > 1e-6 ? Math.max(0.0, Math.min(1.0, (target - walked) / segLen)) : 0.0;
                break;
            }
            walked += segLen;
        }
        RoadPoint a = pts.get(segIdx);
        RoadPoint b = pts.get(segIdx + 1);
        double dx = b.x() - a.x();
        double dy = b.y() - a.y();
        double len = Math.max(1e-6, Math.hypot(dx, dy));
        double curUx = dx / len;
        double curUy = dy / len;
        double tx1 = curUx;
        double ty1 = curUy;
        if (segIdx > 0) {
            double px = a.x() - pts.get(segIdx - 1).x();
            double py = a.y() - pts.get(segIdx - 1).y();
            double plen = Math.hypot(px, py);
            if (plen > 1e-6) {
                double sx = px / plen + curUx;
                double sy = py / plen + curUy;
                double slen = Math.hypot(sx, sy);
                if (slen > 1e-6) {
                    tx1 = sx / slen;
                    ty1 = sy / slen;
                }
            }
        }
        double tx2 = curUx;
        double ty2 = curUy;
        if (segIdx + 2 < pts.size()) {
            double nx2 = pts.get(segIdx + 2).x() - b.x();
            double ny2 = pts.get(segIdx + 2).y() - b.y();
            double nlen = Math.hypot(nx2, ny2);
            if (nlen > 1e-6) {
                double sx = curUx + nx2 / nlen;
                double sy = curUy + ny2 / nlen;
                double slen = Math.hypot(sx, sy);
                if (slen > 1e-6) {
                    tx2 = sx / slen;
                    ty2 = sy / slen;
                }
            }
        }
        double tx = tx1 * (1.0 - ratio) + tx2 * ratio;
        double ty = ty1 * (1.0 - ratio) + ty2 * ratio;
        double tlen = Math.hypot(tx, ty);
        if (tlen > 1e-6) {
            tx /= tlen;
            ty /= tlen;
        } else {
            tx = curUx;
            ty = curUy;
        }
        double x = a.x() + dx * ratio;
        double y = a.y() + dy * ratio;
        double lat = a.lat() + (b.lat() - a.lat()) * ratio;
        double lon = a.lon() + (b.lon() - a.lon()) * ratio;
        return new SampledPoint(new RoadPoint(x, y, lat, lon), tx, ty);
    }

    private static List<RoadPoint> buildBezierCurve(SampledPoint start, SampledPoint end) {
        double chord = Math.hypot(end.pt.x() - start.pt.x(), end.pt.y() - start.pt.y());
        double handle = Math.max(4.0, chord * 0.55);
        double c1x = start.pt.x() + start.dx * handle;
        double c1y = start.pt.y() + start.dy * handle;
        double c2x = end.pt.x() - end.dx * handle;
        double c2y = end.pt.y() - end.dy * handle;

        int steps = 16;
        List<RoadPoint> out = new ArrayList<>(steps + 1);
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double u = 1.0 - t;
            double b0 = u * u * u;
            double b1 = 3 * u * u * t;
            double b2 = 3 * u * t * t;
            double b3 = t * t * t;
            double x = b0 * start.pt.x() + b1 * c1x + b2 * c2x + b3 * end.pt.x();
            double y = b0 * start.pt.y() + b1 * c1y + b2 * c2y + b3 * end.pt.y();
            double lat = start.pt.lat() + (end.pt.lat() - start.pt.lat()) * t;
            double lon = start.pt.lon() + (end.pt.lon() - start.pt.lon()) * t;
            out.add(new RoadPoint(x, y, lat, lon));
        }
        return out;
    }

    private static List<RoadPoint> buildRoundaboutArc(SampledPoint startSample, SampledPoint endSample, RoundaboutRing ring) {
        RoadPoint start = startSample.pt();
        RoadPoint end = endSample.pt();
        List<RoadPoint> ringPts = ring.getPoints();
        int n = ringPts.size() > 1 && Math.hypot(
                ringPts.get(0).x() - ringPts.get(ringPts.size() - 1).x(),
                ringPts.get(0).y() - ringPts.get(ringPts.size() - 1).y()) < 1.0
                ? ringPts.size() - 1
                : ringPts.size();
        if (n < 3) {
            return List.of(start, end);
        }
        double area = 0.0;
        for (int i = 0; i < n; i++) {
            RoadPoint a = ringPts.get(i);
            RoadPoint b = ringPts.get((i + 1) % n);
            area += (a.x() * b.y() - b.x() * a.y());
        }
        int stepDir = area < 0 ? 1 : -1;

        int startIdx = nearestIdx(ringPts, n, start);
        int endIdx = nearestIdx(ringPts, n, end);
        List<RoadPoint> out = new ArrayList<>();
        out.add(start);
        // Tangent-align entry segment with incoming road
        out.add(new RoadPoint(start.x() + startSample.dx() * 4.0, start.y() + startSample.dy() * 4.0, start.lat(), start.lon()));
        int idx = startIdx;
        for (int k = 0; k < n; k++) {
            RoadPoint rp = ringPts.get(idx);
            double dStart = Math.hypot(rp.x() - start.x(), rp.y() - start.y());
            double dEnd = Math.hypot(rp.x() - end.x(), rp.y() - end.y());
            if (dStart > 10.0 && dEnd > 10.0
                    && Math.hypot(rp.x() - out.get(out.size() - 1).x(), rp.y() - out.get(out.size() - 1).y()) > 1.5) {
                out.add(rp);
            }
            if (idx == endIdx) {
                break;
            }
            idx = Math.floorMod(idx + stepDir, n);
        }
        // Tangent-align exit segment with outgoing road
        out.add(new RoadPoint(end.x() - endSample.dx() * 4.0, end.y() - endSample.dy() * 4.0, end.lat(), end.lon()));
        out.add(end);
        return out;
    }

    private static int nearestIdx(List<RoadPoint> pts, int n, RoadPoint target) {
        int best = 0;
        double bestD = Double.POSITIVE_INFINITY;
        for (int i = 0; i < n; i++) {
            double d = Math.hypot(pts.get(i).x() - target.x(), pts.get(i).y() - target.y());
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    private static double normalizeAngle(double a) {
        while (a > Math.PI) {
            a -= 2.0 * Math.PI;
        }
        while (a < -Math.PI) {
            a += 2.0 * Math.PI;
        }
        return a;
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
