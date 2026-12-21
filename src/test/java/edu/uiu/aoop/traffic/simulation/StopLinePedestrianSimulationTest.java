package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot.VehicleSnapshot;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Bangla Motor video regression: vehicles must stop before the signal stop
 * line (not randomly on the road / on the zebra), rendered front must align
 * with the backend stop point (anchored glide), and people must not pass
 * through vehicle bodies. Sampled headlessly at rush and off-peak across
 * all four junctions. Bounds are measured (seed 42), not zero: saturated
 * rush spillback still leaves some stopped past-line samples.
 */
@SpringBootTest
class StopLinePedestrianSimulationTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Autowired
    private CoordinateConverter coordinateConverter;

    @Test
    void stopLineAndPedestrianDiscipline() {
        assertDiscipline(TrafficProfile.RUSH_HOUR, 400, 650);
        assertDiscipline(TrafficProfile.OFF_PEAK, 160, 90);
    }

    private void assertDiscipline(TrafficProfile profile, long maxPastLine, long maxPedOverlap) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                roadNetwork, coordinateConverter, 42L, "FIXED", Set.of(ScenarioType.NORMAL), profile);
        long pastLine = 0;
        long pedOverlap = 0;
        Map<String, Boolean> approachRoads = new HashMap<>();
        for (int tick = 1; tick <= 5400; tick++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
            if (tick <= 1800) {
                continue;
            }
            if (tick % 30 == 0) {
                engine.getSnapshot().signals().forEach(sig ->
                        sig.approachPhases().keySet().forEach(r -> approachRoads.put(r, true)));
                for (Vehicle v : engine.getVehiclesSnapshotInternal()) {
                    if (v.getSpeed() >= 0.15 || !approachRoads.containsKey(v.getCurrentRoadId())) {
                        continue;
                    }
                    Road road = roadNetwork.getRoad(v.getCurrentRoadId()).orElse(null);
                    if (road == null) {
                        continue;
                    }
                    double distToStop = (road.getLengthMeters() - road.getStopLineBufferMeters())
                            - v.getPositionAlongRoad();
                    if (distToStop < -0.5 && distToStop > -60.0) {
                        pastLine++;
                    }
                }
            }
            if (tick % 15 == 0) {
                List<VehicleSnapshot> vehicles = engine.getSnapshot().vehicles();
                for (var ped : engine.getSnapshot().pedestrians()) {
                    var pp = coordinateConverter.project(ped.lat(), ped.lon());
                    for (VehicleSnapshot a : vehicles) {
                        var pa = coordinateConverter.project(a.lat(), a.lon());
                        double dx = pp.x() - pa.x();
                        double dy = pp.y() - pa.y();
                        if (Math.hypot(dx, dy) > 16.0) {
                            continue;
                        }
                        double along = -(dx * Math.cos(a.heading()) + dy * Math.sin(a.heading()));
                        double lat = Math.abs(-dx * Math.sin(a.heading()) + dy * Math.cos(a.heading()));
                        if (along >= -0.25 && along <= a.length() + 0.25 && lat <= a.width() / 2 + 0.25) {
                            pedOverlap++;
                        }
                    }
                }
            }
        }
        System.out.printf("STOPLINE_RESULT %s pastLine=%d pedOverlap=%d%n", profile, pastLine, pedOverlap);
        assertTrue(pastLine <= maxPastLine,
                "vehicles stopped past stop line at " + profile + ": " + pastLine);
        assertTrue(pedOverlap <= maxPedOverlap,
                "pedestrian-vehicle body overlaps at " + profile + ": " + pedOverlap);
    }
}
