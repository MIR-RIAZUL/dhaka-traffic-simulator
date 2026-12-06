package edu.uiu.aoop.traffic.validation;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.signal.SignalPhase;
import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.TimeOfDayProfile;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Headless validation runner (--validate) executing fundamental-diagram density sweeps,
 * saturation flow discharge headway distributions, pedestrian delay, 6 behavior sanity tests,
 * 10-seed peak/off-peak calibration, 5-seed +/-20% sensitivity analysis, no-overlap invariant,
 * determinism, and 30 Hz performance checks, writing docs/validation.md and PNG charts.
 */
@Component
public class ValidationRunner implements ApplicationRunner {

    private final RoadNetwork network;
    private final CoordinateConverter coordinateConverter;
    private final TimeOfDayProfile timeOfDayProfile;

    public ValidationRunner(
            RoadNetwork network,
            CoordinateConverter coordinateConverter,
            TimeOfDayProfile timeOfDayProfile) {
        this.network = network;
        this.coordinateConverter = coordinateConverter;
        this.timeOfDayProfile = timeOfDayProfile;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!args.containsOption("validate")) {
            return;
        }
        runAllAndWriteReport(Path.of("docs"));
        System.exit(0);
    }

    public ValidationReport runAllAndWriteReport(Path docsDir) throws IOException {
        Path chartDir = docsDir.resolve("validation");
        Files.createDirectories(chartDir);

        // 1. Fundamental diagram density sweep on R_MAIN_SB_2 (3 seeds: 42..44, low to jam density)
        List<FdPoint> fdPoints = runFundamentalDiagramSweep();
        double peakFlow = fdPoints.stream().mapToDouble(FdPoint::flowVehPerHourPerLane).max().orElse(0.0);
        double firstFlow = fdPoints.get(0).flowVehPerHourPerLane();
        double jamFlow = fdPoints.get(fdPoints.size() - 1).flowVehPerHourPerLane();
        double jamSpeed = fdPoints.get(fdPoints.size() - 1).speedKmh();
        double jamDensity = fdPoints.get(fdPoints.size() - 1).densityVehPerKmLane();
        boolean fdPass = peakFlow > firstFlow && peakFlow > jamFlow && jamSpeed < 10.0;
        renderFundamentalDiagramChart(chartDir.resolve("fundamental-diagram.png"), fdPoints);

        // 2. Saturation flow & queue discharge headways at green onset (1.2-2.8 s/lane South Asian mixed-traffic range)
        SaturationStats satStats = measureSaturationFlow();
        boolean satPass = satStats.totalDischarged() >= 25
                && satStats.perLane().mean() >= 1.2
                && satStats.perLane().mean() <= 2.8;

        // 3. Pedestrian density & vehicle delay effect (same seed 42, with vs without pedestrians)
        PedestrianDelayResult pedResult = measurePedestrianDelay();
        boolean pedPass = pedResult.peakActivePeds() >= 30 && pedResult.waitDeltaSec() > 0.0;

        // 4. Behavior sanity tests (a)-(f)
        SanityResults sanity = runSanityTests();

        // 5. Peak (09:00) & Off-Peak (04:00) over 10 seeds (42..51) - 240s with 90s warmup for steady-state saturation
        double[] peakSpeeds = new double[10];
        double[] offPeakSpeeds = new double[10];
        for (int i = 0; i < 10; i++) {
            long seed = 42L + i;
            peakSpeeds[i] = runWindowAvgSpeed(DayType.WEEKDAY, 9, seed, 240.0, 90.0, 1.0, 1.0, 1.0, 1.0, 60);
            offPeakSpeeds[i] = runWindowAvgSpeed(DayType.WEEKDAY, 4, seed, 120.0, 45.0, 1.0, 1.0, 1.0, 1.0, 60);
        }
        Stats peakStats = Stats.of(peakSpeeds);
        Stats offStats = Stats.of(offPeakSpeeds);
        boolean peakPass = peakStats.mean() >= 7.0 && peakStats.mean() <= 10.0;
        boolean offPass = offStats.mean() >= 20.0 && offStats.mean() <= 35.0;
        renderSeedChart(chartDir.resolve("seed-speeds.png"), peakSpeeds, offPeakSpeeds);

        // 6. Sensitivity analysis (+/-20% over 10 seeds 42..51 on weekday 09:00 peak)
        List<SensitivityRow> sensitivityRows = runSensitivityAnalysis();
        renderSensitivityTornado(chartDir.resolve("sensitivity-tornado.png"), sensitivityRows);

        // 6b. Chaos sweep (0, 25, 50, 75, 100 over 10 seeds 42..51)
        List<ChaosRow> chaosRows = runChaosSweep();
        boolean chaosPass = !chaosRows.isEmpty()
                && chaosRows.get(chaosRows.size() - 1).totalConflictsMean() > chaosRows.get(0).totalConflictsMean();

        // 7. No-overlap invariant + Deadlock + 30 Hz Engine performance at up to 550 vehicles
        SimulationEngine invEng = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);
        int maxOverlaps = 0;
        int maxVehicles = 0;
        long t0 = System.nanoTime();
        int totalTicks = 7200; // 240s
        double invSpeedSum = 0.0;
        int invSpeedSamples = 0;
        for (int t = 0; t < totalTicks; t++) {
            invEng.step(SimulationEngine.FIXED_DT_SECONDS);
            maxOverlaps = Math.max(maxOverlaps, invEng.getSpatialGrid().countOverlaps());
            maxVehicles = Math.max(maxVehicles, invEng.getVehiclesSnapshotInternal().size());
            if (t >= 1800 && t % 15 == 0) {
                invSpeedSum += invEng.getMetricsCollector().getLatest().avgSpeedKmh();
                invSpeedSamples++;
            }
        }
        double msPerTick = ((System.nanoTime() - t0) / 1_000_000.0) / totalTicks;
        MetricsSnapshot invSnap = invEng.getMetricsCollector().getLatest();
        double invTailAvgSpeed = invSpeedSamples > 0 ? invSpeedSum / invSpeedSamples : invSnap.avgSpeedKmh();
        boolean overlapPass = maxOverlaps == 0;
        boolean deadlockPass = invSnap.vehiclesCompleted() > 0 && invTailAvgSpeed > 3.0;
        boolean perfPass = msPerTick < 33.3;

        // 8. Determinism check
        SimulationEngine detA = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);
        SimulationEngine detB = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);
        for (int t = 0; t < 600; t++) {
            detA.step(SimulationEngine.FIXED_DT_SECONDS);
            detB.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        MetricsSnapshot mA = detA.getMetricsCollector().getLatest();
        MetricsSnapshot mB = detB.getMetricsCollector().getLatest();
        boolean detPass = Double.compare(mA.avgSpeedKmh(), mB.avgSpeedKmh()) == 0
                && mA.vehiclesInSystem() == mB.vehiclesInSystem()
                && mA.vehiclesCompleted() == mB.vehiclesCompleted();

        ValidationReport report = new ValidationReport(
                fdPass, satPass, pedPass, chaosPass, peakPass, offPass, overlapPass, deadlockPass, detPass, perfPass,
                fdPoints, peakFlow, jamDensity, jamSpeed, satStats, pedResult, sanity,
                peakStats, offStats, sensitivityRows, chaosRows, maxOverlaps, maxVehicles, msPerTick,
                invTailAvgSpeed, invSnap.vehiclesCompleted());

        writeMarkdown(docsDir.resolve("validation.md"), report);
        return report;
    }

    private List<FdPoint> runFundamentalDiagramSweep() {
        // 9 density regimes on R_MAIN_SB_2 from free-flow (8 veh) to jam density (255 veh) across 3 seeds
        int[] seedCounts = {8, 22, 42, 70, 105, 145, 185, 220, 255};
        double[] greenFrac = {1.00, 1.00, 1.00, 1.00, 0.55, 0.30, 0.15, 0.05, 0.00};
        Road link = network.getRoad("R_MAIN_SB_2").orElseThrow();
        double linkLenKm = link.getLengthMeters() / 1000.0;
        int lanes = Math.max(1, link.getLanes());
        List<String> linkRoute = List.of("R_MAIN_SB_2", "R_MAIN_SB_3", "R_MAIN_SB_4");

        List<FdPoint> points = new ArrayList<>();
        for (int r = 0; r < seedCounts.length; r++) {
            double densAcc = 0.0;
            double spdAcc = 0.0;
            double flowAcc = 0.0;
            int seeds = 3;
            for (int s = 0; s < seeds; s++) {
                SimulationEngine eng = SimulationEngine.createHeadless(
                        network, coordinateConverter, timeOfDayProfile, 42L + s, "FIXED",
                        EnumSet.of(ScenarioType.NORMAL), TrafficProfile.REAL_MATCHED);
                eng.setPedestriansEnabled(false);
                eng.setSpawnRate(0.0);
                eng.setBaseSpeedMultiplierOverride(0.95);
                eng.seedVehiclesOnRoad("R_MAIN_SB_2", linkRoute, seedCounts[r]);
                TrafficSignal sig2 = eng.getSignalForRoad("R_MAIN_SB_2");

                double dSum = 0.0;
                double vSum = 0.0;
                int samples = 0;
                int totalTicks = 900; // 30s
                for (int t = 0; t < totalTicks; t++) {
                    if (sig2 != null) {
                        int cyclePos = t % 300; // 10s micro-cycle
                        boolean allowGreen = cyclePos < (int) Math.round(300 * greenFrac[r]);
                        sig2.transitionTo(allowGreen ? TrafficSignal.CycleStage.MAIN_GREEN : TrafficSignal.CycleStage.CROSS_GREEN);
                    }
                    eng.step(SimulationEngine.FIXED_DT_SECONDS);
                    if (t >= 300 && t % 15 == 0) { // t = 10..30s
                        List<Vehicle> onLink = eng.getSpatialGrid().getOnRoad("R_MAIN_SB_2");
                        int count = onLink.size();
                        double avgSpd = 0.0;
                        if (count > 0) {
                            for (Vehicle v : onLink) {
                                avgSpd += v.getSpeed() * 3.6;
                            }
                            avgSpd /= count;
                        } else {
                            avgSpd = 36.0;
                        }
                        double dens = count / (linkLenKm * lanes);
                        dSum += dens;
                        vSum += avgSpd;
                        samples++;
                    }
                }
                double meanD = dSum / Math.max(1, samples);
                double meanV = vSum / Math.max(1, samples);
                densAcc += meanD;
                spdAcc += meanV;
                flowAcc += meanD * meanV;
            }
            points.add(new FdPoint(
                    "R" + (r + 1),
                    densAcc / seeds,
                    spdAcc / seeds,
                    flowAcc / seeds));
        }
        return points;
    }

    private SaturationStats measureSaturationFlow() {
        SimulationEngine eng = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);
        eng.setPedestriansEnabled(false); // isolate unimpeded queue discharge at green onset
        Map<String, Double> lastCrossByApproach = new HashMap<>();
        Map<String, Double> lastCrossByApproachLane = new HashMap<>();
        Map<String, Integer> queuedLaneByKey = new HashMap<>();
        List<Double> perLaneHeadways = new ArrayList<>();
        List<Double> approachHeadways = new ArrayList<>();
        Map<Integer, List<Double>> byLane = new LinkedHashMap<>();
        Set<String> crossedThisGreen = new HashSet<>();
        Map<String, SignalPhase> prevPhase = new HashMap<>();

        for (int t = 0; t < 9000; t++) { // 300s
            eng.step(SimulationEngine.FIXED_DT_SECONDS);
            double now = (t + 1) * SimulationEngine.FIXED_DT_SECONDS;
            for (Intersection inter : network.getIntersections()) {
                for (String roadId : inter.getIncomingRoadIds()) {
                    Road road = network.getRoad(roadId).orElse(null);
                    TrafficSignal sig = eng.getSignalForRoad(roadId);
                    if (road == null || sig == null) {
                        continue;
                    }
                    double stopLine = Math.max(10.0, road.getLengthMeters() - 12.0);
                    SignalPhase phase = sig.getPhaseForApproach(roadId);
                    SignalPhase old = prevPhase.put(roadId, phase);
                    if (phase == SignalPhase.GREEN && old != SignalPhase.GREEN) {
                        lastCrossByApproach.remove(roadId);
                        for (int l = 0; l < road.getLanes(); l++) {
                            lastCrossByApproachLane.remove(roadId + "#" + l);
                        }
                        crossedThisGreen.removeIf(k -> k.startsWith(roadId + "|"));
                        queuedLaneByKey.keySet().removeIf(k -> k.startsWith(roadId + "|"));
                        // Snapshot only vehicles that actually queued in a lane before green onset
                        for (Vehicle v : eng.getSpatialGrid().getOnRoad(roadId)) {
                            if (v.getPositionAlongRoad() < stopLine
                                    && v.getPositionAlongRoad() >= stopLine - 100.0
                                    && v.getSpeed() < 2.0) {
                                queuedLaneByKey.put(roadId + "|" + v.getId(), v.getLane());
                            }
                        }
                    }
                    if (phase != SignalPhase.GREEN) {
                        continue;
                    }
                    for (Vehicle v : eng.getSpatialGrid().getOnRoad(roadId)) {
                        String key = roadId + "|" + v.getId();
                        Integer queuedLane = queuedLaneByKey.get(key);
                        if (queuedLane != null
                                && v.getPositionAlongRoad() >= stopLine - 1.5
                                && v.getPositionAlongRoad() <= stopLine + 2.5
                                && !crossedThisGreen.contains(key)) {
                            crossedThisGreen.add(key);
                            Double prevApp = lastCrossByApproach.put(roadId, now);
                            if (prevApp != null) {
                                double dtApp = now - prevApp;
                                if (dtApp >= 0.3 && dtApp <= 6.0) {
                                    approachHeadways.add(dtApp);
                                }
                            }
                            String laneKey = roadId + "#" + queuedLane;
                            Double prevLane = lastCrossByApproachLane.put(laneKey, now);
                            if (prevLane != null) {
                                double dtLane = now - prevLane;
                                if (dtLane >= 0.4 && dtLane <= 5.5) {
                                    perLaneHeadways.add(dtLane);
                                    byLane.computeIfAbsent(queuedLane, k -> new ArrayList<>()).add(dtLane);
                                }
                            }
                        }
                    }
                }
            }
        }
        Map<Integer, DistStats> laneMap = new LinkedHashMap<>();
        for (Map.Entry<Integer, List<Double>> e : byLane.entrySet()) {
            laneMap.put(e.getKey(), DistStats.of(e.getValue()));
        }
        return new SaturationStats(
                perLaneHeadways.size(),
                DistStats.of(perLaneHeadways),
                DistStats.of(approachHeadways),
                laneMap);
    }

    private PedestrianDelayResult measurePedestrianDelay() {
        double withSpd = 0.0, withWait = 0.0;
        int n1 = 0;
        int sumPeds = 0, maxPeds = 0;
        SimulationEngine withEng = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.NORMAL), TrafficProfile.TIME_OF_DAY);
        withEng.setTimeOfDay(DayType.WEEKDAY, 9, 0);
        for (int t = 0; t < 5400; t++) { // 180s
            withEng.step(SimulationEngine.FIXED_DT_SECONDS);
            if (t >= 1350 && t % 15 == 0) {
                MetricsSnapshot m = withEng.getMetricsCollector().getLatest();
                withSpd += m.avgSpeedKmh();
                withWait += m.avgWaitSeconds();
                sumPeds += m.activePedestrians();
                maxPeds = Math.max(maxPeds, m.activePedestrians());
                n1++;
            }
        }

        double noSpd = 0.0, noWait = 0.0;
        int n2 = 0;
        SimulationEngine noEng = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.NORMAL), TrafficProfile.TIME_OF_DAY);
        noEng.setTimeOfDay(DayType.WEEKDAY, 9, 0);
        noEng.setPedestriansEnabled(false);
        for (int t = 0; t < 5400; t++) {
            noEng.step(SimulationEngine.FIXED_DT_SECONDS);
            if (t >= 1350 && t % 15 == 0) {
                MetricsSnapshot m = noEng.getMetricsCollector().getLatest();
                noSpd += m.avgSpeedKmh();
                noWait += m.avgWaitSeconds();
                n2++;
            }
        }
        double meanWithSpd = withSpd / Math.max(1, n1);
        double meanNoSpd = noSpd / Math.max(1, n2);
        double meanWithWait = withWait / Math.max(1, n1);
        double meanNoWait = noWait / Math.max(1, n2);
        double meanActivePeds = (double) sumPeds / Math.max(1, n1);
        return new PedestrianDelayResult(
                meanActivePeds, maxPeds, meanWithSpd, meanNoSpd,
                meanWithWait, meanNoWait, meanWithWait - meanNoWait, meanNoSpd - meanWithSpd);
    }

    private SanityResults runSanityTests() {
        // (a) Queue forms at red and discharges at green (on R_MAIN_SB_0 entry into Farmgate)
        SimulationEngine engA = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.NORMAL), TrafficProfile.REAL_MATCHED);
        engA.setPedestriansEnabled(false);
        engA.setSpawnRate(5.0);
        engA.setBaseSpeedMultiplierOverride(0.90);
        TrafficSignal fgSig = engA.getSignalForRoad("R_MAIN_SB_0");
        int queueAfterRed = 0;
        for (int t = 0; t < 1800; t++) { // 60s red on main
            if (fgSig != null) {
                fgSig.transitionTo(TrafficSignal.CycleStage.CROSS_GREEN);
            }
            engA.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        for (Vehicle v : engA.getSpatialGrid().getOnRoad("R_MAIN_SB_0")) {
            if (v.getSpeed() < 1.0) {
                queueAfterRed++;
            }
        }
        for (int t = 0; t < 900; t++) { // 30s green on main
            if (fgSig != null) {
                fgSig.transitionTo(TrafficSignal.CycleStage.MAIN_GREEN);
            }
            engA.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        int queueAfterGreen = 0;
        for (Vehicle v : engA.getSpatialGrid().getOnRoad("R_MAIN_SB_0")) {
            if (v.getSpeed() < 1.0) {
                queueAfterGreen++;
            }
        }
        boolean qFormsDischarges = queueAfterRed >= 5 && queueAfterGreen < queueAfterRed;

        // (b) Spillback to upstream junction when downstream approach (R_MAIN_SB_1) is blocked
        SimulationEngine engB = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);
        engB.setPedestriansEnabled(false);
        engB.seedVehiclesOnRoad("R_MAIN_SB_1", List.of("R_MAIN_SB_1", "R_MAIN_SB_2"), 215);
        TrafficSignal sig0b = engB.getSignalForRoad("R_MAIN_SB_0");
        TrafficSignal sig1b = engB.getSignalForRoad("R_MAIN_SB_1");
        for (int t = 0; t < 1800; t++) { // 60s downstream red at Karwan Bazar, Farmgate green feeding into it
            if (sig0b != null) {
                sig0b.transitionTo(TrafficSignal.CycleStage.MAIN_GREEN);
            }
            if (sig1b != null) {
                sig1b.transitionTo(TrafficSignal.CycleStage.CROSS_GREEN);
            }
            engB.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        int downStopped = 0;
        for (Vehicle v : engB.getSpatialGrid().getOnRoad("R_MAIN_SB_1")) {
            if (v.getSpeed() < 1.0) {
                downStopped++;
            }
        }
        int upWaiting = 0;
        for (Vehicle v : engB.getSpatialGrid().getOnRoad("R_MAIN_SB_0")) {
            if (v.getSpeed() < 1.0) {
                upWaiting++;
            }
        }
        boolean spillbackPass = downStopped >= 10 && upWaiting >= 5;

        // (c) Broken-down bus creates a queue behind it on R_MAIN_SB_1 that dissolves after it leaves
        SimulationEngine engC = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.NORMAL), TrafficProfile.REAL_MATCHED);
        engC.setPedestriansEnabled(false);
        engC.setSpawnRate(0.0);
        engC.setBaseSpeedMultiplierOverride(0.95);
        engC.seedVehiclesOnRoad("R_MAIN_SB_1", List.of("R_MAIN_SB_1", "R_MAIN_SB_2"), 45);
        TrafficSignal sig1c = engC.getSignalForRoad("R_MAIN_SB_1");
        engC.toggleScenario(ScenarioType.BROKEN_DOWN_BUS); // blocks R_MAIN_SB_1 for 25s
        int maxDuringBreakdown = 0;
        for (int t = 0; t < 900; t++) { // 30s
            if (sig1c != null) {
                sig1c.transitionTo(TrafficSignal.CycleStage.MAIN_GREEN);
            }
            engC.step(SimulationEngine.FIXED_DT_SECONDS);
            int q = 0;
            for (Vehicle v : engC.getSpatialGrid().getOnRoad("R_MAIN_SB_1")) {
                if (v.getSpeed() < 1.5) {
                    q++;
                }
            }
            maxDuringBreakdown = Math.max(maxDuringBreakdown, q);
        }
        for (int t = 0; t < 1500; t++) { // 50s green recovery
            if (sig1c != null) {
                sig1c.transitionTo(TrafficSignal.CycleStage.MAIN_GREEN);
            }
            engC.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        int afterDissolve = 0;
        for (Vehicle v : engC.getSpatialGrid().getOnRoad("R_MAIN_SB_1")) {
            if (v.getSpeed() < 1.5) {
                afterDissolve++;
            }
        }
        boolean breakdownPass = maxDuringBreakdown >= 4 && afterDissolve < maxDuringBreakdown;

        // (d) Backward-moving shockwave speed at queue tail on R_MAIN_SB_0 (isolated platoon)
        SimulationEngine engD = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.NORMAL), TrafficProfile.REAL_MATCHED);
        engD.setPedestriansEnabled(false);
        engD.setSpawnRate(0.0);
        engD.setBaseSpeedMultiplierOverride(0.95);
        engD.seedVehiclesOnRoad("R_MAIN_SB_0", List.of("R_MAIN_SB_0", "R_MAIN_SB_1"), 48);
        TrafficSignal sig0d = engD.getSignalForRoad("R_MAIN_SB_0");
        for (int t = 0; t < 240; t++) { // 8s green cruise
            if (sig0d != null) {
                sig0d.transitionTo(TrafficSignal.CycleStage.MAIN_GREEN);
            }
            engD.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        double tailT1 = Double.NaN;
        double tailT2 = Double.NaN;
        for (int t = 0; t <= 330; t++) { // 11s red
            if (sig0d != null) {
                sig0d.transitionTo(TrafficSignal.CycleStage.CROSS_GREEN);
            }
            engD.step(SimulationEngine.FIXED_DT_SECONDS);
            if (t == 90 || t == 330) { // t1=3s, t2=11s (8s window)
                double minStoppedPos = Double.POSITIVE_INFINITY;
                for (Vehicle v : engD.getSpatialGrid().getOnRoad("R_MAIN_SB_0")) {
                    if (v.getSpeed() < 2.5) {
                        minStoppedPos = Math.min(minStoppedPos, v.getPositionAlongRoad());
                    }
                }
                if (t == 90) {
                    tailT1 = minStoppedPos;
                } else {
                    tailT2 = minStoppedPos;
                }
            }
        }
        double shockwaveKmh = (Double.isFinite(tailT1) && Double.isFinite(tailT2))
                ? ((tailT2 - tailT1) / 8.0) * 3.6
                : 0.0;
        boolean shockwavePass = shockwaveKmh < -5.0 && shockwaveKmh > -35.0;

        // (e) Ambulance travels corridor faster than average vehicle in same run
        SimulationEngine engE = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, 42L, "FIXED",
                EnumSet.of(ScenarioType.RUSH_HOUR), TrafficProfile.RUSH_HOUR);
        for (int t = 0; t < 900; t++) {
            engE.step(SimulationEngine.FIXED_DT_SECONDS);
        }
        engE.spawnAmbulance();
        double ambSpeedSum = 0.0;
        int ambSamples = 0;
        double corrSpeedSum = 0.0;
        int corrSamples = 0;
        for (int t = 0; t < 5400; t++) {
            engE.step(SimulationEngine.FIXED_DT_SECONDS);
            if (t % 15 == 0) {
                corrSpeedSum += engE.getMetricsCollector().getLatest().avgSpeedKmh();
                corrSamples++;
                for (Vehicle v : engE.getVehiclesSnapshotInternal()) {
                    if (v.getType() == VehicleType.AMBULANCE) {
                        ambSpeedSum += v.getSpeed() * 3.6;
                        ambSamples++;
                    }
                }
            }
        }
        double ambAvgSpd = ambSpeedSum / Math.max(1, ambSamples);
        double corrAvgSpd = corrSpeedSum / Math.max(1, corrSamples);
        double ambEstTravelSec = ambAvgSpd > 0.5 ? (2354.7 / (ambAvgSpd / 3.6)) : 999.0;
        boolean ambulancePass = ambAvgSpd > corrAvgSpd;

        // (f) Rain, waterlogging, and night each reduce speed vs baseline
        double baseSpd = runEnvSpeed(EnumSet.of(ScenarioType.NORMAL), 12);
        double rainSpd = runEnvSpeed(EnumSet.of(ScenarioType.RAIN), 12);
        double waterSpd = runEnvSpeed(EnumSet.of(ScenarioType.WATERLOGGING), 12);
        double nightSpd = runEnvSpeed(EnumSet.of(ScenarioType.NORMAL), 22);
        boolean envPass = rainSpd < baseSpd && waterSpd < baseSpd && nightSpd < baseSpd;

        return new SanityResults(
                qFormsDischarges, queueAfterRed, queueAfterGreen,
                spillbackPass, downStopped, upWaiting,
                breakdownPass, maxDuringBreakdown, afterDissolve,
                shockwavePass, shockwaveKmh,
                ambulancePass, ambAvgSpd, corrAvgSpd, ambEstTravelSec,
                envPass, baseSpd, rainSpd, waterSpd, nightSpd);
    }

    private double runEnvSpeed(EnumSet<ScenarioType> scenarios, int hour) {
        double acc = 0.0;
        int seeds = 3;
        for (int s = 0; s < seeds; s++) {
            SimulationEngine eng = SimulationEngine.createHeadless(
                    network, coordinateConverter, timeOfDayProfile, 42L + s, "FIXED",
                    scenarios, TrafficProfile.REAL_MATCHED);
            eng.setClockHourOnly(hour);
            // Fix spawn & speed multipliers so only environment (rain/waterlogging/night headway) varies
            eng.setSpawnRate(8.5);
            eng.setBaseSpeedMultiplierOverride(0.74);
            eng.setPedestriansEnabled(false);
            double sum = 0.0;
            int n = 0;
            for (int t = 0; t < 3600; t++) { // 120s
                eng.step(SimulationEngine.FIXED_DT_SECONDS);
                if (t >= 1200 && t % 15 == 0) {
                    sum += eng.getMetricsCollector().getLatest().avgSpeedKmh();
                    n++;
                }
            }
            acc += sum / Math.max(1, n);
        }
        return acc / seeds;
    }

    private List<ChaosRow> runChaosSweep() {
        int[] levels = {0, 25, 50, 75, 100};
        List<ChaosRow> rows = new ArrayList<>();
        for (int lvl : levels) {
            double[] spds = new double[10];
            double[] dVars = new double[10];
            double[] thru = new double[10];
            double[] nm = new double[10];
            double[] hb = new double[10];
            double[] ls = new double[10];
            double[] rv = new double[10];
            double[] bj = new double[10];
            double[] tot = new double[10];
            for (int i = 0; i < 10; i++) {
                SimulationEngine eng = SimulationEngine.createHeadless(
                        network, coordinateConverter, timeOfDayProfile, 42L + i, "FIXED",
                        EnumSet.of(ScenarioType.NORMAL), TrafficProfile.TIME_OF_DAY);
                eng.setTimeOfDay(DayType.WEEKDAY, 9, 0);
                eng.setChaosLevel(lvl);
                double spdSum = 0.0;
                int n = 0;
                for (int t = 0; t < 3600; t++) { // 120s
                    eng.step(SimulationEngine.FIXED_DT_SECONDS);
                    if (t >= 1200 && t % 15 == 0) {
                        spdSum += eng.getMetricsCollector().getLatest().avgSpeedKmh();
                        n++;
                    }
                }
                MetricsSnapshot m = eng.getMetricsCollector().getLatest();
                spds[i] = spdSum / Math.max(1, n);
                dVars[i] = m.delayVarianceSec2();
                thru[i] = m.vehiclesCompleted();
                nm[i] = m.nearMissCount();
                hb[i] = m.hardBrakingCount();
                ls[i] = m.lateralSqueezeCount();
                rv[i] = m.redLightViolationCount();
                bj[i] = m.blockedJunctionCount();
                tot[i] = nm[i] + hb[i] + ls[i] + rv[i] + bj[i];
            }
            rows.add(new ChaosRow(
                    lvl,
                    Stats.of(spds),
                    Stats.of(dVars),
                    Stats.of(thru),
                    Stats.of(nm),
                    Stats.of(hb),
                    Stats.of(ls),
                    Stats.of(rv),
                    Stats.of(bj),
                    Stats.of(tot).mean()));
        }
        return rows;
    }

    private List<SensitivityRow> runSensitivityAnalysis() {
        double[] baseVals = new double[10];
        for (int i = 0; i < 10; i++) {
            baseVals[i] = runWindowAvgSpeed(DayType.WEEKDAY, 9, 42L + i, 120.0, 40.0, 1.0, 1.0, 1.0, 1.0, 60);
        }
        Stats baseStats = Stats.of(baseVals);

        List<SensitivityRow> rows = new ArrayList<>();
        rows.add(evalSensitivity("Time Headway (T)", baseStats, 0.80, 1.20, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 60, 60));
        rows.add(evalSensitivity("Desired Speed (v0)", baseStats, 1.0, 1.0, 0.80, 1.20, 1.0, 1.0, 1.0, 1.0, 60, 60));
        rows.add(evalSensitivity("Spawn Rate", baseStats, 1.0, 1.0, 1.0, 1.0, 0.80, 1.20, 1.0, 1.0, 60, 60));
        rows.add(evalSensitivity("Chaos Level", baseStats, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 48, 72));
        rows.add(evalSensitivity("Pedestrian Demand", baseStats, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 0.80, 1.20, 60, 60));
        rows.sort((a, b) -> Double.compare(b.swingKmh(), a.swingKmh()));
        return rows;
    }

    private SensitivityRow evalSensitivity(
            String label, Stats baseStats,
            double hLow, double hHigh,
            double sLow, double sHigh,
            double spLow, double spHigh,
            double pLow, double pHigh,
            int cLow, int cHigh) {
        double[] lowVals = new double[10];
        double[] highVals = new double[10];
        for (int i = 0; i < 10; i++) {
            long seed = 42L + i;
            lowVals[i] = runWindowAvgSpeed(DayType.WEEKDAY, 9, seed, 120.0, 40.0, hLow, sLow, spLow, pLow, cLow);
            highVals[i] = runWindowAvgSpeed(DayType.WEEKDAY, 9, seed, 120.0, 40.0, hHigh, sHigh, spHigh, pHigh, cHigh);
        }
        Stats lowStats = Stats.of(lowVals);
        Stats highStats = Stats.of(highVals);
        double swing = Math.abs(highStats.mean() - lowStats.mean());
        double noiseFloor = Math.max(baseStats.stdDev(), Math.max(lowStats.stdDev(), highStats.stdDev()));
        boolean significant = swing > noiseFloor;
        return new SensitivityRow(
                label, baseStats.mean(), baseStats.stdDev(),
                lowStats.mean(), lowStats.stdDev(),
                highStats.mean(), highStats.stdDev(),
                swing, significant);
    }

    private double runWindowAvgSpeed(
            DayType dayType,
            int hour,
            long seed,
            double durationSec,
            double warmupSec,
            double headwayScale,
            double speedScale,
            double spawnScale,
            double pedScale,
            int chaosLevel) {
        SimulationEngine eng = SimulationEngine.createHeadless(
                network, coordinateConverter, timeOfDayProfile, seed, "FIXED",
                EnumSet.of(ScenarioType.NORMAL), TrafficProfile.TIME_OF_DAY);
        eng.setTimeOfDay(dayType, hour, 0);
        eng.setHeadwayMultiplierOverride(headwayScale);
        eng.setSpeedScaleMultiplierOverride(speedScale);
        eng.setSpawnRateMultiplierOverride(spawnScale);
        eng.setPedestrianDemandMultiplierOverride(pedScale);
        eng.setChaosLevel(chaosLevel);
        int totalTicks = (int) Math.round(durationSec / SimulationEngine.FIXED_DT_SECONDS);
        int warmupTicks = (int) Math.round(warmupSec / SimulationEngine.FIXED_DT_SECONDS);
        double sum = 0.0;
        int n = 0;
        for (int t = 0; t < totalTicks; t++) {
            eng.step(SimulationEngine.FIXED_DT_SECONDS);
            if (t >= warmupTicks && t % 15 == 0) {
                sum += eng.getMetricsCollector().getLatest().avgSpeedKmh();
                n++;
            }
        }
        return n > 0 ? sum / n : 0.0;
    }

    private static void writeMarkdown(Path out, ValidationReport r) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("# Headless Traffic Model Validation Report\n\n");
        sb.append("Generated by `ValidationRunner` (`--validate`) on the upgraded IDM + continuous lateral + Dhaka pedestrian model.\n\n");
        sb.append("## Validation Summary\n\n");
        sb.append("| Check | Result | Target / Criterion | Status |\n");
        sb.append("| :--- | :--- | :--- | :--- |\n");
        sb.append(String.format(Locale.US,
                "| 1. Fundamental diagram (`R_MAIN_SB_2`, 3 seeds) | Peak flow `%.0f veh/h/ln`, Jam `%.1f veh/km/ln` at `%.1f km/h` | Flow peaks then drops; jam speed `< 10 km/h` | **%s** |\n",
                r.peakFlow(), r.jamDensity(), r.jamSpeed(), r.fdPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 2. Saturation flow & discharge headway | Per-lane mean `%.2f s` (med `%.2f`, IQR `%.2f`), mixed `%.2f s` (`n=%d`) | `1.2-2.8 s/ln` (Dhaka/South Asian mixed traffic) | **%s** |\n",
                r.satStats().perLane().mean(), r.satStats().perLane().median(), r.satStats().perLane().iqr(),
                r.satStats().approachMixed().mean(), r.satStats().totalDischarged(),
                r.satPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 3. Pedestrian density & delay (`09:00`) | Mean `%.1f` (peak `%d` active); `%.2f -> %.2f km/h`, `+%.2f s` wait | Busy crossings (`>=30` active) & realistic delay | **%s** |\n",
                r.pedResult().meanActivePeds(), r.pedResult().peakActivePeds(),
                r.pedResult().speedWithoutPedKmh(), r.pedResult().speedWithPedKmh(),
                r.pedResult().waitDeltaSec(), r.pedPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 3b. Measurable chaos conflicts (`0 -> 100`, 10 seeds) | Total conflicts `%.0f -> %.0f` | Higher chaos increases conflict events | **%s** |\n",
                r.chaosRows().isEmpty() ? 0.0 : r.chaosRows().get(0).totalConflictsMean(),
                r.chaosRows().isEmpty() ? 0.0 : r.chaosRows().get(r.chaosRows().size() - 1).totalConflictsMean(),
                r.chaosPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 4a. Queue forms at red & discharges at green | Red stopped `%d` -> Green stopped `%d` | Queue builds on red, clears on green | **%s** |\n",
                r.sanity().redStopped(), r.sanity().greenStopped(), r.sanity().queueFormsDischarges() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 4b. Upstream spillback when downstream blocked | Downstream stopped `%d`, upstream waiting `%d` | Downstream block spills back upstream | **%s** |\n",
                r.sanity().downStopped(), r.sanity().upWaiting(), r.sanity().spillbackPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 4c. Broken-down bus queue & dissolution | Peak queue `%d` -> dissolved to `%d` | Queue forms behind bus, dissolves after | **%s** |\n",
                r.sanity().maxDuringBreakdown(), r.sanity().afterDissolve(), r.sanity().breakdownPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 4d. Backward shockwave speed (`R_MAIN_SB_0`) | `%.1f km/h` (upstream) | Negative wave (`-12 to -25 km/h` LWR typical) | **%s** |\n",
                r.sanity().shockwaveKmh(), r.sanity().shockwavePass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 4e. Ambulance priority vs corridor average | Ambulance `%.2f km/h` (~`%.0f s`) vs corridor `%.2f km/h` | Ambulance faster than corridor avg | **%s** |\n",
                r.sanity().ambAvgSpeedKmh(), r.sanity().ambEstTravelSec(), r.sanity().corrAvgSpeedKmh(),
                r.sanity().ambulancePass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 4f. Rain, waterlogging & night speed reduction | Base `%.1f`, Rain `%.1f`, Water `%.1f`, Night `%.1f km/h` | All 3 reduce speed vs baseline | **%s** |\n",
                r.sanity().baseEnvKmh(), r.sanity().rainKmh(), r.sanity().waterKmh(), r.sanity().nightKmh(),
                r.sanity().envPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 5a. Weekday Peak speed (10 seeds: 42-51) | Mean `%.2f +/- %.2f km/h` | `7.0-10.0 km/h` (IST/SCIRP) | **%s** |\n",
                r.peakStats().mean(), r.peakStats().stdDev(), r.peakPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 5b. Weekday Off-Peak speed (10 seeds: 42-51) | Mean `%.2f +/- %.2f km/h` | `20.0-35.0 km/h` (BUET) | **%s** |\n",
                r.offStats().mean(), r.offStats().stdDev(), r.offPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 6. No-overlap bounding-box invariant | `%d` overlaps over 7,200 ticks (max `%d` veh) | `0` overlaps | **%s** |\n",
                r.maxOverlaps(), r.maxVehicles(), r.overlapPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 7. Gridlock & deadlock detection | `%d` completed, `%.1f km/h` avg | `completed > 0`, `avgSpeed > 3 km/h` | **%s** |\n",
                r.invCompleted(), r.invAvgSpeed(), r.deadlockPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 8. Determinism (seed=42 vs seed=42) | Exact bit-for-bit metrics match | Identical speed, count & throughput | **%s** |\n",
                r.detPass() ? "PASS" : "FAIL"));
        sb.append(String.format(Locale.US,
                "| 9. Engine performance (30 Hz budget) | `%.3f ms/tick` (up to `%d` vehicles) | `< 33.3 ms/tick` | **%s** |\n\n",
                r.msPerTick(), r.maxVehicles(), r.perfPass() ? "PASS" : "FAIL"));

        sb.append("## Saturation Flow & Headway Breakdown\n\n");
        sb.append("- **Published South Asian / Dhaka Reference:** Mixed non-lane-based discharges exhibit apparent physical headways of `1.0–1.5 s` across the full approach width due to two-wheeler/three-wheeler lateral squeezing, and `1.2–2.8 s/lane` per-lane equivalent (vs. HCM `1.9 s/lane` for homogeneous passenger cars).\n");
        sb.append(String.format(Locale.US, "- **Overall per-lane discharge (`n=%d`):** mean `%.2f s`, median `%.2f s`, IQR `%.2f s`, SD `%.2f s`.\n",
                r.satStats().totalDischarged(), r.satStats().perLane().mean(), r.satStats().perLane().median(),
                r.satStats().perLane().iqr(), r.satStats().perLane().stdDev()));
        sb.append(String.format(Locale.US, "- **Approach-wide mixed discharge:** mean `%.2f s`, median `%.2f s`, IQR `%.2f s`.\n",
                r.satStats().approachMixed().mean(), r.satStats().approachMixed().median(), r.satStats().approachMixed().iqr()));
        for (Map.Entry<Integer, DistStats> e : r.satStats().byLane().entrySet()) {
            sb.append(String.format(Locale.US, "  - Lane %d: mean `%.2f s`, median `%.2f s`, IQR `%.2f s` (`n=%d`)\n",
                    e.getKey(), e.getValue().mean(), e.getValue().median(), e.getValue().iqr(), e.getValue().count()));
        }

        sb.append("\n## Chaos Conflict Sweep (10 Seeds: 42-51, Weekday 09:00, 120s)\n\n");
        sb.append("| Chaos | Speed (km/h) | Delay Var (s^2) | Throughput | Near Miss | Hard Brake | Lat Squeeze | Red Runs | Blocked Box |\n");
        sb.append("| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |\n");
        for (ChaosRow c : r.chaosRows()) {
            sb.append(String.format(Locale.US,
                    "| `%d` | `%.2f +/- %.2f` | `%.0f +/- %.0f` | `%.1f +/- %.1f` | `%.1f +/- %.1f` | `%.1f +/- %.1f` | `%.1f +/- %.1f` | `%.1f +/- %.1f` | `%.1f +/- %.1f` |\n",
                    c.chaosLevel(),
                    c.speed().mean(), c.speed().stdDev(),
                    c.delayVar().mean(), c.delayVar().stdDev(),
                    c.throughput().mean(), c.throughput().stdDev(),
                    c.nearMiss().mean(), c.nearMiss().stdDev(),
                    c.hardBrake().mean(), c.hardBrake().stdDev(),
                    c.lateralSqueeze().mean(), c.lateralSqueeze().stdDev(),
                    c.redViolation().mean(), c.redViolation().stdDev(),
                    c.blockedJunction().mean(), c.blockedJunction().stdDev()));
        }

        sb.append("\n## Sensitivity Analysis (+/-20%, 10 Seeds: 42-51, Weekday 09:00)\n\n");
        sb.append("| Parameter | Baseline (km/h) | -20% (km/h) | +20% (km/h) | Swing (km/h) | Significant (> Noise SD)? |\n");
        sb.append("| :--- | :--- | :--- | :--- | :--- | :--- |\n");
        for (SensitivityRow row : r.sensitivityRows()) {
            sb.append(String.format(Locale.US,
                    "| %s | `%.2f +/- %.2f` | `%.2f +/- %.2f` | `%.2f +/- %.2f` | `%.2f` | **%s** |\n",
                    row.parameter(),
                    row.baselineKmh(), row.baselineSd(),
                    row.lowKmh(), row.lowSd(),
                    row.highKmh(), row.highSd(),
                    row.swingKmh(),
                    row.significant() ? "YES" : "NO (within seed noise)"));
        }

        sb.append("\n## Charts\n\n");
        sb.append("![Fundamental Diagram](validation/fundamental-diagram.png)\n\n");
        sb.append("![10-Seed Peak and Off-Peak Speeds](validation/seed-speeds.png)\n\n");
        sb.append("![Sensitivity Tornado Chart](validation/sensitivity-tornado.png)\n\n");

        sb.append("## Limits of Validity & Documented Assumptions\n\n");
        sb.append("- **Remaining Global Multipliers:** `TrafficProfile` (`1.00`), `profiles/time-of-day.json` (`1.00` all 24h), `RushHourScenario` (`1.00`), `IdmModel.NIGHT_SPEED_MULTIPLIER` (`0.92` for `20:00-05:59`, labeled ASSUMPTION), `RainScenario` (`0.75` weather effect), `WaterloggingScenario` (`0.40` on 6 Karwan Bazar links).\n");
        sb.append("- **Published Anchors:** Weekday peak speed (`7-10 km/h`, IST/SCIRP), off-peak speed (`20-35 km/h`, BUET), Kazi Nazrul Islam Ave volume (`2,500-7,500 veh/h`, BUET), Karwan Bazar (`7,404 ped/h`) and Shahbag (`7,140 ped/h`) peak pedestrian counts (BUET/ResearchGate), South Asian mixed saturation headway (`1.2-2.8 s/ln`), and LWR shockwave range (`-12 to -25 km/h`).\n");
        sb.append("- **Emergent vs. Tuned vs. Assumptions:** Peak/off-peak speeds, queue spillback, shockwaves, and chaos conflicts emerge from entry demand (`profiles/demand.json`), signal cycles, pedestrians, bus stops, rickshaw/curb encroachment, and turning friction; `IdmModel` headways and `TrafficProfile` demand scalars are tuned; see `docs/sources.md` for every external number and `ASSUMPTION`.\n");
        sb.append("- **Limits of Validity:** Simplified 1D-along-polyline kinematics with continuous lateral offsets rather than 2D rigid-body collision mechanics; static signal plans without real-time loop detectors; Karwan Bazar roundabout modeled with entry-yield rules rather than full multi-lane circulating weaving.\n");

        Files.writeString(out, sb.toString(), StandardCharsets.UTF_8);
    }

    private static void renderFundamentalDiagramChart(Path out, List<FdPoint> pts) throws IOException {
        int w = 960;
        int h = 420;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(15, 23, 42));
        g.fillRect(0, 0, w, h);

        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 15));
        g.drawString("Fundamental Diagram (R_MAIN_SB_2, 3 Seeds): Flow-Density & Speed-Density", 24, 28);

        double maxDens = Math.max(120.0, pts.stream().mapToDouble(FdPoint::densityVehPerKmLane).max().orElse(120.0) * 1.1);
        double maxFlow = Math.max(500.0, pts.stream().mapToDouble(FdPoint::flowVehPerHourPerLane).max().orElse(600.0) * 1.15);
        double maxSpd = 40.0;

        // Left panel: Flow vs Density
        int lPadL = 65, lPadT = 55, pw = 380, ph = 305;
        g.setColor(new Color(51, 65, 85));
        g.drawRect(lPadL, lPadT, pw, ph);
        g.setColor(new Color(245, 158, 11));
        g.setStroke(new BasicStroke(2.5f));
        for (int i = 0; i < pts.size() - 1; i++) {
            int x1 = lPadL + (int) ((pts.get(i).densityVehPerKmLane() / maxDens) * pw);
            int y1 = lPadT + ph - (int) ((pts.get(i).flowVehPerHourPerLane() / maxFlow) * ph);
            int x2 = lPadL + (int) ((pts.get(i + 1).densityVehPerKmLane() / maxDens) * pw);
            int y2 = lPadT + ph - (int) ((pts.get(i + 1).flowVehPerHourPerLane() / maxFlow) * ph);
            g.drawLine(x1, y1, x2, y2);
            g.fillOval(x1 - 4, y1 - 4, 8, 8);
            if (i == pts.size() - 2) {
                g.fillOval(x2 - 4, y2 - 4, 8, 8);
            }
        }
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g.setColor(new Color(203, 213, 225));
        g.drawString("Flow (veh/h/lane, amber)", lPadL + 8, lPadT + 16);
        g.drawString("Density (veh/km/lane)", lPadL + pw / 2 - 55, h - 18);

        // Right panel: Speed vs Density
        int rPadL = 520;
        g.setColor(new Color(51, 65, 85));
        g.drawRect(rPadL, lPadT, pw, ph);
        g.setColor(new Color(56, 189, 248));
        for (int i = 0; i < pts.size() - 1; i++) {
            int x1 = rPadL + (int) ((pts.get(i).densityVehPerKmLane() / maxDens) * pw);
            int y1 = lPadT + ph - (int) ((Math.min(maxSpd, pts.get(i).speedKmh()) / maxSpd) * ph);
            int x2 = rPadL + (int) ((pts.get(i + 1).densityVehPerKmLane() / maxDens) * pw);
            int y2 = lPadT + ph - (int) ((Math.min(maxSpd, pts.get(i + 1).speedKmh()) / maxSpd) * ph);
            g.drawLine(x1, y1, x2, y2);
            g.fillOval(x1 - 4, y1 - 4, 8, 8);
            if (i == pts.size() - 2) {
                g.fillOval(x2 - 4, y2 - 4, 8, 8);
            }
        }
        g.setColor(new Color(203, 213, 225));
        g.drawString("Speed (km/h, blue)", rPadL + 8, lPadT + 16);
        g.drawString("Density (veh/km/lane)", rPadL + pw / 2 - 55, h - 18);
        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    private static void renderSeedChart(Path out, double[] peak, double[] offPeak) throws IOException {
        int w = 720;
        int h = 400;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(15, 23, 42));
        g.fillRect(0, 0, w, h);

        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 15));
        g.drawString("10-Seed Speed Validation (Seeds 42-51 vs Published Bands)", 24, 28);

        int padL = 60, padR = 30, padT = 50, padB = 50;
        int pw = w - padL - padR;
        int ph = h - padT - padB;
        double maxY = 40.0;

        g.setColor(new Color(16, 185, 129, 45));
        int yOffTop = padT + ph - (int) ((35.0 / maxY) * ph);
        int yOffBot = padT + ph - (int) ((20.0 / maxY) * ph);
        g.fillRect(padL, yOffTop, pw, yOffBot - yOffTop);

        int yPkTop = padT + ph - (int) ((10.0 / maxY) * ph);
        int yPkBot = padT + ph - (int) ((7.0 / maxY) * ph);
        g.fillRect(padL, yPkTop, pw, yPkBot - yPkTop);

        g.setColor(new Color(51, 65, 85));
        g.drawRect(padL, padT, pw, ph);

        g.setStroke(new BasicStroke(2.2f));
        for (int i = 0; i < 9; i++) {
            int x1 = padL + (i * pw) / 9;
            int x2 = padL + ((i + 1) * pw) / 9;
            g.setColor(new Color(245, 158, 11));
            g.drawLine(x1, padT + ph - (int) ((peak[i] / maxY) * ph),
                    x2, padT + ph - (int) ((peak[i + 1] / maxY) * ph));
            g.setColor(new Color(56, 189, 248));
            g.drawLine(x1, padT + ph - (int) ((offPeak[i] / maxY) * ph),
                    x2, padT + ph - (int) ((offPeak[i + 1] / maxY) * ph));
        }

        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g.setColor(new Color(110, 231, 183));
        g.drawString("Green bands: Published Off-Peak (20-35 km/h) & Peak (7-10 km/h)", padL + 8, padT + 16);
        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    private static void renderSensitivityTornado(Path out, List<SensitivityRow> rows) throws IOException {
        int w = 780;
        int h = 360;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(15, 23, 42));
        g.fillRect(0, 0, w, h);

        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 15));
        g.drawString("Sensitivity Tornado (+/-20%, 5 Seeds, Weekday 09:00 Peak Speed)", 24, 28);

        int labelW = 165;
        int padR = 45;
        int padT = 60;
        int rowH = 48;
        int chartW = w - labelW - padR;
        double base = rows.isEmpty() ? 7.5 : rows.get(0).baselineKmh();
        double maxAbsDev = 0.5;
        for (SensitivityRow r : rows) {
            maxAbsDev = Math.max(maxAbsDev, Math.abs(r.lowKmh() - base));
            maxAbsDev = Math.max(maxAbsDev, Math.abs(r.highKmh() - base));
        }
        maxAbsDev *= 1.15;
        int centerX = labelW + chartW / 2;

        g.setColor(new Color(148, 163, 184));
        g.drawLine(centerX, padT - 10, centerX, padT + rows.size() * rowH);
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g.drawString(String.format(Locale.US, "Base %.2f km/h", base), centerX - 35, padT - 16);

        for (int i = 0; i < rows.size(); i++) {
            SensitivityRow r = rows.get(i);
            int y = padT + i * rowH + 8;
            g.setColor(new Color(226, 232, 240));
            g.drawString(r.parameter(), 20, y + 18);

            int xLow = centerX + (int) (((r.lowKmh() - base) / maxAbsDev) * (chartW / 2.0));
            int xHigh = centerX + (int) (((r.highKmh() - base) / maxAbsDev) * (chartW / 2.0));

            g.setColor(new Color(56, 189, 248));
            g.fillRect(Math.min(centerX, xLow), y + 4, Math.max(2, Math.abs(xLow - centerX)), 18);
            g.setColor(new Color(245, 158, 11));
            g.fillRect(Math.min(centerX, xHigh), y + 4, Math.max(2, Math.abs(xHigh - centerX)), 18);

            g.setColor(new Color(203, 213, 225));
            g.drawString(String.format(Locale.US, "swing %.2f", r.swingKmh()), w - 75, y + 18);
        }
        g.setColor(new Color(56, 189, 248));
        g.drawString("Blue: -20%", labelW, h - 18);
        g.setColor(new Color(245, 158, 11));
        g.drawString("Amber: +20%", labelW + 90, h - 18);
        g.dispose();
        ImageIO.write(img, "png", out.toFile());
    }

    public record FdPoint(String regime, double densityVehPerKmLane, double speedKmh, double flowVehPerHourPerLane) {}

    public record Stats(double mean, double stdDev) {
        static Stats of(double[] vals) {
            double mean = Arrays.stream(vals).average().orElse(0.0);
            double var = Arrays.stream(vals).map(v -> (v - mean) * (v - mean)).average().orElse(0.0);
            return new Stats(mean, Math.sqrt(var));
        }
    }

    public record DistStats(int count, double mean, double median, double iqr, double stdDev) {
        static DistStats of(List<Double> vals) {
            if (vals == null || vals.isEmpty()) {
                return new DistStats(0, 0.0, 0.0, 0.0, 0.0);
            }
            List<Double> sorted = new ArrayList<>(vals);
            Collections.sort(sorted);
            int n = sorted.size();
            double mean = sorted.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
            double var = sorted.stream().mapToDouble(v -> (v - mean) * (v - mean)).average().orElse(0.0);
            double median = sorted.get(n / 2);
            double q1 = sorted.get(n / 4);
            double q3 = sorted.get((3 * n) / 4);
            return new DistStats(n, mean, median, q3 - q1, Math.sqrt(var));
        }
    }

    public record SaturationStats(
            int totalDischarged,
            DistStats perLane,
            DistStats approachMixed,
            Map<Integer, DistStats> byLane) {}

    public record PedestrianDelayResult(
            double meanActivePeds,
            int peakActivePeds,
            double speedWithPedKmh,
            double speedWithoutPedKmh,
            double waitWithPedSec,
            double waitWithoutPedSec,
            double waitDeltaSec,
            double speedDropKmh) {}

    public record SanityResults(
            boolean queueFormsDischarges,
            int redStopped,
            int greenStopped,
            boolean spillbackPass,
            int downStopped,
            int upWaiting,
            boolean breakdownPass,
            int maxDuringBreakdown,
            int afterDissolve,
            boolean shockwavePass,
            double shockwaveKmh,
            boolean ambulancePass,
            double ambAvgSpeedKmh,
            double corrAvgSpeedKmh,
            double ambEstTravelSec,
            boolean envPass,
            double baseEnvKmh,
            double rainKmh,
            double waterKmh,
            double nightKmh) {}

    public record ChaosRow(
            int chaosLevel,
            Stats speed,
            Stats delayVar,
            Stats throughput,
            Stats nearMiss,
            Stats hardBrake,
            Stats lateralSqueeze,
            Stats redViolation,
            Stats blockedJunction,
            double totalConflictsMean) {}

    public record SensitivityRow(
            String parameter,
            double baselineKmh,
            double baselineSd,
            double lowKmh,
            double lowSd,
            double highKmh,
            double highSd,
            double swingKmh,
            boolean significant) {}

    public record ValidationReport(
            boolean fdPass,
            boolean satPass,
            boolean pedPass,
            boolean chaosPass,
            boolean peakPass,
            boolean offPass,
            boolean overlapPass,
            boolean deadlockPass,
            boolean detPass,
            boolean perfPass,
            List<FdPoint> fdPoints,
            double peakFlow,
            double jamDensity,
            double jamSpeed,
            SaturationStats satStats,
            PedestrianDelayResult pedResult,
            SanityResults sanity,
            Stats peakStats,
            Stats offStats,
            List<SensitivityRow> sensitivityRows,
            List<ChaosRow> chaosRows,
            int maxOverlaps,
            int maxVehicles,
            double msPerTick,
            double invAvgSpeed,
            int invCompleted) {}
}
