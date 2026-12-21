package edu.uiu.aoop.traffic.strategy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Loads hourly spawn and speed multipliers for WEEKDAY, FRIDAY, and WEEKEND
 * from {@code profiles/time-of-day.json}.
 */
@Component
public class JsonTimeOfDayProfile implements TimeOfDayProfile {

    private static final String RESOURCE_PATH = "profiles/time-of-day.json";

    private final double baselineRushSpawnPerSecond;
    private final String source;
    private final Map<DayType, HourEntry[]> entriesByDay = new EnumMap<>(DayType.class);

    public JsonTimeOfDayProfile() {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream is = new ClassPathResource(RESOURCE_PATH).getInputStream()) {
            JsonNode root = mapper.readTree(is);
            this.source = root.path("source").asText("profiles/time-of-day.json");
            this.baselineRushSpawnPerSecond = root.path("baselineRushSpawnPerSecond").asDouble(8.5);
            JsonNode dayTypesNode = root.path("dayTypes");
            for (DayType dayType : DayType.values()) {
                HourEntry[] hours = new HourEntry[24];
                JsonNode arr = dayTypesNode.path(dayType.name());
                for (int h = 0; h < 24; h++) {
                    hours[h] = new HourEntry(h, 0.5, 0.85, "Default");
                }
                if (arr.isArray()) {
                    for (JsonNode item : arr) {
                        int h = item.path("hour").asInt(-1);
                        if (h >= 0 && h < 24) {
                            hours[h] = new HourEntry(
                                    h,
                                    item.path("spawnMultiplier").asDouble(0.5),
                                    item.path("speedMultiplier").asDouble(0.85),
                                    item.path("label").asText(""));
                        }
                    }
                }
                entriesByDay.put(dayType, hours);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load " + RESOURCE_PATH, e);
        }
    }

    @Override
    public double getSpawnMultiplier(DayType dayType, int hour, int minute) {
        int h = Math.floorMod(hour, 24);
        int nextH = (h + 1) % 24;
        double frac = Math.max(0.0, Math.min(1.0, minute / 60.0));
        HourEntry[] arr = entriesByDay.get(dayType == null ? DayType.WEEKDAY : dayType);
        return arr[h].spawnMultiplier() * (1.0 - frac) + arr[nextH].spawnMultiplier() * frac;
    }

    @Override
    public double getSpeedMultiplier(DayType dayType, int hour, int minute) {
        int h = Math.floorMod(hour, 24);
        int nextH = (h + 1) % 24;
        double frac = Math.max(0.0, Math.min(1.0, minute / 60.0));
        HourEntry[] arr = entriesByDay.get(dayType == null ? DayType.WEEKDAY : dayType);
        return arr[h].speedMultiplier() * (1.0 - frac) + arr[nextH].speedMultiplier() * frac;
    }

    @Override
    public double getBaselineRushSpawnPerSecond() {
        return baselineRushSpawnPerSecond;
    }

    @Override
    public String getHourLabel(DayType dayType, int hour) {
        int h = Math.floorMod(hour, 24);
        HourEntry[] arr = entriesByDay.get(dayType == null ? DayType.WEEKDAY : dayType);
        return arr[h].label();
    }

    @Override
    public String getSource() {
        return source;
    }

    public record HourEntry(int hour, double spawnMultiplier, double speedMultiplier, String label) {
    }
}
