package edu.uiu.aoop.traffic.prediction;

import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.prediction.WeatherClient.WeatherInfo;
import edu.uiu.aoop.traffic.reference.RealWorldObservation;
import edu.uiu.aoop.traffic.reference.RealWorldObservationRepository;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.TimeOfDayProfile;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Tomorrow/day-after (or any date/time) corridor congestion prediction.
 *
 * <p>Method, in order:
 * <ol>
 *   <li><b>Historical baseline</b> — stored real-world observations and
 *       prediction-vs-actual records for the same day type and hour.</li>
 *   <li><b>Calibrated profile fallback</b> — the existing time-of-day demand
 *       profile ({@code profiles/time-of-day.json}, with its own source and
 *       ASSUMPTION labels) mapped through a documented demand-to-speed curve
 *       anchored to this project's calibration ranges (rush ~7-15 km/h,
 *       off-peak ~20-35 km/h). Thin historical data is blended with, not
 *       replaced by, the profile.</li>
 *   <li><b>Adjustments</b> — real Open-Meteo weather for Dhaka, Bangladesh
 *       weekend (Fri/Sat), Jummah window, public holidays, and user-selected
 *       exceptions with documented assumption multipliers.</li>
 * </ol>
 * No dummy data is presented as real: when history is thin,
 * {@code insufficientData=true}, confidence is low, and every source and
 * assumption is named in {@code reasons}/{@code dataSources}.
 */
@Service
public class PredictionService {

    public static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");

    /** Free-flow reference speed for travel-time/queue estimates (off-peak calibration anchor). */
    private static final double FREE_FLOW_KMH = 28.0;

    private final RealWorldObservationRepository observations;
    private final PredictionRecordRepository predictions;
    private final TimeOfDayProfile timeOfDayProfile;
    private final WeatherClient weatherClient;
    private final double corridorLengthKm;

    public PredictionService(
            RealWorldObservationRepository observations,
            PredictionRecordRepository predictions,
            TimeOfDayProfile timeOfDayProfile,
            WeatherClient weatherClient,
            RoadNetwork network) {
        this.observations = observations;
        this.predictions = predictions;
        this.timeOfDayProfile = timeOfDayProfile;
        this.weatherClient = weatherClient;
        this.corridorLengthKm = computeCorridorLengthKm(network);
    }

    /** Farmgate -> Shahbag mainline length from the actual network geometry. */
    private static double computeCorridorLengthKm(RoadNetwork network) {
        double meters = 0.0;
        for (String roadId : List.of("R_MAIN_SB_1", "R_MAIN_SB_2", "R_MAIN_SB_3")) {
            meters += network.getRoad(roadId).map(road -> road.getLengthMeters()).orElse(0.0);
        }
        // Fallback only if the network changes shape; labelled in responses via travel-time basis.
        return meters > 100.0 ? meters / 1000.0 : 2.6;
    }

    public record Baseline(String source, int sampleCount, double avgSpeedKmh) {
    }

    public record PredictionResponse(
            Long predictionId,
            String date,
            String time,
            String dayType,
            String holidayName,
            String congestionLevel,
            double predictedAvgSpeedKmh,
            double predictedTravelTimeMinutes,
            int predictedQueueVehicles,
            int confidencePercent,
            String confidenceLabel,
            boolean insufficientData,
            List<String> reasons,
            List<String> dataSources,
            WeatherInfo weather,
            Baseline baseline) {
    }

    /** Internal estimate reused by the recommendation optimiser (not persisted). */
    public record DemandEstimate(
            String dayType,
            DayType engineDayType,
            double demandMultiplier,
            double profileDemandMultiplier,
            double spawnRatePerSecond,
            double predictedAvgSpeedKmh,
            int confidencePercent,
            boolean insufficientData,
            List<String> reasons) {
    }

    public record HistoryEntry(
            Long predictionId,
            String date,
            String time,
            String dayType,
            String exceptions,
            double predictedAvgSpeedKmh,
            Double actualSpeedKmh,
            Double errorPercent,
            int confidencePercent,
            boolean insufficientData,
            Instant createdAt,
            Instant actualRecordedAt) {
    }

    /** Predicts and stores the prediction for later actual-vs-predicted tracking. */
    public PredictionResponse predict(LocalDate date, LocalTime time, Set<TrafficException> exceptions) {
        Computed computed = compute(date, time, exceptions);
        PredictionRecord saved = predictions.save(new PredictionRecord(
                date,
                time,
                computed.dayType(),
                exceptions.stream().map(Enum::name).sorted().collect(Collectors.joining(",")),
                computed.speedKmh(),
                computed.travelMinutes(),
                computed.congestionLevel(),
                computed.confidencePercent(),
                computed.insufficientData()));
        return new PredictionResponse(
                saved.getId(),
                date.toString(),
                formatTime(time),
                computed.dayType(),
                computed.holidayName(),
                computed.congestionLevel(),
                computed.speedKmh(),
                computed.travelMinutes(),
                computed.queueVehicles(),
                computed.confidencePercent(),
                confidenceLabel(computed.confidencePercent()),
                computed.insufficientData(),
                computed.reasons(),
                computed.dataSources(),
                computed.weather(),
                computed.baseline());
    }

    /** Demand estimate for the optimiser; does not store a prediction record. */
    public DemandEstimate estimateDemand(LocalDate date, LocalTime time, Set<TrafficException> exceptions) {
        Computed computed = compute(date, time, exceptions);
        return new DemandEstimate(
                computed.dayType(),
                computed.engineDayType(),
                computed.demandMultiplier(),
                computed.profileDemandMultiplier(),
                computed.spawnRatePerSecond(),
                computed.speedKmh(),
                computed.confidencePercent(),
                computed.insufficientData(),
                computed.reasons());
    }

    public HistoryEntry recordActual(Long predictionId, double actualSpeedKmh) {
        if (!Double.isFinite(actualSpeedKmh) || actualSpeedKmh <= 0.0 || actualSpeedKmh > 120.0) {
            throw new IllegalArgumentException("actualSpeedKmh must be between 0.1 and 120");
        }
        PredictionRecord record = predictions.findById(predictionId)
                .orElseThrow(() -> new NoSuchElementException("Prediction not found: " + predictionId));
        record.setActualSpeedKmh(round1(actualSpeedKmh));
        record.setActualRecordedAt(Instant.now());
        return toHistoryEntry(predictions.save(record));
    }

    public List<HistoryEntry> history() {
        return predictions.findTop50ByOrderByCreatedAtDesc().stream()
                .map(PredictionService::toHistoryEntry)
                .toList();
    }

    private static HistoryEntry toHistoryEntry(PredictionRecord record) {
        Double errorPercent = null;
        if (record.getActualSpeedKmh() != null && record.getActualSpeedKmh() > 0.0) {
            errorPercent = round1(
                    (record.getPredictedAvgSpeedKmh() - record.getActualSpeedKmh())
                            / record.getActualSpeedKmh() * 100.0);
        }
        return new HistoryEntry(
                record.getId(),
                record.getTargetDate() != null ? record.getTargetDate().toString() : null,
                record.getTargetTime() != null ? formatTime(record.getTargetTime()) : null,
                record.getDayType(),
                record.getExceptions(),
                record.getPredictedAvgSpeedKmh(),
                record.getActualSpeedKmh(),
                errorPercent,
                record.getConfidencePercent(),
                record.isInsufficientData(),
                record.getCreatedAt(),
                record.getActualRecordedAt());
    }

    private record Computed(
            String dayType,
            DayType engineDayType,
            String holidayName,
            String congestionLevel,
            double speedKmh,
            double travelMinutes,
            int queueVehicles,
            int confidencePercent,
            boolean insufficientData,
            double demandMultiplier,
            double profileDemandMultiplier,
            double spawnRatePerSecond,
            List<String> reasons,
            List<String> dataSources,
            WeatherInfo weather,
            Baseline baseline) {
    }

    private Computed compute(LocalDate date, LocalTime time, Set<TrafficException> exceptions) {
        if (date == null || time == null) {
            throw new IllegalArgumentException("date and time are required");
        }
        Set<TrafficException> active = exceptions == null ? Set.of() : exceptions;
        List<String> reasons = new ArrayList<>();
        List<String> dataSources = new ArrayList<>();

        String holidayName = BangladeshHolidays.holidayName(date).orElse(null);
        String dayType = classifyDay(date, holidayName);
        DayType engineDayType = switch (dayType) {
            case "FRIDAY" -> DayType.FRIDAY;
            case "WEEKEND", "HOLIDAY" -> DayType.WEEKEND;
            default -> DayType.WEEKDAY;
        };
        reasons.add(switch (dayType) {
            case "FRIDAY" -> "Friday is part of the Bangladesh weekend (Fri/Sat); Friday demand profile used";
            case "WEEKEND" -> "Saturday is part of the Bangladesh weekend (Fri/Sat); weekend demand profile used";
            case "HOLIDAY" -> "Public holiday (" + holidayName + "); weekend profile with holiday adjustment used"
                    + (BangladeshHolidays.isApproximate(date) ? " (date approximate, verify against gazette)" : "");
            default -> "Regular weekday (Sun-Thu in Bangladesh); weekday demand profile used";
        });

        // --- Baseline: historical same day-type/hour, blended with profile ---
        double profileDemand = timeOfDayProfile.getSpawnMultiplier(engineDayType, time.getHour(), time.getMinute());
        double profileSpeed = profileSpeedKmh(profileDemand);
        List<Double> historicalSpeeds = historicalSpeeds(engineDayType, dayType, time.getHour());
        int sampleCount = historicalSpeeds.size();
        double baselineSpeed;
        String baselineSource;
        if (sampleCount >= 8) {
            baselineSpeed = average(historicalSpeeds);
            baselineSource = "Historical observations/actuals for same day type and hour (n=" + sampleCount + ")";
        } else if (sampleCount > 0) {
            double historicalWeight = sampleCount / (sampleCount + 4.0);
            baselineSpeed = historicalWeight * average(historicalSpeeds)
                    + (1.0 - historicalWeight) * profileSpeed;
            baselineSource = "Blend of " + sampleCount + " historical sample(s) and calibrated time-of-day profile"
                    + " (history too thin to use alone)";
        } else {
            baselineSpeed = profileSpeed;
            baselineSource = "Calibrated time-of-day profile only (no historical samples for this day type/hour)";
        }
        dataSources.add("Baseline: " + baselineSource);
        dataSources.add("Time-of-day profile: " + timeOfDayProfile.getSource());
        reasons.add("Demand level for " + formatTime(time) + " is "
                + timeOfDayProfile.getHourLabel(engineDayType, time.getHour())
                + " (profile demand multiplier " + round2(profileDemand) + ")");

        double speed = baselineSpeed;
        double demandMultiplier = profileDemand;

        if ("HOLIDAY".equals(dayType)) {
            // ASSUMPTION: holidays are lighter than a normal Saturday.
            speed *= 1.10;
            demandMultiplier *= 0.80;
            reasons.add("Holiday adjustment: lighter traffic than a normal weekend (assumption)");
        }

        // Jummah window: Friday ~12:30-14:00 mosque dispersal near the corridor.
        if (date.getDayOfWeek() == DayOfWeek.FRIDAY
                && !time.isBefore(LocalTime.of(12, 30)) && time.isBefore(LocalTime.of(14, 0))) {
            // ASSUMPTION: localised slowing around mosques during Jummah dispersal,
            // on top of the Friday profile which already models the demand shape.
            speed *= 0.92;
            demandMultiplier *= 1.10;
            reasons.add("Jummah window (Fri 12:30-14:00): localised slowing near mosques (assumption)");
        }

        // --- Real weather ---
        WeatherInfo weather = weatherClient.weatherAt(LocalDateTime.of(date, time));
        double weatherSpeedFactor = 1.0;
        if (weather.available()) {
            dataSources.add("Weather: " + weather.source());
            Double precipitationValue = weather.precipitationMm();
            double precipitation = precipitationValue != null ? precipitationValue : 0.0;
            Integer probabilityValue = weather.precipitationProbabilityPercent();
            int probability = probabilityValue != null ? probabilityValue : 0;
            // ASSUMPTION bands for rain impact on Dhaka mixed traffic.
            if (precipitation >= 10.0) {
                weatherSpeedFactor = 0.78;
            } else if (precipitation >= 5.0) {
                weatherSpeedFactor = 0.85;
            } else if (precipitation >= 1.0) {
                weatherSpeedFactor = 0.92;
            } else if (precipitation > 0.1) {
                weatherSpeedFactor = 0.96;
            } else if (probability >= 70) {
                weatherSpeedFactor = 0.97;
            }
            reasons.add("Weather: " + weather.description()
                    + (weather.temperatureC() != null ? ", " + round1(weather.temperatureC()) + "°C" : "")
                    + ", precipitation " + (precipitationValue != null
                            ? round1(precipitation) + " mm" : "not reported")
                    + " (" + (probabilityValue != null
                            ? probability + "% probability" : "probability not reported") + ")"
                    + (weatherSpeedFactor < 1.0 ? "; rain slowing applied (assumption bands)" : ""));
        } else {
            reasons.add("Weather unavailable: " + weather.description()
                    + "; prediction does not include weather effects and confidence is reduced");
        }

        // --- User-selected exceptions (assumption multipliers) ---
        double exceptionSpeedFactor = 1.0;
        for (TrafficException exception : active) {
            exceptionSpeedFactor *= exception.speedFactor();
            demandMultiplier *= exception.demandFactor();
            reasons.add(exception.name() + ": " + exception.reasoning());
        }
        // Avoid double-counting rain: forecast rain and a manual RAIN
        // exception describe the same effect, so take the stronger one.
        if (active.contains(TrafficException.RAIN) && weatherSpeedFactor < 1.0) {
            double combined = Math.min(weatherSpeedFactor, TrafficException.RAIN.speedFactor());
            exceptionSpeedFactor = exceptionSpeedFactor / TrafficException.RAIN.speedFactor() * combined;
            weatherSpeedFactor = 1.0;
            reasons.add("Forecast rain and RAIN exception combined once (stronger effect only, no double-count)");
        }
        double totalFactor = Math.max(0.35, weatherSpeedFactor * exceptionSpeedFactor);
        speed *= totalFactor;
        speed = clamp(speed, 3.0, 40.0);

        // --- Derived quantities ---
        double travelMinutes = corridorLengthKm / speed * 60.0;
        double freeFlowMinutes = corridorLengthKm / FREE_FLOW_KMH * 60.0;
        double demandVehiclesPerHour =
                timeOfDayProfile.getBaselineRushSpawnPerSecond() * 3600.0 * demandMultiplier;
        // Queue estimate via Little's law: vehicles delayed in the corridor
        // = arrival rate x extra delay. Labelled estimate, rounded coarsely.
        double queueEstimate = demandVehiclesPerHour * Math.max(0.0, travelMinutes - freeFlowMinutes) / 60.0;
        // Cap by corridor storage: a 2.35 km corridor cannot physically hold
        // more queued vehicles than its jam-density storage (ASSUMPTION:
        // ~105 veh/km/lane over roughly 6 effective lanes both directions).
        double corridorStorageVehicles = corridorLengthKm * 105.0 * 6.0;
        queueEstimate = Math.min(queueEstimate, corridorStorageVehicles);
        int queueVehicles = (int) (Math.round(queueEstimate / 10.0) * 10);
        reasons.add("Queue figure is an estimate (Little's law from predicted demand and delay, "
                + "capped by corridor storage), not a count");
        reasons.add("Travel time is for the Farmgate-Shahbag corridor ("
                + round1(corridorLengthKm) + " km) at the predicted average speed");

        // --- Confidence: honest about thin data ---
        boolean insufficientData = sampleCount < 3;
        int confidence = switch (Integer.signum(sampleCount)) {
            case 0 -> 35;
            default -> sampleCount < 3 ? 45 : sampleCount < 8 ? 55 : sampleCount <= 20 ? 70 : 80;
        };
        if (!weather.available()) {
            confidence -= 10;
        }
        confidence -= active.size() * 4;
        if (holidayName != null && BangladeshHolidays.isApproximate(date)) {
            confidence -= 5;
        }
        long daysAhead = ChronoUnit.DAYS.between(LocalDate.now(DHAKA), date);
        if (daysAhead > 14) {
            confidence -= 10;
            reasons.add("Date is more than two weeks ahead; weather and demand are less certain");
        } else if (daysAhead < 0) {
            reasons.add("Date is in the past; this is a hindcast estimate, not a forecast");
        }
        if (insufficientData) {
            reasons.add("Insufficient historical data for this day type/hour (n=" + sampleCount
                    + "); estimate relies mainly on the calibrated profile — treat as approximate");
        }
        confidence = Math.max(5, Math.min(90, confidence));

        double spawnRate = timeOfDayProfile.getBaselineRushSpawnPerSecond() * demandMultiplier;
        return new Computed(
                dayType,
                engineDayType,
                holidayName,
                congestionLevel(speed),
                round1(speed),
                round1(travelMinutes),
                queueVehicles,
                confidence,
                insufficientData,
                demandMultiplier,
                profileDemand,
                spawnRate,
                List.copyOf(reasons),
                List.copyOf(dataSources),
                weather,
                new Baseline(baselineSource, sampleCount, round1(baselineSpeed)));
    }

    private List<Double> historicalSpeeds(DayType engineDayType, String dayType, int hour) {
        List<Double> speeds = new ArrayList<>();
        for (RealWorldObservation observation : observations.findAllByOrderByDayTypeAscHourOfDayAsc()) {
            if (observation.getDayType() == engineDayType && observation.getHourOfDay() == hour
                    && observation.getObservedSpeedKmh() > 0.0) {
                speeds.add(observation.getObservedSpeedKmh());
            }
        }
        for (PredictionRecord record
                : predictions.findByDayTypeAndHourOfDayAndActualSpeedKmhIsNotNull(dayType, hour)) {
            if (record.getActualSpeedKmh() != null && record.getActualSpeedKmh() > 0.0) {
                speeds.add(record.getActualSpeedKmh());
            }
        }
        return speeds;
    }

    static String classifyDay(LocalDate date, String holidayName) {
        if (holidayName != null) {
            return "HOLIDAY";
        }
        return switch (date.getDayOfWeek()) {
            case FRIDAY -> "FRIDAY";
            case SATURDAY -> "WEEKEND";
            default -> "WEEKDAY";
        };
    }

    /**
     * Demand-multiplier to speed curve (ASSUMPTION), anchored to this
     * project's calibration: multiplier ~1.1 (peak) -> ~9 km/h (rush range
     * 7-15), ~0.6 (midday) -> ~16 km/h, ~0.1 (night) -> ~29 km/h (off-peak
     * range 20-35). Congestion emerges from demand in the simulator itself;
     * this curve is only the prediction shortcut when history is thin.
     */
    static double profileSpeedKmh(double demandMultiplier) {
        double m = Math.max(0.0, demandMultiplier);
        return clamp(30.0 / (1.0 + 1.9 * Math.pow(m, 1.6)), 5.0, 32.0);
    }

    static String congestionLevel(double speedKmh) {
        if (speedKmh >= 22.0) {
            return "LOW";
        }
        if (speedKmh >= 15.0) {
            return "MODERATE";
        }
        if (speedKmh >= 9.0) {
            return "HIGH";
        }
        return "SEVERE";
    }

    static String confidenceLabel(int confidencePercent) {
        if (confidencePercent >= 70) {
            return "HIGH";
        }
        if (confidencePercent >= 45) {
            return "MEDIUM";
        }
        return "LOW";
    }

    private static double average(List<Double> values) {
        return values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static String formatTime(LocalTime time) {
        return String.format("%02d:%02d", time.getHour(), time.getMinute());
    }
}
