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
    private final List<JunctionConnector> connectors;
    private final RoundaboutRing roundaboutRing;
    private final Map<String, Node> nodesById;
    private final Map<String, Road> roadsById;
    private final Map<String, Road> connectorRoadsById;
    private final Map<String, JunctionConnector> connectorsById;
    private final Map<String, JunctionConnector> connectorByFromTo;
    private final Map<String, List<JunctionConnector>> connectorsByIntersection;
    private final Map<String, Intersection> intersectionsById;
    private final Map<String, List<Road>> roadsFromNode;
    private final Map<String, List<Road>> roadsToNode;

    RoadNetwork(List<Node> nodes, List<Road> roads, List<Intersection> intersections) {
        this(nodes, roads, intersections, List.of(), null);
    }

    RoadNetwork(
            List<Node> nodes,
            List<Road> roads,
            List<Intersection> intersections,
            List<JunctionConnector> connectors,
            RoundaboutRing roundaboutRing) {
        this.nodes = List.copyOf(nodes);
        this.roads = List.copyOf(roads);
        this.intersections = List.copyOf(intersections);
        this.connectors = connectors == null ? List.of() : List.copyOf(connectors);
        this.roundaboutRing = roundaboutRing;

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

        Map<String, Road> connRoadMap = new LinkedHashMap<>();
        Map<String, JunctionConnector> connMap = new LinkedHashMap<>();
        Map<String, JunctionConnector> fromToMap = new LinkedHashMap<>();
        Map<String, List<JunctionConnector>> byInter = new LinkedHashMap<>();
        for (JunctionConnector c : this.connectors) {
            connMap.put(c.getId(), c);
            connRoadMap.put(c.getId(), c.asRoad());
            fromToMap.put(c.getFrom() + "->" + c.getTo(), c);
            byInter.computeIfAbsent(c.getIntersectionId(), k -> new ArrayList<>()).add(c);
        }
        if (this.roundaboutRing != null && this.roundaboutRing.getPoints().size() >= 3) {
            List<RoadPoint> cwPts = RoadNetworkBuilder.toClockwiseClosedRing(this.roundaboutRing.getPoints());
            double ringLen = 0.0;
            for (int i = 1; i < cwPts.size(); i++) {
                ringLen += Math.hypot(cwPts.get(i).x() - cwPts.get(i - 1).x(), cwPts.get(i).y() - cwPts.get(i - 1).y());
            }
            Road ringRoad = new Road(
                    "R_I2_RING",
                    this.roundaboutRing.getName(),
                    "N_KARWAN_BAZAR",
                    "N_KARWAN_BAZAR",
                    this.roundaboutRing.getLanes(),
                    Math.max(10.0, ringLen),
                    30,
                    true,
                    false,
                    false,
                    cwPts);
            connRoadMap.put("R_I2_RING", ringRoad);
        }
        this.connectorRoadsById = Map.copyOf(connRoadMap);
        this.connectorsById = Map.copyOf(connMap);
        this.connectorByFromTo = Map.copyOf(fromToMap);
        Map<String, List<JunctionConnector>> frozenByInter = new LinkedHashMap<>();
        for (Map.Entry<String, List<JunctionConnector>> e : byInter.entrySet()) {
            frozenByInter.put(e.getKey(), List.copyOf(e.getValue()));
        }
        this.connectorsByIntersection = Map.copyOf(frozenByInter);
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

    public List<JunctionConnector> getConnectors() {
        return connectors;
    }

    public RoundaboutRing getRoundaboutRing() {
        return roundaboutRing;
    }

    public Optional<JunctionConnector> getConnector(String connectorId) {
        return connectorId == null ? Optional.empty() : Optional.ofNullable(connectorsById.get(connectorId));
    }

    public Optional<JunctionConnector> getConnectorBetween(String fromRoadId, String toRoadId) {
        if (fromRoadId == null || toRoadId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(connectorByFromTo.get(fromRoadId + "->" + toRoadId));
    }

    public List<JunctionConnector> connectorsAt(String intersectionId) {
        return intersectionId == null ? List.of() : connectorsByIntersection.getOrDefault(intersectionId, List.of());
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
        Road r = roadsById.get(roadId);
        return r != null ? Optional.of(r) : Optional.ofNullable(connectorRoadsById.get(roadId));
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
