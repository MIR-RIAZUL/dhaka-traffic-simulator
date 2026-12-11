package edu.uiu.aoop.traffic.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.TimeOfDayProfile;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class GridlockGateTest {

    private static final int TOTAL_TICKS = 40 * 60 * 30;
    private static final int MEASURE_START_TICK = 30 * 60 * 30;
    private static final int GRIDLOCK_TICKS_THRESHOLD = 120 * 30;

    @Autowired
    private RoadNetwork roadNetwork;

    @Autowired
    private CoordinateConverter coordinateConverter;

    @Autowired
    private TimeOfDayProfile timeOfDayProfile;

    @Test
    void weekdayPeakAndOffPeakMustNotGridlockOverFortyMinutes() {
        long startNs = System.nanoTime();
        GateResult offPeak = runFortyMinutes(4);
        GateResult peak = runFortyMinutes(9);
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

        System.out.printf(
                "GRIDLOCK_GATE_04 avgSpeed=%.2f km/h gridlocked=%.1f%% completed=%d%n",
                offPeak.avgSpeedKmh(), offPeak.gridlockedPct(), offPeak.completedInLastTenMin());
        System.out.printf(
                "GRIDLOCK_GATE_09 avgSpeed=%.2f km/h gridlocked=%.1f%% completed=%d elapsedMs=%d%n",
                peak.avgSpeedKmh(), peak.gridlockedPct(), peak.completedInLastTenMin(), elapsedMs);

        assertTrue(elapsedMs < 120_000L, "GridlockGateTest exceeded 2 minutes real time: " + elapsedMs + " ms");
        assertGatePasses("04:00", offPeak);
        assertGatePasses("09:00", peak);
    }

    private void assertGatePasses(String label, GateResult r) {
        assertTrue(r.avgSpeedKmh() >= 3.0, label + " avg speed in min 30-40 < 3 km/h: " + r.avgSpeedKmh());
        assertTrue(r.gridlockedPct() <= 10.0, label + " >10% vehicles <1 km/h for >120s: " + r.gridlockedPct() + "%");
        assertTrue(r.completedInLastTenMin() >= 100, label + " completed in min 30-40 < 100: " + r.completedInLastTenMin());
    }

    private GateResult runFortyMinutes(int hour) {
        SimulationEngine engine = SimulationEngine.createHeadless(
                roadNetwork,
                coordinateConverter,
                timeOfDayProfile,
                42L,
                "FIXED",
                EnumSet.of(ScenarioType.NORMAL),
                TrafficProfile.TIME_OF_DAY);
        engine.setTimeOfDay(DayType.WEEKDAY, hour, 0);
        engine.setHeadlessFastMode(true);

        Map<String, Integer> lowSpeedConsecutiveTicks = new HashMap<>();
        Set<String> seenInWindow = new HashSet<>();
        Set<String> gridlockedInWindow = new HashSet<>();

        double speedSum = 0.0;
        int speedSamples = 0;
        int completedAt30Min = 0;

        for (int tick = 1; tick <= TOTAL_TICKS; tick++) {
            engine.step(SimulationEngine.FIXED_DT_SECONDS);
            if (tick == MEASURE_START_TICK) {
                completedAt30Min = engine.getMetricsCollector().getLatest().vehiclesCompleted();
            }
            if (tick >= MEASURE_START_TICK) {
                if (tick % 15 == 0) {
                    speedSum += engine.getMetricsCollector().getLatest().avgSpeedKmh();
                    speedSamples++;
                }
                for (Vehicle v : engine.getVehiclesSnapshotInternal()) {
                    String id = v.getId();
                    seenInWindow.add(id);
                    if (v.getSpeed() * 3.6 < 1.0) {
                        int streak = lowSpeedConsecutiveTicks.getOrDefault(id, 0) + 1;
                        lowSpeedConsecutiveTicks.put(id, streak);
                        if (streak > GRIDLOCK_TICKS_THRESHOLD) {
                            gridlockedInWindow.add(id);
                        }
                    } else {
                        lowSpeedConsecutiveTicks.put(id, 0);
                    }
                }
            }
        }

        MetricsSnapshot endSnap = engine.getMetricsCollector().getLatest();
        double avgSpeed = speedSamples > 0 ? speedSum / speedSamples : endSnap.avgSpeedKmh();
        double gridlockedPct = seenInWindow.isEmpty()
                ? 100.0
                : (100.0 * gridlockedInWindow.size()) / seenInWindow.size();
        int completedDelta = endSnap.vehiclesCompleted() - completedAt30Min;
        return new GateResult(avgSpeed, gridlockedPct, completedDelta);
    }

    private record GateResult(double avgSpeedKmh, double gridlockedPct, int completedInLastTenMin) {}
}
