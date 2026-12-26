package edu.uiu.aoop.traffic.web;

import edu.uiu.aoop.traffic.jobs.SimulationJobService;
import edu.uiu.aoop.traffic.jobs.SimulationJobService.JobView;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationComparator;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.web.SimulationController.CompareRequest;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Async job API for heavy work: POST returns a job id immediately, poll
 * GET /api/jobs/{id} for status/progress/result, DELETE cancels. The older
 * synchronous endpoints still work (they submit to the same pool and wait).
 */
@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final SimulationJobService jobs;
    private final SimulationComparator comparator;
    private final SimulationEngine engine;

    public JobController(
            SimulationJobService jobs, SimulationComparator comparator, SimulationEngine engine) {
        this.jobs = jobs;
        this.comparator = comparator;
        this.engine = engine;
    }

    @PostMapping("/compare")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> submitCompare(@RequestBody(required = false) CompareRequest request) {
        String strategyA = (request != null && request.strategyA() != null) ? request.strategyA() : "FIXED";
        String strategyB = (request != null && request.strategyB() != null) ? request.strategyB() : "ADAPTIVE";
        validateStrategy(strategyA);
        validateStrategy(strategyB);
        Set<ScenarioType> scenariosA = (request != null && request.scenariosA() != null)
                ? request.scenariosA() : engine.getActiveScenarios();
        Set<ScenarioType> scenariosB = (request != null && request.scenariosB() != null)
                ? request.scenariosB() : engine.getActiveScenarios();
        double duration = 120.0;
        if (request != null && request.durationSeconds() != 0.0) {
            if (!Double.isFinite(request.durationSeconds())
                    || request.durationSeconds() < 10.0 || request.durationSeconds() > 300.0) {
                throw new IllegalArgumentException("durationSeconds must be between 10 and 300");
            }
            duration = request.durationSeconds();
        }
        long seed = (request != null && request.seed() != 0) ? request.seed() : 42L;
        double effectiveDuration = duration;
        String id = jobs.submit("what-if compare", ctx -> {
            ctx.setProgress(10);
            var result = comparator.compare(
                    strategyA + " Signals", strategyA, scenariosA,
                    strategyB + " Signals", strategyB, scenariosB,
                    effectiveDuration, seed,
                    new SimulationComparator.LiveSettings(engine.getChaosLevel(),
                            engine.hasTrafficMixOverride() ? engine.getTrafficMix() : null));
            ctx.setProgress(100);
            return result;
        });
        return Map.of("jobId", id);
    }

    @PostMapping("/run24h")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> submitRun24h(
            @RequestParam(defaultValue = "WEEKDAY") DayType dayType,
            @RequestParam(defaultValue = "FIXED") String strategy,
            @RequestParam(defaultValue = "42") long seed) {
        validateStrategy(strategy);
        Set<ScenarioType> scenarios = engine.getActiveScenarios();
        String id = jobs.submit("24h sweep",
                ctx -> comparator.run24HourSweep(dayType, strategy, scenarios, seed));
        return Map.of("jobId", id);
    }

    @GetMapping("/{id}")
    public JobView get(@PathVariable String id) {
        JobView view = jobs.get(id);
        if (view == null) {
            throw new NoSuchElementException("Job not found: " + id);
        }
        return view;
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> cancel(@PathVariable String id) {
        if (jobs.get(id) == null) {
            throw new NoSuchElementException("Job not found: " + id);
        }
        boolean cancelled = jobs.cancel(id);
        return Map.of("jobId", id, "cancelled", cancelled, "status", jobs.get(id).status().name());
    }

    private static void validateStrategy(String strategy) {
        if (strategy == null
                || (!strategy.equalsIgnoreCase("FIXED") && !strategy.equalsIgnoreCase("ADAPTIVE"))) {
            throw new IllegalArgumentException(
                    "Strategy must be FIXED or ADAPTIVE for comparison, got '" + strategy + "'");
        }
    }
}
