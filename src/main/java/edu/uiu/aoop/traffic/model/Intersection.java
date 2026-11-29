package edu.uiu.aoop.traffic.model;

import java.util.List;
import java.util.Objects;

/** Represents a road network intersection attached to a node, tracking signal presence, control mode, data confidence, and incoming road ids. */
public final class Intersection {

    private final String id;
    private final String name;
    private final String nodeId;
    private final boolean hasSignal;
    private final ControlType controlType;
    private final DataConfidence dataConfidence;
    private final List<String> incomingRoadIds;

    public Intersection(String id, String name, String nodeId, boolean hasSignal, List<String> incomingRoadIds) {
        this(id, name, nodeId, hasSignal, ControlType.SIGNAL, DataConfidence.MEDIUM, incomingRoadIds);
    }

    public Intersection(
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
        if (name == null) {
            throw new IllegalArgumentException("Intersection name must not be null");
        }
        if (nodeId == null || nodeId.isBlank()) {
            throw new IllegalArgumentException("Intersection nodeId must not be blank");
        }
        if (controlType == null) {
            throw new IllegalArgumentException("Intersection controlType must not be null");
        }
        if (dataConfidence == null) {
            throw new IllegalArgumentException("Intersection dataConfidence must not be null");
        }
        this.id = id;
        this.name = name;
        this.nodeId = nodeId;
        this.hasSignal = hasSignal;
        this.controlType = controlType;
        this.dataConfidence = dataConfidence;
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

    public ControlType getControlType() {
        return controlType;
    }

    public DataConfidence getDataConfidence() {
        return dataConfidence;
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
                + "', hasSignal=" + hasSignal + ", controlType=" + controlType
                + ", dataConfidence=" + dataConfidence + ", incomingRoadIds=" + incomingRoadIds + '}';
    }
}
