package edu.uiu.aoop.traffic.factory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.scenario.ScenarioModifiers;
import edu.uiu.aoop.traffic.strategy.AggressiveDriverStrategy;
import edu.uiu.aoop.traffic.strategy.CautiousDriverStrategy;
import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import edu.uiu.aoop.traffic.strategy.RuleFollowingDriverStrategy;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Spawns vehicles at corridor entry points using per-arm hourly demand and vehicle mix
 * from profiles/demand.json (docs/research/demand-data.md) and active scenario modifiers.
 */
public final class VehicleSpawner {

    private static final Logger log = LoggerFactory.getLogger(VehicleSpawner.class);

    /** Default driver-style mix (percent), matching the historical 35/40/25 split. */
    public static final Map<String, Double> DEFAULT_DRIVER_MIX =
            Map.of("AGGRESSIVE", 35.0, "RULE_FOLLOWING", 40.0, "CAUTIOUS", 25.0);

    private record EntryArmDemand(
            String roadId,
            double peakVehiclesPerHour,
            Map<VehicleType, Double> mixWeights) {}

    private final RoadNetwork network;
    private final VehicleFactory factory = new VehicleFactory();
    private final AtomicInteger sequence = new AtomicInteger(1);
    private final List<List<String>> throughRoutes;
    private final List<List<String>> crossTurnRoutes;
    private final Map<String, List<List<String>>> routesByEntryRoad = new LinkedHashMap<>();
    private final List<EntryArmDemand> entryArms = new ArrayList<>();
    private final double baselineTotalPerSec;

    private double spawnRatePerSecond;
    private double accumulator;
    private boolean nightPreDawnMode;
    // User/config overrides. Null = use per-arm demand.json mix / default driver
    // mix, which preserves the original deterministic behaviour bit-for-bit.
    private Map<VehicleType, Double> trafficMixOverride;
    private Map<String, Double> driverMixOverride;

    public VehicleSpawner(RoadNetwork network, TrafficProfile profile) {
        this.network = network;
        this.throughRoutes = buildThroughRoutes(network);
        this.crossTurnRoutes = buildCrossTurnRoutes(network);
        indexRoutesByEntry();
        loadDemandProfile();
        double sumPerSec = entryArms.stream().mapToDouble(a -> a.peakVehiclesPerHour() / 3600.0).sum();
        this.baselineTotalPerSec = sumPerSec > 0.0 ? sumPerSec : profile.getSpawnsPerSecond();
        this.spawnRatePerSecond = profile.getSpawnsPerSecond();
    }

    private void indexRoutesByEntry() {
        for (List<String> r : throughRoutes) {
            if (!r.isEmpty()) {
                routesByEntryRoad.computeIfAbsent(r.get(0), k -> new ArrayList<>()).add(r);
            }
        }
        for (List<String> r : crossTurnRoutes) {
            if (!r.isEmpty()) {
                routesByEntryRoad.computeIfAbsent(r.get(0), k -> new ArrayList<>()).add(r);
            }
        }
    }

    private void loadDemandProfile() {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("profiles/demand.json")) {
            if (is == null) {
                return;
            }
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(is);
            for (JsonNode node : root.path("entryArms")) {
                String roadId = node.path("roadId").asText();
                double vph = node.path("peakVehiclesPerHour").asDouble(1200.0);
                Map<VehicleType, Double> mix = new EnumMap<>(VehicleType.class);
                JsonNode mixNode = node.path("mix");
                for (VehicleType vt : VehicleType.values()) {
                    mix.put(vt, mixNode.path(vt.name()).asDouble(1.0));
                }
                if (routesByEntryRoad.containsKey(roadId)) {
                    entryArms.add(new EntryArmDemand(roadId, vph, mix));
                }
            }
        } catch (Exception e) {
            // Fall back to uniform route picking if demand.json cannot be read,
            // but never silently: a broken demand file changes realism.
            log.warn("Could not load profiles/demand.json; falling back to uniform route picking", e);
        }
    }

    public double getBaselineTotalPerSec() {
        return baselineTotalPerSec;
    }

    public List<Vehicle> trySpawn(
            double dt,
            Random random,
            int currentVehicleCount,
            int maxVehicles,
            ScenarioModifiers modifiers) {
        if (spawnRatePerSecond <= 0.0) {
            return List.of();
        }
        // Demand is not discarded at the vehicle cap: it accumulates
        // (bounded, so a long jam cannot create an unbounded burst).
        accumulator = Math.min(100.0,
                accumulator + spawnRatePerSecond * modifiers.getSpawnRateMultiplier() * dt);
        if (currentVehicleCount >= maxVehicles) {
            return List.of();
        }
        List<Vehicle> spawned = new ArrayList<>();
        while (accumulator >= 1.0 && currentVehicleCount + spawned.size() < maxVehicles) {
            accumulator -= 1.0;
            Vehicle vehicle = spawnOne(random, modifiers);
            if (vehicle != null) {
                spawned.add(vehicle);
            }
        }
        return spawned;
    }

    public Vehicle spawnOne(Random random, ScenarioModifiers modifiers) {
        EntryArmDemand arm = pickEntryArm(random, modifiers.getClosedRoadIds());
        List<String> route = arm != null
                ? pickRouteForArm(arm.roadId(), random, modifiers.getClosedRoadIds())
                : pickFallbackRoute(random, modifiers.getClosedRoadIds());
        if (route.isEmpty()) {
            return null;
        }
        Road firstRoad = network.getRoad(route.get(0)).orElse(null);
        if (firstRoad == null) {
            return null;
        }
        VehicleType type = pickVehicleType(arm, random, modifiers);
        DriverStyleStrategy style = pickDriverStyle(type, random);
        int lane = random.nextInt(Math.max(1, firstRoad.getLanes()));
        String id = "V" + sequence.getAndIncrement();
        return factory.create(id, type, style, route, lane);
    }

    public Vehicle spawnAmbulance(Random random) {
        List<String> route = throughRoutes.isEmpty() ? List.of() : throughRoutes.get(0);
        if (route.isEmpty()) {
            return null;
        }
        Road firstRoad = network.getRoad(route.get(0)).orElse(null);
        int lane = firstRoad != null ? Math.max(0, firstRoad.getLanes() - 1) : 0;
        return spawnAmbulanceOnLane(lane);
    }

    /** Creates an ambulance on a specific entry lane (engine checks clearance per lane). */
    public Vehicle spawnAmbulanceOnLane(int lane) {
        List<String> route = throughRoutes.isEmpty() ? List.of() : throughRoutes.get(0);
        if (route.isEmpty()) {
            return null;
        }
        String id = "AMB-" + sequence.getAndIncrement();
        return factory.create(id, VehicleType.AMBULANCE, new AggressiveDriverStrategy(), route, Math.max(0, lane));
    }

    /** Through routes a dispatched ambulance can enter on (clearest entry first is engine's choice). */
    public List<List<String>> ambulanceRoutes() {
        return throughRoutes;
    }

    /** Creates an ambulance on a specific route/lane (engine checks clearance). */
    public Vehicle spawnAmbulanceOnRoute(List<String> route, int lane) {
        if (route == null || route.isEmpty()) {
            return null;
        }
        String id = "AMB-" + sequence.getAndIncrement();
        return factory.create(id, VehicleType.AMBULANCE, new AggressiveDriverStrategy(), route, Math.max(0, lane));
    }

    /** Entry road id used by dispatched ambulances, or null if no through route exists. */
    public String ambulanceEntryRoadId() {
        return throughRoutes.isEmpty() || throughRoutes.get(0).isEmpty() ? null : throughRoutes.get(0).get(0);
    }

    public Vehicle spawnBusOnRoad(String roadId, List<String> route) {
        Road road = network.getRoad(roadId).orElse(null);
        if (road == null) {
            return null;
        }
        String id = "BUS-STALL-" + sequence.getAndIncrement();
        return factory.create(id, VehicleType.BUS, new RuleFollowingDriverStrategy(), route, 0);
    }

    public Vehicle spawnSpecificVehicleOnRoad(String roadId, List<String> route, int lane, double posAlongRoad) {
        Road road = network.getRoad(roadId).orElse(null);
        if (road == null) {
            return null;
        }
        String id = "V-" + sequence.getAndIncrement();
        Vehicle v = factory.create(id, VehicleType.CAR, new RuleFollowingDriverStrategy(), route, lane);
        v.setPositionAlongRoad(posAlongRoad);
        return v;
    }

    public double getSpawnRatePerSecond() {
        return spawnRatePerSecond;
    }

    public void setSpawnRatePerSecond(double spawnRatePerSecond) {
        this.spawnRatePerSecond = Math.max(0.0, spawnRatePerSecond);
    }

    /** ASSUMPTION: Pre-dawn (00:00-05:59) arterial rickshaw share is 0.15x daytime share. */
    public void setNightPreDawnMode(boolean nightPreDawnMode) {
        this.nightPreDawnMode = nightPreDawnMode;
    }

    public void reset() {
        accumulator = 0.0;
        sequence.set(1);
        // Mix overrides intentionally survive reset: config load applies them
        // and then resets, and they must still be in force afterwards.
    }

    /**
     * Sets a global traffic-mix override (weights per vehicle type), replacing
     * the per-arm demand.json mix until cleared with {@code null}. Weights are
     * relative; they need not sum to 100.
     */
    public void setTrafficMixOverride(Map<VehicleType, Double> mix) {
        this.trafficMixOverride = (mix == null || mix.isEmpty()) ? null : Map.copyOf(mix);
    }

    public Map<VehicleType, Double> getTrafficMixOverride() {
        return trafficMixOverride;
    }

    /**
     * Effective traffic mix for reporting/config save: the override if set,
     * otherwise the demand-weighted average of the per-arm demand.json mixes.
     */
    public Map<VehicleType, Double> getEffectiveTrafficMix() {
        if (trafficMixOverride != null) {
            return trafficMixOverride;
        }
        Map<VehicleType, Double> weighted = new EnumMap<>(VehicleType.class);
        double totalVph = 0.0;
        for (EntryArmDemand arm : entryArms) {
            totalVph += arm.peakVehiclesPerHour();
            for (VehicleType type : VehicleType.values()) {
                weighted.merge(type,
                        arm.mixWeights().getOrDefault(type, 0.0) * arm.peakVehiclesPerHour(),
                        Double::sum);
            }
        }
        if (totalVph <= 0.0) {
            return Map.of(VehicleType.MOTORBIKE, 27.0, VehicleType.RICKSHAW, 22.0,
                    VehicleType.CAR, 20.0, VehicleType.CNG, 13.0, VehicleType.BUS, 3.0,
                    VehicleType.AMBULANCE, 1.0);
        }
        double total = totalVph;
        weighted.replaceAll((type, value) -> Math.round(value / total * 10.0) / 10.0);
        return weighted;
    }

    /** Sets driver-style mix weights (AGGRESSIVE/RULE_FOLLOWING/CAUTIOUS); null restores defaults. */
    public void setDriverMixOverride(Map<String, Double> mix) {
        this.driverMixOverride = (mix == null || mix.isEmpty()) ? null : Map.copyOf(mix);
    }

    public Map<String, Double> getEffectiveDriverMix() {
        return driverMixOverride != null ? driverMixOverride : DEFAULT_DRIVER_MIX;
    }

    private EntryArmDemand pickEntryArm(Random random, Set<String> closedRoads) {
        if (entryArms.isEmpty()) {
            return null;
        }
        double totalW = 0.0;
        List<EntryArmDemand> openArms = new ArrayList<>();
        for (EntryArmDemand arm : entryArms) {
            if (!closedRoads.contains(arm.roadId()) && !pickOpenRoutes(arm.roadId(), closedRoads).isEmpty()) {
                openArms.add(arm);
                totalW += arm.peakVehiclesPerHour();
            }
        }
        if (openArms.isEmpty() || totalW <= 0.0) {
            return null;
        }
        double roll = random.nextDouble() * totalW;
        for (EntryArmDemand arm : openArms) {
            roll -= arm.peakVehiclesPerHour();
            if (roll <= 0.0) {
                return arm;
            }
        }
        return openArms.get(openArms.size() - 1);
    }

    private List<List<String>> pickOpenRoutes(String entryRoadId, Set<String> closedRoads) {
        List<List<String>> all = routesByEntryRoad.getOrDefault(entryRoadId, List.of());
        List<List<String>> open = new ArrayList<>();
        for (List<String> r : all) {
            if (r.stream().noneMatch(closedRoads::contains)) {
                open.add(r);
            }
        }
        return open;
    }

    private List<String> pickRouteForArm(String entryRoadId, Random random, Set<String> closedRoads) {
        List<List<String>> open = pickOpenRoutes(entryRoadId, closedRoads);
        if (open.isEmpty()) {
            return List.of();
        }
        return open.get(random.nextInt(open.size()));
    }

    private VehicleType pickVehicleType(EntryArmDemand arm, Random random, ScenarioModifiers modifiers) {
        // Config override replaces the per-arm mix (scenario factors still
        // apply). A type missing from an explicit mix means weight 0, not
        // the default: CAR:100 must spawn only cars.
        Map<VehicleType, Double> mix = trafficMixOverride != null
                ? trafficMixOverride
                : (arm != null ? arm.mixWeights() : null);
        double wMoto = (mix != null ? Math.max(0.0, mix.getOrDefault(VehicleType.MOTORBIKE, 0.0)) : 27.0) * modifiers.getMotorbikeWeightFactor();
        double wRick = (mix != null ? Math.max(0.0, mix.getOrDefault(VehicleType.RICKSHAW, 0.0)) : 22.0)
                * modifiers.getRickshawWeightFactor()
                * (nightPreDawnMode ? 0.15 : 1.0);
        double wCar = (mix != null ? Math.max(0.0, mix.getOrDefault(VehicleType.CAR, 0.0)) : 20.0) * modifiers.getCarWeightFactor();
        double wCng = mix != null ? Math.max(0.0, mix.getOrDefault(VehicleType.CNG, 0.0)) : 13.0;
        double wBus = (mix != null ? Math.max(0.0, mix.getOrDefault(VehicleType.BUS, 0.0)) : 3.0) * modifiers.getBusWeightFactor();
        double wAmb = mix != null ? Math.max(0.0, mix.getOrDefault(VehicleType.AMBULANCE, 0.0)) : 1.0;
        double total = wMoto + wRick + wCar + wCng + wBus + wAmb;
        if (total <= 0) {
            return VehicleType.CAR;
        }
        double roll = random.nextDouble() * total;
        if ((roll -= wMoto) < 0) return VehicleType.MOTORBIKE;
        if ((roll -= wRick) < 0) return VehicleType.RICKSHAW;
        if ((roll -= wCar) < 0) return VehicleType.CAR;
        if ((roll -= wCng) < 0) return VehicleType.CNG;
        if ((roll -= wBus) < 0) return VehicleType.BUS;
        return VehicleType.AMBULANCE;
    }

    private DriverStyleStrategy pickDriverStyle(VehicleType type, Random random) {
        if (type == VehicleType.AMBULANCE) {
            return new AggressiveDriverStrategy();
        }
        // Single roll against cumulative weights. With the default 35/40/25 mix
        // the thresholds are exactly 0.35 / 0.75 as before, so seeded runs are
        // unchanged when no override is set.
        Map<String, Double> mix = getEffectiveDriverMix();
        double aggressive = Math.max(0.0, mix.getOrDefault("AGGRESSIVE", 0.0));
        double ruleFollowing = Math.max(0.0, mix.getOrDefault("RULE_FOLLOWING", 0.0));
        double cautious = Math.max(0.0, mix.getOrDefault("CAUTIOUS", 0.0));
        double total = aggressive + ruleFollowing + cautious;
        if (total <= 0.0) {
            return new RuleFollowingDriverStrategy();
        }
        double roll = random.nextDouble() * total;
        if (roll < aggressive) {
            return new AggressiveDriverStrategy();
        }
        if (roll < aggressive + ruleFollowing) {
            return new RuleFollowingDriverStrategy();
        }
        return new CautiousDriverStrategy();
    }

    private List<String> pickFallbackRoute(Random random, Set<String> closedRoads) {
        List<List<String>> openThrough = throughRoutes.stream()
                .filter(r -> r.stream().noneMatch(closedRoads::contains))
                .toList();
        List<List<String>> openCross = crossTurnRoutes.stream()
                .filter(r -> r.stream().noneMatch(closedRoads::contains))
                .toList();
        if (!openThrough.isEmpty() && (openCross.isEmpty() || random.nextDouble() < 0.68)) {
            return openThrough.get(random.nextInt(openThrough.size()));
        }
        if (!openCross.isEmpty()) {
            return openCross.get(random.nextInt(openCross.size()));
        }
        return List.of();
    }

    private static List<List<String>> buildThroughRoutes(RoadNetwork network) {
        List<List<String>> routes = new ArrayList<>();
        addIfValid(network, routes, List.of("R_MAIN_SB_0", "R_MAIN_SB_1", "R_MAIN_SB_2", "R_MAIN_SB_3", "R_MAIN_SB_4"));
        addIfValid(network, routes, List.of("R_MAIN_NB_4", "R_MAIN_NB_3", "R_MAIN_NB_2", "R_MAIN_NB_1", "R_MAIN_NB_0"));
        return routes;
    }

    private static List<List<String>> buildCrossTurnRoutes(RoadNetwork network) {
        List<List<String>> routes = new ArrayList<>();
        addIfValid(network, routes, List.of("R_FG_W_IN", "R_MAIN_SB_1", "R_MAIN_SB_2", "R_BM_E_OUT"));
        addIfValid(network, routes, List.of("R_FG_SW_IN", "R_MAIN_SB_1", "R_KB_E_OUT"));
        addIfValid(network, routes, List.of("R_KB_W_IN", "R_MAIN_SB_2", "R_MAIN_SB_3", "R_SB_E_OUT"));
        addIfValid(network, routes, List.of("R_KB_E_IN", "R_MAIN_NB_1", "R_MAIN_NB_0"));
        addIfValid(network, routes, List.of("R_BM_E_IN", "R_MAIN_NB_2", "R_KB_W_OUT"));
        addIfValid(network, routes, List.of("R_BM_W_IN", "R_MAIN_SB_3", "R_MAIN_SB_4"));
        addIfValid(network, routes, List.of("R_SB_W_IN", "R_MAIN_NB_3", "R_MAIN_NB_2", "R_MAIN_NB_1", "R_FG_W_OUT"));
        addIfValid(network, routes, List.of("R_SB_E_IN", "R_MAIN_NB_3", "R_BM_W_OUT"));
        addIfValid(network, routes, List.of("R_MAIN_SB_0", "R_MAIN_SB_1", "R_KB_W_OUT"));
        addIfValid(network, routes, List.of("R_MAIN_NB_4", "R_MAIN_NB_3", "R_BM_E_OUT"));
        return routes;
    }

    private static void addIfValid(RoadNetwork network, List<List<String>> target, List<String> roadIds) {
        for (String roadId : roadIds) {
            if (network.getRoad(roadId).isEmpty()) {
                return;
            }
        }
        target.add(roadIds);
    }
}
