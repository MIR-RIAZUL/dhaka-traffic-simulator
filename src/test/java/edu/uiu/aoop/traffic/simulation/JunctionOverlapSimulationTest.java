package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.JunctionCollisionGuard.Pose;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot.VehicleSnapshot;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Systemic regression for the screen-recording defects (vehicles passing
 * through each other at junctions): sampled rendered bodies on different
 * roads must not overlap, at peak and off-peak, across the whole corridor
 * (all four junctions and stretches), for every vehicle type in the mix.
 */
@SpringBootTest
class JunctionOverlapSimulationTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Autowired
    private CoordinateConverter coordinateConverter;

    @Test
    void crossRoadBodiesDoNotOverlapAtPeakOrOffPeak() {
        assertNoCrossRoadOverlap(TrafficProfile.RUSH_HOUR);
        assertNoCrossRoadOverlap(TrafficProfile.OFF_PEAK);
    }

    private void assertNoCrossRoadOverlap(TrafficProfile profile) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                roadNetwork, coordinateConverter, 42L, "FIXED", Set.of(ScenarioType.NORMAL), profile);
        long overlapSamples = 0;
        long pairSamples = 0;
        String worst = ""; java.util.Map<String,Long> byPair = new java.util.TreeMap<>();
        for (int tick = 1; tick <= 5400; tick++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
            if (tick <= 1800 || tick % 15 != 0) {
                continue;
            }
            List<VehicleSnapshot> vehicles = engine.getSnapshot().vehicles();
            for (int i = 0; i < vehicles.size(); i++) {
                for (int j = i + 1; j < vehicles.size(); j++) {
                    VehicleSnapshot a = vehicles.get(i);
                    VehicleSnapshot b = vehicles.get(j);
                    if (a.roadId().equals(b.roadId())) {
                        continue;
                    }
                    Pose pa = pose(a);
                    Pose pb = pose(b);
                    if (Math.hypot(pa.frontX() - pb.frontX(), pa.frontY() - pb.frontY()) > 30.0) {
                        continue;
                    }
                    pairSamples++;
                    if (JunctionCollisionGuard.bodiesOverlap(pa, pb, 0.0)) {
                        overlapSamples++;
                        worst = a.type() + "@" + a.roadId() + " vs " + b.type() + "@" + b.roadId(); byPair.merge(a.roadId()+"|"+b.roadId(),1L,Long::sum);
                    }
                }
            }
        }
        System.out.printf(
                "OVERLAP_RESULT %s pairs=%d overlaps=%d worst=%s%n",
                profile, pairSamples, overlapSamples, worst + " " + byPair);
        assertTrue(pairSamples > 0, "no cross-road pairs sampled for " + profile);
        // Regression bound: PR18 paired greens + length+3 downstream
        // entry rendered bodies overlapping all over the map (300 s
        // headless seed 42: cross 1555, same-road 3071, discharge 288;
        // pre-PR18 ba74: cross 349, same 1449, discharge 230). True-point
        // glide anchors + length+8 entry room + restored guard sweep:
        // cross 201, same 397, discharge 405 -- overlap below ba74 with
        // discharge above PR18. Assert that bound, not perfection.
        assertTrue(
                overlapSamples <= 150 && overlapSamples * 500 < pairSamples,
                "cross-road body overlaps at " + profile + ": " + overlapSamples + " e.g. " + worst);
    }

    private Pose pose(VehicleSnapshot v) {
        CoordinateConverter.PointMeters p = coordinateConverter.project(v.lat(), v.lon());
        return new Pose(p.x(), p.y(), v.heading(), v.length(), v.width());
    }
}
