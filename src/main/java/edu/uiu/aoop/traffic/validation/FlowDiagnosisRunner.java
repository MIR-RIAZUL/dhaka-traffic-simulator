package edu.uiu.aoop.traffic.validation;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.simulation.SimulationEngine.BlockReason;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.TimeOfDayProfile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Headless steady-state junction flow diagnosis runner (--flow-diagnosis).
 * Runs weekday 09:00 and 04:00 (30 min warm-up + 20 min measurement, 3 seeds) and writes logs/flow-diagnosis.md.
 */
@Component
public class FlowDiagnosisRunner implements ApplicationRunner {

    private final RoadNetwork network;
    private final CoordinateConverter coordinateConverter;
    private final TimeOfDayProfile timeOfDayProfile;

    public FlowDiagnosisRunner(
            RoadNetwork network,
            CoordinateConverter coordinateConverter,
            TimeOfDayProfile timeOfDayProfile) {
        this.network = network;
        this.coordinateConverter = coordinateConverter;
        this.timeOfDayProfile = timeOfDayProfile;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!args.containsOption("flow-diagnosis")) {
            return;
        }
        runDiagnosis(Path.of("logs", "flow-diagnosis.md"));
        System.exit(0);
    }

    public void runDiagnosis(Path outPath) throws IOException {
        Files.createDirectories(outPath.getParent());
        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            HourSummary peak = runHour(pool, 9, TrafficProfile.TIME_OF_DAY, 3);
            HourSummary offPeak = runHour(pool, 4, TrafficProfile.TIME_OF_DAY, 3);

            StringBuilder sb = new StringBuilder();
            sb.append("# Steady-State Junction Flow Diagnosis (30m warm-up + 20m meas, 3 seeds)\n\n");
            sb.append(String.format("- Weekday 09:00 mean speed: **%.2f km/h** | gridlocked(>120s <1km/h): **%.1f veh**\n",
                    peak.meanSpeedKmh, peak.meanGridlocked));
            sb.append(String.format("- Weekday 04:00 mean speed: **%.2f km/h** | gridlocked(>120s <1km/h): **%.1f veh**\n\n",
                    offPeak.meanSpeedKmh, offPeak.meanGridlocked));
            sb.append("| Hour | Jct | Approach | Disch(v/h) | v/grn | Lost(s) | IdleGrn% | RedQ | Spill(m) | Top Block Reasons |\n");
            sb.append("|---|---|---|---|---|---|---|---|---|---|\n");
            appendHourRows(sb, "09:00", peak);
            appendHourRows(sb, "04:00", offPeak);
            Files.writeString(outPath, sb.toString());
        } finally {
            pool.shutdown();
        }
    }

    private void appendHourRows(StringBuilder sb, String hourLabel, HourSummary summary) {
        for (Intersection inter : network.getIntersections()) {
            for (String roadId : inter.getIncomingRoadIds()) {
                ApproachStat st = summary.approaches.get(roadId);
                if (st == null) continue;
                sb.append(String.format("| %s | %s | %s | %.0f | %.1f | %.2f | %.0f%% | %.1f | %.0f | %s |\n",
                        hourLabel,
                        inter.getId().replace("I_", ""),
                        roadId.replace("R_", ""),
                        st.vehPerHour,
                        st.vehPerGreen,
                        st.startupLostSec,
                        st.idleGreenPct,
                        st.avgRedQueue,
                        st.maxSpillbackM,
                        st.topReasons));
            }
        }
    }

    private HourSummary runHour(ExecutorService pool, int hour, TrafficProfile profile, int seeds) {
        List<Callable<SingleDiag>> tasks = new ArrayList<>();
        for (int i = 0; i < seeds; i++) {
            final long seed = 42L + i;
            tasks.add(() -> runSingle(seed, hour, profile));
        }
        List<SingleDiag> runs = new ArrayList<>();
        try {
            for (Future<SingleDiag> f : pool.invokeAll(tasks)) {
                runs.add(f.get());
            }
        } catch (Exception e) {
            throw new IllegalStateException("Flow diagnosis failed", e);
        }
        double meanSpeed = runs.stream().mapToDouble(r -> r.meanSpeedKmh).average().orElse(0.0);
        double meanGrid = runs.stream().mapToDouble(r -> r.gridlocked).average().orElse(0.0);
        Map<String, ApproachStat> agg = new LinkedHashMap<>();
        for (Intersection inter : network.getIntersections()) {
            for (String roadId : inter.getIncomingRoadIds()) {
                double vph = 0, vpg = 0, lost = 0, idle = 0, redq = 0, spill = 0;
                EnumMap<BlockReason, Long> reasons = new EnumMap<>(BlockReason.class);
                for (SingleDiag r : runs) {
                    ApproachStat s = r.approaches.get(roadId);
                    if (s == null) continue;
                    vph += s.vehPerHour;
                    vpg += s.vehPerGreen;
                    lost += s.startupLostSec;
                    idle += s.idleGreenPct;
                    redq += s.avgRedQueue;
                    spill = Math.max(spill, s.maxSpillbackM);
                    s.reasonTicks.forEach((k, v) -> reasons.merge(k, v, Long::sum));
                }
                double n = runs.size();
                long totalReason = reasons.values().stream().mapToLong(Long::longValue).sum();
                String top = reasons.entrySet().stream()
                        .sorted(Map.Entry.<BlockReason, Long>comparingByValue(Comparator.reverseOrder()))
                        .limit(2)
                        .map(e -> e.getKey().name() + "(" + (totalReason > 0 ? (e.getValue() * 100 / totalReason) : 0) + "%)")
                        .reduce((a, b) -> a + ", " + b)
                        .orElse("-");
                ApproachStat out = new ApproachStat();
                out.vehPerHour = vph / n;
                out.vehPerGreen = vpg / n;
                out.startupLostSec = lost / n;
                out.idleGreenPct = idle / n;
                out.avgRedQueue = redq / n;
                out.maxSpillbackM = spill;
                out.topReasons = top;
                agg.put(roadId, out);
            }
        }
        return new HourSummary(meanSpeed, meanGrid, agg);
    }

    private SingleDiag runSingle(long seed, int hour, TrafficProfile profile) {
        SimulationEngine eng = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, seed, "FIXED", EnumSet.of(ScenarioType.NORMAL), profile);
        eng.setHeadlessFastMode(true);
        eng.setTimeOfDay(DayType.WEEKDAY, hour, 0);

        int ticksPerMin = (int) Math.round(60.0 / SimulationEngine.FIXED_DT_SECONDS);
        for (int t = 0; t < 30 * ticksPerMin; t++) {
            eng.step(SimulationEngine.FIXED_DT_SECONDS);
        }

        eng.setDiagnosisEnabled(true);
        int measTicks = 20 * ticksPerMin;
        double speedSum = 0.0;
        int samples = 0;
        for (int t = 0; t < measTicks; t++) {
            eng.step(SimulationEngine.FIXED_DT_SECONDS);
            if ((t + 1) % 30 == 0) {
                MetricsSnapshot snap = eng.getMetricsCollector().getLatest();
                speedSum += snap.avgSpeedKmh();
                samples++;
            }
        }

        Map<String, ApproachStat> stats = new LinkedHashMap<>();
        double measHours = 20.0 / 60.0;
        for (Intersection inter : network.getIntersections()) {
            for (String roadId : inter.getIncomingRoadIds()) {
                ApproachStat st = new ApproachStat();
                int crossings = eng.getDiagCrossings().getOrDefault(roadId, 0);
                long greenTicks = eng.getDiagGreenTicks().getOrDefault(roadId, 0L);
                long idleTicks = eng.getDiagGreenIdleTicks().getOrDefault(roadId, 0L);
                long redWaitTicks = eng.getDiagRedWaitTicks().getOrDefault(roadId, 0L);
                List<Double> lostList = eng.getDiagStartupLostSec().getOrDefault(roadId, List.of());

                st.vehPerHour = crossings / measHours;
                double greenCycles = Math.max(1.0, (greenTicks / 30.0) / 30.0);
                st.vehPerGreen = crossings / greenCycles;
                st.startupLostSec = lostList.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                st.idleGreenPct = greenTicks > 0 ? (idleTicks * 100.0 / greenTicks) : 0.0;
                st.avgRedQueue = redWaitTicks / (double) Math.max(1, measTicks);
                st.maxSpillbackM = eng.getDiagMaxSpillbackMeters().getOrDefault(roadId, 0.0);
                EnumMap<BlockReason, Long> bt = eng.getDiagBlockTicks().get(roadId);
                if (bt != null) {
                    st.reasonTicks.putAll(bt);
                }
                stats.put(roadId, st);
            }
        }
        return new SingleDiag(samples > 0 ? speedSum / samples : 0.0, eng.getDiagGridlockedVehicleCount(), stats);
    }

    private static final class ApproachStat {
        double vehPerHour;
        double vehPerGreen;
        double startupLostSec;
        double idleGreenPct;
        double avgRedQueue;
        double maxSpillbackM;
        String topReasons = "-";
        final EnumMap<BlockReason, Long> reasonTicks = new EnumMap<>(BlockReason.class);
    }

    private record SingleDiag(double meanSpeedKmh, int gridlocked, Map<String, ApproachStat> approaches) {}

    private record HourSummary(double meanSpeedKmh, double meanGridlocked, Map<String, ApproachStat> approaches) {}
}
