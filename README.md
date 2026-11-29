# Dhaka Traffic Chaos Simulator

A real-time, microscopic urban traffic simulator for the **Kazi Nazrul Islam Avenue** corridor (**Farmgate → Karwan Bazar → Bangla Motor → Shahbag**) in Dhaka, Bangladesh, built with **Java 17 / Spring Boot 3.5.3** and a **Leaflet + HTML5 Canvas + Chart.js** web interface.

## Key Features

- **Real Dhaka Corridor Geometry:** Ground-level OpenStreetMap polylines (`2,354.7 m` total main corridor) across 4 signalized/hybrid intersections (`Farmgate`, `Karwan Bazar (SAARC Fountain)`, `Bangla Motor`, `Shahbag`).
- **Base Maps & Real-Scale Overlay:** Switch between **Satellite** (Esri World Imagery), **Light map** (CARTO), and **Street map** (OpenStreetMap) with real-scale (`3.0 m` lane width) semi-transparent lane guides, zebra crossings, congestion queue tints, and glowing stop-line signal heads.
- **Heterogeneous Dhaka Vehicles:** `Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, and `Ambulance` with realistic dimensions, top-down canvas sprites, shadows, headlights, brake lights, and smooth client interpolation.
- **Chaos Slider & Driver Strategies:** `ChaosProfile` (`0–100`) layered over `Aggressive`, `Cautious`, and `RuleFollowing` driver strategies.
- **Signals, Ambulance Priority & Scenarios:** `Fixed` vs. `Adaptive` signals with hybrid DMP police overrides, emergency ambulance lane yielding & signal preemption, plus 7 live-toggleable scenarios (`Normal`, `Rush Hour`, `Rain`, `Hartal`, `VIP Closure`, `Broken Bus`, `Waterlogging`).
- **Live Dashboard, Calibration & What-If Comparison:** Real-time Chart.js speed/jam/queue charts, research calibration indicator, H2 Save/Load (`ScenarioConfig`), 120s headless Fixed vs. Adaptive comparison, vehicle click-to-follow camera, and 3-minute scripted **Demo Mode**.
- **Real-World Live Check & Auto-Calibration (Optional):** Integrates with the **TomTom Traffic Flow Segment Data API** across 6 corridor sample points, compares simulated vs. live speeds, optionally overlays live congestion colors on the map, and auto-calibrates (`LIVE_MATCHED`) to match real-world corridor speeds.

## Tech Stack

- **Backend:** Java 17, Maven, Spring Boot 3.5.3 (`Web`, `WebSocket`, `Data JPA`, `H2`, `Validation`, `DevTools`, `Test`)
- **Frontend:** Plain HTML/CSS/JS, Leaflet 1.9.4 (cdnjs), Chart.js 4.4.1 (cdnjs), HTML5 Canvas 2D

## How to Run

1. Run tests:
   ```cmd
   test.bat
   ```
2. Start the application:
   ```cmd
   run.bat
   ```
3. Open `http://localhost:8080` in your browser (port `8080`).
   - Health API: `http://localhost:8080/api/health`
   - Network API: `http://localhost:8080/api/network`
   - Live Traffic API: `http://localhost:8080/api/live`
   - H2 Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:dhakatraffic`, user: `sa`, empty password)
4. Capture headless verification screenshots (while running):
   ```cmd
   verify-map.bat docs\screenshots\map.png corridor 15 satellite
   ```

## Optional: Live Traffic Data (TomTom API)

The simulator runs completely normally **without** an API key (all offline simulation, scenarios, charts, H2 persistence, and What-If comparisons work; the **Real-World Check** panel displays `"Live data not configured"`).

To enable live real-world traffic checks and auto-calibration:
1. Get a free API key from [developer.tomtom.com](https://developer.tomtom.com).
2. Configure it using **either** method:
   - Environment variable: `set TOMTOM_API_KEY=your_key_here`
   - Local file (git-ignored): copy `config/local.properties.example` to `config/local.properties` and set `tomtom.api.key=your_key_here`
3. Restart the app. It polls 6 corridor points every 10 minutes (capped at 2,000 requests/day, cached in memory only).

## Project Structure (`edu.uiu.aoop.traffic`)

- `model` — Immutable `RoadNetwork`, `Node`, `Road`, `RoadPoint`, `Intersection`, `ControlType`, `DataConfidence`, `RoadNetworkBuilder`
- `config` — `NetworkLoader`, `CoordinateConverter`, `WebSocketConfig`
- `vehicle` — `Vehicle` base class & `Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, `Ambulance`
- `factory` — `VehicleFactory`, `VehicleSpawner`, `TrafficProfile`
- `state` — `VehicleState` (`MovingState`, `WaitingState`, `BrokenDownState`, `ParkedState`)
- `strategy` — `DriverStyleStrategy`, `ChaosProfile`, `SignalStrategy` (`FixedTimeStrategy`, `AdaptiveStrategy`)
- `signal` — `TrafficSignal`, `SignalPhase`
- `scenario` — `Scenario` interface & 7 Dhaka scenario implementations, `ScenarioModifiers`
- `observer` — `SimulationListener`, `MetricsCollector`, `MetricsSnapshot`
- `live` — `LiveTrafficService`, `LiveTrafficSnapshot`, `CorridorStretch`, `AutoCalibrationService`, `LiveTrafficController`
- `simulation` — `SimulationEngine` (30 Hz loop & headless mode), `SimulationSnapshot`, `SimulationComparator`
- `persistence` — `ScenarioConfig` JPA entity & `ScenarioConfigRepository`
- `web` — `HealthController`, `NetworkController`, `SimulationController`, `ConfigController`, `WebSocketSimulationBroadcaster`

## Documentation

- [Project Report (Markdown)](docs/report/Project_Report.md) & [Project Report (DOCX)](docs/report/Project_Report.docx)
- [Final Presentation (PPTX)](docs/presentation/Final_Presentation.pptx)
- [5-Minute Demo Script](docs/demo-script.md)
- [OOP & Design Patterns Mapping](docs/oop-concepts.md)
- [Calibration Notes](docs/calibration.md)
- [Dhaka Corridor Research Data](docs/research/dhaka-corridor-data.md) & [Data Gaps](docs/research/data-gaps.md)
- [UML Diagrams (Mermaid + PNG)](docs/uml/)

## Data Sources & Attributions

- **Road Geometry:** OpenStreetMap contributors (`openstreetmap.org` / Overpass API)
- **Live Traffic Data (optional):** Traffic data © TomTom (`developer.tomtom.com`)
- **Satellite Tiles:** Tiles © Esri — Source: Esri, Maxar, Earthstar Geographics
- **Light Map Tiles:** © OpenStreetMap contributors © CARTO
- **Frontend Libraries:** Leaflet (`leafletjs.com`) & Chart.js (`chartjs.org`)
- **Transport Studies:** DTCA / JICA STP & RSTP, BUET, IST, SCIRP, and local news reports (see [docs/research/dhaka-corridor-data.md](docs/research/dhaka-corridor-data.md))

## Known Limitations

- Simplified 1D-along-polyline kinematics with lateral drift rather than full 2D rigid-body collision physics.
- Per-intersection static signal cycle timings are not publicly tabulated and rely on documented assumptions.
- Karwan Bazar (SAARC Fountain) roundabout is modeled as a single 4-arm junction node.
- Designed for educational and what-if policy exploration, not real-time traffic prediction.
