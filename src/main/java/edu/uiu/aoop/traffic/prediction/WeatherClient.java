package edu.uiu.aoop.traffic.prediction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Real Dhaka weather from the Open-Meteo forecast API (no API key required).
 *
 * <p>Responses are cached for ~30 minutes, requests time out quickly, and any
 * failure (offline, API down, date outside the forecast window) returns
 * {@code available=false} so prediction can fall back honestly with reduced
 * confidence instead of inventing weather.
 */
@Component
public class WeatherClient {

    private static final Logger log = LoggerFactory.getLogger(WeatherClient.class);
    private static final Duration CACHE_TTL = Duration.ofMinutes(30);
    private static final DateTimeFormatter HOUR_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:00");

    /** Weather for one hour. Numeric fields are null when unavailable. */
    public record WeatherInfo(
            boolean available,
            Double temperatureC,
            Double precipitationMm,
            Integer precipitationProbabilityPercent,
            String description,
            String source) {

        public static WeatherInfo unavailable(String reason) {
            return new WeatherInfo(false, null, null, null, reason, "Open-Meteo (unavailable)");
        }
    }

    private final String forecastUrl;
    private final Duration requestTimeout;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient;

    private volatile JsonNode cachedForecast;
    private volatile Instant cachedAt = Instant.EPOCH;

    public WeatherClient(
            @Value("${app.weather.open-meteo-url:https://api.open-meteo.com/v1/forecast?latitude=23.8103&longitude=90.4125&hourly=temperature_2m,precipitation,precipitation_probability,weather_code&timezone=Asia%2FDhaka&past_days=7&forecast_days=16}")
            String forecastUrl,
            @Value("${app.weather.timeout-seconds:8}") long timeoutSeconds) {
        this.forecastUrl = forecastUrl;
        this.requestTimeout = Duration.ofSeconds(Math.max(1, timeoutSeconds));
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    /** Forecast/observed weather for the given Dhaka local date-time (hour resolution). */
    public WeatherInfo weatherAt(LocalDateTime dateTime) {
        boolean stale = cachedForecast != null
                && Duration.between(cachedAt, Instant.now()).compareTo(CACHE_TTL) >= 0;
        JsonNode forecast = fetchForecast();
        if (forecast == null) {
            return WeatherInfo.unavailable("Weather service unreachable (offline or API error)");
        }
        WeatherInfo info = parseHour(forecast, dateTime);
        if (stale && info.available()
                && Duration.between(cachedAt, Instant.now()).compareTo(CACHE_TTL) >= 0) {
            // Refresh failed and we fell back to an old cache: say so instead
            // of presenting it as a fresh forecast.
            return new WeatherInfo(true, info.temperatureC(), info.precipitationMm(),
                    info.precipitationProbabilityPercent(),
                    info.description() + " (stale cached forecast, refresh failed)",
                    info.source() + " (stale cache)");
        }
        return info;
    }

    private JsonNode fetchForecast() {
        JsonNode cached = cachedForecast;
        if (cached != null && Duration.between(cachedAt, Instant.now()).compareTo(CACHE_TTL) < 0) {
            return cached;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(forecastUrl))
                    .timeout(requestTimeout)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("Open-Meteo returned HTTP {}", response.statusCode());
                return cached; // stale cache beats nothing; may be null
            }
            JsonNode parsed = objectMapper.readTree(response.body());
            cachedForecast = parsed;
            cachedAt = Instant.now();
            return parsed;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Open-Meteo request interrupted");
            return cached;
        } catch (Exception e) {
            log.warn("Open-Meteo request failed: {}", e.toString());
            return cached;
        }
    }

    /** Extracts one hour from an Open-Meteo hourly response. Visible for tests. */
    static WeatherInfo parseHour(JsonNode forecast, LocalDateTime dateTime) {
        JsonNode hourly = forecast.path("hourly");
        JsonNode times = hourly.path("time");
        if (!times.isArray()) {
            return WeatherInfo.unavailable("Weather response had no hourly data");
        }
        String target = dateTime.format(HOUR_FORMAT);
        int index = -1;
        for (int i = 0; i < times.size(); i++) {
            if (target.equals(times.get(i).asText())) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            return WeatherInfo.unavailable(
                    "No weather forecast for " + target + " (outside Open-Meteo forecast window)");
        }
        Double temperature = numberAt(hourly.path("temperature_2m"), index);
        Double precipitation = numberAt(hourly.path("precipitation"), index);
        JsonNode probabilityNode = hourly.path("precipitation_probability");
        Integer probability = probabilityNode.isArray() && index < probabilityNode.size()
                && !probabilityNode.get(index).isNull()
                ? probabilityNode.get(index).asInt()
                : null;
        JsonNode codeNode = hourly.path("weather_code");
        int code = codeNode.isArray() && index < codeNode.size() ? codeNode.get(index).asInt(-1) : -1;
        return new WeatherInfo(
                true,
                temperature,
                precipitation,
                probability,
                describeWeatherCode(code),
                "Open-Meteo forecast for Dhaka (23.8103, 90.4125)");
    }

    private static Double numberAt(JsonNode array, int index) {
        if (!array.isArray() || index >= array.size() || array.get(index).isNull()) {
            return null;
        }
        return array.get(index).asDouble();
    }

    /** WMO weather-code descriptions (subset relevant to Dhaka). */
    static String describeWeatherCode(int code) {
        return switch (code) {
            case 0 -> "Clear sky";
            case 1, 2 -> "Partly cloudy";
            case 3 -> "Overcast";
            case 45, 48 -> "Fog";
            case 51, 53, 55 -> "Drizzle";
            case 56, 57 -> "Freezing drizzle";
            case 61, 63, 65 -> "Rain";
            case 66, 67 -> "Freezing rain";
            case 71, 73, 75, 77 -> "Snow";
            case 80, 81, 82 -> "Rain showers";
            case 85, 86 -> "Snow showers";
            case 95 -> "Thunderstorm";
            case 96, 99 -> "Thunderstorm with hail";
            default -> "Unknown";
        };
    }
}
