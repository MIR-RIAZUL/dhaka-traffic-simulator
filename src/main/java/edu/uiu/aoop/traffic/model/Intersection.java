package edu.uiu.aoop.traffic.model;

import java.util.List;
import java.util.Objects;

/** Represents a road network intersection attached to a node, tracking signal presence and incoming road ids. */
public final class Intersection {

    private final String id;
    private final String name;
    private final String nodeId;
    private final boolean hasSignal;
    private final List<String> incomingRoadIds;

    public Intersection(String id, String name, String nodeId, boolean hasSignal, List<String> incomingRoadIds) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Intersection id must not be blank");
        }
        if (name == null) {
            throw new IllegalArgumentException("Intersection name must not be null");
        }
        if (nodeId == null || nodeId.isBlank()) {
            throw new IllegalArgumentException("Intersection nodeId must not be blank");
        }
        this.id = id;
        this.name = name;
        this.nodeId = nodeId;
        this.hasSignal = hasSignal;
        this.incomingRoadIds = incomingRoadIds == null ? List.of() : List.copyOf(incomingRoadIds);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getNodeId() {
        return nodeId;
    }

    public boolean isHasSignal() {
        return hasSignal;
    }

    public List<String> getIncomingRoadIds() {
        return incomingRoadIds;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Intersection other)) {
            return false;
        }
        return id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Intersection{id='" + id + "', name='" + name + "', nodeId='" + nodeId
                + "', hasSignal=" + hasSignal + ", incomingRoadIds=" + incomingRoadIds + '}';
    }
}
