package edu.uiu.aoop.traffic.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.model.RoadNetworkBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

/** Loads the road network corridor JSON via Jackson and exposes the built RoadNetwork as a Spring bean. */
@Configuration
public class NetworkLoader {

    private static final String CORRIDOR_RESOURCE = "network/corridor.json";

    @Bean
    public RoadNetwork roadNetwork(ObjectMapper objectMapper) throws IOException {
        return loadFromClasspath(objectMapper, CORRIDOR_RESOURCE);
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

        if (config.nodes() != null) {
            for (NodeConfig node : config.nodes()) {
                builder.addNode(node.id(), node.name(), node.x(), node.y());
            }
        }
        if (config.roads() != null) {
            for (RoadConfig road : config.roads()) {
                builder.addRoad(
                        road.id(),
                        road.name(),
                        road.fromNodeId(),
                        road.toNodeId(),
                        road.lanes(),
                        road.speedLimitKmh(),
                        road.oneWay());
            }
        }
        if (config.intersections() != null) {
            for (IntersectionConfig intersection : config.intersections()) {
                builder.addIntersection(
                        intersection.id(),
                        intersection.name(),
                        intersection.nodeId(),
                        intersection.hasSignal(),
                        intersection.incomingRoadIds());
            }
        }
        return builder.build();
    }

    private record CorridorConfig(
            String comment,
            List<NodeConfig> nodes,
            List<RoadConfig> roads,
            List<IntersectionConfig> intersections) {
    }

    private record NodeConfig(String id, String name, double x, double y) {
    }

    private record RoadConfig(
            String id,
            String name,
            String fromNodeId,
            String toNodeId,
            int lanes,
            int speedLimitKmh,
            boolean oneWay) {
    }

    private record IntersectionConfig(
            String id,
            String name,
            String nodeId,
            boolean hasSignal,
            List<String> incomingRoadIds) {
    }
}
