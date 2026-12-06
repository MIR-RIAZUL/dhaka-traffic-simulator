package edu.uiu.aoop.traffic.model;

import java.util.List;

/**
 * Circulating ring-road geometry (e.g., Karwan Bazar SAARC Fountain roundabout)
 * exposed in GET /api/network and used to trace roundabout connector arcs.
 */
public final class RoundaboutRing {

    private final String id;
    private final String intersectionId;
    private final String name;
    private final int lanes;
    private final double lengthMeters;
    private final List<RoadPoint> points;

    public RoundaboutRing(
            String id,
            String intersectionId,
            String name,
            int lanes,
            double lengthMeters,
            List<RoadPoint> points) {
        this.id = id;
        this.intersectionId = intersectionId;
        this.name = name;
        this.lanes = lanes;
        this.lengthMeters = lengthMeters;
        this.points = points == null ? List.of() : List.copyOf(points);
    }

    public String getId() {
        return id;
    }

    public String getIntersectionId() {
        return intersectionId;
    }

    public String getName() {
        return name;
    }

    public int getLanes() {
        return lanes;
    }

    public double getLengthMeters() {
        return lengthMeters;
    }

    public List<RoadPoint> getPoints() {
        return points;
    }
}
