package edu.uiu.aoop.traffic.persistence;

import edu.uiu.aoop.traffic.strategy.RecommendedSignalStrategy;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Parses/formats the compact mix and plan strings stored in
 * {@link ScenarioConfig}, e.g. {@code MOTORBIKE:27,RICKSHAW:22,...} and
 * {@code I1=55,35,0;I2=60,30,42}. Invalid input is rejected with
 * {@link IllegalArgumentException} (mapped to HTTP 400) instead of being
 * silently coerced.
 */
public final class MixCodec {

    private static final Set<String> DRIVER_STYLES = Set.of("AGGRESSIVE", "RULE_FOLLOWING", "CAUTIOUS");

    private MixCodec() {
    }

    public static Map<VehicleType, Double> parseTrafficMix(String text) {
        Map<VehicleType, Double> mix = new EnumMap<>(VehicleType.class);
        for (Map.Entry<String, Double> entry : parseWeights(text, "trafficMix").entrySet()) {
            try {
                mix.put(VehicleType.valueOf(entry.getKey()), entry.getValue());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Unknown vehicle type in trafficMix: " + entry.getKey());
            }
        }
        requirePositiveTotal(mix.values().stream().mapToDouble(Double::doubleValue).sum(), "trafficMix");
        return mix;
    }

    public static Map<String, Double> parseDriverMix(String text) {
        Map<String, Double> mix = parseWeights(text, "driverStyleMix");
        for (String key : mix.keySet()) {
            if (!DRIVER_STYLES.contains(key)) {
                throw new IllegalArgumentException(
                        "Unknown driver style in driverStyleMix: " + key + " (expected AGGRESSIVE, RULE_FOLLOWING, CAUTIOUS)");
            }
        }
        requirePositiveTotal(mix.values().stream().mapToDouble(Double::doubleValue).sum(), "driverStyleMix");
        return mix;
    }

    private static Map<String, Double> parseWeights(String text, String field) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        Map<String, Double> weights = new LinkedHashMap<>();
        for (String part : text.split(",")) {
            String[] kv = part.trim().split(":", 2);
            if (kv.length != 2 || kv[0].isBlank()) {
                throw new IllegalArgumentException(field + " entry must look like NAME:weight, got '" + part.trim() + "'");
            }
            double weight;
            try {
                weight = Double.parseDouble(kv[1].trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(field + " weight is not a number: '" + kv[1].trim() + "'");
            }
            if (!Double.isFinite(weight) || weight < 0.0) {
                throw new IllegalArgumentException(field + " weights must be finite and >= 0");
            }
            weights.put(kv[0].trim().toUpperCase(), weight);
        }
        return weights;
    }

    private static void requirePositiveTotal(double total, String field) {
        if (!(total > 0.0)) {
            throw new IllegalArgumentException(field + " weights must sum to more than 0");
        }
    }

    public static String formatTrafficMix(Map<VehicleType, Double> mix) {
        return mix.entrySet().stream()
                .map(e -> e.getKey().name() + ":" + trimNumber(e.getValue()))
                .collect(Collectors.joining(","));
    }

    public static String formatDriverMix(Map<String, Double> mix) {
        return mix.entrySet().stream()
                .map(e -> e.getKey() + ":" + trimNumber(e.getValue()))
                .collect(Collectors.joining(","));
    }

    private static String trimNumber(double value) {
        double rounded = Math.round(value * 10.0) / 10.0;
        return rounded == Math.rint(rounded)
                ? String.valueOf((long) rounded)
                : String.valueOf(rounded);
    }

    public static String formatRecommendedPlan(Map<String, RecommendedSignalStrategy.Timing> plan) {
        return plan.entrySet().stream()
                .map(e -> e.getKey() + "=" + trimNumber(e.getValue().mainGreenSeconds())
                        + "," + trimNumber(e.getValue().crossGreenSeconds())
                        + "," + trimNumber(e.getValue().offsetSeconds()))
                .collect(Collectors.joining(";"));
    }

    public static Map<String, RecommendedSignalStrategy.Timing> parseRecommendedPlan(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("recommendedPlan must not be blank");
        }
        Map<String, RecommendedSignalStrategy.Timing> plan = new LinkedHashMap<>();
        for (String part : text.split(";")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length != 2 || kv[0].isBlank()) {
                throw new IllegalArgumentException("recommendedPlan entry must look like I1=main,cross,offset");
            }
            String[] values = kv[1].split(",");
            if (values.length != 3) {
                throw new IllegalArgumentException("recommendedPlan entry must have main,cross,offset: '" + part.trim() + "'");
            }
            try {
                plan.put(kv[0].trim(), new RecommendedSignalStrategy.Timing(
                        Double.parseDouble(values[0].trim()),
                        Double.parseDouble(values[1].trim()),
                        Double.parseDouble(values[2].trim())));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("recommendedPlan values must be numbers: '" + part.trim() + "'");
            }
        }
        return plan;
    }
}
