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

        // Separate shared-centerline two-way opposing arms onto left-hand carriageways (Bangladesh LHT)
        builtRoads = separateSharedTwoWayCarriageways(builtRoads);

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

    private static List<Road> separateSharedTwoWayCarriageways(List<Road> roads) {
        List<Road> out = new ArrayList<>(roads);
        for (int i = 0; i < out.size(); i++) {
            Road a = out.get(i);
            for (int j = i + 1; j < out.size(); j++) {
                Road b = out.get(j);
                if (!a.getFromNodeId().equals(b.getToNodeId()) || !a.getToNodeId().equals(b.getFromNodeId())) {
                    continue;
                }
                List<RoadPoint> pa = a.getShapePoints();
                List<RoadPoint> pb = b.getShapePoints();
                if (pa.size() < 2 || pb.size() < 2) {
                    continue;
                }
                double axMid = 0.5 * (pa.get(0).x() + pa.get(pa.size() - 1).x());
                double ayMid = 0.5 * (pa.get(0).y() + pa.get(pa.size() - 1).y());
                double bxMid = 0.5 * (pb.get(0).x() + pb.get(pb.size() - 1).x());
                double byMid = 0.5 * (pb.get(0).y() + pb.get(pb.size() - 1).y());
                if (Math.hypot(axMid - bxMid, ayMid - byMid) > 3.5) {
                    continue;
                }
                double offsetA = a.getLanes() * 1.5 + 0.85;
                double offsetB = b.getLanes() * 1.5 + 0.85;
                List<RoadPoint> shiftedA = offsetPointsLeft(pa, offsetA);
                List<RoadPoint> shiftedB = offsetPointsLeft(pb, offsetB);
                out.set(i, new Road(a.getId(), a.getName(), a.getFromNodeId(), a.getToNodeId(),
                        a.getLanes(), computePolylineLength(shiftedA), a.getSpeedLimitKmh(),
                        a.isOneWay(), a.isAssumed(), a.isConnector(), shiftedA));
                out.set(j, new Road(b.getId(), b.getName(), b.getFromNodeId(), b.getToNodeId(),
                        b.getLanes(), computePolylineLength(shiftedB), b.getSpeedLimitKmh(),
                        b.isOneWay(), b.isAssumed(), b.isConnector(), shiftedB));
            }
        }
        return out;
    }

    private static List<RoadPoint> offsetPointsLeft(List<RoadPoint> pts, double leftMeters) {
        List<RoadPoint> out = new ArrayList<>(pts.size());
        double earthR = 6_371_000.0;
        for (int i = 0; i < pts.size(); i++) {
            RoadPoint p = pts.get(i);
            double dx = i < pts.size() - 1 ? pts.get(i + 1).x() - p.x() : p.x() - pts.get(i - 1).x();
            double dy = i < pts.size() - 1 ? pts.get(i + 1).y() - p.y() : p.y() - pts.get(i - 1).y();
            double len = Math.max(1e-6, Math.hypot(dx, dy));
            // Left normal in (+x East, +y South) coordinates is (ty, -tx)
            double lx = (dy / len) * leftMeters;
            double ly = (-dx / len) * leftMeters;
            double dLat = -Math.toDegrees(ly / earthR);
            double cosLat = Math.max(0.1, Math.cos(Math.toRadians(p.lat())));
            double dLon = Math.toDegrees(lx / (earthR * cosLat));
            out.add(new RoadPoint(p.x() + lx, p.y() + ly, p.lat() + dLat, p.lon() + dLon));
        }
        return out;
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
            if (isRoundabout) {
                buildRoundaboutConnectors(inter, byId, outgoing, ring, result);
                continue;
            }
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
                    double inSetback = Math.min(isRoundabout ? 36.0 : 22.0, inRoad.getLengthMeters() * 0.35);
                    double outSetback = Math.min(isRoundabout ? 36.0 : 22.0, outRoad.getLengthMeters() * 0.35);
                    SampledPoint start = sampleRoad(inRoad, Math.max(0.0, inRoad.getLengthMeters() - inSetback));
                    SampledPoint end = sampleRoad(outRoad, Math.min(outRoad.getLengthMeters(), outSetback));

                    double turnAngle = normalizeAngle(Math.atan2(end.dy, end.dx) - Math.atan2(start.dy, start.dx));
                    JunctionConnector.Movement movement;
                    // In (+x East, +y South) coordinates, negative turnAngle is LEFT and positive turnAngle is RIGHT
                    if (sameOppositeArm || Math.abs(turnAngle) > 2.45) {
                        movement = JunctionConnector.Movement.U_TURN;
                    } else if (Math.abs(turnAngle) < 0.48) {
                        movement = JunctionConnector.Movement.THROUGH;
                    } else if (turnAngle < 0) {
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
                        speedLimitKmh = isRoundabout ? Math.min(35, minLimit) : minLimit;
                    } else {
                        double rEff = len / Math.max(0.35, Math.abs(turnAngle));
                        double vMps = Math.sqrt(0.32 * 9.81 * rEff);
                        speedLimitKmh = Math.max(16, Math.min(22, (int) Math.round(vMps * 3.6)));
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

    private static void buildRoundaboutConnectors(
            Intersection inter,
            Map<String, Road> byId,
            List<Road> outgoing,
            RoundaboutRing ring,
            List<JunctionConnector> result) {
        List<RoadPoint> cwPts = toClockwiseClosedRing(ring.getPoints());
        int n = Math.max(1, cwPts.size() - 1);
        double[] cumDist = new double[cwPts.size()];
        for (int i = 1; i < cwPts.size(); i++) {
            cumDist[i] = cumDist[i - 1] + Math.hypot(cwPts.get(i).x() - cwPts.get(i - 1).x(), cwPts.get(i).y() - cwPts.get(i - 1).y());
        }
        double ringLen = Math.max(1.0, cumDist[cwPts.size() - 1]);

        for (String inId : inter.getIncomingRoadIds()) {
            Road inRoad = byId.get(inId);
            if (inRoad == null) {
                continue;
            }
            double inSetback = Math.min(28.0, inRoad.getLengthMeters() * 0.35);
            SampledPoint start = sampleRoad(inRoad, Math.max(0.0, inRoad.getLengthMeters() - inSetback));
            int idx = nearestIdx(cwPts, n, start.pt());
            RoadPoint rp = cwPts.get(idx);
            if ((rp.x() - start.pt().x()) * start.dx() + (rp.y() - start.pt().y()) * start.dy() < 4.0) {
                idx = (idx + 1) % n;
            }
            int nextIdx = (idx + 1) % n;
            double tx = cwPts.get(nextIdx).x() - cwPts.get(idx).x();
            double ty = cwPts.get(nextIdx).y() - cwPts.get(idx).y();
            double tlen = Math.max(1e-6, Math.hypot(tx, ty));
            SampledPoint ringSample = new SampledPoint(cwPts.get(idx), tx / tlen, ty / tlen);
            List<RoadPoint> curve = buildBezierCurve(start, ringSample);
            double len = Math.max(4.0, computePolylineLength(curve));
            double mergePos = cumDist[idx] % ringLen;
            int lanes = Math.max(1, Math.min(inRoad.getLanes(), ring.getLanes()));
            result.add(new JunctionConnector(
                    "C_I2_MERGE_" + inRoad.getId(),
                    inRoad.getId(),
                    "R_I2_RING",
                    inter.getId(),
                    JunctionConnector.Movement.LEFT,
                    inSetback,
                    mergePos,
                    len,
                    lanes,
                    25,
                    curve));
        }

        for (Road outRoad : outgoing) {
            double outSetback = Math.min(28.0, outRoad.getLengthMeters() * 0.35);
            SampledPoint end = sampleRoad(outRoad, Math.min(outRoad.getLengthMeters(), outSetback));
            int idx = nearestIdx(cwPts, n, end.pt());
            RoadPoint rp = cwPts.get(idx);
            if ((end.pt().x() - rp.x()) * end.dx() + (end.pt().y() - rp.y()) * end.dy() < 4.0) {
                idx = Math.floorMod(idx - 1, n);
            }
            int prevIdx = Math.floorMod(idx - 1, n);
            double tx = cwPts.get(idx).x() - cwPts.get(prevIdx).x();
            double ty = cwPts.get(idx).y() - cwPts.get(prevIdx).y();
            double tlen = Math.max(1e-6, Math.hypot(tx, ty));
            SampledPoint ringSample = new SampledPoint(cwPts.get(idx), tx / tlen, ty / tlen);
            List<RoadPoint> curve = buildBezierCurve(ringSample, end);
            double len = Math.max(4.0, computePolylineLength(curve));
            double divPos = cumDist[idx] % ringLen;
            int lanes = Math.max(1, Math.min(outRoad.getLanes(), ring.getLanes()));
            result.add(new JunctionConnector(
                    "C_I2_DIV_" + outRoad.getId(),
                    "R_I2_RING",
                    outRoad.getId(),
                    inter.getId(),
                    JunctionConnector.Movement.LEFT,
                    divPos,
                    outSetback,
                    len,
                    lanes,
                    25,
                    curve));
        }
    }

    public static List<RoadPoint> toClockwiseClosedRing(List<RoadPoint> pts) {
        if (pts == null || pts.size() < 3) {
            return pts == null ? List.of() : pts;
        }
        int n = Math.hypot(pts.get(0).x() - pts.get(pts.size() - 1).x(),
                pts.get(0).y() - pts.get(pts.size() - 1).y()) < 1.0
                ? pts.size() - 1
                : pts.size();
        double area = 0.0;
        for (int i = 0; i < n; i++) {
            RoadPoint a = pts.get(i);
            RoadPoint b = pts.get((i + 1) % n);
            area += (a.x() * b.y() - b.x() * a.y());
        }
        List<RoadPoint> cw = new ArrayList<>(n + 1);
        if (area >= 0.0) {
            for (int i = 0; i < n; i++) {
                cw.add(pts.get(i));
            }
        } else {
            for (int i = n - 1; i >= 0; i--) {
                cw.add(pts.get(i));
            }
        }
        cw.add(cw.get(0));
        return List.copyOf(cw);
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
        double handle = Math.max(3.0, chord * 0.35);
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
        int stepDir = area > 0 ? 1 : -1; // Clockwise in (+x East, +y South) coordinates (Bangladesh LHT)

        int startIdx = nearestIdx(ringPts, n, start);
        int endIdx = nearestIdx(ringPts, n, end);
        // Advance startIdx if it lies behind the entry point along the entry tangent
        RoadPoint sPt = ringPts.get(startIdx);
        if ((sPt.x() - start.x()) * startSample.dx() + (sPt.y() - start.y()) * startSample.dy() < 0.0) {
            startIdx = (startIdx + stepDir + n) % n;
        }
        // Step endIdx back if it lies ahead of the exit point along the exit tangent
        RoadPoint ePt = ringPts.get(endIdx);
        if ((ePt.x() - end.x()) * endSample.dx() + (ePt.y() - end.y()) * endSample.dy() > 0.0) {
            endIdx = (endIdx - stepDir + n) % n;
        }
        List<RoadPoint> ringArc = new ArrayList<>();
        List<Integer> ringIndices = new ArrayList<>();
        int idx = startIdx;
        for (int k = 0; k < n; k++) {
            RoadPoint rp = ringPts.get(idx);
            double dStart = Math.hypot(rp.x() - start.x(), rp.y() - start.y());
            double dEnd = Math.hypot(rp.x() - end.x(), rp.y() - end.y());
            if (dStart > 16.0 && dEnd > 16.0
                    && (ringArc.isEmpty() || Math.hypot(rp.x() - ringArc.get(ringArc.size() - 1).x(), rp.y() - ringArc.get(ringArc.size() - 1).y()) > 1.5)) {
                ringArc.add(rp);
                ringIndices.add(idx);
            }
            if (idx == endIdx) {
                break;
            }
            idx = Math.floorMod(idx + stepDir, n);
        }
        if (ringArc.isEmpty()) {
            return buildBezierCurve(startSample, endSample);
        }
        int firstRingIdx = ringIndices.get(0);
        int firstNextIdx = Math.floorMod(firstRingIdx + stepDir, n);
        double edx = ringPts.get(firstNextIdx).x() - ringArc.get(0).x();
        double edy = ringPts.get(firstNextIdx).y() - ringArc.get(0).y();
        double elen = Math.max(1e-6, Math.hypot(edx, edy));
        SampledPoint ringEntrySample = new SampledPoint(ringArc.get(0), edx / elen, edy / elen);

        int lastRingIdx = ringIndices.get(ringIndices.size() - 1);
        int lastPrevIdx = Math.floorMod(lastRingIdx - stepDir, n);
        double xdx = ringArc.get(ringArc.size() - 1).x() - ringPts.get(lastPrevIdx).x();
        double xdy = ringArc.get(ringArc.size() - 1).y() - ringPts.get(lastPrevIdx).y();
        double xlen = Math.max(1e-6, Math.hypot(xdx, xdy));
        SampledPoint ringExitSample = new SampledPoint(ringArc.get(ringArc.size() - 1), xdx / xlen, xdy / xlen);

        List<RoadPoint> out = new ArrayList<>();
        List<RoadPoint> entryBezier = buildBezierCurve(startSample, ringEntrySample);
        out.addAll(entryBezier);
        for (int i = 1; i < ringArc.size() - 1; i++) {
            out.add(ringArc.get(i));
        }
        List<RoadPoint> exitBezier = buildBezierCurve(ringExitSample, endSample);
        if (ringArc.size() > 1) {
            out.addAll(exitBezier);
        } else {
            for (int i = 1; i < exitBezier.size(); i++) {
                out.add(exitBezier.get(i));
            }
        }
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
