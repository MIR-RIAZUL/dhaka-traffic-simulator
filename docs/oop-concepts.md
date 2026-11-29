# OOP Concepts & Design Pattern Mapping

## 1. Object-Oriented Programming (OOP) Concepts

| OOP Concept | Exact Classes & Methods | Why It Is Used |
| :--- | :--- | :--- |
| **Abstraction** | `Vehicle` (`abstract class`, `move(...)`, `canFilterThroughGaps()`), `DriverStyleStrategy`, `SignalStrategy`, `Scenario`, `VehicleState`, `SimulationListener` | Separates high-level simulation contracts (how vehicles move, how signals switch, how observers react) from concrete implementations. |
| **Encapsulation** | `RoadNetwork` (`private final List<Node> nodes`, unmodifiable `List.copyOf` getters), `Node`, `Road`, `Intersection`, `Vehicle` (`private` fields + `protected startTimedStop(...)`) | Protects domain invariants and prevents external callers or the web layer from mutating graph collections or vehicle internals directly. |
| **Inheritance** | `Vehicle` → `Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, `Ambulance`; `TextWebSocketHandler` → `WebSocketSimulationBroadcaster` | Shares common kinematics, car-following, and route-advancement logic in `Vehicle` while letting subclasses customize dimensions and special behaviors. |
| **Polymorphism** | `Vehicle.move(...)` (overridden by `Bus` for curbside stops and `Ambulance` for red-light bypass), `Vehicle.canFilterThroughGaps()` (`Rickshaw`, `Motorbike`), `SignalStrategy.update(...)`, `Scenario.apply(...)` | Allows `SimulationEngine` to iterate over `List<Vehicle>`, `SignalStrategy`, and `Scenario` uniformly while invoking class-specific behavior at runtime. |
| **Interfaces** | `VehicleState`, `DriverStyleStrategy`, `SignalStrategy`, `Scenario`, `SimulationListener` | Enables clean plug-and-play swapping of behaviors, states, and listeners without modifying `SimulationEngine`. |
| **Composition** | `SimulationEngine` owns `RoadNetwork`, `VehicleSpawner`, `MetricsCollector`, `List<TrafficSignal>`, `List<Vehicle>`; `Vehicle` has-a `VehicleState` and `DriverStyleStrategy`; `TrafficSignal` has-a `SignalStrategy` | Favors flexible runtime assembly ("has-a") over rigid deep inheritance hierarchies, enabling live strategy switching and state transitions. |

---

## 2. Design Patterns

| Design Pattern | Exact Classes & Methods | Why It Is Used |
| :--- | :--- | :--- |
| **Builder** | `RoadNetworkBuilder` (`addNode`, `addRoad`, `addIntersection`, `build()`), `RoadNetwork.builder()` | Enforces unique IDs, validates node/road references, and computes polyline `lengthMeters` before creating an immutable `RoadNetwork`. |
| **Factory** | `VehicleFactory.create(id, type, driverStyle, route, initialLane)`, `VehicleSpawner.spawnOne(...)` | Centralizes instantiation of `Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, and `Ambulance` from `VehicleType` enums. |
| **State** | `VehicleState` (`MovingState`, `WaitingState`, `BrokenDownState`, `ParkedState`), `Vehicle.setState(...)` | Cleanly separates movement eligibility (`canMove()`) and timed stop behavior (bus dwell, breakdowns) from core kinematics. |
| **Strategy** | `DriverStyleStrategy` (`AggressiveDriverStrategy`, `CautiousDriverStrategy`, `RuleFollowingDriverStrategy`), `ChaosProfile`, `SignalStrategy` (`FixedTimeStrategy`, `AdaptiveStrategy`), `Scenario` (7 implementations) | Allows runtime swapping of signal timing (`Fixed` vs `Adaptive`), driver behavior, chaos level, and weather/disruption scenarios. |
| **Observer** | `SimulationListener.onSimulationTick(SimulationSnapshot)`, implemented by `MetricsCollector` and `WebSocketSimulationBroadcaster`, registered on `SimulationEngine.addListener(...)` | Decouples the 30 Hz simulation loop from telemetry aggregation and WebSocket broadcasting. |

---

## 3. Spring Boot Features

| Spring Boot Feature | Where Used | Purpose |
| :--- | :--- | :--- |
| **Dependency Injection** | `@Service` (`SimulationEngine`, `SimulationComparator`), `@Component` (`WebSocketSimulationBroadcaster`), `@Configuration` / `@Bean` (`NetworkLoader`, `WebSocketConfig`) | Wires `RoadNetwork`, `CoordinateConverter`, `ObjectMapper`, repositories, and controllers automatically via constructor injection. |
| **REST Controllers** | `HealthController` (`/api/health`), `NetworkController` (`/api/network`), `SimulationController` (`/api/sim/*`), `ConfigController` (`/api/configs/*`) | Exposes JSON endpoints for health checks, corridor geometry, live playback, scenario toggles, ambulance dispatch, and what-if comparisons. |
| **WebSocket** | `WebSocketConfig` (`@EnableWebSocket`, `/ws/simulation`), `WebSocketSimulationBroadcaster` (`TextWebSocketHandler`) | Pushes live `SimulationSnapshot` JSON frames to the browser every simulation tick without polling. |
| **Spring Data JPA & H2** | `ScenarioConfig` (`@Entity`), `ScenarioConfigRepository` (`JpaRepository<ScenarioConfig, Long>`), `application.properties` (`jdbc:h2:mem:dhakatraffic`, `spring.jpa.open-in-view=false`) | Persists and reloads simulation configurations and random seeds in an embedded H2 database. |
| **Configuration & Profiles** | `application.properties`, `NetworkLoader` (`@Configuration`), `TrafficProfile` (`RUSH_HOUR`, `OFF_PEAK`) | Externalizes server port (`8080`), JPA/H2 settings, and classpath loading of `corridor.json` and `geometry.json`. |
