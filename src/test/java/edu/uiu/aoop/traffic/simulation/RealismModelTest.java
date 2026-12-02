package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.strategy.IdmModel;
import edu.uiu.aoop.traffic.strategy.IdmParams;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class RealismModelTest {

    @Autowired
    private RoadNetwork network;

    @Autowired
    private CoordinateConverter converter;

    @Test
    void idmAcceleratesInFreeFlowAndDeceleratesWhenClosing() {
        IdmParams p = IdmModel.baseFor(VehicleType.CAR);
        double freeAccel = IdmModel.computeAcceleration(2.0, 0.0, Double.POSITIVE_INFINITY, p);
        assertTrue(freeAccel > 0.5, "IDM should accelerate in free flow");

        double brakeAccel = IdmModel.computeAcceleration(10.0, 8.0, 3.0, p);
        assertTrue(brakeAccel < -2.0, "IDM should decelerate strongly when closing into short gap");
    }

    @Test
    void noOverlapInvariantHoldsInDenseRushHour() {
        SimulationEngine engine = SimulationEngine.createHeadless(
                network, converter, 42L, "FIXED", EnumSet.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);

        for (int i = 0; i < 900; i++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
            assertEquals(0, engine.getSpatialGrid().countOverlaps(), "Overlap detected at tick " + i);
        }
    }

    @Test
    void sameSeedProducesDeterministicResults() {
        SimulationEngine a = SimulationEngine.createHeadless(
                network, converter, 42L, "FIXED", EnumSet.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);
        SimulationEngine b = SimulationEngine.createHeadless(
                network, converter, 42L, "FIXED", EnumSet.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);

        for (int i = 0; i < 300; i++) {
            a.step(SimulationEngine.FIXED_DT_SECONDS);
            b.step(SimulationEngine.FIXED_DT_SECONDS);
        }

        MetricsSnapshot mA = a.getMetricsCollector().getLatest();
        MetricsSnapshot mB = b.getMetricsCollector().getLatest();
        assertEquals(mA.avgSpeedKmh(), mB.avgSpeedKmh(), 1e-9);
        assertEquals(mA.vehiclesInSystem(), mB.vehiclesInSystem());
        assertEquals(mA.vehiclesCompleted(), mB.vehiclesCompleted());
    }
}
