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
        roads.put(id, new RoadSpec(id, name, fromNodeId, toNodeId, lanes, speedLimitKmh, oneWay, assumed));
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
            double lengthMeters = Math.hypot(toNode.getX() - fromNode.getX(), toNode.getY() - fromNode.getY());
            builtRoads.add(new Road(
                    spec.id,
                    spec.name,
                    spec.fromNodeId,
                    spec.toNodeId,
                    spec.lanes,
                    lengthMeters,
                    spec.speedLimitKmh,
                    spec.oneWay,
                    spec.assumed));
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

        return new RoadNetwork(List.copyOf(nodes.values()), builtRoads, builtIntersections);
    }

    private record RoadSpec(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            int speedLimitKmh,
            boolean oneWay,
            boolean assumed) {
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
