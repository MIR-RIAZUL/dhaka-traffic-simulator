package edu.uiu.aoop.traffic.web;

import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.persistence.MixCodec;
import edu.uiu.aoop.traffic.persistence.ScenarioConfig;
import edu.uiu.aoop.traffic.persistence.ScenarioConfigRepository;
import edu.uiu.aoop.traffic.scenario.ScenarioType;
import edu.uiu.aoop.traffic.simulation.SimulationEngine;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot;
import edu.uiu.aoop.traffic.strategy.DayType;
import edu.uiu.aoop.traffic.strategy.RecommendedSignalStrategy;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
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

/**
 * REST controller for saving, listing, loading, and deleting simulation
 * configurations in H2. Save/load is complete: strategy (incl. RECOMMENDED
 * plan), scenarios, spawn rate, traffic/driver mixes, chaos, traffic
 * profile, clock/day type, speed multiplier and seed all round-trip.
 * Invalid values are rejected with 400 before any state changes.
 */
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
        if (name.length() > 120) {
            throw new IllegalArgumentException("Config name must be at most 120 characters");
        }
        String strategy = (request != null && request.signalStrategy() != null)
                ? validateStrategy(request.signalStrategy())
                : current.strategyName();
        String scenarios = (request != null && request.scenarios() != null)
                ? formatScenarios(parseScenarios(request.scenarios()))
                : current.activeScenarios().stream().map(Enum::name).collect(Collectors.joining(","));
        double spawnRate = engine.getSpawnRate();
        if (request != null && request.spawnRate() != 0.0) {
            if (!Double.isFinite(request.spawnRate()) || request.spawnRate() < 0.0 || request.spawnRate() > 30.0) {
                throw new IllegalArgumentException("spawnRate must be between 0 and 30 vehicles/s");
            }
            spawnRate = request.spawnRate();
        }
        long seed = (request != null && request.randomSeed() != 0)
                ? request.randomSeed()
                : engine.getRandomSeed();
        // Traffic mix: store an explicit override only. Null means "per-arm
        // demand.json mix", so loading does not flatten arm-level variation
        // into a global average.
        String trafficMix = null;
        if (request != null && request.trafficMix() != null) {
            trafficMix = MixCodec.formatTrafficMix(MixCodec.parseTrafficMix(request.trafficMix()));
        } else if (engine.hasTrafficMixOverride()) {
            trafficMix = MixCodec.formatTrafficMix(engine.getTrafficMix());
        }
        String driverMix = (request != null && request.driverStyleMix() != null)
                ? MixCodec.formatDriverMix(MixCodec.parseDriverMix(request.driverStyleMix()))
                : MixCodec.formatDriverMix(engine.getDriverMix());
        int chaos = (request != null && request.chaosLevel() != null)
                ? validateChaos(request.chaosLevel())
                : engine.getChaosLevel();
        String profile = (request != null && request.trafficProfile() != null)
                ? parseProfile(request.trafficProfile()).name()
                : engine.getTrafficProfile().name();
        String dayType = (request != null && request.dayType() != null)
                ? parseDayType(request.dayType()).name()
                : engine.getDayType().name();
        double clockMinutes = (request != null && request.clockMinutesOfDay() != null)
                ? validateClock(request.clockMinutesOfDay())
                : engine.getClockMinutesOfDay();
        int speed = (request != null && request.speedMultiplier() != null)
                ? validateSpeed(request.speedMultiplier())
                : engine.getSpeedMultiplier();

        ScenarioConfig entity = new ScenarioConfig(
                name, strategy, scenarios, spawnRate, trafficMix, driverMix, seed);
        entity.setChaosLevel(chaos);
        entity.setTrafficProfile(profile);
        entity.setDayType(dayType);
        entity.setClockMinutesOfDay(clockMinutes);
        entity.setSpeedMultiplier(speed);
        if ("RECOMMENDED".equals(strategy)
                && engine.getSignalStrategy() instanceof RecommendedSignalStrategy recommended) {
            entity.setRecommendedPlan(MixCodec.formatRecommendedPlan(recommended.getTimings()));
        }
        return repository.save(entity);
    }

    @PostMapping("/{id}/load")
    public SimulationSnapshot load(@PathVariable Long id) {
        ScenarioConfig config = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Config not found"));

        // Validate everything before mutating the engine, so a bad stored
        // config cannot leave the simulation half-configured.
        String strategy = validateStrategy(config.getSignalStrategy());
        Set<ScenarioType> scenarios = parseScenarios(config.getScenarios());
        Map<edu.uiu.aoop.traffic.vehicle.VehicleType, Double> trafficMix =
                config.getTrafficMix() != null ? MixCodec.parseTrafficMix(config.getTrafficMix()) : null;
        Map<String, Double> driverMix =
                config.getDriverStyleMix() != null ? MixCodec.parseDriverMix(config.getDriverStyleMix()) : null;
        TrafficProfile profile = config.getTrafficProfile() != null
                ? parseProfile(config.getTrafficProfile())
                : TrafficProfile.RUSH_HOUR;
        DayType dayType = config.getDayType() != null ? parseDayType(config.getDayType()) : DayType.WEEKDAY;
        double clockMinutes = config.getClockMinutesOfDay() != null
                ? validateClock(config.getClockMinutesOfDay())
                : 9 * 60.0;
        int chaos = config.getChaosLevel() != null ? validateChaos(config.getChaosLevel()) : 60;
        int speed = config.getSpeedMultiplier() != null ? validateSpeed(config.getSpeedMultiplier()) : 1;
        if (!Double.isFinite(config.getSpawnRate()) || config.getSpawnRate() < 0.0 || config.getSpawnRate() > 30.0) {
            throw new IllegalArgumentException("Stored spawnRate is out of range: " + config.getSpawnRate());
        }
        Map<String, RecommendedSignalStrategy.Timing> plan = null;
        if ("RECOMMENDED".equals(strategy)) {
            if (config.getRecommendedPlan() == null) {
                throw new IllegalArgumentException(
                        "Config uses RECOMMENDED strategy but has no stored timing plan");
            }
            plan = MixCodec.parseRecommendedPlan(config.getRecommendedPlan());
        }

        engine.setTrafficProfile(profile);
        if (profile == TrafficProfile.TIME_OF_DAY) {
            int hour = (int) (clockMinutes / 60.0);
            int minute = (int) Math.round(clockMinutes - hour * 60.0) % 60;
            engine.setTimeOfDay(dayType, Math.min(23, hour), minute);
        } else if (config.getSpawnRate() > 0.0) {
            // For TIME_OF_DAY the spawn rate is derived from the clock each
            // tick, so a stored rate would be overwritten immediately.
            engine.setSpawnRate(config.getSpawnRate());
        }
        if (plan != null) {
            engine.applyRecommendedPlan(plan);
        } else {
            engine.setSignalStrategy(strategy);
        }
        engine.setTrafficMix(trafficMix);
        engine.setDriverMix(driverMix);
        engine.setChaosLevel(chaos);
        engine.setRandomSeed(config.getRandomSeed());
        engine.setScenarios(scenarios);
        engine.reset();
        engine.setSpeedMultiplier(speed);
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

    private static String validateStrategy(String strategy) {
        if (strategy == null || strategy.isBlank()) {
            throw new IllegalArgumentException("signalStrategy is required (FIXED, ADAPTIVE or RECOMMENDED)");
        }
        String normalized = strategy.trim().toUpperCase();
        if (!normalized.equals("FIXED") && !normalized.equals("ADAPTIVE") && !normalized.equals("RECOMMENDED")) {
            throw new IllegalArgumentException("Unknown signalStrategy '" + strategy + "'");
        }
        return normalized;
    }

    private static Set<ScenarioType> parseScenarios(String text) {
        Set<ScenarioType> parsed = EnumSet.noneOf(ScenarioType.class);
        if (text == null || text.isBlank()) {
            return parsed;
        }
        Arrays.stream(text.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .forEach(s -> {
                    try {
                        parsed.add(ScenarioType.valueOf(s.toUpperCase()));
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("Unknown scenario '" + s + "'");
                    }
                });
        return parsed;
    }

    private static String formatScenarios(Set<ScenarioType> scenarios) {
        return scenarios.stream().map(Enum::name).collect(Collectors.joining(","));
    }

    private static TrafficProfile parseProfile(String text) {
        try {
            return TrafficProfile.valueOf(text.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown trafficProfile '" + text + "'");
        }
    }

    private static DayType parseDayType(String text) {
        try {
            return DayType.valueOf(text.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown dayType '" + text + "' (WEEKDAY, FRIDAY or WEEKEND)");
        }
    }

    private static int validateChaos(int chaos) {
        if (chaos < 0 || chaos > 100) {
            throw new IllegalArgumentException("chaosLevel must be 0-100, got " + chaos);
        }
        return chaos;
    }

    private static int validateSpeed(int speed) {
        if (speed != 1 && speed != 2 && speed != 5) {
            throw new IllegalArgumentException("speedMultiplier must be 1, 2 or 5, got " + speed);
        }
        return speed;
    }

    private static double validateClock(double clockMinutes) {
        if (!Double.isFinite(clockMinutes) || clockMinutes < 0.0 || clockMinutes >= 1440.0) {
            throw new IllegalArgumentException("clockMinutesOfDay must be 0-1439, got " + clockMinutes);
        }
        return clockMinutes;
    }

    public record SaveConfigRequest(
            String name,
            String signalStrategy,
            String scenarios,
            double spawnRate,
            String trafficMix,
            String driverStyleMix,
            long randomSeed,
            Integer chaosLevel,
            String trafficProfile,
            String dayType,
            Double clockMinutesOfDay,
            Integer speedMultiplier) {

        /** Backward-compatible constructor for the original request shape. */
        public SaveConfigRequest(
                String name, String signalStrategy, String scenarios, double spawnRate,
                String trafficMix, String driverStyleMix, long randomSeed) {
            this(name, signalStrategy, scenarios, spawnRate, trafficMix, driverStyleMix,
                    randomSeed, null, null, null, null, null);
        }
    }
}
