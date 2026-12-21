package edu.uiu.aoop.traffic.prediction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uiu.aoop.traffic.prediction.WeatherClient.WeatherInfo;
import edu.uiu.aoop.traffic.reference.RealWorldObservation;
import edu.uiu.aoop.traffic.reference.RealWorldObservationRepository;
import edu.uiu.aoop.traffic.strategy.DayType;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Scheduled background data collection on its own {@code data-collector}
 * thread (ScheduledExecutorService): periodically stores an Open-Meteo
 * weather snapshot for Dhaka, and — only if a TomTom API key is configured
 * ({@code app.traffic.api-key}) — a real flow-segment speed observation that
 * feeds the prediction baseline. No key is required; without one the traffic
 * step is skipped. Disable with {@code app.data-collector.enabled=false}
 * (tests do this).
 */
@Service
public class DataCollectorService {

    private static final Logger log = LoggerFactory.getLogger(DataCollectorService.class);

    private final WeatherClient weatherClient;
    private final WeatherSnapshotRepository weatherSnapshots;
    private final RealWorldObservationRepository observations;
    private final boolean enabled;
    private final long intervalMinutes;
    private final String trafficApiKey;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private ScheduledExecutorService scheduler;

    public DataCollectorService(
            WeatherClient weatherClient,
            WeatherSnapshotRepository weatherSnapshots,
            RealWorldObservationRepository observations,
            @Value("${app.data-collector.enabled:true}") boolean enabled,
            @Value("${app.data-collector.interval-minutes:15}") long intervalMinutes,
            @Value("${app.traffic.api-key:}") String trafficApiKey) {
        this.weatherClient = weatherClient;
        this.weatherSnapshots = weatherSnapshots;
        this.observations = observations;
        this.enabled = enabled;
        this.intervalMinutes = Math.max(1, intervalMinutes);
        this.trafficApiKey = trafficApiKey == null ? "" : trafficApiKey.trim();
    }

    @PostConstruct
    public void start() {
        if (!enabled) {
            log.info("Data collector disabled (app.data-collector.enabled=false)");
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "data-collector");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleAtFixedRate(this::collectSafely, 1, intervalMinutes, TimeUnit.MINUTES);
        log.info("Data collector started (every {} min, traffic API {})",
                intervalMinutes, trafficApiKey.isEmpty() ? "not configured" : "configured");
    }

    @PreDestroy
    public void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    private void collectSafely() {
        try {
            collectOnce();
        } catch (Exception e) {
            // A collector failure must never kill the scheduler thread silently.
            log.warn("Data collection cycle failed", e);
        }
    }

    /** One collection cycle. Visible for tests/manual triggering. */
    public void collectOnce() {
        LocalDateTime nowDhaka = LocalDateTime.now(PredictionService.DHAKA);
        WeatherInfo weather = weatherClient.weatherAt(nowDhaka);
        if (weather.available()) {
            weatherSnapshots.save(new WeatherSnapshot(weather));
            log.debug("Stored weather snapshot: {} {}C", weather.description(), weather.temperatureC());
        } else {
            log.debug("Weather snapshot skipped: {}", weather.description());
        }
        collectTrafficSpeed(nowDhaka);
    }

    /**
     * Optional TomTom Flow Segment Data for a point on the corridor
     * (Karwan Bazar area). Guarded by key presence; failures are logged and
     * skipped. The key is never logged.
     */
    private void collectTrafficSpeed(LocalDateTime nowDhaka) {
        if (trafficApiKey.isEmpty()) {
            return;
        }
        try {
            String url = "https://api.tomtom.com/traffic/services/4/flowSegmentData/absolute/10/json"
                    + "?point=23.7499,90.3932&key=" + trafficApiKey;
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("TomTom flow segment returned HTTP {}", response.statusCode());
                return;
            }
            JsonNode segment = objectMapper.readTree(response.body()).path("flowSegmentData");
            double currentSpeed = segment.path("currentSpeed").asDouble(0.0);
            if (currentSpeed <= 0.0) {
                log.debug("TomTom flow segment had no currentSpeed; skipping");
                return;
            }
            DayType dayType = switch (nowDhaka.getDayOfWeek()) {
                case FRIDAY -> DayType.FRIDAY;
                case SATURDAY -> DayType.WEEKEND;
                default -> DayType.WEEKDAY;
            };
            observations.save(new RealWorldObservation(
                    dayType,
                    nowDhaka.getHour(),
                    currentSpeed,
                    "Automated flow-segment speed near Karwan Bazar",
                    "TomTom Traffic Flow API (automated collector)"));
            log.debug("Stored TomTom speed observation {} km/h", currentSpeed);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("TomTom collection interrupted");
        } catch (Exception e) {
            log.warn("TomTom collection failed: {}", e.toString());
        }
    }
}
