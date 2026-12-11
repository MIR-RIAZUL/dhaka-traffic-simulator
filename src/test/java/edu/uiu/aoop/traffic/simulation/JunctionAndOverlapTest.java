package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.JunctionConnector;
import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.model.RoadPoint;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import java.io.InputStream;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

@SpringBootTest
class JunctionAndOverlapTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Autowired
    private CoordinateConverter coordinateConverter;

    @Test
    void buildsConnectorsRoundaboutAndExtendsStubsOutsideScenes() throws Exception {
        assertEquals(12, roadNetwork.connectorsAt("I1").size(), "Farmgate connectors");
        assertEquals(8, roadNetwork.connectorsAt("I2").size(), "Karwan Bazar roundabout merge/diverge connectors");
        assertEquals(12, roadNetwork.connectorsAt("I3").size(), "Bangla Motor connectors");
        assertEquals(12, roadNetwork.connectorsAt("I4").size(), "Shahbag connectors");
        assertNotNull(roadNetwork.getRoundaboutRing(), "Karwan Bazar roundaboutRing");
        assertTrue(roadNetwork.getRoundaboutRing().getPoints().size() >= 20);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode scenesArr;
        try (InputStream is = new ClassPathResource("network/scenes.json").getInputStream()) {
            scenesArr = mapper.readTree(is).path("scenes");
        }

        Map<String, String> stubToJunction = Map.of(
                "N_FG_N", "N_FG",
                "N_FG_W", "N_FG",
                "N_FG_SW", "N_FG",
                "N_KB_E", "N_KB",
                "N_KB_W", "N_KB",
                "N_BM_E", "N_BM",
                "N_BM_W", "N_BM",
                "N_SB_E", "N_SB",
                "N_SB_W", "N_SB",
                "N_SB_S", "N_SB");

        for (Map.Entry<String, String> e : stubToJunction.entrySet()) {
            Node stub = roadNetwork.getNode(e.getKey()).orElseThrow();
            Node junc = roadNetwork.getNode(e.getValue()).orElseThrow();
            double distJunc = haversineMeters(stub.getLat(), stub.getLon(), junc.getLat(), junc.getLon());
            assertTrue(distJunc >= 350.0, e.getKey() + " distance from junction < 350m: " + distJunc);

            for (JsonNode sc : scenesArr) {
                double limit = sc.path("radiusMeters").asDouble() + sc.path("borderMeters").asDouble();
                double dScene = haversineMeters(
                        stub.getLat(), stub.getLon(),
                        sc.path("centerLat").asDouble(), sc.path("centerLon").asDouble());
                assertTrue(dScene > limit,
                        e.getKey() + " inside scene " + sc.path("id").asText() + ": " + dScene + " <= " + limit);
            }
        }
    }

    @Test
    void zeroOverlapsAndZeroTeleportsAcrossRushHourChaosAndSeeds() {
        int[] chaosLevels = {0, 60, 100};
        long[] seeds = {42L, 43L, 44L};
        int maxOverlapSeen = 0;
        int maxTeleportSeen = 0;
        double maxStandardRearDev = 0.0;
        double maxHeavyRearDev = 0.0;
        Set<JunctionConnector.Movement> usedMovements = EnumSet.noneOf(JunctionConnector.Movement.class);

        for (int chaos : chaosLevels) {
            for (long seed : seeds) {
                SimulationEngine engine = SimulationEngine.createHeadless(
                        roadNetwork, coordinateConverter, seed, "FIXED",
                        Set.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);
                engine.setChaosLevel(chaos);
                for (int t = 0; t < 18000; t++) { // 10 simulated minutes at 30 Hz
                    engine.step(SimulationEngine.FIXED_DT_SECONDS);
                    if ((t + 1) % 15 == 0) {
                        int ov = engine.getMetricsCollector().getLatest().overlapCount();
                        maxOverlapSeen = Math.max(maxOverlapSeen, ov);
                        for (Vehicle v : engine.getSpatialGrid().getOnRoad("R_I2_RING")) {
                            List<String> route = v.getRoute();
                            int rIdx = route.indexOf("R_I2_RING");
                            if (rIdx >= 2 && rIdx + 2 < route.size()) {
                                String inArm = route.get(rIdx - 2);
                                String outArm = route.get(rIdx + 2);
                                if ((inArm.equals("R_KB_W_IN") && outArm.equals("R_KB_W_OUT"))
                                        || (inArm.equals("R_MAIN_SB_1") && outArm.equals("R_MAIN_NB_1"))) {
                                    usedMovements.add(JunctionConnector.Movement.U_TURN);
                                }
                            }
                        }
                        for (JunctionConnector conn : roadNetwork.getConnectors()) {
                            for (Vehicle v : engine.getSpatialGrid().getOnRoad(conn.getId())) {
                                usedMovements.add(conn.getMovement());
                                if (conn.getMovement() != JunctionConnector.Movement.THROUGH
                                        && v.getPositionAlongRoad() >= v.getLength()
                                        && v.getPositionAlongRoad() <= conn.getLengthMeters() - 1.0) {
                                    // Measure rear-axle off-tracking relative to vehicle center on the connector
                                    double rearDist = pointToPolylineDist(v.getRearX(), v.getRearY(), conn.getPoints());
                                    double centerDist = pointToPolylineDist(v.getX(), v.getY(), conn.getPoints());
                                    double dev = Math.abs(rearDist - centerDist);
                                    if (v.getLength() > 6.0) {
                                        maxHeavyRearDev = Math.max(maxHeavyRearDev, dev);
                                    } else {
                                        maxStandardRearDev = Math.max(maxStandardRearDev, dev);
                                    }
                                }
                            }
                        }
                    }
                }
                maxTeleportSeen = Math.max(maxTeleportSeen, engine.getTeleportCount());
                assertEquals(0, maxOverlapSeen,
                        "Non-zero world-space overlapCount at chaos=" + chaos + ", seed=" + seed);
                assertEquals(0, maxTeleportSeen,
                        "Non-zero teleports at chaos=" + chaos + ", seed=" + seed);
            }
        }
        assertTrue(maxStandardRearDev < 1.5,
                "Standard-vehicle turning rear-axle deviation exceeded 1.5 m: " + maxStandardRearDev);
        assertTrue(maxHeavyRearDev < 2.6,
                "Heavy-vehicle (bus/truck) turning rear-axle off-tracking exceeded 2.6 m: " + maxHeavyRearDev);
        for (JunctionConnector.Movement m : JunctionConnector.Movement.values()) {
            assertTrue(usedMovements.contains(m), "Turn type not used by any vehicle: " + m);
        }
        System.out.printf("JUNCTION_OVERLAP_TELEPORT_RESULT maxOverlap=%d maxTeleport=%d stdRearDev=%.3fm heavyRearDev=%.3fm movements=%s%n",
                maxOverlapSeen, maxTeleportSeen, maxStandardRearDev, maxHeavyRearDev, usedMovements);
    }

    private static double pointToPolylineDist(double px, double py, List<RoadPoint> pts) {
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < pts.size() - 1; i++) {
            double ax = pts.get(i).x();
            double ay = pts.get(i).y();
            double bx = pts.get(i + 1).x();
            double by = pts.get(i + 1).y();
            double dx = bx - ax;
            double dy = by - ay;
            double lenSq = dx * dx + dy * dy;
            double t = lenSq > 1e-9 ? Math.max(0.0, Math.min(1.0, ((px - ax) * dx + (py - ay) * dy) / lenSq)) : 0.0;
            double d = Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
            if (d < best) {
                best = d;
            }
        }
        return best;
    }

    private static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000.0;
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = Math.toRadians(lat2 - lat1);
        double dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2.0 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
    }
}
