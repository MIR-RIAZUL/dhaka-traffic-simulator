package edu.uiu.aoop.traffic.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.List;

/**
 * Smooth curved connector path joining the stop-line end of an incoming approach road
 * to the entry of an outgoing exit road across an intersection or roundabout.
 */
public final class JunctionConnector {

    public enum Movement {
        THROUGH,
        LEFT,
        RIGHT,
        U_TURN
    }

    private final String id;
    private final String from;
    private final String to;
    private final String intersectionId;
    private final Movement movement;
    private final double fromSetbackMeters;
    private final double toSetbackMeters;
    private final double lengthMeters;
    private final int lanes;
    private final int speedLimitKmh;
    private final List<RoadPoint> points;
    private final Road asRoad;

    public JunctionConnector(
            String id,
            String from,
            String to,
            String intersectionId,
            Movement movement,
            double fromSetbackMeters,
            double toSetbackMeters,
            double lengthMeters,
            int lanes,
            int speedLimitKmh,
            List<RoadPoint> points) {
        this.id = id;
        this.from = from;
        this.to = to;
        this.intersectionId = intersectionId;
        this.movement = movement;
        this.fromSetbackMeters = fromSetbackMeters;
        this.toSetbackMeters = toSetbackMeters;
        this.lengthMeters = lengthMeters;
        this.lanes = lanes;
        this.speedLimitKmh = speedLimitKmh;
        this.points = points == null ? List.of() : List.copyOf(points);
        this.asRoad = new Road(
                id,
                intersectionId + " " + movement.name() + " (" + from + " -> " + to + ")",
                from,
                to,
                lanes,
                lengthMeters,
                speedLimitKmh,
                true,
                false,
                true,
                this.points);
    }

    public String getId() {
        return id;
    }

    public String getFrom() {
        return from;
    }

    public String getTo() {
        return to;
    }

    public String getIntersectionId() {
        return intersectionId;
    }

    public Movement getMovement() {
        return movement;
    }

    public double getFromSetbackMeters() {
        return fromSetbackMeters;
    }

    public double getToSetbackMeters() {
        return toSetbackMeters;
    }

    public double getLengthMeters() {
        return lengthMeters;
    }

    public int getLanes() {
        return lanes;
    }

    public int getSpeedLimitKmh() {
        return speedLimitKmh;
    }

    public List<RoadPoint> getPoints() {
        return points;
    }

    @JsonIgnore
    public Road asRoad() {
        return asRoad;
    }
}
