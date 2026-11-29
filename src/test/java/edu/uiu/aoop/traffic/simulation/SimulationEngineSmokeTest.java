package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class SimulationEngineSmokeTest {

    @Autowired
    private SimulationEngine simulationEngine;

    @Autowired
    private RoadNetwork roadNetwork;

    @Autowired
    private CoordinateConverter coordinateConverter;

    @Test
    void runsOneHundredSimulationTicksWithoutExceptions() {
        assertDoesNotThrow(() -> {
            for (int i = 0; i < 100; i++) {
                simulationEngine.step(SimulationEngine.FIXED_DT_SECONDS);
            }
        });

        SimulationSnapshot snapshot = simulationEngine.getSnapshot();
        assertTrue(snapshot.tickCount() >= 100);
        assertTrue(snapshot.signals().size() == 4);
    }

    @Test
    void verifiesCalibrationForRushHourAndOffPeakSeed42() {
        double rushSpeed = measurePostWarmupSpeed(TrafficProfile.RUSH_HOUR);
        double offPeakSpeed = measurePostWarmupSpeed(TrafficProfile.OFF_PEAK);
        System.out.printf("CALIBRATION_RESULT RUSH_HOUR=%.2f km/h OFF_PEAK=%.2f km/h%n", rushSpeed, offPeakSpeed);
        assertTrue(rushSpeed >= 7.0 && rushSpeed <= 15.0, "Rush hour speed out of [7, 15]: " + rushSpeed);
        assertTrue(offPeakSpeed >= 20.0 && offPeakSpeed <= 35.0, "Off-peak speed out of [20, 35]: " + offPeakSpeed);
    }

    private double measurePostWarmupSpeed(TrafficProfile profile) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                roadNetwork, coordinateConverter, 42L, "FIXED", Set.of(ScenarioType.NORMAL), profile);
        double speedSum = 0.0;
        int samples = 0;
        for (int tick = 1; tick <= 9000; tick++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
            if (tick > 1800 && tick % 30 == 0) {
                speedSum += engine.getMetricsCollector().getLatest().avgSpeedKmh();
                samples++;
            }
        }
        return speedSum / samples;
    }
}
