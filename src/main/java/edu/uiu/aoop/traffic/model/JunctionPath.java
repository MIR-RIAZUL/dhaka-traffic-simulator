package edu.uiu.aoop.traffic.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.List;

/**
 * Smooth visual-only centreline path joining a point h metres before the end of an incoming road
 * to a point h metres after the start of an outgoing road across a junction.
 */
public record JunctionPath(
        String id,
        String fromRoadId,
        String toRoadId,
        List<RoadPoint> points,
        double length,
        @JsonIgnore double windowHalfMeters,
        @JsonIgnore double exitWindowMeters) {

    public JunctionPath(
            String id,
            String fromRoadId,
            String toRoadId,
            List<RoadPoint> points,
            double length,
            double windowHalfMeters) {
        this(id, fromRoadId, toRoadId, points, length, windowHalfMeters, windowHalfMeters);
    }
}
