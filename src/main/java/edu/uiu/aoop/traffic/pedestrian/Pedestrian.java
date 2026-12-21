package edu.uiu.aoop.traffic.pedestrian;

/** Pedestrian agent crossing a corridor road at a zebra crossing or jaywalking mid-block. */
public final class Pedestrian {

    private final String id;
    private final String roadId;
    private double positionAlongRoad;
    private final double crossingSpeedMps;
    private final boolean jaywalking;
    private final double direction; // +1 (left->right) or -1 (right->left)

    private double lateralOffsetMeters;
    private double waitSeconds;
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

    public double candidateLateral(double dt, double speedMultiplier) {
        return lateralOffsetMeters + direction * crossingSpeedMps * speedMultiplier * dt;
    }

    public void setLateralOffsetMeters(double lateralOffsetMeters) {
        this.lateralOffsetMeters = lateralOffsetMeters;
    }

    /** Longitudinal detour around the front/rear of a stopped vehicle. */
    public void shiftAlongRoad(double deltaMeters) {
        positionAlongRoad = Math.max(0.0, positionAlongRoad + deltaMeters);
    }

    public double getDirection() {
        return direction;
    }

    public double getWaitSeconds() { return waitSeconds; }
    public void addWait(double dt) { waitSeconds += dt; }
    public void clearWait() { waitSeconds = 0.0; }

    public double getCrossingSpeedMps() {
        return crossingSpeedMps;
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
