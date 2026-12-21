package edu.uiu.aoop.traffic.model;

import java.util.List;
import java.util.Objects;

/** Represents a road segment connecting two nodes with lane count, polyline shape, computed length, speed limit, directionality, and assumption flag. */
public final class Road {

    public static final double DEFAULT_STOP_LINE_BUFFER_METERS = 12.0;

    private final String id;
    private final String name;
    private final String fromNodeId;
    private final String toNodeId;
    private final int lanes;
    private final double lengthMeters;
    private final int speedLimitKmh;
    private final boolean oneWay;
    private final boolean assumed;
    private final double stopLineBufferMeters;
    private final List<RoadPoint> shapePoints;

    public Road(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            double lengthMeters,
            int speedLimitKmh,
            boolean oneWay) {
        this(id, name, fromNodeId, toNodeId, lanes, lengthMeters, speedLimitKmh, oneWay, false, List.of());
    }

    public Road(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            double lengthMeters,
            int speedLimitKmh,
            boolean oneWay,
            boolean assumed) {
        this(id, name, fromNodeId, toNodeId, lanes, lengthMeters, speedLimitKmh, oneWay, assumed, List.of());
    }

    public Road(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            double lengthMeters,
            int speedLimitKmh,
            boolean oneWay,
            boolean assumed,
            List<RoadPoint> shapePoints) {
        this(id, name, fromNodeId, toNodeId, lanes, lengthMeters, speedLimitKmh, oneWay, assumed,
                DEFAULT_STOP_LINE_BUFFER_METERS, shapePoints);
    }

    public Road(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            double lengthMeters,
            int speedLimitKmh,
            boolean oneWay,
            boolean assumed,
            double stopLineBufferMeters,
            List<RoadPoint> shapePoints) {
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
        this.assumed = assumed;
        this.stopLineBufferMeters = Math.max(0.0, Math.min(stopLineBufferMeters, lengthMeters * 0.60));
        this.shapePoints = shapePoints == null ? List.of() : List.copyOf(shapePoints);
    }

    /** Backend stop-line setback; exposed so painted stop line/zebra/signal align exactly. */
    public double getStopLineBufferMeters() {
        return stopLineBufferMeters;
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

    public boolean isAssumed() {
        return assumed;
    }

    public List<RoadPoint> getShapePoints() {
        return shapePoints;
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
                + ", lengthMeters=" + lengthMeters + ", speedLimitKmh=" + speedLimitKmh
                + ", oneWay=" + oneWay + ", assumed=" + assumed + '}';
    }
}
