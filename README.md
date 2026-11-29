# Dhaka Traffic Chaos Simulator

A real-time, microscopic urban traffic simulator for the **Kazi Nazrul Islam Avenue** corridor (**Farmgate → Karwan Bazar → Bangla Motor → Shahbag**) in Dhaka, Bangladesh, built with **Java 17 / Spring Boot 3.5.3** and a **Leaflet + HTML5 Canvas + Chart.js** web interface.

## Key Features

- **Real Dhaka Corridor Geometry:** Ground-level OpenStreetMap polylines (`2,354.7 m` total main corridor) across 4 signalized/hybrid intersections (`Farmgate`, `Karwan Bazar (SAARC Fountain)`, `Bangla Motor`, `Shahbag`).
- **8 Focused Scene Views & Corridor Overview:** Switch between 4 junction scenes (`Farmgate`, `Karwan Bazar`, `Bangla Motor`, `Shahbag`) and 4 key stretch/approach scenes (`Farmgate–Karwan`, `Karwan–Bangla`, `Bangla–Shahbag`, `Panthapath`) defined in `src/main/resources/network/scenes.json`, complete with a schematic corridor overview strip, scene-locked bounds, and per-scene mini metrics while full-corridor simulation continues uninterrupted.
- **Offline Vector Base Map & Realistic Roads:** Default offline GeoJSON base map (`src/main/resources/network/scenes/*.geojson`, © OpenStreetMap contributors (ODbL)) rendering muted buildings, parks, water, footways, non-simulated roads, and raised metro/flyover structures, alongside `Light map`, `Street map`, and an optional `Reference satellite` toggle. Simulated roads feature textured asphalt, curbs, sidewalks, lane dividers, medians, zebra crossings, stop lines, 3-light signal heads on poles, and curb-strip congestion indicators.
- **Heterogeneous Dhaka Vehicles (2x Canvas):** `Rickshaw`, `CNG`, `Bus` (Dhaka liveries), `Car` (muted real paint colors, mirrors, windows), `Motorbike` (rider + helmet), and `Ambulance` (red cross + flashing lightbar) with soft shadows, headlights, glowing brake lights, and smooth client interpolation.
- **Chaos Slider & Driver Strategies:** `ChaosProfile` (`0–100`) layered over `Aggressive`, `Cautious`, and `RuleFollowing` driver strategies.
- **Signals, Ambulance Priority & Scenarios:** `Fixed` vs. `Adaptive` signals with hybrid DMP police overrides, emergency ambulance lane yielding & signal preemption, plus 7 live-toggleable scenarios (`Normal`, `Rush Hour`, `Rain`, `Hartal`, `VIP Closure`, `Broken Bus`, `Waterlogging`).
- **Live Dashboard, Calibration & What-If Comparison:** Real-time Chart.js speed/jam/queue charts, research calibration indicator, H2 Save/Load (`ScenarioConfig`), 120s headless Fixed vs. Adaptive comparison, vehicle click-to-follow camera, and 3-minute scripted **Demo Mode**.
- **Time-of-Day Model & 24-Hour Sweep:** Simulated clock (`00:00–23:59`) with `Weekday`, `Friday`, and `Weekend` hourly profiles loaded from `profiles/time-of-day.json`, plus a one-click headless 24-hour speed/jam sweep chart.
- **Real-World Reference Check & Auto-Match (H2):** Enter observed corridor speeds (e.g., from Google Maps typical traffic) by day type and hour, compare against simulated speeds with Green/Yellow/Red indicators, and run **Auto-match** (`REAL_MATCHED`) via `SimulationComparator`.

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
   - Reference API: `http://localhost:8080/api/reference`
   - H2 Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:dhakatraffic`, user: `sa`, empty password)
4. Capture headless verification screenshots (while running):
   ```cmd
   verify-map.bat docs\screenshots\farmgate.png farmgate vector
   ```
5. Re-fetch offline OpenStreetMap vector GeoJSON for all 8 scenes (optional; pre-bundled in `src/main/resources/network/scenes/`):
   ```cmd
   python tools/fetch_scenes_geojson.py
   ```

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
- `reference` — `RealWorldObservation`, `RealWorldObservationRepository`, `RealWorldReferenceService`, `RealWorldReferenceController`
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
- **Satellite Tiles:** Tiles © Esri — Source: Esri, Maxar, Earthstar Geographics
- **Light Map Tiles:** © OpenStreetMap contributors © CARTO
- **Frontend Libraries:** Leaflet (`leafletjs.com`) & Chart.js (`chartjs.org`)
- **Transport Studies:** DTCA / JICA STP & RSTP, BUET, IST, SCIRP, and local news reports (see [docs/research/dhaka-corridor-data.md](docs/research/dhaka-corridor-data.md))

## Known Limitations

- Simplified 1D-along-polyline kinematics with lateral drift rather than full 2D rigid-body collision physics.
- Per-intersection static signal cycle timings are not publicly tabulated and rely on documented assumptions.
- Karwan Bazar (SAARC Fountain) roundabout is modeled as a single 4-arm junction node.
- Designed for educational and what-if policy exploration, not real-time traffic prediction.
