package edu.uiu.aoop.traffic.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class JunctionPathBuilderTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Test
    void everyVehicleTransitionHasValidSmoothJunctionPath() {
        List<JunctionPath> paths = roadNetwork.getJunctionPaths();
        assertFalse(paths.isEmpty(), "junctionPaths must not be empty");

        Map<String, Node> nodesById = new LinkedHashMap<>();
        for (Node n : roadNetwork.getNodes()) {
            nodesById.put(n.getId(), n);
        }

        List<List<String>> vehicleRoutes = List.of(
                List.of("R_MAIN_SB_0", "R_MAIN_SB_1", "R_MAIN_SB_2", "R_MAIN_SB_3", "R_MAIN_SB_4"),
                List.of("R_MAIN_NB_4", "R_MAIN_NB_3", "R_MAIN_NB_2", "R_MAIN_NB_1", "R_MAIN_NB_0"),
                List.of("R_FG_W_IN", "R_MAIN_SB_1", "R_MAIN_SB_2", "R_BM_E_OUT"),
                List.of("R_FG_SW_IN", "R_MAIN_SB_1", "R_KB_E_OUT"),
                List.of("R_KB_W_IN", "R_MAIN_SB_2", "R_MAIN_SB_3", "R_SB_E_OUT"),
                List.of("R_KB_E_IN", "R_MAIN_NB_1", "R_MAIN_NB_0"),
                List.of("R_BM_E_IN", "R_MAIN_NB_2", "R_KB_W_OUT"),
                List.of("R_BM_W_IN", "R_MAIN_SB_3", "R_MAIN_SB_4"),
                List.of("R_SB_W_IN", "R_MAIN_NB_3", "R_MAIN_NB_2", "R_MAIN_NB_1", "R_FG_W_OUT"),
                List.of("R_SB_E_IN", "R_MAIN_NB_3", "R_BM_W_OUT"),
                List.of("R_MAIN_SB_0", "R_MAIN_SB_1", "R_KB_W_OUT"),
                List.of("R_MAIN_NB_4", "R_MAIN_NB_3", "R_BM_E_OUT"));
        for (List<String> route : vehicleRoutes) {
            for (int i = 0; i + 1 < route.size(); i++) {
                String from = route.get(i);
                String to = route.get(i + 1);
                Optional<JunctionPath> jp = roadNetwork.getJunctionPath(from, to);
                assertTrue(jp.isPresent(), "Missing JunctionPath for transition " + from + " -> " + to);
            }
        }

        for (JunctionPath jp : paths) {
            assertFalse(Double.isNaN(jp.length()), "NaN length on " + jp.id());
            assertTrue(jp.points().size() >= 2, "Path needs >= 2 points: " + jp.id());
            for (RoadPoint pt : jp.points()) {
                assertFalse(Double.isNaN(pt.x()) || Double.isNaN(pt.y())
                        || Double.isNaN(pt.lat()) || Double.isNaN(pt.lon()), "NaN point on " + jp.id());
            }
            RoadPoint p0 = jp.points().get(0);
            RoadPoint pN = jp.points().get(jp.points().size() - 1);
            double chord = Math.hypot(pN.x() - p0.x(), pN.y() - p0.y());
            assertTrue(jp.length() + 1e-6 >= chord, "Length < chord on " + jp.id());

            Road inRoad = roadNetwork.getRoad(jp.fromRoadId()).orElseThrow();
            Road outRoad = roadNetwork.getRoad(jp.toRoadId()).orElseThrow();
            double hIn = jp.windowHalfMeters();
            double hOut = jp.exitWindowMeters();
            var expStart = JunctionPathBuilder.sampleRoadAt(inRoad, inRoad.getLengthMeters() - hIn, nodesById);
            var expEnd = JunctionPathBuilder.sampleRoadAt(outRoad, hOut, nodesById);
            double dStart = Math.hypot(p0.x() - expStart.pt().x(), p0.y() - expStart.pt().y());
            double dEnd = Math.hypot(pN.x() - expEnd.pt().x(), pN.y() - expEnd.pt().y());
            assertTrue(dStart <= 0.1, "Start endpoint > 0.1 m from road on " + jp.id() + ": " + dStart);
            assertTrue(dEnd <= 0.1, "End endpoint > 0.1 m from road on " + jp.id() + ": " + dEnd);

            RoadPoint p1 = jp.points().get(1);
            RoadPoint pPrev = jp.points().get(jp.points().size() - 2);
            double pathStartH = Math.atan2(p1.y() - p0.y(), p1.x() - p0.x());
            double roadStartH = Math.atan2(expStart.dy(), expStart.dx());
            double pathEndH = Math.atan2(pN.y() - pPrev.y(), pN.x() - pPrev.x());
            double roadEndH = Math.atan2(expEnd.dy(), expEnd.dx());
            double startDeg = Math.toDegrees(Math.abs(normalizeAngle(pathStartH - roadStartH)));
            double endDeg = Math.toDegrees(Math.abs(normalizeAngle(pathEndH - roadEndH)));
            assertTrue(startDeg <= 5.0, "Start heading diff > 5 deg on " + jp.id() + ": " + startDeg);
            assertTrue(endDeg <= 5.0, "End heading diff > 5 deg on " + jp.id() + ": " + endDeg);
        }

        for (String iid : List.of("I1", "I2", "I3", "I4")) {
            double aIn = 0.0, maxP = 0.0, maxRatio = 0.0;
            for (JunctionPath jp : paths) {
                if (jp.id().startsWith("JP_" + iid + "_")) {
                    aIn = jp.windowHalfMeters();
                    maxP = Math.max(maxP, jp.length());
                    maxRatio = Math.max(maxRatio, jp.length() / (jp.windowHalfMeters() + jp.exitWindowMeters()));
                }
            }
            System.out.printf("JP_STATS %s a_in=%.2f P=%.2f max_ratio=%.2f%n", iid, aIn, maxP, maxRatio);
            // Glide maps window distance onto arc length; a large ratio
            // multiplies render speed/yaw (bus sliding diagonally at I2).
            assertTrue(maxRatio <= 1.85,
                    "Path/window ratio too large at " + iid + ": " + maxRatio);
        }
    }

    private static double normalizeAngle(double a) {
        while (a > Math.PI) a -= 2.0 * Math.PI;
        while (a < -Math.PI) a += 2.0 * Math.PI;
        return a;
    }
}
