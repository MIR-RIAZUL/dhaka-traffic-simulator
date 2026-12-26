package edu.uiu.aoop.traffic.web;

import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.jobs.SimulationJobService;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationComparator;
import edu.uiu.aoop.traffic.simulation.SimulationComparator.ComparisonResult;
import edu.uiu.aoop.traffic.simulation.SimulationComparator.DailySweepResult;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot.VehicleSnapshot;
import edu.uiu.aoop.traffic.strategy.DayType;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for simulation playback, scenario toggles, ambulance dispatch, and what-if comparisons. */
@RestController
@RequestMapping("/api/sim")
public class SimulationController {

    private final SimulationEngine engine;
    private final SimulationComparator comparator;
    private final SimulationJobService jobs;

    public SimulationController(
            SimulationEngine engine, SimulationComparator comparator, SimulationJobService jobs) {
        this.engine = engine;
        this.comparator = comparator;
        this.jobs = jobs;
    }

    @PostMapping("/start")
    public SimulationSnapshot start() {
        engine.start();
        return engine.getSnapshot();
    }

    @PostMapping("/pause")
    public SimulationSnapshot pause() {
        engine.pause();
        return engine.getSnapshot();
    }

    @PostMapping("/reset")
    public SimulationSnapshot reset() {
        engine.reset();
        return engine.getSnapshot();
    }

    @PostMapping("/speed")
    public SimulationSnapshot speed(@RequestParam(defaultValue = "1") int multiplier) {
        engine.setSpeedMultiplier(multiplier);
        return engine.getSnapshot();
    }

    @PostMapping("/strategy")
    public SimulationSnapshot strategy(@RequestParam(defaultValue = "FIXED") String type) {
        engine.setSignalStrategy(type);
        return engine.getSnapshot();
    }

    @PostMapping("/profile")
    public SimulationSnapshot profile(@RequestParam(defaultValue = "RUSH_HOUR") TrafficProfile profile) {
        engine.setTrafficProfile(profile);
        return engine.getSnapshot();
    }

    @PostMapping("/clock")
    public SimulationSnapshot clock(
            @RequestParam(defaultValue = "WEEKDAY") DayType dayType,
            @RequestParam(defaultValue = "9") int hour,
            @RequestParam(defaultValue = "0") int minute) {
        engine.setTimeOfDay(dayType, hour, minute);
        return engine.getSnapshot();
    }

    @PostMapping("/run24h")
    public DailySweepResult run24h(
            @RequestParam(defaultValue = "WEEKDAY") DayType dayType,
            @RequestParam(defaultValue = "FIXED") String strategy,
            @RequestParam(defaultValue = "42") long seed) {
        validateComparableStrategy(strategy);
        Set<ScenarioType> scenarios = engine.getActiveScenarios();
        // Heavy headless work runs on the worker pool, not the HTTP thread;
        // the synchronous response shape is unchanged for the frontend.
        return jobs.submitAndWait("24h sweep",
                ctx -> comparator.run24HourSweep(dayType, strategy, scenarios, seed), 900);
    }

    @PostMapping("/chaos")
    public SimulationSnapshot chaos(@RequestParam(defaultValue = "60") int level) {
        engine.setChaosLevel(level);
        return engine.getSnapshot();
    }

    @PostMapping("/scenarios/toggle")
    public SimulationSnapshot toggleScenario(@RequestParam ScenarioType type) {
        engine.toggleScenario(type);
        return engine.getSnapshot();
    }

    @GetMapping("/scenarios")
    public Set<ScenarioType> activeScenarios() {
        return engine.getActiveScenarios();
    }

    @PostMapping("/ambulance")
    public ResponseEntity<Map<String, Object>> spawnAmbulance() {
        var dispatch = engine.spawnAmbulance();
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("status", dispatch.status());
        body.put("message", dispatch.message());
        body.put("ambulance", dispatch.ambulance());
        // Queued is a success (202): the engine auto-retries until an entry
        // lane clears, so the user never sees a raw 409 conflict.
        return ResponseEntity.status("DISPATCHED".equals(dispatch.status())
                ? HttpStatus.OK : HttpStatus.ACCEPTED).body(body);
    }

    @PostMapping("/start-empty")
    public SimulationSnapshot setStartEmpty(@RequestParam boolean enabled) {
        engine.setStartEmpty(enabled);
        return engine.getSnapshot();
    }

    @GetMapping("/warm-start/status")
    public Map<String, Object> getWarmStartStatus() {
        return Map.of(
                "warmingUp", engine.isWarmingUp(),
                "progress", engine.getWarmStartProgress(),
                "startEmpty", engine.isStartEmpty());
    }

    @PostMapping("/compare")
    public ComparisonResult compare(@RequestBody(required = false) CompareRequest request) {
        String strategyA = (request != null && request.strategyA() != null) ? request.strategyA() : "FIXED";
        String strategyB = (request != null && request.strategyB() != null) ? request.strategyB() : "ADAPTIVE";
        Set<ScenarioType> scenariosA = (request != null && request.scenariosA() != null)
                ? request.scenariosA()
                : engine.getActiveScenarios();
        Set<ScenarioType> scenariosB = (request != null && request.scenariosB() != null)
                ? request.scenariosB()
                : engine.getActiveScenarios();
        validateComparableStrategy(strategyA);
        validateComparableStrategy(strategyB);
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
        return jobs.submitAndWait("what-if compare",
                ctx -> comparator.compare(
                        strategyA + " Signals", strategyA, scenariosA,
                        strategyB + " Signals", strategyB, scenariosB,
                        effectiveDuration, seed,
                        new SimulationComparator.LiveSettings(engine.getChaosLevel(),
                                engine.hasTrafficMixOverride() ? engine.getTrafficMix() : null)),
                600);
    }

    private static void validateComparableStrategy(String strategy) {
        if (strategy == null
                || (!strategy.equalsIgnoreCase("FIXED") && !strategy.equalsIgnoreCase("ADAPTIVE"))) {
            throw new IllegalArgumentException(
                    "Strategy must be FIXED or ADAPTIVE for comparison, got '" + strategy + "'");
        }
    }

    @GetMapping("/state")
    public SimulationSnapshot state() {
        return engine.getSnapshot();
    }

    public record CompareRequest(
            String strategyA,
            String strategyB,
            Set<ScenarioType> scenariosA,
            Set<ScenarioType> scenariosB,
            double durationSeconds,
            long seed) {
    }
}
