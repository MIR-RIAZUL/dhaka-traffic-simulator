package edu.uiu.aoop.traffic.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.model.ControlType;
import edu.uiu.aoop.traffic.model.DataConfidence;
import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class NetworkLoaderTest {

    private static final double RESEARCH_CORRIDOR_TOTAL_METERS = 2352.0;

    @Autowired
    private RoadNetwork roadNetwork;

    @Test
    void corridorLoadsWithFourSignalizedIntersectionsAndAccurateCorridorLength() {
        List<Intersection> signalized = roadNetwork.getIntersections().stream()
                .filter(Intersection::isHasSignal)
                .toList();

        assertEquals(4, roadNetwork.getIntersections().size());
        assertEquals(4, signalized.size());
        assertEquals(
                List.of("Farmgate", "Karwan Bazar (SAARC Fountain)", "Bangla Motor", "Shahbag"),
                signalized.stream().map(Intersection::getName).toList());
        assertTrue(signalized.stream().allMatch(i -> i.getControlType() == ControlType.HYBRID));
        assertTrue(signalized.stream().allMatch(i -> i.getDataConfidence() == DataConfidence.MEDIUM));

        Road seg1 = roadNetwork.getRoad("R_MAIN_SB_1").orElseThrow();
        Road seg2 = roadNetwork.getRoad("R_MAIN_SB_2").orElseThrow();
        Road seg3 = roadNetwork.getRoad("R_MAIN_SB_3").orElseThrow();
        double totalLength = seg1.getLengthMeters() + seg2.getLengthMeters() + seg3.getLengthMeters();

        double relativeError = Math.abs(totalLength - RESEARCH_CORRIDOR_TOTAL_METERS) / RESEARCH_CORRIDOR_TOTAL_METERS;
        assertTrue(relativeError <= 0.02,
                "Expected total corridor length within 2% of 2352 m, got " + totalLength);
    }
}
