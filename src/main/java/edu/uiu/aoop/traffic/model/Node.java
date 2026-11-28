package edu.uiu.aoop.traffic.model;

import java.util.Objects;

/** Represents a spatial junction or endpoint in the road network with meter coordinates from top-left. */
public final class Node {

    private final String id;
    private final String name;
    private final double x;
    private final double y;

    public Node(String id, String name, double x, double y) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Node id must not be blank");
        }
        if (name == null) {
            throw new IllegalArgumentException("Node name must not be null");
        }
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Node coordinates must be finite numbers");
        }
        this.id = id;
        this.name = name;
        this.x = x;
        this.y = y;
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
        return "Node{id='" + id + "', name='" + name + "', x=" + x + ", y=" + y + '}';
    }
}
