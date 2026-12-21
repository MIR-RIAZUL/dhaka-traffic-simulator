package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Broken-down bus lifecycle: it must spawn on every activation path
 * (headless setScenarios, toggle, reset/config-load) and be removed when
 * the scenario is switched off.
 */
@SpringBootTest
class BrokenDownBusLifecycleTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Autowired
    private CoordinateConverter coordinateConverter;

    private SimulationEngine headless(Set<ScenarioType> scenarios) {
        return SimulationEngine.createHeadless(
                roadNetwork, coordinateConverter, 42L, "FIXED", scenarios, TrafficProfile.RUSH_HOUR);
    }

    private static boolean hasStalledBus(SimulationEngine engine) {
        return engine.getVehiclesSnapshotInternal().stream()
                .anyMatch(v -> v.getId().startsWith("BUS-STALL"));
    }

    @Test
    void headlessSetScenariosSpawnsBusAndToggleOffRemovesIt() {
        SimulationEngine engine = headless(Set.of(ScenarioType.NORMAL));
        assertFalse(hasStalledBus(engine));

        engine.setScenarios(Set.of(ScenarioType.BROKEN_DOWN_BUS));
        assertTrue(hasStalledBus(engine), "setScenarios should spawn the broken-down bus");

        engine.toggleScenario(ScenarioType.BROKEN_DOWN_BUS);
        assertFalse(hasStalledBus(engine), "toggling off should remove the broken-down bus");

        engine.toggleScenario(ScenarioType.BROKEN_DOWN_BUS);
        assertTrue(hasStalledBus(engine), "toggling on should spawn it again");
    }

    @Test
    void headlessCreationWithScenarioSpawnsBus() {
        SimulationEngine engine = headless(Set.of(ScenarioType.BROKEN_DOWN_BUS));
        assertTrue(hasStalledBus(engine));
    }

    @Test
    void resetKeepsActiveBrokenDownBusScenario() {
        SimulationEngine engine = headless(Set.of(ScenarioType.BROKEN_DOWN_BUS));
        engine.reset();
        assertTrue(hasStalledBus(engine), "reset (as in config load) must respawn the bus");
    }

    @Test
    void snapshotSignalsExposePhaseAndRemainingSeconds() {
        SimulationEngine engine = headless(Set.of(ScenarioType.NORMAL));
        for (int i = 0; i < 90; i++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        SimulationSnapshot snapshot = engine.getSnapshot();
        assertFalse(snapshot.signals().isEmpty());
        for (SimulationSnapshot.SignalSnapshot signal : snapshot.signals()) {
            assertTrue(signal.phase() != null);
            assertTrue(signal.remainingSeconds() >= 0.0 && signal.remainingSeconds() <= 90.0,
                    "remainingSeconds out of range: " + signal.remainingSeconds());
        }
        for (SimulationSnapshot.VehicleSnapshot vehicle : snapshot.vehicles()) {
            assertTrue(Set.of("NONE", "LEFT", "RIGHT").contains(vehicle.indicator()),
                    "unexpected indicator: " + vehicle.indicator());
        }
    }
}
