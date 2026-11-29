package edu.uiu.aoop.traffic.live;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Immutable snapshot of latest live traffic data from TomTom API.
 * Returned by GET /api/live.
 */
public record LiveTrafficSnapshot(
        boolean configured,
        String status,
        List<StretchData> stretches,
        double corridorAvgSpeedKmh,
        double corridorFreeFlowSpeedKmh,
        double congestionRatio,
        Instant timestamp,
        int requestsToday,
        int dailyLimit,
        String error) {

    public static LiveTrafficSnapshot notConfigured() {
        return new LiveTrafficSnapshot(
                false,
                "Live data not configured",
                List.of(),
                0.0, 0.0, 0.0,
                Instant.now(),
                0, 2000,
                null);
    }

    public static LiveTrafficSnapshot error(String error, int requestsToday) {
        return new LiveTrafficSnapshot(
                true,
                "Error",
                List.of(),
                0.0, 0.0, 0.0,
                Instant.now(),
                requestsToday, 2000,
                error);
    }

    /**
     * Per-stretch live data from TomTom.
     */
    public record StretchData(
            String name,
            String stretchKey,
            String roadId,
            double currentSpeedKmh,
            double freeFlowSpeedKmh,
            double currentTravelTimeSeconds,
            double freeFlowTravelTimeSeconds,
            double confidence,
            boolean roadClosure) {
    }

    /**
     * Parse a single TomTom flowSegmentData JSON response into a StretchData.
     */
    public static StretchData parseFlowSegmentData(
            String name,
            String stretchKey,
            String roadId,
            Map<String, Object> flowData) {
        double currentSpeed = toDouble(flowData.get("currentSpeed"));
        double freeFlowSpeed = toDouble(flowData.get("freeFlowSpeed"));
        double currentTravelTime = toDouble(flowData.get("currentTravelTime"));
        double freeFlowTravelTime = toDouble(flowData.get("freeFlowTravelTime"));
        double confidence = toDouble(flowData.get("confidence"));
        boolean roadClosure = Boolean.TRUE.equals(flowData.get("roadClosure"));

        return new StretchData(
                name, stretchKey, roadId,
                currentSpeed, freeFlowSpeed,
                currentTravelTime, freeFlowTravelTime,
                confidence, roadClosure);
    }

    private static double toDouble(Object val) {
        if (val instanceof Number n) {
            return n.doubleValue();
        }
        if (val instanceof String s) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException e) {
                return 0.0;
            }
        }
        return 0.0;
    }
}
