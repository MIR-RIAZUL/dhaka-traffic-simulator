package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.TimeOfDayProfile;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class VisualOnlyInvarianceTest {

    @Autowired
    private RoadNetwork roadNetwork;

    @Autowired
    private CoordinateConverter coordinateConverter;

    @Autowired
    private TimeOfDayProfile timeOfDayProfile;

    @Test
    void visualJunctionGlideLeavesSimulationBitIdentical() {
        SimulationEngine off = runFiveMinutes(false);
        SimulationEngine on = runFiveMinutes(true);

        assertEquals(
                off.getMetricsCollector().getLatest().vehiclesCompleted(),
                on.getMetricsCollector().getLatest().vehiclesCompleted(),
                "Completed vehicles must be identical");
        assertEquals(
                off.getMetricsCollector().getLatest().avgSpeedKmh(),
                on.getMetricsCollector().getLatest().avgSpeedKmh(),
                1e-9,
                "Average speed must be identical");

        List<Vehicle> vOff = off.getVehiclesSnapshotInternal();
        List<Vehicle> vOn = on.getVehiclesSnapshotInternal();
        assertEquals(vOff.size(), vOn.size(), "Vehicle count at final tick must match");
        for (int i = 0; i < vOff.size(); i++) {
            Vehicle a = vOff.get(i);
            Vehicle b = vOn.get(i);
            assertEquals(a.getId(), b.getId());
            assertEquals(a.getCurrentRoadId(), b.getCurrentRoadId());
            assertEquals(a.getPositionAlongRoad(), b.getPositionAlongRoad(), 1e-12);
            assertEquals(a.getX(), b.getX(), 1e-12);
            assertEquals(a.getY(), b.getY(), 1e-12);
        }
    }

    private SimulationEngine runFiveMinutes(boolean glide) {
        SimulationEngine eng = SimulationEngine.createHeadless(
                roadNetwork,
                coordinateConverter,
                timeOfDayProfile,
                42L,
                "FIXED",
                EnumSet.of(ScenarioType.NORMAL),
                TrafficProfile.TIME_OF_DAY);
        eng.setTimeOfDay(DayType.WEEKDAY, 9, 0);
        eng.setVisualJunctionGlide(glide);
        int ticks = 5 * 60 * 30;
        for (int t = 0; t < ticks; t++) {
            eng.step(SimulationEngine.FIXED_DT_SECONDS);
            if (t % 15 == 0) {
                eng.getSnapshot();
            }
        }
        return eng;
    }
}
