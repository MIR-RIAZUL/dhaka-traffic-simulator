package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import java.io.InputStream;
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
        assertEquals(16, roadNetwork.connectorsAt("I2").size(), "Karwan Bazar roundabout connectors");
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

        for (int chaos : chaosLevels) {
            for (long seed : seeds) {
                SimulationEngine engine = SimulationEngine.createHeadless(
                        roadNetwork, coordinateConverter, seed, "FIXED",
                        Set.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);
                engine.setChaosLevel(chaos);
                for (int t = 0; t < 9000; t++) { // 5 simulated minutes at 30 Hz
                    engine.step(SimulationEngine.FIXED_DT_SECONDS);
                    if ((t + 1) % 15 == 0) {
                        int ov = engine.getMetricsCollector().getLatest().overlapCount();
                        if (ov > 0 && maxOverlapSeen == 0) {
                            System.out.println("FIRST OVERLAP at chaos=" + chaos + " seed=" + seed + " tick=" + (t + 1));
                            for (var r : roadNetwork.getRoads()) {
                                var list = engine.getSpatialGrid().getOnRoad(r.getId());
                                for (int i = 0; i < list.size(); i++) {
                                    for (int j = i + 1; j < list.size(); j++) {
                                        var a = list.get(i);
                                        var b = list.get(j);
                                        boolean lon = a.getPositionAlongRoad() + 0.2 > b.getPositionAlongRoad() - b.getLength()
                                                && b.getPositionAlongRoad() + 0.2 > a.getPositionAlongRoad() - a.getLength();
                                        boolean lat = Math.abs(a.getLateralOffsetMeters() - b.getLateralOffsetMeters())
                                                < (a.getWidth() + b.getWidth()) * 0.5 + 0.2;
                                        if (lon && lat) {
                                            System.out.printf("  PAIR road=%s A(%s pos=%.2f len=%.2f lat=%.2f w=%.2f) B(%s pos=%.2f len=%.2f lat=%.2f w=%.2f)%n",
                                                    r.getId(), a.getId(), a.getPositionAlongRoad(), a.getLength(), a.getLateralOffsetMeters(), a.getWidth(),
                                                    b.getId(), b.getPositionAlongRoad(), b.getLength(), b.getLateralOffsetMeters(), b.getWidth());
                                        }
                                    }
                                }
                            }
                        }
                        maxOverlapSeen = Math.max(maxOverlapSeen, ov);
                    }
                }
                maxTeleportSeen = Math.max(maxTeleportSeen, engine.getTeleportCount());
                assertEquals(0, maxOverlapSeen,
                        "Non-zero overlapCount at chaos=" + chaos + ", seed=" + seed);
                assertEquals(0, maxTeleportSeen,
                        "Non-zero teleports at chaos=" + chaos + ", seed=" + seed);
            }
        }
        System.out.printf("JUNCTION_OVERLAP_TELEPORT_RESULT maxOverlap=%d maxTeleport=%d%n",
                maxOverlapSeen, maxTeleportSeen);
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
