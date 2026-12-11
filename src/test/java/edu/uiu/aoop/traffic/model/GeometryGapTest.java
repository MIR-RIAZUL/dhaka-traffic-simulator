package edu.uiu.aoop.traffic.model;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class GeometryGapTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Test
    void everyConnectedRoadTransitionHasZeroOrMinimalPolylineGap() {
        double maxGap = 0.0;
        for (Road inRoad : roadNetwork.getRoads()) {
            List<RoadPoint> inPts = inRoad.getShapePoints();
            if (inPts.size() < 2) {
                continue;
            }
            RoadPoint endPt = inPts.get(inPts.size() - 1);
            for (Road outRoad : roadNetwork.roadsFrom(inRoad.getToNodeId())) {
                if (inRoad.getId().equals(outRoad.getId()) || inRoad.getFromNodeId().equals(outRoad.getToNodeId())) {
                    continue;
                }
                List<RoadPoint> outPts = outRoad.getShapePoints();
                if (outPts.size() < 2) {
                    continue;
                }
                RoadPoint startPt = outPts.get(0);
                double gap = Math.hypot(startPt.x() - endPt.x(), startPt.y() - endPt.y());
                maxGap = Math.max(maxGap, gap);
                assertTrue(gap <= 2.0,
                        "Polyline gap > 2.0 m for " + inRoad.getId() + " -> " + outRoad.getId() + ": " + gap + " m");
            }
        }
        System.out.printf("GEOMETRY_GAP_MAX=%.3f m%n", maxGap);
    }
}
