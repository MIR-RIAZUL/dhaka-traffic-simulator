# Dhaka Traffic Chaos Simulator

**Course:** CSE 2118 — Advanced Object Oriented Programming Lab  
**Institution:** United International University (UIU)  
**Section:** H  
**Authors:** Mir md Riazul Islam, Khorsed Alom  
**Date:** November 2026  

---

## Abstract

Urban congestion along Dhaka's arterial corridors is driven by heterogeneous non-lane-based traffic, hybrid police-signal control, and frequent weather or street-level disruptions. **Dhaka Traffic Chaos Simulator** is a real-time, web-based microscopic traffic simulator built with **Java 17 / Spring Boot 3.5.3** and a **Leaflet + HTML5 Canvas + Chart.js** frontend. It models the real **2,352 m** Kazi Nazrul Islam Avenue corridor from **Farmgate** through **Karwan Bazar (SAARC Fountain)** and **Bangla Motor** to **Shahbag** using ground-level OpenStreetMap (OSM) polyline geometry, calibrated against published Dhaka transport studies (`8.58 km/h` Rush Hour, `23.13 km/h` Off-Peak with `seed = 42`). The architecture demonstrates **Builder, Factory, State, Strategy, and Observer** design patterns, live WebSocket telemetry, H2 persistence, emergency ambulance preemption, and headless what-if signal comparisons.

---

## 1. Problem Statement

Dhaka's central arterials suffer severe peak-hour gridlock where speeds drop to **7–10 km/h** (barely above walking pace). Unlike lane-disciplined homogeneous traffic, Dhaka's traffic stream mixes pedal rickshaws, CNG auto-rickshaws, motorbikes, private cars, and buses sharing unlaned space. Traditional static tools fail to capture Dhaka-specific chaos (gap squeezing, red-light creep, monsoon waterlogging, hartals, VIP road closures, and manual police overrides) or let planners compare signal strategies interactively.

---

## 2. Objectives

1. Model a real Dhaka corridor (**Farmgate → Karwan Bazar → Bangla Motor → Shahbag**) using verifiable OpenStreetMap geometry and published transport data.
2. Apply clean OOP principles and five GoF design patterns (**Builder, Factory, State, Strategy, Observer**) in a maintainable Spring Boot codebase.
3. Simulate heterogeneous Dhaka vehicles (`Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, `Ambulance`) with a configurable **Chaos Level (0–100)**, **Fixed vs. Adaptive** signals, and **Ambulance Preemption**.
4. Provide a realistic Satellite/Light/Street map interface with real-scale vehicle sprites, live Chart.js telemetry, H2 configuration persistence, and headless **What-If Comparison**.

---

## 3. Scope

- **Geographic Corridor:** Kazi Nazrul Islam Avenue, Dhaka (4 signalized/hybrid intersections, 14 nodes, 26 directed ground-level road segments totaling `2,354.7 m` along the southbound main polyline vs. `2,352 m` Haversine research distance).
- **In-Scope:** Microscopic 1D-along-polyline car-following with lateral lane drift, signal phase control, scenario modifiers, live WebSocket visualization, H2 save/load, and headless comparison.
- **Out-of-Scope:** Predictive AI forecasting, multi-corridor city-wide routing, and pedestrian micro-modeling.

---

## 4. Data Sources & Methodology

All geometry and baseline parameters are documented in [dhaka-corridor-data.md](../research/dhaka-corridor-data.md) and unverified items in [data-gaps.md](../research/data-gaps.md).

### 4.1 Corridor Geometry (OpenStreetMap / Overpass API)

| Order | Intersection | Coordinates (Lat, Lon) | Arms | Distance to Next |
| :--- | :--- | :--- | :--- | :--- |
| 1 | **Farmgate** | `23.75847, 90.38994` | 4 | `1,011 m` (OSM polyline: `1,030.9 m`) |
| 2 | **Karwan Bazar (SAARC Fountain)** *(modeled as single node; roundabout in reality)* | `23.74989, 90.39323` | 4 | `486 m` (OSM polyline: `447.5 m`) |
| 3 | **Bangla Motor** | `23.74582, 90.39497` | 4 | `855 m` (OSM polyline: `876.3 m`) |
| 4 | **Shahbag** | `23.73818, 90.39590` | 4 | *End (`2,352 m` total / `2,354.7 m` polyline)* |

### 4.2 Documented Assumptions

Where open-access Dhaka data was unavailable:
- **Missing OSM `maxspeed` tags** (Farmgate north, Indira/Khamarbari Rd, Karwan Bazar FDC Rd, Panthapath): marked `"assumed": true` (`40–50 km/h`).
- **Fixed signal cycle:** `55 s` main green, `35 s` cross green, `3 s` yellow, `2 s` all-red clearance (derived from 50–80 s BUET pilot phase reports).
- **Vehicle top speeds & Ambulance:** `CNG 42 km/h`, `Bus 40 km/h`, `Motorbike 55 km/h`, `Ambulance 55 km/h` (`5.20 m × 1.95 m`, `2.20 m/s²`), `1%` ambulance/other mix share.
- **Scenario multipliers:** `RushHour` (`1.60x` spawn, `0.90x` speed), `Rain` (`0.75x` speed, `0.70x` braking, `0.65x` motorbike weight), `Hartal` (`0.35x` car, `0.25x` bus, `1.50x` rickshaw), `Waterlogging` (`0.40x` speed on Karwan Bazar approaches).

---

## 5. System Design (UML)

### System Architecture
![Architecture](../uml/architecture.png)

### Simulation Tick Sequence
![Sequence Tick](../uml/sequence-tick.png)

### Vehicle Hierarchy & States
![Vehicles Class Diagram](../uml/class-diagram-vehicles.png)

### Signals & Scenarios
![Signals and Scenarios Class Diagram](../uml/class-diagram-signals-scenarios.png)

### Engine, Observers & Road Network
![Engine Class Diagram](../uml/class-diagram-engine.png)

---

## 6. OOP Concepts & Design Patterns

Full class/method mapping is provided in [oop-concepts.md](../oop-concepts.md):
- **Abstraction & Inheritance:** `Vehicle` base class extended by `Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, and `Ambulance`.
- **Encapsulation:** Immutable `RoadNetwork`, `Node`, `Road`, and `Intersection` collections (`List.copyOf`).
- **Polymorphism:** Uniform `Vehicle.move(...)`, `canFilterThroughGaps()`, `SignalStrategy.update(...)`, and `Scenario.apply(...)`.
- **Patterns:** **Builder** (`RoadNetworkBuilder`), **Factory** (`VehicleFactory`), **State** (`VehicleState`), **Strategy** (`DriverStyleStrategy`, `ChaosProfile`, `SignalStrategy`, `Scenario`), and **Observer** (`SimulationListener` → `MetricsCollector`, `WebSocketSimulationBroadcaster`).

---

## 7. Implementation

- **Backend (Java 17, Spring Boot 3.5.3):**
  - `NetworkLoader` projects WGS84 coordinates to planar meters via `CoordinateConverter` (equirectangular projection with inverse `toLatLon`), loading `corridor.json` and `geometry.json`.
  - `SimulationEngine` runs at 30 Hz (`dt = 1/30 s`), enforcing entry-lane spawn clearance, car-following, chaos lateral drift, signal preemption, and broadcasting compact JSON snapshots over `/ws/simulation`.
  - `ConfigController` persists `ScenarioConfig` entities in embedded H2 (`spring.jpa.open-in-view=false`).
  - `SimulationComparator` executes deterministic headless comparisons.
- **Frontend (HTML/CSS/JS):**
  - **Leaflet 1.9.4** with Esri Satellite (default), CARTO Light, and OpenStreetMap Street layers.
  - Synchronized transparent **HTML5 Canvas** drawing real-scale (`3.0 m` lane width) semi-transparent lane guides, zebra crossings, glowing stop-line signal heads, congestion tints, and interpolated top-down vehicle sprites with shadows, headlights, and brake lights.
  - **Chart.js 4.4.1** live speed, jam level, queue, and comparison charts.

---

## 8. Calibration & What-If Results

### 8.1 Calibration (`seed = 42`, 5 simulated minutes, post-60s average)

| Profile | Spawn Rate | Speed Mult | Research Target | Measured Speed | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Rush Hour (`RUSH_HOUR`)** | `8.5 veh/s` | `0.68` | `7–15 km/h` | **8.58 km/h** | IN RANGE |
| **Off-Peak (`OFF_PEAK`)** | `1.4 veh/s` | `1.00` | `20–35 km/h` | **23.13 km/h** | IN RANGE |

### 8.2 Headless What-If Comparison (`120 s`, `seed = 42`)

| Strategy | Avg Speed | Avg Wait | Jam Level | Completed |
| :--- | :--- | :--- | :--- | :--- |
| **Fixed Signals (`55s / 35s`)** | `8.7 km/h` | `6.7 s` | `44 / 100` | `5` |
| **Adaptive Signals (`15–80 s`)** | `10.0 km/h` (+1.3 km/h) | `4.2 s` (−2.5 s) | `42 / 100` | `0` |

---

## 9. Screenshots

### Corridor Overview (Satellite)
![Corridor Overview](../screenshots/map.png)

### Bangla Motor Zoom 19 (Satellite)
![Bangla Motor Zoom 19](../screenshots/bangla-motor.png)

### Rush Hour with Live Dashboard
![Rush Hour](../screenshots/rush-hour.png)

### Monsoon Rain Scenario
![Rain Scenario](../screenshots/rain.png)

### What-If Comparison Result
![Comparison Result](../screenshots/comparison.png)

---

## 10. Limitations & Future Work

- **Limitations:** Simplified 1D-along-polyline kinematics (no full 2D collision physics), assumed static signal timings where DMP cycles are unpublished, Karwan Bazar roundabout modeled as a single junction node, and no predictive forecasting.
- **Future Work:** Multi-ring roundabout geometry for SAARC Fountain, pedestrian crosswalk demand, real-time Dhaka traffic camera/API ingestion, and multi-corridor network expansion.

---

## 11. References

1. OpenStreetMap & Overpass API — `https://www.openstreetmap.org/#map=16/23.748/90.393`
2. Dhaka Transport Coordination Authority (DTCA) / JICA STP & RSTP Studies — documented in [dhaka-corridor-data.md](../research/dhaka-corridor-data.md)
3. BUET / TBS News / The Daily Star / Prothom Alo reports on Dhaka signalization, speed, and monsoon waterlogging — URLs indexed in [dhaka-corridor-data.md](../research/dhaka-corridor-data.md)
