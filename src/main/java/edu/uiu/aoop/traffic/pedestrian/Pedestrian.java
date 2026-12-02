package edu.uiu.aoop.traffic.pedestrian;

/** Pedestrian agent crossing a corridor road at a zebra crossing or jaywalking mid-block. */
public final class Pedestrian {

    private final String id;
    private final String roadId;
    private final double positionAlongRoad;
    private final double crossingSpeedMps;
    private final boolean jaywalking;
    private final double direction; // +1 (left->right) or -1 (right->left)

    private double lateralOffsetMeters;
    private double x;
    private double y;

    public Pedestrian(
            String id,
            String roadId,
            double positionAlongRoad,
            double initialLateralMeters,
            double direction,
            double crossingSpeedMps,
            boolean jaywalking) {
        this.id = id;
        this.roadId = roadId;
        this.positionAlongRoad = positionAlongRoad;
        this.lateralOffsetMeters = initialLateralMeters;
        this.direction = direction;
        this.crossingSpeedMps = crossingSpeedMps;
        this.jaywalking = jaywalking;
    }

    public void step(double dt, double speedMultiplier) {
        lateralOffsetMeters += direction * crossingSpeedMps * speedMultiplier * dt;
    }

    public boolean hasCrossed(double roadHalfWidthMeters) {
        return (direction > 0 && lateralOffsetMeters > roadHalfWidthMeters + 1.0)
                || (direction < 0 && lateralOffsetMeters < -roadHalfWidthMeters - 1.0);
    }

    public String getId() {
        return id;
    }

    public String getRoadId() {
        return roadId;
    }

    public double getPositionAlongRoad() {
        return positionAlongRoad;
    }

    public double getLateralOffsetMeters() {
        return lateralOffsetMeters;
    }

    public boolean isJaywalking() {
        return jaywalking;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public void setPlanarCoords(double x, double y) {
        this.x = x;
        this.y = y;
    }
}
