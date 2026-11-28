package edu.uiu.aoop.traffic.model;

import java.util.Objects;

/** Represents a road segment connecting two nodes with lane count, computed length, speed limit, and directionality. */
public final class Road {

    private final String id;
    private final String name;
    private final String fromNodeId;
    private final String toNodeId;
    private final int lanes;
    private final double lengthMeters;
    private final int speedLimitKmh;
    private final boolean oneWay;

    public Road(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            double lengthMeters,
            int speedLimitKmh,
            boolean oneWay) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Road id must not be blank");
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
        if (!Double.isFinite(lengthMeters) || lengthMeters < 0) {
            throw new IllegalArgumentException("Road lengthMeters must be non-negative: " + lengthMeters);
        }
        if (speedLimitKmh <= 0) {
            throw new IllegalArgumentException("Road speedLimitKmh must be positive: " + speedLimitKmh);
        }
        this.id = id;
        this.name = name;
        this.fromNodeId = fromNodeId;
        this.toNodeId = toNodeId;
        this.lanes = lanes;
        this.lengthMeters = lengthMeters;
        this.speedLimitKmh = speedLimitKmh;
        this.oneWay = oneWay;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getFromNodeId() {
        return fromNodeId;
    }

    public String getToNodeId() {
        return toNodeId;
    }

    public int getLanes() {
        return lanes;
    }

    public double getLengthMeters() {
        return lengthMeters;
    }

    public int getSpeedLimitKmh() {
        return speedLimitKmh;
    }

    public boolean isOneWay() {
        return oneWay;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Road other)) {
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
        return "Road{id='" + id + "', from='" + fromNodeId + "', to='" + toNodeId + "', lanes=" + lanes
                + ", lengthMeters=" + lengthMeters + ", speedLimitKmh=" + speedLimitKmh + ", oneWay=" + oneWay + '}';
    }
}
