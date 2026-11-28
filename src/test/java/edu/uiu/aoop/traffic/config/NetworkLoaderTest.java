package edu.uiu.aoop.traffic.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class NetworkLoaderTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Test
    void corridorLoadsWithExactlyFourSignalizedIntersections() {
        List<Intersection> signalized = roadNetwork.getIntersections().stream()
                .filter(Intersection::isHasSignal)
                .toList();

        assertEquals(4, roadNetwork.getIntersections().size());
        assertEquals(4, signalized.size());
        assertEquals(List.of("I1", "I2", "I3", "I4"),
                signalized.stream().map(Intersection::getId).toList());

        List<Road> mainRoads = roadNetwork.getRoads().stream()
                .filter(road -> road.getId().startsWith("R_MAIN_"))
                .toList();
        assertTrue(mainRoads.stream().allMatch(r -> r.getLanes() == 3 && r.getSpeedLimitKmh() == 50 && r.isOneWay()));

        List<Road> sideRoads = roadNetwork.getRoads().stream()
                .filter(road -> road.getId().startsWith("R_SIDE_"))
                .toList();
        assertEquals(8, sideRoads.size());
        assertTrue(sideRoads.stream().allMatch(
                r -> r.getLanes() == 2 && r.getSpeedLimitKmh() == 30 && Math.abs(r.getLengthMeters() - 120.0) < 1e-6));
    }
}
