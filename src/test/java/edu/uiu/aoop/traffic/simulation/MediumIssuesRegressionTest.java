package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.factory.VehicleSpawner;
import edu.uiu.aoop.traffic.model.ControlType;
import edu.uiu.aoop.traffic.model.DataConfidence;
import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsCollector;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.scenario.ScenarioModifiers;
import edu.uiu.aoop.traffic.signal.SignalPhase;
import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.state.VehicleStateType;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.FixedTimeStrategy;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Regression tests for the MEDIUM issues found in review (2026-12-26). */
@SpringBootTest
class MediumIssuesRegressionTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Autowired
    private CoordinateConverter coordinateConverter;

    private TrafficSignal hybridSignal() {
        return new TrafficSignal(
                new Intersection("I2", "Karwan Bazar", "N_KB", true,
                        ControlType.HYBRID, DataConfidence.MEDIUM,
                        List.of("R_MAIN_SB_1", "R_MAIN_NB_2", "R_KB_E_IN", "R_KB_W_IN")),
                new FixedTimeStrategy(), 0.0);
    }

    @Test
    void policeOverrideStartsAndEndsThroughYellowAndAllRed() {
        TrafficSignal signal = hybridSignal();
        Random random = new Random(1);
        assertEquals(SignalPhase.GREEN, signal.getPhaseForApproach("R_MAIN_SB_1"));

        signal.requestPoliceOverride(false, 0.2);
        assertEquals(SignalPhase.YELLOW, signal.getPhaseForApproach("R_MAIN_SB_1"),
                "police start must show yellow first, not flip greens");
        assertEquals(SignalPhase.RED, signal.getPhaseForApproach("R_KB_E_IN"));
        signal.update(2.1, Map.of(), random);
        assertTrue(signal.getApproachPhases().values().stream()
                        .allMatch(ph -> ph == SignalPhase.RED),
                "all-red clearance before police green");
        signal.update(1.0, Map.of(), random);
        assertTrue(signal.isPoliceOverrideActive());
        assertEquals(SignalPhase.GREEN, signal.getPhaseForApproach("R_KB_E_IN"));

        signal.update(0.3, Map.of(), random);
        assertEquals(SignalPhase.YELLOW, signal.getPhaseForApproach("R_KB_E_IN"),
                "police end must show yellow first");
        signal.update(2.1, Map.of(), random);
        assertTrue(signal.getApproachPhases().values().stream()
                .allMatch(ph -> ph == SignalPhase.RED));
        signal.update(1.0, Map.of(), random);
        assertFalse(signal.isPoliceOverrideActive());
        assertEquals(SignalPhase.GREEN, signal.getPhaseForApproach("R_MAIN_SB_1"));
    }

    @Test
    void recommendedRephaseGoesThroughYellowAndAllRed() {
        TrafficSignal signal = hybridSignal();
        Random random = new Random(1);
        signal.requestStageElapsed(TrafficSignal.CycleStage.CROSS_GREEN, 0.0);
        assertEquals(SignalPhase.YELLOW, signal.getPhaseForApproach("R_MAIN_SB_1"));
        assertEquals(SignalPhase.RED, signal.getPhaseForApproach("R_KB_E_IN"));
        signal.update(2.1, Map.of(), random);
        assertTrue(signal.getApproachPhases().values().stream()
                .allMatch(ph -> ph == SignalPhase.RED));
        signal.update(1.0, Map.of(), random);
        assertEquals(TrafficSignal.CycleStage.CROSS_GREEN, signal.getStage());
        assertEquals(SignalPhase.GREEN, signal.getPhaseForApproach("R_KB_E_IN"));
    }

    @Test
    void partialTrafficMixMissingTypesAreZero() {
        VehicleSpawner spawner = new VehicleSpawner(roadNetwork, TrafficProfile.RUSH_HOUR);
        spawner.setTrafficMixOverride(Map.of(VehicleType.CAR, 100.0));
        Random random = new Random(42);
        for (int i = 0; i < 50; i++) {
            Vehicle vehicle = spawner.spawnOne(random, new ScenarioModifiers());
            assertEquals(VehicleType.CAR, vehicle.getType(),
                    "CAR:100 must spawn only cars");
        }
    }

    @Test
    void secondStartDuringWarmupDoesNotRunLiveTicks() {
        SimulationEngine engine = new SimulationEngine(roadNetwork, coordinateConverter);
        engine.start();
        assertTrue(engine.isWarmingUp());
        engine.start();
        assertFalse(engine.isRunning(),
                "second Start during warm-up must not enable live ticks");
        engine.reset();
        assertFalse(engine.isWarmingUp());
        engine.start();
        assertTrue(engine.isWarmingUp(), "Start after Reset begins a fresh warm-up");
        engine.pause();
        assertFalse(engine.isWarmingUp());
        assertFalse(engine.isRunning());
    }

    @Test
    void waitTimeUsesVehicleTotalAndDoesNotLeakFinishedVehicles() {
        MetricsCollector collector = new MetricsCollector(roadNetwork);
        SimulationSnapshot.VehicleSnapshot waiting = new SimulationSnapshot.VehicleSnapshot(
                "V1", VehicleType.CAR, VehicleStateType.WAITING, "RULE_FOLLOWING",
                0.0, 0.0, 0.0, 0.0, 4.5, 1.8, false, "R_MAIN_SB_1", 0, 12.5);
        collector.onSimulationTick(snapshotWith(List.of(waiting)));
        assertEquals(12.5, collector.getLatest().avgWaitSeconds(), 1e-9,
                "collector must use the vehicle's own wait total");
        collector.onSimulationTick(snapshotWith(List.of()));
        assertEquals(0.0, collector.getLatest().avgWaitSeconds(), 1e-9,
                "finished vehicle wait must not linger");
    }

    private SimulationSnapshot snapshotWith(
            List<SimulationSnapshot.VehicleSnapshot> vehicles) {
        return new SimulationSnapshot(
                1L, 0.0, true, 1, "FIXED", TrafficProfile.RUSH_HOUR,
                DayType.WEEKDAY, "09:00", 9, 60, Set.of(ScenarioType.NORMAL),
                List.of(), new MetricsSnapshot(0.0, 0, Map.of(), 0, 0.0, Map.of(), 0, 0.0),
                vehicles, List.of());
    }

    @Test
    void interruptedJobStopsSimulationLoop() {
        SimulationEngine engine = SimulationEngine.createHeadless(
                roadNetwork, coordinateConverter, 42L, "FIXED",
                Set.of(ScenarioType.NORMAL), TrafficProfile.RUSH_HOUR);
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class,
                    () -> engine.step(SimulationEngine.FIXED_DT_SECONDS),
                    "cancelled/timed-out job must stop stepping");
        } finally {
            Thread.interrupted(); // clear for other tests
        }
    }
}
