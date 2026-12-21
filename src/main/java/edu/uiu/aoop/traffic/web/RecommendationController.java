package edu.uiu.aoop.traffic.web;

import edu.uiu.aoop.traffic.jobs.SimulationJobService;
import edu.uiu.aoop.traffic.prediction.TrafficException;
import edu.uiu.aoop.traffic.recommendation.RecommendationService;
import edu.uiu.aoop.traffic.recommendation.RecommendationService.RecommendationResponse;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot;
import edu.uiu.aoop.traffic.strategy.RecommendedSignalStrategy;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Green Light recommendation API:
 * {@code GET /api/recommendation?date=&time=&exceptions=} and
 * {@code POST /api/simulation/apply-recommendation} to install a plan in the
 * live simulation (strategy becomes RECOMMENDED).
 */
@RestController
public class RecommendationController {

    private final RecommendationService recommendationService;
    private final SimulationEngine engine;
    private final SimulationJobService jobs;

    public RecommendationController(
            RecommendationService recommendationService,
            SimulationEngine engine,
            SimulationJobService jobs) {
        this.recommendationService = recommendationService;
        this.engine = engine;
        this.jobs = jobs;
    }

    @GetMapping("/api/recommendation")
    public RecommendationResponse recommend(
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String time,
            @RequestParam(required = false) String exceptions) {
        LocalDate parsedDate = PredictionController.parseDate(date);
        LocalTime parsedTime = PredictionController.parseTime(time);
        Set<TrafficException> parsedExceptions = TrafficException.parse(exceptions);
        return jobs.submitAndWait("green-light recommendation",
                ctx -> recommendationService.recommend(parsedDate, parsedTime, parsedExceptions), 900);
    }

    /** Async variant: returns a job id to poll at GET /api/jobs/{id}. */
    @PostMapping("/api/jobs/recommendation")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> submitRecommendation(
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String time,
            @RequestParam(required = false) String exceptions) {
        LocalDate parsedDate = PredictionController.parseDate(date);
        LocalTime parsedTime = PredictionController.parseTime(time);
        Set<TrafficException> parsedExceptions = TrafficException.parse(exceptions);
        String id = jobs.submit("green-light recommendation", ctx -> {
            ctx.setProgress(10);
            RecommendationResponse result =
                    recommendationService.recommend(parsedDate, parsedTime, parsedExceptions);
            ctx.setProgress(100);
            return result;
        });
        return Map.of("jobId", id);
    }

    @PostMapping({"/api/simulation/apply-recommendation", "/api/sim/apply-recommendation"})
    public SimulationSnapshot applyRecommendation(@RequestBody ApplyRecommendationRequest request) {
        if (request == null || request.intersections() == null || request.intersections().isEmpty()) {
            throw new IllegalArgumentException("intersections list is required");
        }
        Map<String, RecommendedSignalStrategy.Timing> plan = new LinkedHashMap<>();
        for (IntersectionTiming timing : request.intersections()) {
            if (timing.intersectionId() == null || timing.intersectionId().isBlank()) {
                throw new IllegalArgumentException("intersectionId is required for every entry");
            }
            // Timing constructor validates green 10-90s and offset 0-300s.
            plan.put(timing.intersectionId().trim(), new RecommendedSignalStrategy.Timing(
                    timing.mainGreenSeconds(), timing.crossGreenSeconds(), timing.offsetSeconds()));
        }
        engine.applyRecommendedPlan(plan);
        return engine.getSnapshot();
    }

    public record ApplyRecommendationRequest(List<IntersectionTiming> intersections) {
    }

    public record IntersectionTiming(
            String intersectionId,
            double mainGreenSeconds,
            double crossGreenSeconds,
            double offsetSeconds) {
    }
}
