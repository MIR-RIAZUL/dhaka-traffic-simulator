package edu.uiu.aoop.traffic.factory;

import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.scenario.ScenarioModifiers;
import edu.uiu.aoop.traffic.strategy.AggressiveDriverStrategy;
import edu.uiu.aoop.traffic.strategy.CautiousDriverStrategy;
import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import edu.uiu.aoop.traffic.strategy.RuleFollowingDriverStrategy;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Spawns vehicles at corridor entry points using Dhaka research traffic mix weights and active scenario modifiers. */
public final class VehicleSpawner {

    // Relative weights from docs/research/dhaka-corridor-data.md:
    // Motorbike 27%, Rickshaw 22%, Car 20%, CNG 13%, Bus 3%, Ambulance/Other 1%.
    private static final double WEIGHT_MOTORBIKE = 27.0;
    private static final double WEIGHT_RICKSHAW = 22.0;
    private static final double WEIGHT_CAR = 20.0;
    private static final double WEIGHT_CNG = 13.0;
    private static final double WEIGHT_BUS = 3.0;
    private static final double WEIGHT_AMBULANCE = 1.0;

    private final RoadNetwork network;
    private final VehicleFactory factory = new VehicleFactory();
    private final AtomicInteger sequence = new AtomicInteger(1);
    private final List<List<String>> throughRoutes;
    private final List<List<String>> crossTurnRoutes;

    private double spawnRatePerSecond;
    private double accumulator;

    public VehicleSpawner(RoadNetwork network, TrafficProfile profile) {
        this.network = network;
        this.spawnRatePerSecond = profile.getSpawnsPerSecond();
        this.throughRoutes = buildThroughRoutes(network);
        this.crossTurnRoutes = buildCrossTurnRoutes(network);
    }

    public List<Vehicle> trySpawn(
            double dt,
            Random random,
            int currentVehicleCount,
            int maxVehicles,
            ScenarioModifiers modifiers) {
        if (currentVehicleCount >= maxVehicles) {
            return List.of();
        }
        accumulator += spawnRatePerSecond * modifiers.getSpawnRateMultiplier() * dt;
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
        List<String> route = pickRoute(random, modifiers.getClosedRoadIds());
        if (route.isEmpty()) {
            return null;
        }
        Road firstRoad = network.getRoad(route.get(0)).orElse(null);
        if (firstRoad == null) {
            return null;
        }
        VehicleType type = pickVehicleType(random, modifiers);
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
        String id = "AMB-" + sequence.getAndIncrement();
        return factory.create(id, VehicleType.AMBULANCE, new AggressiveDriverStrategy(), route, lane);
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
        this.spawnRatePerSecond = Math.max(0.1, spawnRatePerSecond);
    }

    public void reset() {
        accumulator = 0.0;
        sequence.set(1);
    }

    private VehicleType pickVehicleType(Random random, ScenarioModifiers modifiers) {
        double wMoto = WEIGHT_MOTORBIKE * modifiers.getMotorbikeWeightFactor();
        double wRick = WEIGHT_RICKSHAW * modifiers.getRickshawWeightFactor();
        double wCar = WEIGHT_CAR * modifiers.getCarWeightFactor();
        double wCng = WEIGHT_CNG;
        double wBus = WEIGHT_BUS * modifiers.getBusWeightFactor();
        double wAmb = WEIGHT_AMBULANCE;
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
        double roll = random.nextDouble();
        if (roll < 0.35) {
            return new AggressiveDriverStrategy();
        }
        if (roll < 0.75) {
            return new RuleFollowingDriverStrategy();
        }
        return new CautiousDriverStrategy();
    }

    private List<String> pickRoute(Random random, Set<String> closedRoads) {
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
        if (!throughRoutes.isEmpty()) {
            return throughRoutes.get(random.nextInt(throughRoutes.size()));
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
