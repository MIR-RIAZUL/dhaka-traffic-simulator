package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Ambulance dispatch must never fail with a conflict: it enters the
 * clearest entry lane, or queues and auto-retries until a lane clears.
 */
@SpringBootTest
class AmbulanceDispatchTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Autowired
    private CoordinateConverter coordinateConverter;

    @Test
    void dispatchAlwaysSucceedsOrQueuesAndEventuallyEnters() {
        for (TrafficProfile profile : new TrafficProfile[] {TrafficProfile.RUSH_HOUR, TrafficProfile.OFF_PEAK}) {
            SimulationEngine engine = SimulationEngine.createHeadless(
                    roadNetwork, coordinateConverter, 42L, "FIXED", Set.of(ScenarioType.NORMAL), profile);
            for (int tick = 0; tick < 3600; tick++) {
                engine.step(SimulationEngine.FIXED_DT_SECONDS);
            }
            long ambulancesBefore = countAmbulances(engine);
            for (int i = 0; i < 5; i++) {
                var dispatch = engine.spawnAmbulance();
                assertTrue("DISPATCHED".equals(dispatch.status()) || "QUEUED".equals(dispatch.status()),
                        profile + " dispatch status " + dispatch.status());
                assertTrue(dispatch.message() != null && !dispatch.message().isBlank());
            }
            for (int tick = 0; tick < 5400 && engine.getPendingAmbulanceDispatches() > 0; tick++) {
                engine.step(SimulationEngine.FIXED_DT_SECONDS);
            }
            assertTrue(countAmbulances(engine) > ambulancesBefore,
                    profile + ": at least one dispatched ambulance entered");
        }
    }

    private long countAmbulances(SimulationEngine engine) {
        return engine.getVehiclesSnapshotInternal().stream()
                .filter(v -> v.getType() == VehicleType.AMBULANCE).count();
    }
}
