package edu.uiu.aoop.traffic.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uiu.aoop.traffic.config.CoordinateConverter.PointMeters;
import edu.uiu.aoop.traffic.model.ControlType;
import edu.uiu.aoop.traffic.model.DataConfidence;
import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.model.RoadNetworkBuilder;
import edu.uiu.aoop.traffic.model.RoadPoint;
import edu.uiu.aoop.traffic.model.RoundaboutRing;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

/** Loads the road network corridor JSON and OSM polyline geometry via Jackson, and exposes RoadNetwork and CoordinateConverter as Spring beans. */
@Configuration
public class NetworkLoader {

    private static final String CORRIDOR_RESOURCE = "network/corridor.json";
    private static final String GEOMETRY_RESOURCE = "network/geometry.json";

    private CoordinateConverter lastConverter = new CoordinateConverter(23.748325, 90.39292);

    @Bean
    public RoadNetwork roadNetwork(ObjectMapper objectMapper) throws IOException {
        return loadFromClasspath(objectMapper, CORRIDOR_RESOURCE);
    }

    @Bean
    public CoordinateConverter coordinateConverter(RoadNetwork roadNetwork) {
        return lastConverter;
    }

    public RoadNetwork loadFromClasspath(ObjectMapper objectMapper, String resourcePath) throws IOException {
        ClassPathResource resource = new ClassPathResource(resourcePath);
        try (InputStream inputStream = resource.getInputStream()) {
            return load(objectMapper, inputStream);
        }
    }

    public RoadNetwork load(ObjectMapper objectMapper, InputStream inputStream) throws IOException {
        CorridorConfig config = objectMapper.readValue(inputStream, CorridorConfig.class);
        RoadNetworkBuilder builder = RoadNetwork.builder();

        if (config.nodes() != null && !config.nodes().isEmpty()) {
            addProjectedNodes(config.nodes(), builder);
        }
        Map<String, List<List<Double>>> rawGeometry = loadGeometryIfPresent(objectMapper);
        if (rawGeometry.containsKey("ROUNDABOUT_I2")) {
            List<RoadPoint> ringPts = projectShapePoints(rawGeometry.get("ROUNDABOUT_I2"));
            if (ringPts.size() >= 3) {
                double ringLen = 0.0;
                for (int i = 0; i < ringPts.size() - 1; i++) {
                    ringLen += Math.hypot(ringPts.get(i + 1).x() - ringPts.get(i).x(),
                            ringPts.get(i + 1).y() - ringPts.get(i).y());
                }
                builder.setRoundaboutRing(new RoundaboutRing(
                        "RING_I2", "I2", "Saarc Shonargaon Circle", 3, ringLen, ringPts));
            }
        }
        if (config.roads() != null) {
            for (RoadConfig road : config.roads()) {
                List<RoadPoint> shapePoints = projectShapePoints(rawGeometry.get(road.id()));
                builder.addRoad(
                        road.id(),
                        road.name(),
                        road.fromNodeId(),
                        road.toNodeId(),
                        road.lanes(),
                        road.speedLimitKmh(),
                        road.oneWay(),
                        Boolean.TRUE.equals(road.assumed()),
                        shapePoints);
            }
        }
        if (config.intersections() != null) {
            for (IntersectionConfig intersection : config.intersections()) {
                ControlType controlType = intersection.controlType() != null
                        ? intersection.controlType()
                        : ControlType.SIGNAL;
                DataConfidence confidence = intersection.dataConfidence() != null
                        ? intersection.dataConfidence()
                        : DataConfidence.MEDIUM;
                builder.addIntersection(
                        intersection.id(),
                        intersection.name(),
                        intersection.nodeId(),
                        intersection.hasSignal(),
                        controlType,
                        confidence,
                        intersection.incomingRoadIds());
            }
        }
        return builder.build();
    }

    private void addProjectedNodes(List<NodeConfig> nodeConfigs, RoadNetworkBuilder builder) {
        boolean usesLatLon = nodeConfigs.stream().allMatch(n -> n.lat() != null && n.lon() != null);
        if (!usesLatLon) {
            for (NodeConfig node : nodeConfigs) {
                double x = node.x() != null ? node.x() : 0.0;
                double y = node.y() != null ? node.y() : 0.0;
                builder.addNode(node.id(), node.name(), x, y);
            }
            return;
        }

        double minLat = nodeConfigs.stream().mapToDouble(NodeConfig::lat).min().orElse(0.0);
        double maxLat = nodeConfigs.stream().mapToDouble(NodeConfig::lat).max().orElse(0.0);
        double minLon = nodeConfigs.stream().mapToDouble(NodeConfig::lon).min().orElse(0.0);
        double maxLon = nodeConfigs.stream().mapToDouble(NodeConfig::lon).max().orElse(0.0);
        double refLat = (minLat + maxLat) / 2.0;
        double refLon = (minLon + maxLon) / 2.0;

        CoordinateConverter rawConverter = new CoordinateConverter(refLat, refLon);
        List<PointMeters> projected = new ArrayList<>(nodeConfigs.size());
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;

        for (NodeConfig node : nodeConfigs) {
            PointMeters point = rawConverter.project(node.lat(), node.lon());
            projected.add(point);
            if (point.x() < minX) {
                minX = point.x();
            }
            if (point.y() < minY) {
                minY = point.y();
            }
        }

        this.lastConverter = new CoordinateConverter(refLat, refLon, minX, minY);
        for (NodeConfig node : nodeConfigs) {
            PointMeters point = this.lastConverter.project(node.lat(), node.lon());
            builder.addNode(new Node(node.id(), node.name(), point.x(), point.y(), node.lat(), node.lon()));
        }
    }

    private Map<String, List<List<Double>>> loadGeometryIfPresent(ObjectMapper objectMapper) {
        ClassPathResource resource = new ClassPathResource(GEOMETRY_RESOURCE);
        if (!resource.exists()) {
            return Map.of();
        }
        try (InputStream is = resource.getInputStream()) {
            return objectMapper.readValue(is, new TypeReference<>() {
            });
        } catch (IOException ignored) {
            return Map.of();
        }
    }

    private List<RoadPoint> projectShapePoints(List<List<Double>> coords) {
        if (coords == null || coords.size() < 2) {
            return List.of();
        }
        List<RoadPoint> points = new ArrayList<>(coords.size());
        for (List<Double> pair : coords) {
            if (pair.size() >= 2) {
                double lat = pair.get(0);
                double lon = pair.get(1);
                PointMeters meters = this.lastConverter.project(lat, lon);
                points.add(new RoadPoint(meters.x(), meters.y(), lat, lon));
            }
        }
        return points;
    }

    private record CorridorConfig(
            String comment,
            List<NodeConfig> nodes,
            List<RoadConfig> roads,
            List<IntersectionConfig> intersections) {
    }

    private record NodeConfig(String id, String name, Double lat, Double lon, Double x, Double y) {
    }

    private record RoadConfig(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            int speedLimitKmh,
            boolean oneWay,
            Boolean assumed) {
    }

    private record IntersectionConfig(
            String id,
            String name,
            String nodeId,
            boolean hasSignal,
            ControlType controlType,
            DataConfidence dataConfidence,
            List<String> incomingRoadIds) {
    }
}
