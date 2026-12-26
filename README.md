# Dhaka Traffic Chaos Simulator

A real-time, microscopic urban traffic simulator for the **Kazi Nazrul Islam Avenue** corridor (**Farmgate → Karwan Bazar → Bangla Motor → Shahbag**) in Dhaka, Bangladesh, built with **Java 17 / Spring Boot 3.5.3** and a **React 18 + TypeScript + PixiJS v8 (WebGL) + Chart.js** live web interface.

## Key Features

- **Real Dhaka Corridor Geometry:** Ground-level OpenStreetMap polylines (`2,354.7 m` total main corridor) across 4 signalized/hybrid intersections (`Farmgate`, `Karwan Bazar (SAARC Fountain)`, `Bangla Motor`, `Shahbag`).
- **8 Focused Scene Views & Corridor Overview:** Switch between 4 junction scenes (`Farmgate`, `Karwan Bazar`, `Bangla Motor`, `Shahbag`) and 4 key stretch/approach scenes (`Farmgate–Karwan`, `Karwan–Bangla`, `Bangla–Shahbag`, `Panthapath`) defined in `src/main/resources/network/scenes.json`, complete with a schematic corridor overview strip, scene-locked bounds, and per-scene mini metrics while full-corridor simulation continues uninterrupted.
- **Offline Vector Base Map & Realistic Roads:** Default offline GeoJSON base map (`src/main/resources/network/scenes/*.geojson`, © OpenStreetMap contributors (ODbL)) rendered in WebGL via PixiJS v8 (`SceneRenderer`) with muted buildings, parks, water, footways, non-simulated roads, and raised metro/flyover structures. Simulated roads feature textured asphalt, curbs, sidewalks, lane dividers, medians, zebra crossings, stop lines, 3-light signal heads on poles, and opt-in curb-strip congestion indicators.
- **Heterogeneous Dhaka Vehicles (3× Procedural Sprites):** `Rickshaw`, `CNG`, `Bus` (Dhaka liveries), `Car` (muted real paint colors, mirrors, windows), `Motorbike` (rider + helmet), and `Ambulance` (red cross + flashing lightbar) with soft shadows, headlights, glowing brake lights, and smooth client interpolation.
- **Intelligent Driver Model (IDM) & Continuous Lateral Filtering:** Per-vehicle-class IDM car-following (`IdmModel`, `IdmParams`) with continuous lateral positions inside road width, gap filtering for motorbikes/rickshaws/CNGs, lane centering for cars/buses, a `10 m × 10 m` `SpatialGrid` for `0.94 ms/tick` 30 Hz performance at 550 vehicles, and a junction collision guard with same-road no-overlap bounding. Overlap is greatly reduced and measured in tests, but in saturated rush-hour spillback a small residual can still occur; it is not claimed to be zero.
- **Chaos Slider & Driver Strategies:** `ChaosProfile` (`0–100`) layered over `Aggressive`, `Cautious`, and `RuleFollowing` driver strategies, including yellow-light dilemma behavior, once-per-approach red-light running, blocking-the-box queue spillback, and Karwan Bazar roundabout yielding.
- **Signals, Pedestrians, Ambulance Priority & Scenarios:** `Fixed` vs. `Adaptive` signals with hybrid DMP police overrides, crossing/jaywalking `Pedestrian` agents (`PedestrianManager` driven by published Karwan Bazar `7,404 ped/h` and Shahbag `7,140 ped/h` peak crossing volumes), emergency ambulance lane yielding & signal preemption, plus 9 live-toggleable scenarios (`Normal`, `Rush Hour`, `Rain`, `Hartal`, `VIP Closure`, `Broken Bus`, `Waterlogging`, `Bus Stops`, `Encroachment`).
- **Emergent Congestion from Demand & Friction:** Per-arm hourly entry volumes and vehicle mixes (`src/main/resources/profiles/demand.json`, [docs/research/demand-data.md](docs/research/demand-data.md)) combined with explicit friction (pedestrians, bus stops, curbside encroachment/rickshaw stands, informal stops, turning speed caps, signal cycle losses, and junction blocking) without artificial peak-hour global speed multipliers.
- **Measurable Chaos Conflict Metrics & Space Utilization:** Live dashboard tracking of near-misses (`TTC < 1.5 s`), hard-braking events, lateral squeezes, red-light violations, blocked-junction events, space utilization (`%`), and delay variance (`s^2`).
- **Warm Start & Start Empty Toggle:** Pressing **Play** on an empty network runs a background `15`-minute (`27,000`-tick) headless warmup with an inline `Warming XX%` progress bar (`GET /api/sim/warm-start/status`) so traffic begins in realistic steady state, with a **Start empty** checkbox (`POST /api/sim/start-empty`) to observe cold-start buildup.
- **Headless Validation & Sensitivity Suite (`--validate`):** `ExperimentRunner` enforces one unified steady-state protocol (`>=15 min` stability warmup `< 5%` over `5` min + `20 min` measurement across `10` seeds `42–51`) for Peak (`9.65 +/- 0.45 km/h`), Off-Peak (`22.92 +/- 1.81 km/h`), Pedestrian Delay, Chaos Sweep (`0–100` with throughput `/10m` and space utilization `%`), `±20%` Sensitivity Analysis, Ambulance Priority, and Environment Effects (see [docs/validation.md](docs/validation.md); two checks are marked PARTIAL after a 2026-12-21 honesty audit). Full verified citations and `ASSUMPTION` tags are catalogued in [docs/sources.md](docs/sources.md).
- **Live Dashboard, Calibration & What-If Comparison:** Real-time Chart.js speed/jam/queue charts, research calibration indicator, H2 Save/Load (`ScenarioConfig`), 120s headless Fixed vs. Adaptive comparison using your live chaos level, traffic-mix override and active scenarios, vehicle click-to-follow camera, and 3-minute scripted **Demo Mode**.
- **Time-of-Day Model & 24-Hour Sweep:** Simulated clock (`00:00–23:59`) with `Weekday`, `Friday`, and `Weekend` hourly profiles loaded from `profiles/time-of-day.json`, plus a one-click headless 24-hour speed/jam sweep chart.
- **Real-World Reference Check & Auto-Match (H2):** Enter observed corridor speeds (e.g., from Google Maps typical traffic) by day type and hour, compare against simulated speeds with Green/Yellow/Red indicators, and run **Auto-match** (`REAL_MATCHED`) via `SimulationComparator`.
- **Tomorrow / Day-After Prediction:** Pick a date and time, add exceptions (rain, waterlogging, hartal, VIP closure, accident, roadwork), and get predicted congestion, speed, Farmgate to Shahbag travel time and queue with confidence, reasons and data sources. Baseline comes from stored observations or the calibrated profile; real Dhaka weather comes from Open-Meteo (no API key), with Bangladesh weekend, holiday and Jummah handling. Thin data is flagged as insufficient instead of inventing numbers. Predictions are stored and scored against actual outcomes. See [docs/threading-prediction-greenlight.md](docs/threading-prediction-greenlight.md).
- **Green Light-Style Recommendation:** Our own optimiser (Google Green Light is only for partner city authorities) tests signal timing candidates in parallel headless simulations, coordinates green-wave offsets, and recommends per-intersection timing with predicted delay, stops, travel-time and emissions impact. Apply the plan live and compare Fixed vs Adaptive vs Recommended.
- **Realistic Map:** Pseudo-3D extruded buildings (OpenStreetMap levels where tagged, labelled estimates elsewhere), time-of-day lighting, and scenario overlays for rain, waterlogging, closures, encroachment and bus stops (schematic locations, labelled in the legend).
- **Threading:** Simulation loop thread, separate WebSocket broadcaster thread with frame coalescing, worker pool for heavy jobs with progress and cancellation, and a scheduled data collector. Not one thread per vehicle.

**Course project:** CSE 2118 Advanced OOP Lab, United International University (UIU), Section H — Mir md Riazul Islam and Khorsed Alom.

## Tech Stack

- **Backend:** Java 17, Maven (`frontend-maven-plugin`), Spring Boot 3.5.3 (`Web`, `WebSocket`, `Data JPA`, `H2`, `Validation`, `DevTools`, `Test`)
- **Frontend (`/frontend`):** React 18, TypeScript (strict), Vite 6, PixiJS v8 (WebGL), Chart.js 4 (`react-chartjs-2`), Zustand, CSS Modules

## How to Run

**Prerequisites:** JDK 17 or newer and Maven 3.9+ on PATH (or use the
Maven Wrapper if present). Node is installed automatically by the Maven
frontend plugin for production builds; for `dev.bat`, Node 20+ on PATH or
the plugin-installed copy is used. Scripts are portable and do not contain
machine-specific paths. Linux/macOS: `./run.sh` and `./test.sh`.
Saved data lives in a file-based H2 database under `./data` and survives
restarts. Optional: set `TOMTOM_API_KEY` to collect real traffic segment
speeds for prediction; without it, prediction uses stored observations,
the calibrated profile and real weather, and says so.

1. Run tests (builds `/frontend` via `frontend-maven-plugin` and runs all Java tests):
   ```cmd
   test.bat
   ```
2. Start the production app (one-click build + Spring Boot on `http://localhost:8080`):
   ```cmd
   run.bat
   ```
3. Develop the frontend with instant Vite hot reload (proxies `/api` and `/ws` to port `8080`):
   ```cmd
   dev.bat
   ```
4. Open `http://localhost:8080` in your browser (or `http://localhost:5173` in dev mode).
   - Health API: `http://localhost:8080/api/health`
   - Network API: `http://localhost:8080/api/network`
   - Scenes API: `http://localhost:8080/api/scenes`
   - Reference API: `http://localhost:8080/api/reference`
   - H2 Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:file:./data/dhaka-traffic`, user: `sa`, empty password)
5. Run the headless model validation suite (writes `docs/validation.md` and charts in `docs/validation/`):
   ```cmd
   mvn package -DskipTests
   java -jar target\dhaka-traffic-simulator-0.0.1-SNAPSHOT.jar --validate
   ```
6. Capture headless WebGL verification screenshots (while running):
   ```cmd
   verify-map.bat docs\screenshots\pixi-farmgate.png farmgate
   ```
7. Re-fetch offline OpenStreetMap vector GeoJSON for all 8 scenes (optional; pre-bundled in `src/main/resources/network/scenes/`):
   ```cmd
   python tools/fetch_scenes_geojson.py
   ```

## Project Structure

**Backend (`edu.uiu.aoop.traffic`):**
- `model` — Immutable `RoadNetwork`, `Node`, `Road`, `RoadPoint`, `Intersection`, `ControlType`, `DataConfidence`, `RoadNetworkBuilder`
- `config` — `NetworkLoader`, `CoordinateConverter`, `WebSocketConfig`
- `vehicle` — `Vehicle` base class & `Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, `Ambulance`
- `factory` — `VehicleFactory`, `VehicleSpawner`, `TrafficProfile`
- `state` — `VehicleState` (`MovingState`, `WaitingState`, `BrokenDownState`, `ParkedState`)
- `strategy` — `IdmParams`, `IdmModel`, `DriverStyleStrategy`, `ChaosProfile`, `SignalStrategy` (`FixedTimeStrategy`, `AdaptiveStrategy`), `TimeOfDayProfile`
- `signal` — `TrafficSignal`, `SignalPhase`
- `scenario` — `Scenario` interface & 9 Dhaka scenario implementations, `ScenarioModifiers`, `EncroachmentZone`
- `observer` — `SimulationListener`, `MetricsCollector`, `MetricsSnapshot`
- `reference` — `RealWorldObservation`, `RealWorldObservationRepository`, `RealWorldReferenceService`, `RealWorldReferenceController`
- `simulation` — `SimulationEngine` (30 Hz loop & headless mode), `SpatialGrid`, `Pedestrian`, `PedestrianManager`, `SimulationSnapshot`, `SimulationComparator`
- `validation` — `ValidationRunner` (`--validate` headless verification suite & chart generator)
- `persistence` — `ScenarioConfig` JPA entity & `ScenarioConfigRepository`
- `web` — `HealthController`, `NetworkController`, `SimulationController`, `ConfigController`, `WebSocketSimulationBroadcaster`

**Frontend (`/frontend/src`):**
- `pixi/SceneRenderer.ts` — PixiJS v8 WebGL renderer (offline vector base, simulated roads, signals, vehicles, effects, camera lock, interpolation)
- `pixi/vehicleSprites.ts` — Procedural 3× vehicle & effect textures
- `components/TopBar.tsx`, `SceneToolbar.tsx`, `MapStage.tsx`, `DashboardPanel.tsx`
- `store/useSimStore.ts` (Zustand), `hooks/useSimulationSocket.ts`, `api/client.ts`, `types/sim.ts`

## Documentation

- [Project Report (Markdown)](docs/report/Project_Report.md) & [Project Report (DOCX)](docs/report/Project_Report.docx)
- [Final Presentation (PPTX)](docs/presentation/Final_Presentation.pptx)
- [5-Minute Demo Script](docs/demo-script.md)
- [OOP & Design Patterns Mapping](docs/oop-concepts.md)
- [Calibration Notes](docs/calibration.md), [Headless Validation Report](docs/validation.md), and [Sources & Assumptions](docs/sources.md)
- [Dhaka Corridor Research Data](docs/research/dhaka-corridor-data.md) & [Data Gaps](docs/research/data-gaps.md)
- [UML Diagrams (Mermaid + PNG)](docs/uml/)
- [Threading, Prediction and Green Light Design](docs/threading-prediction-greenlight.md)
- [Viva Questions and Answers](docs/viva-qa.md)

## Data Sources & Attributions

- **Offline Vector Base Map & Road Geometry:** © OpenStreetMap contributors (ODbL), extracted via Overpass API
- **Frontend Libraries:** React (`react.dev`), PixiJS (`pixijs.com`), Chart.js (`chartjs.org`), Zustand
- **Transport Studies:** DTCA / JICA STP & RSTP, BUET, IST, SCIRP, and local news reports (see [docs/research/dhaka-corridor-data.md](docs/research/dhaka-corridor-data.md))

## Known Limitations

- Simplified 1D-along-polyline kinematics with lateral drift rather than full 2D rigid-body collision physics.
- Per-intersection static signal cycle timings are not publicly tabulated and rely on documented assumptions.
- Karwan Bazar (SAARC Fountain) roundabout is modeled as a single 4-arm junction node.
- Designed for educational and what-if policy exploration. Prediction is a transparent statistical model whose confidence depends on collected real data; it is not Google Green Light and not an operational traffic-control system. Real deployment needs the city authority to accept and apply recommendations.
- Demand per entry arm, some signal timings and exception effect sizes are documented ASSUMPTIONs; see [docs/sources.md](docs/sources.md).
- In saturated rush hour, residual vehicle/pedestrian overlap and stop-line spillback are reduced, not zero. The signal cycle is 84s (main 22s and cross 14s per direction, 2s yellow, 1s all-red).
- Prediction confidence is low until stored observations accumulate; holiday dates for Eid/Durga Puja are approximate and must be checked against the government gazette. Weather comes from Open-Meteo; if it is unreachable or stale, the response says so and confidence drops.
