package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Green-but-not-going regression: a queue leader at the stop line on green
 * must discharge when its exit lane can clear the box. The old any-lane
 * downstream check (length+17 m, any slow vehicle in any exit lane) froze
 * whole green phases. Bounds measured seed 42: rush green-stopped samples
 * 372 -&gt; 294, discharge 84 -&gt; 112; off-peak 62 -&gt; 48, 82 -&gt; 90.
 * Saturated rush still leaves some green-stopped samples (exit jam).
 */
@SpringBootTest
class GreenDischargeSimulationTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Autowired
    private CoordinateConverter coordinateConverter;

    @Test
    void greenQueueDischarges() {
        assertDischarge(TrafficProfile.RUSH_HOUR, 340, 100);
        assertDischarge(TrafficProfile.OFF_PEAK, 60, 85);
    }

    private void assertDischarge(TrafficProfile profile, long maxGreenStopped, long minDischarge) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                roadNetwork, coordinateConverter, 42L, "FIXED", Set.of(ScenarioType.NORMAL), profile);
        Map<String, String> phaseByRoad = new HashMap<>();
        Set<String> wasBeforeLine = new HashSet<>();
        long greenStoppedSamples = 0;
        long discharge = 0;
        for (int tick = 1; tick <= 5400; tick++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
            if (tick % 10 == 0) {
                phaseByRoad.clear();
                engine.getSnapshot().signals().forEach(sig -> sig.approachPhases()
                        .forEach((road, phase) -> phaseByRoad.put(road, phase.name())));
            }
            if (tick <= 1800) {
                continue;
            }
            for (Vehicle v : engine.getVehiclesSnapshotInternal()) {
                Road road = roadNetwork.getRoad(v.getCurrentRoadId()).orElse(null);
                if (road == null) {
                    continue;
                }
                double dist = (road.getLengthMeters() - road.getStopLineBufferMeters())
                        - v.getPositionAlongRoad();
                boolean green = "GREEN".equals(phaseByRoad.get(v.getCurrentRoadId()));
                if (dist >= 0) {
                    wasBeforeLine.add(v.getId());
                } else if (wasBeforeLine.remove(v.getId()) && green) {
                    discharge++;
                }
                if (green && v.getSpeed() < 0.15 && dist >= -3.0 && dist <= 3.0 && tick % 30 == 0) {
                    greenStoppedSamples++;
                }
            }
        }
        System.out.printf("GREEN_RESULT %s greenStopped=%d discharge=%d%n",
                profile, greenStoppedSamples, discharge);
        assertTrue(greenStoppedSamples <= maxGreenStopped,
                "green-stopped queue samples at " + profile + ": " + greenStoppedSamples);
        assertTrue(discharge >= minDischarge,
                "green discharge count at " + profile + ": " + discharge);
    }
}
