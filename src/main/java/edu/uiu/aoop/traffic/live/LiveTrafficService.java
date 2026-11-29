package edu.uiu.aoop.traffic.live;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Polls TomTom Traffic Flow Segment Data API for 6 corridor sample points
 * (3 stretches × 2 directions). Caches the latest result in memory.
 *
 * <p>API key sourced from environment variable TOMTOM_API_KEY or config/local.properties.
 * Polling interval defaults to 10 minutes; daily request cap: 2000.</p>
 */
@Service
public class LiveTrafficService {

    private static final Logger LOG = Logger.getLogger(LiveTrafficService.class.getName());
    private static final String API_URL_TEMPLATE =
            "https://api.tomtom.com/traffic/services/4/flowSegmentData/absolute/10/json?key=%s&point=%f,%f";
    private static final int DAILY_LIMIT = 2000;

    @Value("${live.traffic.poll.interval.ms:600000}")
    private long pollIntervalMs;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient;

    private final AtomicReference<LiveTrafficSnapshot> latestSnapshot =
            new AtomicReference<>(LiveTrafficSnapshot.notConfigured());
    private final AtomicInteger requestsToday = new AtomicInteger(0);
    private volatile LocalDate requestDay = LocalDate.now();
    private volatile String apiKey;

    private ScheduledExecutorService scheduler;

    @Autowired
    public LiveTrafficService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /** Package-private constructor for unit testing with a mocked HttpClient. */
    LiveTrafficService(HttpClient httpClient, String apiKey) {
        this.httpClient = httpClient;
        this.apiKey = apiKey;
    }

    @PostConstruct
    public void init() {
        apiKey = resolveApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            LOG.info("TomTom API key not configured — live traffic data disabled");
            latestSnapshot.set(LiveTrafficSnapshot.notConfigured());
            return;
        }
        LOG.info("TomTom API key found — live traffic polling enabled (interval " + pollIntervalMs + "ms)");

        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "live-traffic-poller");
            t.setDaemon(true);
            return t;
        });
        // Initial fetch after 5 seconds, then every pollIntervalMs
        scheduler.scheduleWithFixedDelay(this::pollSafe, 5000, pollIntervalMs, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    public void shutdown() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    /** Returns the latest cached live traffic snapshot. */
    public LiveTrafficSnapshot getLatest() {
        return latestSnapshot.get();
    }

    /** Returns true if the service has an API key configured. */
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /**
     * Runs a single poll cycle: fetches all 6 corridor stretches from TomTom.
     * Called by the scheduler, but also callable manually for auto-calibration.
     */
    @SuppressWarnings("unchecked")
    public void poll() {
        // Reset daily counter at midnight
        LocalDate today = LocalDate.now();
        if (!today.equals(requestDay)) {
            requestDay = today;
            requestsToday.set(0);
        }

        if (!isConfigured()) {
            return;
        }

        // Check if we have budget for 6 requests
        if (requestsToday.get() + CorridorStretch.values().length > DAILY_LIMIT) {
            LOG.warning("Daily TomTom API limit reached (" + DAILY_LIMIT + "), skipping poll");
            latestSnapshot.set(LiveTrafficSnapshot.error(
                    "Daily API limit reached (" + DAILY_LIMIT + " requests)",
                    requestsToday.get()));
            return;
        }

        List<LiveTrafficSnapshot.StretchData> stretches = new ArrayList<>();
        String lastError = null;

        for (CorridorStretch stretch : CorridorStretch.values()) {
            try {
                String url = String.format(API_URL_TEMPLATE, apiKey, stretch.getLat(), stretch.getLon());
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(15))
                        .GET()
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                requestsToday.incrementAndGet();

                if (response.statusCode() == 200) {
                    Map<String, Object> body = objectMapper.readValue(response.body(), Map.class);
                    Map<String, Object> flowData = (Map<String, Object>) body.get("flowSegmentData");
                    if (flowData != null) {
                        stretches.add(LiveTrafficSnapshot.parseFlowSegmentData(
                                stretch.getDisplayName(),
                                stretch.getStretchKey(),
                                stretch.getRoadId(),
                                flowData));
                    }
                } else if (response.statusCode() == 401 || response.statusCode() == 403) {
                    lastError = "Invalid API key (HTTP " + response.statusCode() + ")";
                    LOG.warning(lastError);
                    break;
                } else if (response.statusCode() == 429) {
                    lastError = "Rate limited by TomTom (HTTP 429)";
                    LOG.warning(lastError);
                    break;
                } else {
                    lastError = "TomTom API error (HTTP " + response.statusCode() + ")";
                    LOG.warning(lastError + " for " + stretch.getDisplayName());
                }
            } catch (IOException | InterruptedException e) {
                lastError = "Network error: " + e.getMessage();
                LOG.log(Level.WARNING, "Failed to fetch " + stretch.getDisplayName(), e);
            }
        }

        if (stretches.isEmpty() && lastError != null) {
            latestSnapshot.set(LiveTrafficSnapshot.error(lastError, requestsToday.get()));
            return;
        }

        // Compute corridor averages (weighted equally per stretch)
        double avgSpeed = stretches.stream()
                .mapToDouble(LiveTrafficSnapshot.StretchData::currentSpeedKmh)
                .average().orElse(0.0);
        double avgFreeFlow = stretches.stream()
                .mapToDouble(LiveTrafficSnapshot.StretchData::freeFlowSpeedKmh)
                .average().orElse(0.0);
        double congestionRatio = avgFreeFlow > 0 ? 1.0 - (avgSpeed / avgFreeFlow) : 0.0;

        latestSnapshot.set(new LiveTrafficSnapshot(
                true,
                "OK",
                List.copyOf(stretches),
                Math.round(avgSpeed * 10.0) / 10.0,
                Math.round(avgFreeFlow * 10.0) / 10.0,
                Math.round(congestionRatio * 1000.0) / 1000.0,
                Instant.now(),
                requestsToday.get(),
                DAILY_LIMIT,
                lastError));

        LOG.info(String.format("Live traffic updated: %.1f km/h corridor avg (%.1f free-flow), %d requests today",
                avgSpeed, avgFreeFlow, requestsToday.get()));
    }

    private void pollSafe() {
        try {
            poll();
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Unexpected error in live traffic poll", e);
        }
    }

    /** Resolves the TomTom API key from environment variable or config file. */
    private static String resolveApiKey() {
        // 1. Environment variable
        String envKey = System.getenv("TOMTOM_API_KEY");
        if (envKey != null && !envKey.isBlank()) {
            return envKey.trim();
        }

        // 2. config/local.properties
        Path propsFile = Path.of("config", "local.properties");
        if (Files.exists(propsFile)) {
            try (FileInputStream fis = new FileInputStream(propsFile.toFile())) {
                Properties props = new Properties();
                props.load(fis);
                String key = props.getProperty("tomtom.api.key");
                if (key != null && !key.isBlank()) {
                    return key.trim();
                }
            } catch (IOException e) {
                LOG.warning("Failed to read config/local.properties: " + e.getMessage());
            }
        }

        return null;
    }
}
