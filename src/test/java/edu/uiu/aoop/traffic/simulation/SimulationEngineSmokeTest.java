package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class SimulationEngineSmokeTest {

    @Autowired
    private SimulationEngine simulationEngine;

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
}
