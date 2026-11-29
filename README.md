# Dhaka Traffic Chaos Simulator

A Spring Boot 3.x + plain HTML/CSS/JS simulation project for modeling Dhaka traffic dynamics.

## Tech Stack
- **Backend:** Java 17, Maven, Spring Boot 3.5.3 (Web, WebSocket, Data JPA, H2, Lombok, Validation, DevTools, Test)
- **Frontend:** Plain HTML, CSS, and JavaScript served from `src/main/resources/static`

## How to Run

1. Run tests:
   ```cmd
   test.bat
   ```
2. Start the application:
   ```cmd
   run.bat
   ```
3. Verify the rendered map (optional, while the app is running):
   ```cmd
   verify-map.bat
   ```
   This checks `/api/health` and `/api/network` for HTTP 200 and saves a headless browser screenshot to `docs/screenshots/map.png`.
4. Open `http://localhost:8080` in your browser (the server runs on port `8080`).
   - Frontend: `http://localhost:8080`
   - Health API: `http://localhost:8080/api/health`
   - Network API: `http://localhost:8080/api/network`
   - H2 Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:dhakatraffic`, user: `sa`, empty password)

## Real Corridor Data

The simulator models the **Kazi Nazrul Islam Avenue** corridor (`~2,352 m` north-to-south) across 4 signalized/hybrid intersections:

1. **Farmgate** (`23.75847, 90.38994`)
2. **Karwan Bazar (SAARC Fountain)** (`23.74989, 90.39323`) — modeled as a single junction node (roundabout in reality)
3. **Bangla Motor** (`23.74582, 90.39497`)
4. **Shahbag** (`23.73818, 90.39590`)

Full geometry, traffic composition, vehicle characteristics, and cited sources are documented in [docs/research/dhaka-corridor-data.md](docs/research/dhaka-corridor-data.md) (with unverified items logged in [docs/research/data-gaps.md](docs/research/data-gaps.md)).

## Architecture & Design Patterns

- **Builder (`RoadNetworkBuilder`):** Validates unique IDs, resolves node/road references, and computes segment lengths when constructing immutable `RoadNetwork` graphs.
- **Factory (`VehicleFactory`):** Instantiates concrete vehicle subclasses (`Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, `Ambulance`) by `VehicleType`.
- **State (`VehicleState`):** Encapsulates vehicle lifecycle states (`MovingState`, `WaitingState`, `BrokenDownState`, `ParkedState`).
- **Strategy (`DriverStyleStrategy`, `ChaosProfile`, `SignalStrategy`, `Scenario`):**
  - Driver styles: `AggressiveDriverStrategy`, `CautiousDriverStrategy`, `RuleFollowingDriverStrategy`, layered with `ChaosProfile` (`0–100` lane drift, gap squeezing, overtaking, red-light creep)
  - Signal controllers: `FixedTimeStrategy`, `AdaptiveStrategy` (with hybrid DMP police overrides and ambulance preemption in `TrafficSignal`)
  - Scenarios: `NormalScenario`, `RushHourScenario`, `RainScenario`, `HartalScenario`, `VipClosureScenario`, `BrokenDownBusScenario`, `WaterloggingScenario`
- **Observer (`SimulationListener`):** Decouples `SimulationEngine` ticks from `WebSocketSimulationBroadcaster` (`/ws/simulation`) and `MetricsCollector`.

## User Guide

1. Start the app with `run.bat` and open `http://localhost:8080`.
2. Switch base maps (**Satellite**, **Light map**, **Street map**), toggle **Lanes**, **Congestion**, or **Timers**, adjust the **Chaos** slider (`0–100`), and jump between intersections at zoom 19 with **Corridor / Farmgate / Karwan Bazar / Bangla Motor / Shahbag** camera buttons (or `?view=bangla-motor&zoom=19&base=satellite`).
3. Click any vehicle on the map to inspect its live telemetry and click **Follow** to lock the camera onto it.
4. Use **Play / Pause / Reset**, speed (**1x / 2x / 5x**), **Fixed / Adaptive** signal timing, **+ Ambulance**, or **Demo** (3-minute scripted tour with live captions).
5. Check the **Calibration** panel (comparing live average speed against Dhaka research ranges in [docs/calibration.md](docs/calibration.md)), toggle scenarios, save/load setups in H2, or run **Compare Fixed vs Adaptive**.

## Package Structure (`edu.uiu.aoop.traffic`)

- `model` — Core domain models for roads, lanes, intersections, and traffic metrics
- `vehicle` — Vehicle hierarchy and movement behavior
- `signal` — Traffic signal controllers and light phases
- `strategy` — Interchangeable driving and signal timing strategies
- `state` — State pattern classes for vehicle and simulation lifecycle states
- `factory` — Factory classes for spawning vehicles, intersections, and scenarios
- `observer` — Observer interfaces and listeners for simulation events and telemetry
- `simulation` — Simulation engine loop, tick scheduler, and world state management
- `scenario` — Predefined Dhaka traffic scenarios and chaos event presets
- `config` — Spring configuration, WebSocket setup, and application beans
- `web` — REST controllers and WebSocket endpoints for the frontend client
- `persistence` — JPA entities and Spring Data repositories for saving simulation runs
