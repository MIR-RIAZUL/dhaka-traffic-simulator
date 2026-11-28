package edu.uiu.aoop.traffic.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class RoadNetworkBuilderTest {

    @Test
    void rejectsDuplicateNodeRoadAndIntersectionIds() {
        RoadNetworkBuilder duplicateNodeBuilder = RoadNetwork.builder()
                .addNode("N1", "First", 0, 0);
        assertThrows(IllegalArgumentException.class,
                () -> duplicateNodeBuilder.addNode("N1", "Second", 10, 0));

        RoadNetworkBuilder duplicateRoadBuilder = RoadNetwork.builder()
                .addNode("N1", "Start", 0, 0)
                .addNode("N2", "End", 100, 0)
                .addRoad("R1", "Main", "N1", "N2", 2, 50, true);
        assertThrows(IllegalArgumentException.class,
                () -> duplicateRoadBuilder.addRoad("R1", "Duplicate", "N2", "N1", 2, 50, true));

        RoadNetworkBuilder duplicateIntersectionBuilder = RoadNetwork.builder()
                .addNode("N1", "Center", 0, 0)
                .addIntersection("I1", "First", "N1", true);
        assertThrows(IllegalArgumentException.class,
                () -> duplicateIntersectionBuilder.addIntersection("I1", "Second", "N1", false));
    }

    @Test
    void rejectsRoadsAndIntersectionsWithMissingReferences() {
        RoadNetworkBuilder missingFromNode = RoadNetwork.builder()
                .addNode("N2", "End", 100, 0)
                .addRoad("R1", "Main", "N1", "N2", 2, 50, true);
        assertThrows(IllegalArgumentException.class, missingFromNode::build);

        RoadNetworkBuilder missingToNode = RoadNetwork.builder()
                .addNode("N1", "Start", 0, 0)
                .addRoad("R1", "Main", "N1", "N2", 2, 50, true);
        assertThrows(IllegalArgumentException.class, missingToNode::build);

        RoadNetworkBuilder missingIntersectionNode = RoadNetwork.builder()
                .addNode("N1", "Start", 0, 0)
                .addIntersection("I1", "Junction", "N_MISSING", true);
        assertThrows(IllegalArgumentException.class, missingIntersectionNode::build);
    }

    @Test
    void buildsImmutableNetworkWithComputedLengthsAndLookups() {
        RoadNetwork network = RoadNetwork.builder()
                .addNode("N1", "Origin", 0, 0)
                .addNode("N2", "East", 300, 400)
                .addRoad("R1", "Diagonal", "N1", "N2", 3, 50, true)
                .addIntersection("I1", "East Junction", "N2", true)
                .build();

        Road road = network.getRoad("R1").orElseThrow();
        assertEquals(500.0, road.getLengthMeters(), 1e-6);
        assertTrue(network.getNode("N1").isPresent());
        assertEquals(List.of(road), network.roadsFrom("N1"));
        assertEquals(List.of(road), network.roadsTo("N2"));
        assertEquals(List.of("R1"), network.getIntersections().get(0).getIncomingRoadIds());

        assertThrows(UnsupportedOperationException.class, () -> network.getNodes().clear());
        assertThrows(UnsupportedOperationException.class, () -> network.getRoads().clear());
        assertThrows(UnsupportedOperationException.class, () -> network.getIntersections().clear());
    }
}
