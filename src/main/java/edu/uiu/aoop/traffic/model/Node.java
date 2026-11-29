package edu.uiu.aoop.traffic.model;

import java.util.Objects;

/** Represents a spatial junction or endpoint in the road network with meter coordinates from top-left and WGS84 lat/lon. */
public final class Node {

    private final String id;
    private final String name;
    private final double x;
    private final double y;
    private final double lat;
    private final double lon;

    public Node(String id, String name, double x, double y) {
        this(id, name, x, y, 0.0, 0.0);
    }

    public Node(String id, String name, double x, double y, double lat, double lon) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Node id must not be blank");
        }
        if (name == null) {
            throw new IllegalArgumentException("Node name must not be null");
        }
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Node coordinates must be finite numbers");
        }
        if (!Double.isFinite(lat) || !Double.isFinite(lon)) {
            throw new IllegalArgumentException("Node lat/lon must be finite numbers");
        }
        this.id = id;
        this.name = name;
        this.x = x;
        this.y = y;
        this.lat = lat;
        this.lon = lon;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getLat() {
        return lat;
    }

    public double getLon() {
        return lon;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Node other)) {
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
        return "Node{id='" + id + "', name='" + name + "', x=" + x + ", y=" + y
                + ", lat=" + lat + ", lon=" + lon + '}';
    }
}
