package edu.uiu.aoop.traffic.web;

import edu.uiu.aoop.traffic.persistence.ScenarioConfig;
import edu.uiu.aoop.traffic.persistence.ScenarioConfigRepository;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** REST controller for saving, listing, loading, and deleting simulation configurations in H2. */
@RestController
@RequestMapping("/api/configs")
public class ConfigController {

    private final ScenarioConfigRepository repository;
    private final SimulationEngine engine;

    public ConfigController(ScenarioConfigRepository repository, SimulationEngine engine) {
        this.repository = repository;
        this.engine = engine;
    }

    @GetMapping
    public List<ScenarioConfig> list() {
        return repository.findAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ScenarioConfig save(@RequestBody(required = false) SaveConfigRequest request) {
        SimulationSnapshot current = engine.getSnapshot();
        String name = (request != null && request.name() != null && !request.name().isBlank())
                ? request.name().trim()
                : "Config " + System.currentTimeMillis();
        String strategy = (request != null && request.signalStrategy() != null)
                ? request.signalStrategy()
                : current.strategyName();
        String scenarios = (request != null && request.scenarios() != null)
                ? request.scenarios()
                : current.activeScenarios().stream().map(Enum::name).collect(Collectors.joining(","));
        double spawnRate = (request != null && request.spawnRate() > 0)
                ? request.spawnRate()
                : engine.getSpawnRate();
        long seed = (request != null && request.randomSeed() != 0)
                ? request.randomSeed()
                : engine.getRandomSeed();
        String trafficMix = (request != null && request.trafficMix() != null)
                ? request.trafficMix()
                : "MOTORBIKE:27,RICKSHAW:22,CAR:20,CNG:13,BUS:3,AMBULANCE:1";
        String driverMix = (request != null && request.driverStyleMix() != null)
                ? request.driverStyleMix()
                : "AGGRESSIVE:35,RULE_FOLLOWING:40,CAUTIOUS:25";

        ScenarioConfig entity = new ScenarioConfig(
                name, strategy, scenarios, spawnRate, trafficMix, driverMix, seed);
        return repository.save(entity);
    }

    @PostMapping("/{id}/load")
    public SimulationSnapshot load(@PathVariable Long id) {
        ScenarioConfig config = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Config not found"));

        engine.setSignalStrategy(config.getSignalStrategy());
        engine.setSpawnRate(config.getSpawnRate());
        engine.setRandomSeed(config.getRandomSeed());

        Set<ScenarioType> parsed = EnumSet.noneOf(ScenarioType.class);
        if (config.getScenarios() != null && !config.getScenarios().isBlank()) {
            Arrays.stream(config.getScenarios().split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .forEach(s -> {
                        try {
                            parsed.add(ScenarioType.valueOf(s));
                        } catch (IllegalArgumentException ignored) {
                        }
                    });
        }
        engine.setScenarios(parsed);
        engine.reset();
        return engine.getSnapshot();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        if (!repository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Config not found");
        }
        repository.deleteById(id);
    }

    public record SaveConfigRequest(
            String name,
            String signalStrategy,
            String scenarios,
            double spawnRate,
            String trafficMix,
            String driverStyleMix,
            long randomSeed) {
    }
}
