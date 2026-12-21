package edu.uiu.aoop.traffic.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds visual-only smooth centreline paths across junctions for rendering vehicles
 * without modifying the underlying simulation graph or physics.
 */
public final class JunctionPathBuilder {

    public static final double DEFAULT_WINDOW_HALF_METERS = 15.0;

    private JunctionPathBuilder() {}

    public record SampledPoint(RoadPoint pt, double dx, double dy) {}

    public static List<JunctionPath> build(
            List<Node> nodes,
            List<Road> roads,
            List<Intersection> intersections,
            RoundaboutRing ring) {
        if (nodes == null || roads == null || intersections == null) {
            return List.of();
        }
        Map<String, Node> nodesById = new LinkedHashMap<>();
        for (Node n : nodes) {
            nodesById.put(n.getId(), n);
        }
        Map<String, List<Road>> toNode = new LinkedHashMap<>();
        Map<String, List<Road>> fromNode = new LinkedHashMap<>();
        for (Road r : roads) {
            toNode.computeIfAbsent(r.getToNodeId(), k -> new ArrayList<>()).add(r);
            fromNode.computeIfAbsent(r.getFromNodeId(), k -> new ArrayList<>()).add(r);
        }

        List<JunctionPath> result = new ArrayList<>();
        for (Intersection inter : intersections) {
            boolean isRoundabout = ring != null && inter.getId().equals(ring.getIntersectionId());
            List<Road> incoming = toNode.getOrDefault(inter.getNodeId(), List.of());
            List<Road> outgoing = fromNode.getOrDefault(inter.getNodeId(), List.of());
            for (Road inRoad : incoming) {
                for (Road outRoad : outgoing) {
                    if (inRoad.getId().equals(outRoad.getId())) {
                        continue;
                    }
                    boolean sameOppositeArm = inRoad.getFromNodeId().equals(outRoad.getToNodeId());
                    if (sameOppositeArm && !isRoundabout) {
                        continue;
                    }
                    double aIn = Math.max(
                            2.0,
                            Math.min(
                                    inRoad.getStopLineBufferMeters() - 4.0,
                                    inRoad.getLengthMeters() / 3.0));
                    SampledPoint inEnd = sampleRoadAt(inRoad, inRoad.getLengthMeters(), nodesById);
                    SampledPoint outStart = sampleRoadAt(outRoad, 0.0, nodesById);
                    double gap = Math.hypot(outStart.pt().x() - inEnd.pt().x(), outStart.pt().y() - inEnd.pt().y());
                    double ringExtra = isRoundabout && ring != null ? ring.getLengthMeters() * 0.75 : 0.0;
                    double baseOut = Math.max(2.0, Math.min(aIn, outRoad.getLengthMeters() / 3.0));
                    if (isRoundabout) {
                        baseOut = Math.max(baseOut, Math.min(outRoad.getLengthMeters() * 0.4, 32.0));
                    } else {
                        double projOut = projectDistAlong(outRoad, inEnd.pt(), nodesById);
                        if (projOut > baseOut && projOut + 15.0 < outRoad.getLengthMeters() * 0.65) {
                            baseOut = projOut + 15.0;
                        }
                    }
                    double bOut = Math.max(
                            baseOut,
                            Math.min(outRoad.getLengthMeters() * 0.85, aIn + gap * 0.9 + ringExtra));
                    SampledPoint start = sampleRoadAt(inRoad, inRoad.getLengthMeters() - aIn, nodesById);
                    SampledPoint end = sampleRoadAt(outRoad, baseOut, nodesById);

                    List<RoadPoint> pts;
                    if (isRoundabout) {
                        pts = new ArrayList<>(buildRoundaboutArc(start, end, ring));
                    } else {
                        pts = new ArrayList<>(buildBezierCurve(start, end));
                    }
                    if (bOut > baseOut + 1e-3) {
                        int segs = Math.max(2, (int) Math.ceil((bOut - baseOut) / 3.0));
                        for (int k = 1; k <= segs; k++) {
                            double d = baseOut + (bOut - baseOut) * k / segs;
                            pts.add(sampleRoadAt(outRoad, d, nodesById).pt());
                        }
                    }
                    // Arc-length honesty: the glide maps longitudinal window
                    // distance onto path arc length, so the window must be
                    // about as long as the path. Roundabout arcs are far
                    // longer than the old window, which multiplied render
                    // speed and yaw rate (buses appeared to slide/rotate
                    // diagonally). Extend both windows along their roads --
                    // prepending/appending true road-centreline samples --
                    // until window ~= path length.
                    double len = computePolylineLength(pts);
                    // Extension samples also add path length, so extend by
                    // more than the raw deficit to bring the ratio near 1.
                    double deficit = (len - (aIn + bOut)) * 0.5;
                    if (deficit > 1.0) {
                        double maxEntry = Math.max(aIn, inRoad.getLengthMeters() * 0.65);
                        double maxExit = Math.max(bOut, outRoad.getLengthMeters() * 0.92);
                        double extendEntry = Math.min(deficit * 0.45, maxEntry - aIn);
                        double extendExit = Math.min(deficit - extendEntry, maxExit - bOut);
                        extendEntry = Math.min(deficit - extendExit, maxEntry - aIn);
                        if (extendEntry > 1.0) {
                            List<RoadPoint> head = new ArrayList<>();
                            int segs = Math.max(2, (int) Math.ceil(extendEntry / 3.0));
                            for (int k = 0; k < segs; k++) {
                                double d = inRoad.getLengthMeters() - (aIn + extendEntry)
                                        + extendEntry * k / segs;
                                head.add(sampleRoadAt(inRoad, d, nodesById).pt());
                            }
                            head.addAll(pts);
                            pts = head;
                            aIn += extendEntry;
                        }
                        if (extendExit > 1.0) {
                            int segs = Math.max(2, (int) Math.ceil(extendExit / 3.0));
                            for (int k = 1; k <= segs; k++) {
                                double d = bOut + extendExit * k / segs;
                                pts.add(sampleRoadAt(outRoad, d, nodesById).pt());
                            }
                            bOut += extendExit;
                        }
                        len = computePolylineLength(pts);
                    }
                    String id = "JP_" + inter.getId() + "_" + inRoad.getId() + "_" + outRoad.getId();
                    result.add(new JunctionPath(id, inRoad.getId(), outRoad.getId(), List.copyOf(pts), len, aIn, bOut));
                }
            }
        }
        return List.copyOf(result);
    }

    public static SampledPoint sampleRoadAt(Road road, double distAlong, Map<String, Node> nodesById) {
        List<RoadPoint> pts = road.getShapePoints();
        if (pts.size() < 2) {
            Node from = nodesById.get(road.getFromNodeId());
            Node to = nodesById.get(road.getToNodeId());
            if (from != null && to != null) {
                pts = List.of(
                        new RoadPoint(from.getX(), from.getY(), from.getLat(), from.getLon()),
                        new RoadPoint(to.getX(), to.getY(), to.getLat(), to.getLon()));
            }
        }
        return samplePolylineAt(pts, road.getLengthMeters(), distAlong);
    }

    public static SampledPoint samplePolylineAt(List<RoadPoint> pts, double totalLen, double distAlong) {
        if (pts == null || pts.isEmpty()) {
            return new SampledPoint(new RoadPoint(0, 0, 0, 0), 1, 0);
        }
        if (pts.size() < 2) {
            return new SampledPoint(pts.get(0), 1, 0);
        }
        double target = Math.max(0.0, Math.min(totalLen, distAlong));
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
        double x = a.x() + dx * ratio;
        double y = a.y() + dy * ratio;
        double lat = a.lat() + (b.lat() - a.lat()) * ratio;
        double lon = a.lon() + (b.lon() - a.lon()) * ratio;
        return new SampledPoint(new RoadPoint(x, y, lat, lon), dx / len, dy / len);
    }

    private static List<RoadPoint> buildStraightLine(RoadPoint start, RoadPoint end) {
        int steps = 64;
        List<RoadPoint> out = new ArrayList<>(steps + 1);
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            out.add(new RoadPoint(
                    start.x() + (end.x() - start.x()) * t,
                    start.y() + (end.y() - start.y()) * t,
                    start.lat() + (end.lat() - start.lat()) * t,
                    start.lon() + (end.lon() - start.lon()) * t));
        }
        return out;
    }

    private static List<RoadPoint> buildBezierCurve(SampledPoint start, SampledPoint end) {
        double chord = Math.hypot(end.pt.x() - start.pt.x(), end.pt.y() - start.pt.y());
        double handle = Math.max(3.0, chord * 0.35);
        double c1x = start.pt.x() + start.dx * handle;
        double c1y = start.pt.y() + start.dy * handle;
        double c2x = end.pt.x() - end.dx * handle;
        double c2y = end.pt.y() - end.dy * handle;

        int steps = 64;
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
            return buildBezierCurve(startSample, endSample);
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
        RoadPoint sPt = ringPts.get(startIdx);
        if ((sPt.x() - start.x()) * startSample.dx() + (sPt.y() - start.y()) * startSample.dy() < 0.0) {
            startIdx = Math.floorMod(startIdx + stepDir, n);
        }
        RoadPoint ePt = ringPts.get(endIdx);
        if ((ePt.x() - end.x()) * endSample.dx() + (ePt.y() - end.y()) * endSample.dy() > 0.0) {
            endIdx = Math.floorMod(endIdx - stepDir, n);
        }
        List<RoadPoint> ringArc = new ArrayList<>();
        List<Integer> ringIndices = new ArrayList<>();
        int idx = startIdx;
        for (int k = 0; k < n; k++) {
            RoadPoint rp = ringPts.get(idx);
            double dStart = Math.hypot(rp.x() - start.x(), rp.y() - start.y());
            double dEnd = Math.hypot(rp.x() - end.x(), rp.y() - end.y());
            if (dStart > 6.0 && dEnd > 6.0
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

        List<RoadPoint> out = new ArrayList<>(buildBezierCurve(startSample, ringEntrySample));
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

    private static double projectDistAlong(Road road, RoadPoint pt, Map<String, Node> nodesById) {
        List<RoadPoint> pts = road.getShapePoints();
        if (pts.size() < 2) {
            Node from = nodesById.get(road.getFromNodeId());
            Node to = nodesById.get(road.getToNodeId());
            if (from == null || to == null) {
                return 0.0;
            }
            pts = List.of(
                    new RoadPoint(from.getX(), from.getY(), from.getLat(), from.getLon()),
                    new RoadPoint(to.getX(), to.getY(), to.getLat(), to.getLon()));
        }
        double bestD = Double.POSITIVE_INFINITY;
        double bestS = 0.0;
        double walked = 0.0;
        for (int i = 0; i < pts.size() - 1; i++) {
            RoadPoint a = pts.get(i);
            RoadPoint b = pts.get(i + 1);
            double dx = b.x() - a.x();
            double dy = b.y() - a.y();
            double segLen = Math.hypot(dx, dy);
            if (segLen > 1e-6) {
                double t = Math.max(0.0, Math.min(1.0, ((pt.x() - a.x()) * dx + (pt.y() - a.y()) * dy) / (segLen * segLen)));
                double d = Math.hypot(pt.x() - (a.x() + t * dx), pt.y() - (a.y() + t * dy));
                if (d < bestD) {
                    bestD = d;
                    bestS = walked + t * segLen;
                }
            }
            walked += segLen;
        }
        return bestS;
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
}
