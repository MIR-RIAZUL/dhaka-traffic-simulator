package edu.uiu.aoop.traffic.factory;

import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.strategy.AggressiveDriverStrategy;
import edu.uiu.aoop.traffic.strategy.CautiousDriverStrategy;
import edu.uiu.aoop.traffic.strategy.DriverStyleStrategy;
import edu.uiu.aoop.traffic.strategy.RuleFollowingDriverStrategy;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import edu.uiu.aoop.traffic.vehicle.VehicleType;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

/** Spawns vehicles at corridor entry points using Dhaka research traffic mix weights and realistic routes. */
public final class VehicleSpawner {

    // Relative weights from docs/research/dhaka-corridor-data.md:
    // Motorbike 27%, Rickshaw 22%, Car 20%, CNG 13%, Bus 3%, Ambulance/Other 1% (normalized over 86 total weight).
    private static final int WEIGHT_MOTORBIKE = 27;
    private static final int WEIGHT_RICKSHAW = 22;
    private static final int WEIGHT_CAR = 20;
    private static final int WEIGHT_CNG = 13;
    private static final int WEIGHT_BUS = 3;
    private static final int WEIGHT_AMBULANCE = 1;
    private static final int TOTAL_WEIGHT =
            WEIGHT_MOTORBIKE + WEIGHT_RICKSHAW + WEIGHT_CAR + WEIGHT_CNG + WEIGHT_BUS + WEIGHT_AMBULANCE;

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

    public List<Vehicle> trySpawn(double dt, Random random, int currentVehicleCount, int maxVehicles) {
        if (currentVehicleCount >= maxVehicles) {
            return List.of();
        }
        accumulator += spawnRatePerSecond * dt;
        List<Vehicle> spawned = new ArrayList<>();
        while (accumulator >= 1.0 && currentVehicleCount + spawned.size() < maxVehicles) {
            accumulator -= 1.0;
            Vehicle vehicle = spawnOne(random);
            if (vehicle != null) {
                spawned.add(vehicle);
            }
        }
        return spawned;
    }

    public Vehicle spawnOne(Random random) {
        List<String> route = pickRoute(random);
        if (route.isEmpty()) {
            return null;
        }
        Road firstRoad = network.getRoad(route.get(0)).orElse(null);
        if (firstRoad == null) {
            return null;
        }
        VehicleType type = pickVehicleType(random);
        DriverStyleStrategy style = pickDriverStyle(type, random);
        int lane = random.nextInt(Math.max(1, firstRoad.getLanes()));
        String id = "V" + sequence.getAndIncrement();
        return factory.create(id, type, style, route, lane);
    }

    public void setTrafficProfile(TrafficProfile profile) {
        this.spawnRatePerSecond = profile.getSpawnsPerSecond();
    }

    public void setSpawnRatePerSecond(double spawnRatePerSecond) {
        this.spawnRatePerSecond = Math.max(0.1, spawnRatePerSecond);
    }

    public void reset() {
        accumulator = 0.0;
        sequence.set(1);
    }

    private VehicleType pickVehicleType(Random random) {
        int roll = random.nextInt(TOTAL_WEIGHT);
        if (roll < WEIGHT_MOTORBIKE) {
            return VehicleType.MOTORBIKE;
        }
        roll -= WEIGHT_MOTORBIKE;
        if (roll < WEIGHT_RICKSHAW) {
            return VehicleType.RICKSHAW;
        }
        roll -= WEIGHT_RICKSHAW;
        if (roll < WEIGHT_CAR) {
            return VehicleType.CAR;
        }
        roll -= WEIGHT_CAR;
        if (roll < WEIGHT_CNG) {
            return VehicleType.CNG;
        }
        roll -= WEIGHT_CNG;
        if (roll < WEIGHT_BUS) {
            return VehicleType.BUS;
        }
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

    private List<String> pickRoute(Random random) {
        if (throughRoutes.isEmpty() && crossTurnRoutes.isEmpty()) {
            return List.of();
        }
        if (!throughRoutes.isEmpty() && (crossTurnRoutes.isEmpty() || random.nextDouble() < 0.68)) {
            return throughRoutes.get(random.nextInt(throughRoutes.size()));
        }
        return crossTurnRoutes.get(random.nextInt(crossTurnRoutes.size()));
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
