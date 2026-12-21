package edu.uiu.aoop.traffic.web;

import edu.uiu.aoop.traffic.jobs.SimulationJobService;
import edu.uiu.aoop.traffic.prediction.PredictionService;
import edu.uiu.aoop.traffic.prediction.PredictionService.HistoryEntry;
import edu.uiu.aoop.traffic.prediction.PredictionService.PredictionResponse;
import edu.uiu.aoop.traffic.prediction.TrafficException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Prediction API. {@code GET /api/prediction?date=YYYY-MM-DD&time=HH:mm&exceptions=RAIN,HARTAL}
 * (date defaults to tomorrow in Dhaka, time to 09:00). Each prediction is
 * stored; post the observed speed later to measure accuracy.
 */
@RestController
@RequestMapping("/api/prediction")
public class PredictionController {

    private final PredictionService predictionService;
    private final SimulationJobService jobs;

    public PredictionController(PredictionService predictionService, SimulationJobService jobs) {
        this.predictionService = predictionService;
        this.jobs = jobs;
    }

    @GetMapping
    public PredictionResponse predict(
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String time,
            @RequestParam(required = false) String exceptions) {
        LocalDate parsedDate = parseDate(date);
        LocalTime parsedTime = parseTime(time);
        Set<TrafficException> parsedExceptions = TrafficException.parse(exceptions);
        // Weather fetch happens inside; keep it off the HTTP thread with a timeout.
        return jobs.submitAndWait("prediction",
                ctx -> predictionService.predict(parsedDate, parsedTime, parsedExceptions), 60);
    }

    @PostMapping("/{id}/actual")
    public HistoryEntry recordActual(@PathVariable Long id, @RequestBody ActualRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request body with actualSpeedKmh is required");
        }
        return predictionService.recordActual(id, request.actualSpeedKmh());
    }

    @GetMapping("/history")
    public List<HistoryEntry> history() {
        return predictionService.history();
    }

    static LocalDate parseDate(String date) {
        if (date == null || date.isBlank()) {
            return LocalDate.now(PredictionService.DHAKA).plusDays(1);
        }
        try {
            return LocalDate.parse(date.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("date must be YYYY-MM-DD, got '" + date + "'");
        }
    }

    static LocalTime parseTime(String time) {
        if (time == null || time.isBlank()) {
            return LocalTime.of(9, 0);
        }
        try {
            return LocalTime.parse(time.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("time must be HH:mm, got '" + time + "'");
        }
    }

    public record ActualRequest(double actualSpeedKmh) {
    }
}
