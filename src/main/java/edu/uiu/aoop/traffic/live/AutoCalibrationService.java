package edu.uiu.aoop.traffic.live;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.MetricsSnapshot;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.EnumSet;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Auto-calibration service: runs headless simulations with varying parameters
 * to find spawn rate and speed multiplier that best match the live corridor speed,
 * and applies them to the active SimulationEngine.
 */
@Service
public class AutoCalibrationService {

    private static final Logger LOG = Logger.getLogger(AutoCalibrationService.class.getName());

    @Value("${live.traffic.poll.interval.ms:600000}")
    private long autoMatchIntervalMs;

    private final LiveTrafficService liveTrafficService;
    private final RoadNetwork network;
    private final CoordinateConverter coordinateConverter;
    private final SimulationEngine liveEngine;

    private final AtomicReference<CalibrationResult> lastResult = new AtomicReference<>(null);
    private final AtomicBoolean autoMatchEnabled = new AtomicBoolean(false);
    private ScheduledExecutorService scheduler;

    public AutoCalibrationService(
            LiveTrafficService liveTrafficService,
            RoadNetwork network,
            CoordinateConverter coordinateConverter,
            SimulationEngine liveEngine) {
        this.liveTrafficService = liveTrafficService;
        this.network = network;
        this.coordinateConverter = coordinateConverter;
        this.liveEngine = liveEngine;
    }

    @PostConstruct
    public void init() {
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "live-auto-calibrator");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleWithFixedDelay(this::runAutoMatchSafe,
                autoMatchIntervalMs, autoMatchIntervalMs, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    public void shutdown() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    public boolean isAutoMatchEnabled() {
        return autoMatchEnabled.get();
    }

    public void setAutoMatchEnabled(boolean enabled) {
        this.autoMatchEnabled.set(enabled);
        LOG.info("Auto-match every 10 minutes " + (enabled ? "enabled" : "disabled"));
    }

    /** Returns the last calibration result, or null if none yet. */
    public CalibrationResult getLastResult() {
        return lastResult.get();
    }

    /**
     * Runs a grid search over spawn rates and speed multipliers to find the combination
     * that produces a simulated average speed closest to the live corridor speed,
     * then applies the matched parameters to the running SimulationEngine.
     */
    public CalibrationResult calibrateToLive() {
        LiveTrafficSnapshot liveData = liveTrafficService.getLatest();

        if (!liveData.configured() || liveData.corridorAvgSpeedKmh() <= 0) {
            CalibrationResult result = new CalibrationResult(
                    false,
                    "Live data not available for calibration",
                    0, 0, 0, 0, 0,
                    autoMatchEnabled.get(),
                    Instant.now());
            lastResult.set(result);
            return result;
        }

        double targetSpeed = liveData.corridorAvgSpeedKmh();
        LOG.info("Auto-calibration: targeting live corridor speed of " + targetSpeed + " km/h");

        double[] spawnRates = {1.4, 3.0, 5.0, 7.0, 8.5, 10.0};
        double[] speedMults = {0.50, 0.65, 0.80, 0.95, 1.10};

        double bestSpawnRate = TrafficProfile.RUSH_HOUR.getSpawnsPerSecond();
        double bestSpeedMult = TrafficProfile.RUSH_HOUR.getBaseSpeedMultiplier();
        double bestSimSpeed = 0;
        double bestError = Double.MAX_VALUE;

        double simDuration = 45.0;
        int ticks = (int) Math.round(simDuration / SimulationEngine.FIXED_DT_SECONDS);

        for (double spawnRate : spawnRates) {
            for (double speedMult : speedMults) {
                SimulationEngine engine = SimulationEngine.createHeadless(
                        network, coordinateConverter, 42L, "FIXED",
                        EnumSet.of(ScenarioType.NORMAL), TrafficProfile.LIVE_MATCHED);
                engine.setSpawnRate(spawnRate);
                engine.setBaseSpeedMultiplierOverride(speedMult);

                for (int i = 0; i < ticks; i++) {
                    engine.step(SimulationEngine.FIXED_DT_SECONDS);
                }

                MetricsSnapshot metrics = engine.getMetricsCollector().getLatest();
                double simSpeed = metrics.avgSpeedKmh();
                double error = Math.abs(simSpeed - targetSpeed);

                if (error < bestError) {
                    bestError = error;
                    bestSpawnRate = spawnRate;
                    bestSpeedMult = speedMult;
                    bestSimSpeed = simSpeed;
                }
            }
        }

        String summary = String.format(
                "Matched live speed %.1f km/h (sim %.1f km/h, spawn=%.1f/s, speedMult=%.2fx)",
                targetSpeed, bestSimSpeed, bestSpawnRate, bestSpeedMult);
        liveEngine.applyLiveCalibration(bestSpawnRate, bestSpeedMult, "Auto-calibration: " + summary);

        CalibrationResult result = new CalibrationResult(
                true,
                summary,
                targetSpeed,
                Math.round(bestSimSpeed * 10.0) / 10.0,
                bestSpawnRate,
                bestSpeedMult,
                Math.round(bestError * 10.0) / 10.0,
                autoMatchEnabled.get(),
                Instant.now());
        lastResult.set(result);

        LOG.info("Auto-calibration complete: " + summary);
        return result;
    }

    private void runAutoMatchSafe() {
        try {
            if (autoMatchEnabled.get() && liveTrafficService.isConfigured()) {
                calibrateToLive();
            }
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Scheduled auto-match failed", e);
        }
    }

    /** Calibration result record. */
    public record CalibrationResult(
            boolean success,
            String message,
            double targetSpeedKmh,
            double matchedSimSpeedKmh,
            double matchedSpawnRate,
            double matchedSpeedMultiplier,
            double errorKmh,
            boolean autoMatchEnabled,
            Instant timestamp) {
    }
}
