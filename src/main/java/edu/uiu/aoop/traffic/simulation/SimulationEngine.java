package edu.uiu.aoop.traffic.simulation;

import edu.uiu.aoop.traffic.config.CoordinateConverter;
import edu.uiu.aoop.traffic.config.CoordinateConverter.LatLon;
import edu.uiu.aoop.traffic.factory.TrafficProfile;
import edu.uiu.aoop.traffic.factory.VehicleSpawner;
import edu.uiu.aoop.traffic.model.Intersection;
import edu.uiu.aoop.traffic.model.Node;
import edu.uiu.aoop.traffic.model.Road;
import edu.uiu.aoop.traffic.model.RoadNetwork;
import edu.uiu.aoop.traffic.observer.SimulationListener;
import edu.uiu.aoop.traffic.signal.TrafficSignal;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot.SignalSnapshot;
import edu.uiu.aoop.traffic.simulation.SimulationSnapshot.VehicleSnapshot;
import edu.uiu.aoop.traffic.state.WaitingState;
import edu.uiu.aoop.traffic.strategy.AdaptiveStrategy;
import edu.uiu.aoop.traffic.strategy.FixedTimeStrategy;
import edu.uiu.aoop.traffic.strategy.SignalStrategy;
import edu.uiu.aoop.traffic.vehicle.Vehicle;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;

/** Fixed-timestep (~30 ticks/s) traffic simulation engine coordinating vehicles, signals, and observers. */
@Service
public class SimulationEngine {

    public static final double FIXED_DT_SECONDS = 1.0 / 30.0;
    private static final int MAX_VEHICLES = 180;

    private final RoadNetwork network;
    private final CoordinateConverter coordinateConverter;
    private final VehicleSpawner spawner;
    private final Map<String, TrafficSignal> signalsByRoadId = new HashMap<>();
    private final List<TrafficSignal> signals = new ArrayList<>();
    private final List<Vehicle> vehicles = new ArrayList<>();
    private final List<SimulationListener> listeners = new CopyOnWriteArrayList<>();
    private final Random random = new Random(42L);
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "sim-engine-loop");
        thread.setDaemon(true);
        return thread;
    });

    private SignalStrategy signalStrategy = new FixedTimeStrategy();
    private volatile boolean running = false;
    private volatile int speedMultiplier = 1;
    private long tickCount = 0;
    private double simTimeSeconds = 0.0;

    public SimulationEngine(RoadNetwork network, CoordinateConverter coordinateConverter) {
        this.network = network;
        this.coordinateConverter = coordinateConverter;
        this.spawner = new VehicleSpawner(network, TrafficProfile.RUSH_HOUR);
        initSignals();
    }

    @PostConstruct
    public void init() {
        // Seed a few initial vehicles and start the loop so live view is active on page load.
        for (int i = 0; i < 6; i++) {
            step(FIXED_DT_SECONDS);
        }
        running = true;
        executor.scheduleAtFixedRate(this::runTickSafe, 33, 33, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    public void addListener(SimulationListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public synchronized void start() {
        running = true;
    }

    public synchronized void pause() {
        running = false;
    }

    public synchronized void reset() {
        vehicles.clear();
        spawner.reset();
        signals.clear();
        signalsByRoadId.clear();
        initSignals();
        tickCount = 0;
        simTimeSeconds = 0.0;
        notifyListeners(buildSnapshot());
    }

    public synchronized void setSpeedMultiplier(int multiplier) {
        if (multiplier == 1 || multiplier == 2 || multiplier == 5) {
            this.speedMultiplier = multiplier;
        }
    }

    public synchronized void setSignalStrategy(String strategyName) {
        if ("ADAPTIVE".equalsIgnoreCase(strategyName)) {
            this.signalStrategy = new AdaptiveStrategy();
        } else {
            this.signalStrategy = new FixedTimeStrategy();
        }
        for (TrafficSignal signal : signals) {
            signal.setStrategy(this.signalStrategy);
        }
    }

    public synchronized SimulationSnapshot getSnapshot() {
        return buildSnapshot();
    }

    /** Executes one simulation step of duration dt seconds. */
    public synchronized void step(double dt) {
        tickCount++;
        simTimeSeconds += dt;

        // 1. Spawn new vehicles at corridor entry points
        List<Vehicle> spawned = spawner.trySpawn(dt, random, vehicles.size(), MAX_VEHICLES);
        for (Vehicle v : spawned) {
            updateVehicleCoordinates(v);
            vehicles.add(v);
        }

        // 2. Group vehicles by road+lane for car-following and queue counting
        Map<String, List<Vehicle>> byRoadLane = new HashMap<>();
        Map<String, Integer> queuesByApproach = new HashMap<>();
        for (Vehicle v : vehicles) {
            String key = v.getCurrentRoadId() + "#" + v.getLane();
            byRoadLane.computeIfAbsent(key, k -> new ArrayList<>()).add(v);
            if (v.getState() == WaitingState.INSTANCE) {
                queuesByApproach.merge(v.getCurrentRoadId(), 1, Integer::sum);
            }
        }
        for (List<Vehicle> laneVehicles : byRoadLane.values()) {
            laneVehicles.sort(Comparator.comparingDouble(Vehicle::getPositionAlongRoad));
        }

        // 3. Update traffic signals
        for (TrafficSignal signal : signals) {
            signal.update(dt, queuesByApproach, random);
        }

        // 4. Move vehicles, handle overtaking, and advance across intersections
        Iterator<Vehicle> iterator = vehicles.iterator();
        while (iterator.hasNext()) {
            Vehicle vehicle = iterator.next();
            Road road = network.getRoad(vehicle.getCurrentRoadId()).orElse(null);
            if (road == null) {
                iterator.remove();
                continue;
            }

            List<Vehicle> laneVehicles = byRoadLane.getOrDefault(
                    vehicle.getCurrentRoadId() + "#" + vehicle.getLane(), List.of());
            Vehicle ahead = findVehicleAhead(vehicle, laneVehicles);
            TrafficSignal signal = signalsByRoadId.get(road.getId());
            boolean signalRed = signal != null && signal.isRedForApproach(road.getId());

            if (ahead != null) {
                double gap = (ahead.getPositionAlongRoad() - ahead.getLength()) - vehicle.getPositionAlongRoad();
                if (gap < 6.0 && ahead.getSpeed() < vehicle.getMaxSpeed() * 0.5) {
                    boolean canLeft = isLaneClear(byRoadLane, road.getId(), vehicle.getLane() - 1, vehicle);
                    boolean canRight = isLaneClear(byRoadLane, road.getId(), vehicle.getLane() + 1, vehicle);
                    vehicle.overtake(road, canLeft, canRight, random);
                }
            }

            double queueDensity = Math.min(1.0, queuesByApproach.getOrDefault(road.getId(), 0) / 12.0);
            vehicle.reactToJam(queueDensity);
            vehicle.move(dt, road, ahead, signalRed, random);

            if (vehicle.getPositionAlongRoad() >= road.getLengthMeters()) {
                int nextIdx = vehicle.getRoute().indexOf(road.getId()) + 1;
                if (nextIdx <= 0 || nextIdx >= vehicle.getRoute().size()) {
                    iterator.remove();
                    continue;
                }
                Road nextRoad = network.getRoad(vehicle.getRoute().get(nextIdx)).orElse(null);
                if (nextRoad == null || !vehicle.advanceToNextRoad(nextRoad)) {
                    iterator.remove();
                    continue;
                }
            }
            updateVehicleCoordinates(vehicle);
        }

        notifyListeners(buildSnapshot());
    }

    private void runTickSafe() {
        try {
            if (!running) {
                return;
            }
            int steps = speedMultiplier;
            for (int i = 0; i < steps; i++) {
                step(FIXED_DT_SECONDS);
            }
        } catch (Exception ignored) {
            // Keep background simulation thread alive on transient errors.
        }
    }

    private void initSignals() {
        List<Intersection> intersections = network.getIntersections();
        for (int i = 0; i < intersections.size(); i++) {
            Intersection intersection = intersections.get(i);
            double offset = (i * 12.0) % 55.0;
            TrafficSignal signal = new TrafficSignal(intersection, signalStrategy, offset);
            signals.add(signal);
            for (String roadId : intersection.getIncomingRoadIds()) {
                signalsByRoadId.put(roadId, signal);
            }
        }
    }

    private void updateVehicleCoordinates(Vehicle vehicle) {
        Road road = network.getRoad(vehicle.getCurrentRoadId()).orElse(null);
        if (road == null) {
            return;
        }
        Node from = network.getNode(road.getFromNodeId()).orElse(null);
        Node to = network.getNode(road.getToNodeId()).orElse(null);
        if (from != null && to != null) {
            vehicle.updateSpatialPosition(from, to, road);
        }
    }

    private static Vehicle findVehicleAhead(Vehicle self, List<Vehicle> sortedLaneVehicles) {
        for (int i = 0; i < sortedLaneVehicles.size(); i++) {
            if (sortedLaneVehicles.get(i) == self) {
                return (i + 1 < sortedLaneVehicles.size()) ? sortedLaneVehicles.get(i + 1) : null;
            }
        }
        return null;
    }

    private static boolean isLaneClear(
            Map<String, List<Vehicle>> byRoadLane, String roadId, int targetLane, Vehicle self) {
        if (targetLane < 0) {
            return false;
        }
        List<Vehicle> targetVehicles = byRoadLane.get(roadId + "#" + targetLane);
        if (targetVehicles == null) {
            return true;
        }
        double clearance = self.getLength() + 3.0;
        for (Vehicle other : targetVehicles) {
            if (Math.abs(other.getPositionAlongRoad() - self.getPositionAlongRoad()) < clearance) {
                return false;
            }
        }
        return true;
    }

    private SimulationSnapshot buildSnapshot() {
        List<VehicleSnapshot> vehicleSnapshots = new ArrayList<>(vehicles.size());
        for (Vehicle v : vehicles) {
            LatLon geo = coordinateConverter.toLatLon(v.getX(), v.getY());
            vehicleSnapshots.add(new VehicleSnapshot(
                    v.getId(),
                    v.getType(),
                    v.getState().getType(),
                    geo.lat(),
                    geo.lon(),
                    v.getHeading(),
                    v.getSpeed() * 3.6,
                    v.getCurrentRoadId(),
                    v.getLane()));
        }

        List<SignalSnapshot> signalSnapshots = new ArrayList<>(signals.size());
        for (TrafficSignal s : signals) {
            signalSnapshots.add(new SignalSnapshot(
                    s.getIntersectionId(),
                    s.getNodeId(),
                    s.isPoliceOverrideActive(),
                    new LinkedHashMap<>(s.getApproachPhases())));
        }

        return new SimulationSnapshot(
                tickCount,
                simTimeSeconds,
                running,
                speedMultiplier,
                signalStrategy.getName(),
                List.copyOf(vehicleSnapshots),
                List.copyOf(signalSnapshots));
    }

    private void notifyListeners(SimulationSnapshot snapshot) {
        for (SimulationListener listener : listeners) {
            listener.onSimulationTick(snapshot);
        }
    }
}
