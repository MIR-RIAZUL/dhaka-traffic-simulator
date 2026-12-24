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
    void stopBufferScansBackWhenGeometryOvershootsJunctionBox() {
        // Incoming geometry ends 20 m past the crossing carriageway centre
        // (Bangla Motor west arm): fixed 12 m buffer put the stop line and
        // zebra inside the junction. Buffer must scan back until the stop
        // point clears the crossing carriageway by zebra + gap.
        RoadNetwork network = RoadNetwork.builder()
                .addNode("W", "West", -100, 0)
                .addNode("C", "Centre", 0, 0)
                .addNode("E", "East", 100, 0)
                .addNode("N", "North", 0, -100)
                .addNode("S", "South", 0, 100)
                .addRoad("W_IN", "West in", "W", "C", 2, 40, true, false,
                        List.of(new RoadPoint(-100, 0, 0, 0), new RoadPoint(20, 0, 0, 0)))
                .addRoad("E_OUT", "East out", "C", "E", 2, 40, true)
                .addRoad("N_IN", "North in", "N", "C", 2, 40, true)
                .addRoad("S_OUT", "South out", "C", "S", 2, 40, true)
                .addRoad("S_IN", "South in", "S", "C", 2, 40, true)
                .addRoad("N_OUT", "North out", "C", "N", 2, 40, true)
                .addIntersection("I1", "Junction", "C", true)
                .build();

        double buffer = network.getRoad("W_IN").orElseThrow().getStopLineBufferMeters();
        assertTrue(buffer >= 28.5, "stop buffer should scan back past box, was " + buffer);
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
