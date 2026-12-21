package edu.uiu.aoop.traffic.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Immutable container for the road network graph providing node, road, and adjacency lookups. */
public final class RoadNetwork {

    private final List<Node> nodes;
    private final List<Road> roads;
    private final List<Intersection> intersections;
    private final List<JunctionPath> junctionPaths;
    private final Map<String, Node> nodesById;
    private final Map<String, Road> roadsById;
    private final Map<String, JunctionPath> junctionPathByFromTo;
    private final Map<String, Intersection> intersectionsById;
    private final Map<String, List<Road>> roadsFromNode;
    private final Map<String, List<Road>> roadsToNode;

    RoadNetwork(List<Node> nodes, List<Road> roads, List<Intersection> intersections) {
        this(nodes, roads, intersections, List.of());
    }

    RoadNetwork(
            List<Node> nodes,
            List<Road> roads,
            List<Intersection> intersections,
            List<JunctionPath> junctionPaths) {
        this.nodes = List.copyOf(nodes);
        this.roads = List.copyOf(roads);
        this.intersections = List.copyOf(intersections);
        this.junctionPaths = junctionPaths == null ? List.of() : List.copyOf(junctionPaths);

        Map<String, Node> nodeMap = new LinkedHashMap<>();
        for (Node node : this.nodes) {
            nodeMap.put(node.getId(), node);
        }
        this.nodesById = Map.copyOf(nodeMap);

        Map<String, Road> roadMap = new LinkedHashMap<>();
        Map<String, List<Road>> fromMap = new LinkedHashMap<>();
        Map<String, List<Road>> toMap = new LinkedHashMap<>();
        for (Road road : this.roads) {
            roadMap.put(road.getId(), road);
            fromMap.computeIfAbsent(road.getFromNodeId(), k -> new ArrayList<>()).add(road);
            toMap.computeIfAbsent(road.getToNodeId(), k -> new ArrayList<>()).add(road);
        }
        this.roadsById = Map.copyOf(roadMap);
        this.roadsFromNode = freezeAdjacency(fromMap);
        this.roadsToNode = freezeAdjacency(toMap);

        Map<String, Intersection> intersectionMap = new LinkedHashMap<>();
        for (Intersection intersection : this.intersections) {
            intersectionMap.put(intersection.getId(), intersection);
        }
        this.intersectionsById = Map.copyOf(intersectionMap);

        Map<String, JunctionPath> jpMap = new LinkedHashMap<>();
        for (JunctionPath jp : this.junctionPaths) {
            jpMap.put(jp.fromRoadId() + "->" + jp.toRoadId(), jp);
        }
        this.junctionPathByFromTo = Map.copyOf(jpMap);
    }

    public static RoadNetworkBuilder builder() {
        return new RoadNetworkBuilder();
    }

    public List<Node> getNodes() {
        return nodes;
    }

    public List<Road> getRoads() {
        return roads;
    }

    public List<Intersection> getIntersections() {
        return intersections;
    }

    public List<JunctionPath> getJunctionPaths() {
        return junctionPaths;
    }

    public Optional<JunctionPath> getJunctionPath(String fromRoadId, String toRoadId) {
        if (fromRoadId == null || toRoadId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(junctionPathByFromTo.get(fromRoadId + "->" + toRoadId));
    }

    public Optional<Node> getNode(String nodeId) {
        if (nodeId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(nodesById.get(nodeId));
    }

    public Optional<Road> getRoad(String roadId) {
        if (roadId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(roadsById.get(roadId));
    }

    public Optional<Intersection> getIntersection(String intersectionId) {
        if (intersectionId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(intersectionsById.get(intersectionId));
    }

    public List<Road> roadsFrom(String nodeId) {
        if (nodeId == null) {
            return List.of();
        }
        return roadsFromNode.getOrDefault(nodeId, List.of());
    }

    public List<Road> roadsTo(String nodeId) {
        if (nodeId == null) {
            return List.of();
        }
        return roadsToNode.getOrDefault(nodeId, List.of());
    }

    private static Map<String, List<Road>> freezeAdjacency(Map<String, List<Road>> source) {
        Map<String, List<Road>> frozen = new LinkedHashMap<>();
        for (Map.Entry<String, List<Road>> entry : source.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Map.copyOf(frozen);
    }
}
