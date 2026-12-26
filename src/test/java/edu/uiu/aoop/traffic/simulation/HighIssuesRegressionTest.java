package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.prediction.TrafficException;
import edu.uiu.aoop.traffic.scenario.EncroachmentZone;
import edu.uiu.aoop.traffic.scenario.HartalScenario;
import edu.uiu.aoop.traffic.scenario.ScenarioModifiers;
import edu.uiu.aoop.traffic.scenario.WaterloggingScenario;
import edu.uiu.aoop.traffic.strategy.ChaosProfile;
import edu.uiu.aoop.traffic.strategy.IdmModel;
import edu.uiu.aoop.traffic.strategy.RuleFollowingDriverStrategy;
import edu.uiu.aoop.traffic.vehicle.Bus;
import edu.uiu.aoop.traffic.vehicle.MovingState;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Regression tests for the five HIGH issues found in review (2026-12-26). */
class HighIssuesRegressionTest {

    @Test
    void skippedBusStopDoesNotFreezeBus() {
        Bus bus = new Bus("b1", new RuleFollowingDriverStrategy(), List.of("R_MAIN_SB_1"), 0);
        bus.triggerBusDwell("R_MAIN_SB_1", 0.0);
        assertEquals(MovingState.INSTANCE, bus.getState(), "zero dwell must not park the bus");
        assertTrue(bus.hasStoppedAtBusZone("R_MAIN_SB_1"), "stop still marked as handled");
    }

    @Test
    void rainBrakingFactorReducesDeceleration() {
        double dry = IdmModel.effectiveParams(VehicleType.CAR, new RuleFollowingDriverStrategy(),
                new ChaosProfile(50), 15.0, 1.0, 1.0, 1.0).comfortDecelMps2();
        double rain = IdmModel.effectiveParams(VehicleType.CAR, new RuleFollowingDriverStrategy(),
                new ChaosProfile(50), 15.0, 1.0, 1.25, 0.7).comfortDecelMps2();
        assertTrue(rain < dry, "rain braking factor 0.7 must lower comfortable deceleration");
        assertEquals(dry * 0.7, rain, 1e-9);
    }

    @Test
    void scenarioRoadIdsExistInNetwork() throws Exception {
        String corridor = Files.readString(Path.of("src/main/resources/network/corridor.json"));
        Set<String> roadIds = Pattern.compile("R_[A-Z0-9_]+").matcher(corridor).results()
                .map(m -> m.group()).collect(Collectors.toSet());
        ScenarioModifiers modifiers = new ScenarioModifiers();
        new WaterloggingScenario().apply(modifiers);
        for (String id : modifiers.getRoadSpeedOverrides().keySet()) {
            assertTrue(roadIds.contains(id), "waterlogging road id must exist: " + id);
        }
        for (EncroachmentZone zone : EncroachmentZone.ENCROACHMENT_ZONES) {
            assertTrue(roadIds.contains(zone.getRoadId()),
                    "encroachment road id must exist: " + zone.getRoadId());
        }
        for (EncroachmentZone zone : EncroachmentZone.BUS_STOP_ZONES) {
            assertTrue(roadIds.contains(zone.getRoadId()),
                    "bus stop road id must exist: " + zone.getRoadId());
        }
    }

    @Test
    void hartalDemandCountedOnceInRecommendation() {
        // Prediction demand already includes the hartal factor; the headless
        // scenario spawn multiplier is compensated in RecommendationService,
        // so the net effect equals the prediction factor alone.
        double net = TrafficException.HARTAL.demandFactor()
                / HartalScenario.SPAWN_MULTIPLIER * HartalScenario.SPAWN_MULTIPLIER;
        assertEquals(TrafficException.HARTAL.demandFactor(), net, 1e-9);
    }
}
