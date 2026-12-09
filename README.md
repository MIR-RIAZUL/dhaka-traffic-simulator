# Dhaka Traffic Chaos Simulator

[![Java 17](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)](#8-technology-stack)
[![Spring Boot 3.5.3](https://img.shields.io/badge/Spring%20Boot-3.5.3-6DB33F?logo=springboot&logoColor=white)](#8-technology-stack)
[![React 18](https://img.shields.io/badge/React-18.3.1-61DAFB?logo=react&logoColor=black)](#8-technology-stack)
[![TypeScript 5.7](https://img.shields.io/badge/TypeScript-5.7.2-3178C6?logo=typescript&logoColor=white)](#8-technology-stack)
[![PixiJS v8](https://img.shields.io/badge/PixiJS-8.6.6%20(WebGL)-E72264)](#8-technology-stack)
[![H2 Database](https://img.shields.io/badge/Database-H2%20In--Memory-004088)](#14-database-documentation)

> **Course Context:** CSE 2118 — Advanced Object Oriented Programming Lab | **Institution:** United International University (UIU), Section H | **Authors:** Mir md Riazul Islam, Khorsed Alom

---

## Table of Contents

1. [Project Title](#1-project-title)
2. [Project Overview](#2-project-overview)
3. [Project Vision](#3-project-vision)
4. [Problem Statement](#4-problem-statement)
5. [Project Goals and Objectives](#5-project-goals-and-objectives)
6. [Target Users](#6-target-users)
7. [Key Features](#7-key-features)
8. [Technology Stack](#8-technology-stack)
9. [System Architecture](#9-system-architecture)
10. [Existing Project Structure](#10-existing-project-structure)
11. [Application Modules](#11-application-modules)
12. [Backend Documentation](#12-backend-documentation)
13. [Frontend Documentation](#13-frontend-documentation)
14. [Database Documentation](#14-database-documentation)
15. [API Documentation](#15-api-documentation)
16. [Batch Scripts Documentation](#16-batch-scripts-documentation)
17. [Maven Configuration](#17-maven-configuration)
18. [Installation and Setup](#18-installation-and-setup)
19. [Environment Configuration](#19-environment-configuration)
20. [Running the Application](#20-running-the-application)
21. [Testing Guide](#21-testing-guide)
22. [Application Workflow](#22-application-workflow)
23. [Completed Tasks](#23-completed-tasks)
24. [In-Progress Tasks](#24-in-progress-tasks)
25. [Pending Tasks](#25-pending-tasks)
26. [Known Issues and Limitations](#26-known-issues-and-limitations)
27. [Development Roadmap](#27-development-roadmap)
28. [Future Improvements](#28-future-improvements)
29. [Contributing Guidelines](#29-contributing-guidelines)
30. [License](#30-license)

---

## 1. Project Title

**Dhaka Traffic Chaos Simulator** (`edu.uiu.aoop:dhaka-traffic-simulator:0.0.1-SNAPSHOT`)

---

## 2. Project Overview

**Dhaka Traffic Chaos Simulator** is a real-time, web-based microscopic urban traffic simulation system modeling the **Kazi Nazrul Islam Avenue** arterial corridor (**Farmgate → Karwan Bazar (SAARC Fountain) → Bangla Motor → Shahbag**) in central Dhaka, Bangladesh.

The system combines a **Java 17 / Spring Boot 3.5.3** fixed-timestep (`30 Hz`, `dt = 1/30 s`) simulation engine with a **React 18 + TypeScript + PixiJS v8 (WebGL) + Chart.js 4** frontend. It loads verifiable ground-level OpenStreetMap (OSM) polyline geometry (`2,354.7 m` main southbound polyline vs. `2,352 m` Haversine research distance across 14 nodes, 26 directed road segments, and 4 signalized/hybrid intersections) and offline vector GeoJSON surroundings for 8 focused corridor scenes.

The simulator is empirically calibrated against published Dhaka transport studies (BUET, DTCA/JICA RSTP, IST, SCIRP), reproducing peak-hour speeds of **`8.58 km/h`** (research target: `7–15 km/h`) and off-peak speeds of **`23.13 km/h`** (research target: `20–35 km/h`) with deterministic `seed = 42`.

---

## 3. Project Vision

To provide an interactive, research-grounded, and completely offline-capable simulation workbench for exploring how Dhaka's unique non-lane-based heterogeneous traffic stream, driver behavior, signal timing strategies, emergency preemption, and street-level disruptions interact along a real urban arterial corridor.

---

## 4. Problem Statement

Dhaka's central arterials suffer severe peak-hour gridlock where vehicular speeds drop to **7–10 km/h** (barely above walking speed) and corridor travel times for 3–4 km exceed 45–60 minutes. Unlike lane-disciplined homogeneous western traffic, Dhaka's traffic stream exhibits unique characteristics that standard textbook simulators fail to represent out-of-the-box:

1. **Extreme Vehicular Heterogeneity:** Slow non-motorized pedal rickshaws (`12 km/h`), three-wheeler CNG auto-rickshaws (`42 km/h`), agile motorbikes (`55 km/h`), private passenger cars (`45 km/h`), heavy public buses (`10 m`, `40 km/h`) making informal curbside dwell stops, and emergency ambulances sharing the same roadway.
2. **Non-Lane-Based "Chaos" Kinematics:** Lateral drift across lane markings, narrow gap filtering by motorbikes and rickshaws, aggressive overtaking, and red-light compliance decay.
3. **Hybrid Signal & Police Control:** Intersections operate under a hybrid regime combining semi-automatic pilot traffic signals with manual Dhaka Metropolitan Police (DMP) hand-control overrides during congestion and VIP movements.
4. **Frequent Environmental & Civic Disruptions:** Monsoon rain reducing visibility and braking traction, chronic waterlogging at Karwan Bazar, broken-down buses stalling active lanes, political strikes (*hartals*) altering modal shares, and rigid VIP road closures freezing main approaches.

---

## 5. Project Goals and Objectives

### Main Goals
- Model a verifiable Dhaka arterial corridor with authentic geometry, vehicle physics, and traffic composition.
- Demonstrate clean Object-Oriented Programming (OOP) architecture using five Gang of Four (GoF) design patterns (**Builder, Factory, State, Strategy, Observer**).
- Enable deterministic, repeatable **What-If** policy comparisons (Fixed vs. Adaptive signals, 24-hour demand sweeps, and real-world speed calibration).

### Specific Objectives
1. **Real Corridor Network Construction:** Project WGS84 (`lat, lon`) coordinates from `corridor.json` and `geometry.json` into planar meters via `CoordinateConverter` and build an immutable `RoadNetwork` graph via `RoadNetworkBuilder`.
2. **Heterogeneous Vehicle & State Modeling:** Implement an abstract `Vehicle` hierarchy (`Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, `Ambulance`) coupled with `VehicleState` (`MovingState`, `WaitingState`, `BrokenDownState`, `ParkedState`) and `DriverStyleStrategy` (`Aggressive`, `Cautious`, `RuleFollowing`).
3. **Chaos & Disruption Engine:** Layer a configurable `ChaosProfile` (`0–100`) and 7 stackable `Scenario` implementations (`NORMAL`, `RUSH_HOUR`, `RAIN`, `HARTAL`, `VIP_CLOSURE`, `BROKEN_DOWN_BUS`, `WATERLOGGING`).
4. **Signal Control & Ambulance Priority:** Implement `FixedTimeStrategy` (`55s/35s`) and queue-responsive `AdaptiveStrategy` (`15–80s`), random DMP police overrides on `HYBRID` junctions, and automatic ambulance approach preemption (`<= 90 m`) with same-lane vehicle yielding (`< 35 m`).
5. **High-Frame-Rate WebGL Visualization & Telemetry:** Render 8 offline GeoJSON vector scenes with procedural `3x` (`36 px/m`) vehicle textures in PixiJS v8 while streaming `30 Hz` WebSocket snapshots to real-time Chart.js dashboards.
6. **Persistence & Empirical Calibration:** Store user-saved scenario setups (`ScenarioConfig`) and observed corridor speeds (`RealWorldObservation`) in an embedded H2 database, with one-click headless parameter auto-matching (`REAL_MATCHED`).

### Original Requirements vs. Actual Implementation
- **Original UI Architecture (Documented in `docs/report/Project_Report.md` & `docs/uml/architecture.mmd`):** Originally designed around a Leaflet tile map (`Esri Satellite`, `CARTO Light`, `OSM Street`) with an HTML5 Canvas overlay.
- **Actual Current Implementation:** Upgraded to a self-contained **React 18 + TypeScript + Vite 6 + PixiJS v8 (WebGL)** application rendering 8 offline OpenStreetMap vector GeoJSON scenes (`src/main/resources/network/scenes/*.geojson`) with zero external map tile runtime dependencies, plus an expanded Time-of-Day (`WEEKDAY`, `FRIDAY`, `WEEKEND`) and H2 Real-World Reference Auto-Match module (`edu.uiu.aoop.traffic.reference`).

---

## 6. Target Users

- **Computer Science & Software Engineering Students / Educators:** Studying applied OOP principles, GoF design patterns, Spring Boot WebSocket streaming, and full-stack Java + TypeScript system architecture (specifically CSE 2118 AOOP Lab).
- **Urban Transport Researchers & Planners:** Exploring microscopic traffic dynamics, queue spillbacks, and fixed vs. adaptive signal performance along Dhaka's Kazi Nazrul Islam Avenue corridor.
- **Policy & Traffic Operations Analysts:** Running headless what-if simulations of disruptions (rain, waterlogging, VIP closures, broken buses) and emergency vehicle preemption.

---

## 7. Key Features

1. **Authentic Kazi Nazrul Islam Avenue Graph:** 14 nodes, 26 directed one-way road segments, and 4 hybrid-controlled 4-arm intersections (`Farmgate`, `Karwan Bazar (SAARC Fountain)`, `Bangla Motor`, `Shahbag`) with multi-vertex OSM polyline geometry (`2,354.7 m` main southbound chain).
2. **8 Focused Scene Views & Corridor Overview Strip:** Instant camera switching across 4 junction scenes (`Farmgate`, `Karwan Bazar`, `Bangla Motor`, `Shahbag`) and 4 key arterial stretches/approaches (`Farmgate-Karwan`, `Karwan-Bangla`, `Bangla-Shahbag`, `Panthapath`) with an interactive SVG schematic strip and per-scene live mini-metrics (`In scene`, `Avg speed`, `Queue`).
3. **Offline Vector Base Map & High-Detail WebGL Roads:** Pre-bundled OpenStreetMap GeoJSON features (`building`, `park`, `water`, `footway`, `other_road`, `bridge_flyover`, `railway_metro`) rendered in PixiJS v8 alongside textured asphalt roads, sidewalks, curbs, dashed/assumed lane markings, zebra crossings, stop lines, SAARC Fountain roundabout island, and 3-aspect signal poles.
4. **6 Heterogeneous Dhaka Vehicle Classes (`3x` Procedural Sprites):** `Motorbike` (`27%`), `Rickshaw` (`22%`), `Car` (`20%`), `CNG` (`13%`), `Bus` (`3%`), and `Ambulance` (`1%`) rendered at `36 px/m` with realistic Dhaka bus liveries, rickshaw hoods, rider helmets, drop shadows, headlights, brake lights, and alternating red/blue ambulance lightbars.
5. **Dhaka Chaos Slider (`0–100`) & Driver Strategies:** Controls lateral lane drift (`0.00–0.55 m` plus `+0.45 m` gap-squeezing bonus), motorbike/rickshaw gap filtering (enabled at `chaos >= 35`), overtaking bonus (`+0.00–0.45`), red-light running (`0–22%`), and junction box creeping (`0–15%`).
6. **Fixed vs. Adaptive Signals, DMP Police Overrides & Ambulance Preemption:** Switch live between `FixedTimeStrategy` (`55s` main / `35s` cross) and queue-responsive `AdaptiveStrategy` (`15–80s`), observe probabilistic DMP police hand-control overrides (`8–15s`), and dispatch emergency ambulances that preempt signals within `90 m` and force vehicles ahead (`< 35 m`) to yield lanes.
7. **7 Stackable Dhaka Disruption Scenarios:** Live toggle buttons for `Normal`, `Rush Hour`, `Rain`, `Hartal`, `VIP Closure`, `Broken Bus`, and `Waterlogging`, with an automatic timestamped event log.
8. **Time-of-Day Clock & 24-Hour Headless Sweep:** Simulated clock (`00:00–23:59`) across `WEEKDAY`, `FRIDAY` (including Jummah prayer window), and `WEEKEND` profiles (`profiles/time-of-day.json`), plus a one-click 24-hour headless sweep (`24 x 120s` runs) plotted against published IST/SCIRP/BUET speed bands.
9. **Real-World Reference Check & Auto-Match (H2):** Persist observed hourly corridor speeds (e.g., from Google Maps typical traffic) in H2, compare them against hour-matched headless runs with `GREEN` (`<=10%`), `YELLOW` (`<=25%`), or `RED` (`>25%`) accuracy badges, and run a 36-combination grid search (`Auto-match`) to apply the `REAL_MATCHED` profile.
10. **H2 Setup Persistence, 120s What-If Comparator & Scripted Demo Mode:** Save/load/delete custom scenario configurations in H2, execute deterministic 120-second Fixed vs. Adaptive headless comparisons, click any vehicle to inspect and camera-follow it, or run a 5-stage (`175s`) guided **Demo Mode**.

---

## 8. Technology Stack

Only technologies verified in the existing codebase are listed below:

### Backend
| Category | Technology | Version / Details | Purpose |
| :--- | :--- | :--- | :--- |
| **Language** | Java | `17` (`maven.compiler.target=17`) | Core simulation, domain modeling, REST/WebSocket APIs |
| **Framework** | Spring Boot | `3.5.3` | Application container, DI, REST controllers, WebSocket, JPA |
| **Web & REST** | `spring-boot-starter-web` | `3.5.3` (Embedded Tomcat, Jackson) | HTTP REST endpoints (`/api/*`) and static bundle serving |
| **Real-Time Streaming** | `spring-boot-starter-websocket` | `3.5.3` (`TextWebSocketHandler`) | `30 Hz` push streaming of `SimulationSnapshot` over `/ws/simulation` |
| **Persistence / ORM** | `spring-boot-starter-data-jpa` | `3.5.3` (Hibernate / Jakarta Persistence) | Repository persistence for `ScenarioConfig` and `RealWorldObservation` |
| **Validation** | `spring-boot-starter-validation` | `3.5.3` | Bean validation starter included in `pom.xml` |
| **DevTools** | `spring-boot-devtools` | `3.5.3` (`runtime`, optional) | Fast local backend reload during development |
| **Annotation Processor** | Project Lombok | Managed by Spring Boot `3.5.3` | Configured in compiler annotation processor paths |

### Frontend (`frontend/`)
| Category | Technology | Version / Details | Purpose |
| :--- | :--- | :--- | :--- |
| **UI Library** | React & React DOM | `^18.3.1` | Component tree (`TopBar`, `SceneToolbar`, `MapStage`, `DashboardPanel`) |
| **Language** | TypeScript | `~5.7.2` (`strict: true`, `ES2022`) | Type-safe state, API client, and WebGL renderer |
| **Build Tool & Dev Server** | Vite & `@vitejs/plugin-react` | `^6.0.5` / `^4.3.4` | Fast HMR dev server (`:5173`) with `/api` & `/ws` proxy and production bundler |
| **2D WebGL Renderer** | PixiJS | `^8.6.6` | Hardware-accelerated WebGL scene canvas, procedural sprites, camera, lighting |
| **Charts & Telemetry** | Chart.js & `react-chartjs-2` | `^4.4.7` / `^5.3.0` | Live corridor speed, jam level, intersection queues, 24h sweep, what-if bars |
| **State Management** | Zustand | `^5.0.2` | Centralized reactive store (`useSimStore.ts`) |
| **Styling** | CSS Modules & Vanilla CSS | `App.module.css`, `theme.css` | Scoped dark-slate UI layout (`1fr 390px` workspace grid) |

### Database
| Category | Technology | Details | Purpose |
| :--- | :--- | :--- | :--- |
| **Database Engine** | H2 Database (`com.h2database:h2`) | In-memory (`jdbc:h2:mem:dhakatraffic;DB_CLOSE_DELAY=-1`) | Stores `scenario_configs` and `real_world_observations` tables; H2 console at `/h2-console` |

### Integrations & External Data Sources
| Integration | Type | Usage in Codebase |
| :--- | :--- | :--- |
| **OpenStreetMap / Overpass API** | Offline GeoJSON + Python Fetch Tool | Pre-bundled in `src/main/resources/network/` (`corridor.json`, `geometry.json`, `scenes/*.geojson`); refreshable via `tools/fetch_scenes_geojson.py` (`overpass-api.de` / `overpass.private.coffee`) |

### Development & Testing Tools
| Tool | Version / Location | Purpose |
| :--- | :--- | :--- |
| **Apache Maven** | `3.9.16` | Lifecycle build, dependency management, test runner |
| **`frontend-maven-plugin`** | `1.15.1` | Installs local Node `v20.18.1` and npm `10.8.2` into `frontend/node/` and builds `frontend/dist` |
| **JUnit 5 & Spring Test (`MockMvc`)** | `spring-boot-starter-test` | 7 unit, integration, and calibration test suites under `src/test/java` |
| **Windows Batch Scripts** | `run.bat`, `dev.bat`, `test.bat`, `verify-map.bat` | One-command build, execution, testing, and headless Chrome/Edge WebGL screenshot verification |

---

## 9. System Architecture

The application follows a layered, event-driven monolithic architecture where the compiled React/PixiJS frontend is packaged directly into Spring Boot's static classpath (`target/classes/static`) for single-port (`8080`) production execution, or served via Vite (`5173`) proxying `/api` and `/ws` during development.

```mermaid
flowchart LR
    subgraph Client["Browser Client (React 18 + TypeScript + Vite 6)"]
        UI["TopBar + SceneToolbar + DashboardPanel\n(Chart.js 4 + Controls)"]
        Store["Zustand Store\n(useSimStore.ts)"]
        Socket["WebSocket Hook\n(useSimulationSocket.ts)"]
        Pixi["PixiJS v8 WebGL Renderer\n(SceneRenderer.ts + vehicleSprites.ts)"]
    end

    subgraph WebLayer["Spring Boot Web Layer (Port 8080)"]
        HealthCtrl["HealthController\n(/api/health)"]
        NetCtrl["NetworkController\n(/api/network, /api/scenes/*)"]
        SimCtrl["SimulationController\n(/api/sim/*)"]
        CfgCtrl["ConfigController\n(/api/configs/*)"]
        RefCtrl["RealWorldReferenceController\n(/api/reference/*)"]
        WSBroad["WebSocketSimulationBroadcaster\n(/ws/simulation)"]
    end

    subgraph CoreLayer["Simulation & Domain Core (edu.uiu.aoop.traffic)"]
        Engine["SimulationEngine\n(30 Hz ScheduledExecutor & Headless)"]
        Comp["SimulationComparator\n(Headless Compare, 24h Sweep, Grid Match)"]
        RefSvc["RealWorldReferenceService\n(Calibration & Auto-Match)"]
        Metrics["MetricsCollector\n(SimulationListener Observer)"]
        Spawner["VehicleSpawner + VehicleFactory"]
        Domain["RoadNetwork + CoordinateConverter\nVehicles + TrafficSignals + Scenarios\nChaosProfile + JsonTimeOfDayProfile"]
    end

    subgraph DataLayer["Resources & Persistence"]
        Classpath[("Classpath JSON / GeoJSON\ncorridor.json, geometry.json,\nscenes.json, scenes/*.geojson,\nprofiles/time-of-day.json")]
        H2[("H2 In-Memory DB\nscenario_configs\nreal_world_observations")]
    end

    UI <-->|REST Fetch /api/*| SimCtrl
    UI <-->|REST Fetch /api/configs| CfgCtrl
    UI <-->|REST Fetch /api/reference| RefCtrl
    Socket <-->|GET /api/network & /api/scenes| NetCtrl
    WSBroad ==>|30 Hz JSON SimulationSnapshot| Socket
    Socket --> Store
    Store --> UI
    Store --> Pixi

    NetCtrl --> Domain
    NetCtrl --> Classpath
    SimCtrl --> Engine
    SimCtrl --> Comp
    CfgCtrl --> H2
    CfgCtrl --> Engine
    RefCtrl --> RefSvc
    RefSvc --> H2
    RefSvc --> Comp
    RefSvc --> Engine

    Engine --> Spawner
    Engine --> Domain
    Engine --> Metrics
    Engine --> WSBroad
    Comp --> Engine
    Domain --> Classpath
```

### Communication & Data Flow
1. **Startup & Graph Initialization:** `NetworkLoader` reads `corridor.json` and `geometry.json`, projects WGS84 coordinates to planar meters (`+x` East, `+y` South) using `CoordinateConverter`, and builds an immutable `RoadNetwork`. `SimulationEngine.init()` warms up the corridor for `750` ticks (`25.0 s` simulated rush-hour traffic) and starts a daemon thread ticking every `33 ms` (`30 Hz`).
2. **Initial Client Bootstrap:** On page load, `useSimulationSocket` fetches `/api/network`, `/api/scenes`, `/api/scenes/{id}/geojson`, and `/api/sim/state`, populating the Zustand store (`useSimStore`). `DashboardPanel` fetches `/api/reference`, `/api/configs`, and triggers an initial headless 24-hour weekday sweep (`POST /api/sim/run24h`).
3. **30 Hz Real-Time Loop:** Every tick (`dt = 1/30 s`), `SimulationEngine.step(dt)` updates the simulated clock, aggregates `ScenarioModifiers`, spawns vehicles with entry-lane clearance (`> 2.2 m`), advances `TrafficSignal` states (including DMP police overrides and ambulance preemption), moves vehicles along road polylines, and notifies registered `SimulationListener` observers (`MetricsCollector` and `WebSocketSimulationBroadcaster`).
4. **WebSocket Push & WebGL Interpolation:** `WebSocketSimulationBroadcaster` serializes the immutable `SimulationSnapshot` record to JSON and broadcasts it to all active `/ws/simulation` sessions. In the browser, `SceneRenderer` interpolates vehicle positions and headings over a `45 ms` window at `60 FPS` while `useSimStore` throttles Chart.js history updates to every `900 ms` (retaining the latest 35 points).

---

## 10. Existing Project Structure

```text
project-root/
│
├── .vscode/
│   └── settings.json
│
├── docs/
│   ├── calibration.md
│   ├── demo-script.md
│   ├── oop-concepts.md
│   ├── presentation/
│   │   └── Final_Presentation.pptx
│   ├── report/
│   │   ├── Project_Report.docx
│   │   └── Project_Report.md
│   ├── research/
│   │   ├── data-gaps.md
│   │   ├── dhaka-corridor-data.md
│   │   └── time-of-day-data.md
│   ├── screenshots/
│   │   ├── bangla-motor.png
│   │   ├── comparison.png
│   │   ├── farmgate.png
│   │   ├── live-check.png
│   │   ├── map.png
│   │   ├── pixi-bangla-motor.png
│   │   ├── pixi-farmgate-karwan.png
│   │   ├── pixi-farmgate.png
│   │   ├── pixi-karwan-bazar.png
│   │   ├── rain.png
│   │   ├── rush-hour.png
│   │   ├── scene-bangla-motor.png
│   │   ├── scene-farmgate-karwan.png
│   │   ├── scene-farmgate.png
│   │   ├── scene-karwan-bazar.png
│   │   └── time-of-day-reference.png
│   └── uml/
│       ├── architecture.mmd
│       ├── architecture.png
│       ├── class-diagram-engine.mmd
│       ├── class-diagram-engine.png
│       ├── class-diagram-signals-scenarios.mmd
│       ├── class-diagram-signals-scenarios.png
│       ├── class-diagram-vehicles.mmd
│       ├── class-diagram-vehicles.png
│       ├── sequence-tick.mmd
│       └── sequence-tick.png
│
├── frontend/
│   ├── index.html
│   ├── package.json
│   ├── package-lock.json
│   ├── tsconfig.json
│   ├── vite.config.ts
│   └── src/
│       ├── App.module.css
│       ├── App.tsx
│       ├── main.tsx
│       ├── vite-env.d.ts
│       ├── api/
│       │   └── client.ts
│       ├── components/
│       │   ├── DashboardPanel.tsx
│       │   ├── MapStage.tsx
│       │   ├── SceneToolbar.tsx
│       │   └── TopBar.tsx
│       ├── hooks/
│       │   └── useSimulationSocket.ts
│       ├── pixi/
│       │   ├── SceneRenderer.ts
│       │   └── vehicleSprites.ts
│       ├── store/
│       │   └── useSimStore.ts
│       ├── styles/
│       │   └── theme.css
│       └── types/
│           └── sim.ts
│
├── src/
│   ├── main/
│   │   ├── java/edu/uiu/aoop/traffic/
│   │   │   ├── DhakaTrafficSimulatorApplication.java
│   │   │   ├── config/
│   │   │   ├── factory/
│   │   │   ├── model/
│   │   │   ├── observer/
│   │   │   ├── persistence/
│   │   │   ├── reference/
│   │   │   ├── scenario/
│   │   │   ├── signal/
│   │   │   ├── simulation/
│   │   │   ├── state/
│   │   │   ├── strategy/
│   │   │   ├── vehicle/
│   │   │   └── web/
│   │   └── resources/
│   │       ├── application.properties
│   │       ├── network/
│   │       │   ├── corridor.json
│   │       │   ├── geometry.json
│   │       │   ├── scenes.json
│   │       │   └── scenes/
│   │       │       ├── bangla-motor.geojson
│   │       │       ├── bangla-shahbag.geojson
│   │       │       ├── farmgate-karwan.geojson
│   │       │       ├── farmgate.geojson
│   │       │       ├── karwan-bangla.geojson
│   │       │       ├── karwan-bazar.geojson
│   │       │       ├── panthapath-approach.geojson
│   │       │       └── shahbag.geojson
│   │       └── profiles/
│   │           └── time-of-day.json
│   └── test/
│       └── java/edu/uiu/aoop/traffic/
│           ├── DhakaTrafficSimulatorApplicationTests.java
│           ├── config/
│           │   ├── CoordinateConverterTest.java
│           │   └── NetworkLoaderTest.java
│           ├── model/
│           │   └── RoadNetworkBuilderTest.java
│           ├── persistence/
│           │   └── ScenarioConfigSmokeTest.java
│           ├── simulation/
│           │   └── SimulationEngineSmokeTest.java
│           └── web/
│               └── NetworkControllerTest.java
│
├── target/
│
├── tools/
│   └── fetch_scenes_geojson.py
│
├── .gitattributes
├── .gitignore
├── dev.bat
├── pom.xml
├── README.md
├── run.bat
├── test.bat
└── verify-map.bat
```

### Directory and Root File Purpose
- **`.vscode/`**: Workspace IDE configuration containing `settings.json` (`"java.compile.nullAnalysis.mode": "automatic"`).
- **`docs/`**: Comprehensive academic and technical documentation, including calibration logs (`calibration.md`), a 5-minute live presentation script (`demo-script.md`), OOP and GoF design pattern mappings (`oop-concepts.md`), final presentation slides (`presentation/Final_Presentation.pptx`), academic project reports (`report/Project_Report.md` & `.docx`), empirical Dhaka corridor research and data gap analyses (`research/`), verification screenshots (`screenshots/`), and Mermaid UML source/PNG diagrams (`uml/`).
- **`frontend/`**: React 18 + TypeScript + Vite 6 + PixiJS v8 single-page application. Contains `src/` source modules, local Node/npm installation directory (`frontend/node/`, git-ignored), dependencies (`frontend/node_modules/`, git-ignored), and compiled production assets (`frontend/dist/`, git-ignored and copied to `target/classes/static` during Maven build).
- **`src/main/`**: Backend Java 17 source code (`java/edu/uiu/aoop/traffic/` across 13 subpackages) and classpath resources (`resources/application.properties`, `network/` corridor/scene GeoJSON files, and `profiles/time-of-day.json`).
- **`src/test/`**: JUnit 5 and Spring Boot MockMvc automated test suite verifying context startup, equirectangular projection, OSM corridor loading, builder validation, H2 config CRUD, 30 Hz simulation stability, and empirical Rush Hour / Off-Peak speed calibration.
- **`target/`**: Maven build output directory containing compiled `.class` files (`classes/`, `test-classes/`), copied frontend bundle (`classes/static/`), and generated annotation sources.
- **`tools/`**: Contains `fetch_scenes_geojson.py`, a standalone Python 3 utility that queries the OpenStreetMap Overpass API to generate offline vector GeoJSON files for all 8 corridor scenes defined in `scenes.json`.
- **`.gitattributes`**: Git line-ending normalization (`* text=auto`).
- **`.gitignore`**: Excludes compiled Java artifacts (`target/`, `*.class`, `*.jar`), IDE directories (`.idea/`, `.vscode/`), frontend build/dependency folders (`frontend/node/`, `frontend/node_modules/`, `frontend/dist/`), OS files, and `config/local.properties`.
- **`pom.xml`**: Maven project configuration managing Spring Boot 3.5.3 dependencies, Java 17 compiler settings, `frontend-maven-plugin` Node/Vite build execution, and static resource packaging.
- **`dev.bat`**: Windows batch script that bootstraps local Node/npm if missing, starts the Spring Boot backend in a separate window on port `8080`, and runs the Vite hot-reload dev server on port `5173`.
- **`run.bat`**: Windows batch script that builds and runs the unified Spring Boot application on `http://localhost:8080`.
- **`test.bat`**: Windows batch script that runs `mvn clean test` (building the frontend and executing all Java tests).
- **`verify-map.bat`**: Automated verification script that probes `/api/health` and `/api/network` via `curl.exe` and captures a headless Chrome/Edge WebGL screenshot (`1400x900`) of any requested scene.

---

## 11. Application Modules

Below is the complete feature and module breakdown verified directly from the implementation:

### 11.1 Road Network & Spatial Projection Module
- **Purpose:** Models the physical Kazi Nazrul Islam Avenue corridor graph and converts between WGS84 geographic coordinates (`lat, lon`) and planar simulation meters (`x, y`).
- **Functionality & How It Works:**
  - `CoordinateConverter` uses an equirectangular projection (`EARTH_RADIUS_METERS = 6,371,000.0`) centered on the corridor bounding-box midpoint (`refLat = 23.748325, refLon = 90.39292`), shifted by `(minX, minY)` so all planar coordinates are non-negative with `+x` East and `+y` South (North at top).
  - `NetworkLoader` reads `corridor.json` (14 nodes, 26 directed one-way roads, 4 intersections) and `geometry.json` (multi-vertex OSM polylines), projects every node and shape vertex, and constructs an immutable `RoadNetwork` via `RoadNetworkBuilder`.
  - `RoadNetworkBuilder` enforces non-null/non-blank IDs, rejects duplicate IDs or self-loop roads, validates node/road foreign keys, and computes polyline `lengthMeters` via `Math.hypot`.
- **Related Files:** `model/RoadNetwork.java`, `model/RoadNetworkBuilder.java`, `model/Node.java`, `model/Road.java`, `model/RoadPoint.java`, `model/Intersection.java`, `model/ControlType.java`, `model/DataConfidence.java`, `config/CoordinateConverter.java`, `config/NetworkLoader.java`, `resources/network/corridor.json`, `resources/network/geometry.json`.
- **Related APIs:** `GET /api/network`, `GET /api/scenes`, `GET /api/scenes/{id}/geojson`.
- **Status:** Completed.

### 11.2 Heterogeneous Vehicle & Kinematics Module
- **Purpose:** Simulates 6 distinct Dhaka vehicle classes with realistic physical dimensions, top speeds, acceleration limits, car-following, gap filtering, and lane-changing behaviors.
- **Functionality & How It Works:**
  - `Vehicle` (abstract base class) implements 1D distance-along-polyline kinematics (`positionAlongRoad`) combined with continuous lateral lane offset (`3.0 m` lane width + `lateralDriftMeters`) and multi-segment polyline heading interpolation (`updateSpatialPosition`).
  - Enforces a `12.0 m` stop-line setback (`STOP_LINE_BUFFER_METERS`), safe car-following speed (`Math.sqrt(2 * maxAcceleration * availableGap)`), probabilistic overtaking (`overtake`), high-density queue friction (`reactToJam` scales speed by `0.85` when queue density `> 0.75`), and lane yielding for approaching ambulances (`yieldForAmbulance`).
  - Concrete subclasses customize physical attributes and override movement hooks:

| Vehicle Class | Share Weight | Dimensions (`L × W`) | Max Speed | Max Accel | Special Polymorphic Behavior |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`Motorbike`** | `27%` | `1.90 m × 0.75 m` | `55.0 km/h` | `2.50 m/s²` | `canFilterThroughGaps() = true` (`50%` tighter following gap, `1.4x` overtake probability, `+0.45 m` lateral squeeze) |
| **`Rickshaw`** | `22%` | `2.25 m × 1.10 m` | `12.0 km/h` | `0.75 m/s²` | `canFilterThroughGaps() = true` (non-motorized cycle rickshaw) |
| **`Car`** | `20%` | `4.40 m × 1.75 m` | `45.0 km/h` | `2.00 m/s²` | Standard lane-following passenger car |
| **`CNG`** | `13%` | `2.80 m × 1.35 m` | `42.0 km/h` | `1.60 m/s²` | Three-wheeler auto-rickshaw paratransit |
| **`Bus`** | `3%` | `10.0 m × 2.45 m` | `40.0 km/h` | `1.10 m/s²` | Overrides 5-arg `move(...)` for random `2–4 s` curbside `ParkedState` dwell stops; supports `triggerBreakdown(25.0s)` |
| **`Ambulance`** | `1%` | `5.20 m × 1.95 m` | `55.0 km/h` | `2.20 m/s²` | Always uses `AggressiveDriverStrategy`; triggers intersection green preemption within `90 m` and forces vehicles `< 35 m` ahead to yield |

- **Related Files:** `vehicle/Vehicle.java`, `vehicle/VehicleType.java`, `vehicle/Rickshaw.java`, `vehicle/CNG.java`, `vehicle/Bus.java`, `vehicle/Car.java`, `vehicle/Motorbike.java`, `vehicle/Ambulance.java`, `factory/VehicleFactory.java`, `factory/VehicleSpawner.java`, `state/VehicleState.java`, `state/MovingState.java`, `state/WaitingState.java`, `state/BrokenDownState.java`, `state/ParkedState.java`.
- **Related APIs:** `POST /api/sim/ambulance` (plus live vehicle array in `GET /api/sim/state` and `/ws/simulation`).
- **Status:** Completed (Note: see [Section 24](#24-in-progress-tasks) regarding the 5-arg vs. 8-arg `move(...)` overload in `Bus` and `Ambulance`).

### 11.3 Driver Style & Dhaka Chaos Module
- **Purpose:** Captures individual driver temperament and corridor-wide Dhaka lane indiscipline.
- **Functionality & How It Works:**
  - `VehicleSpawner` assigns `AggressiveDriverStrategy` (`35%` probability: `1.2 m` gap, `1.25x` accel, `65%` overtake, `85%` red-light compliance), `RuleFollowingDriverStrategy` (`40%` probability: `2.2 m` gap, `1.0x` accel, `35%` overtake, `98%` compliance), or `CautiousDriverStrategy` (`25%` probability: `3.5 m` gap, `0.80x` accel, `15%` overtake, `100%` compliance).
  - `ChaosProfile` (`0–100`, default `60`) scales lateral drift up to `0.55 m`, enables gap squeezing at `>= 35`, adds up to `+0.45` overtake bonus, and reduces red-light compliance by up to `22%` (floored at `35%`).
- **Related Files:** `strategy/DriverStyleStrategy.java`, `strategy/AggressiveDriverStrategy.java`, `strategy/CautiousDriverStrategy.java`, `strategy/RuleFollowingDriverStrategy.java`, `strategy/ChaosProfile.java`.
- **Related APIs:** `POST /api/sim/chaos?level={0..100}`.
- **Related Frontend Components:** `SceneToolbar.tsx` (Chaos range slider `0–100`).
- **Status:** Completed.

### 11.4 Traffic Signal Control & Hybrid DMP Police Override Module
- **Purpose:** Controls phase transitions across the 4 major corridor intersections (`I1` Farmgate, `I2` Karwan Bazar, `I3` Bangla Motor, `I4` Shahbag) with green-wave coordination offsets (`(i * 12.0) % 55.0 s`).
- **Functionality & How It Works:**
  - `TrafficSignal` partitions incoming roads into `mainApproachIds` (`R_MAIN_*`) and `crossApproachIds` and cycles through 6 stages: `MAIN_GREEN → MAIN_YELLOW (3s) → ALL_RED_TO_CROSS (2s) → CROSS_GREEN → CROSS_YELLOW (3s) → ALL_RED_TO_MAIN (2s)`.
  - `FixedTimeStrategy` uses fixed `55.0 s` main green and `35.0 s` cross green (`95.0 s` full cycle).
  - `AdaptiveStrategy` enforces `MIN_GREEN_SEC = 15.0` and `MAX_GREEN_SEC = 80.0`, switching early whenever the opposing approach queue exceeds the active green approach queue by more than `2` waiting vehicles.
  - Because all 4 intersections have `ControlType.HYBRID`, `TrafficSignal.update(...)` triggers random DMP police hand-control overrides (`probability = 0.0015 * dt` per tick) lasting `8.0–15.0 s` (`75%` probability of holding main corridor green).
  - `preemptForApproach(roadId)` immediately transitions the signal to green for an approaching emergency ambulance (`<= 90 m`).
- **Related Files:** `signal/TrafficSignal.java`, `signal/SignalPhase.java`, `strategy/SignalStrategy.java`, `strategy/FixedTimeStrategy.java`, `strategy/AdaptiveStrategy.java`.
- **Related APIs:** `POST /api/sim/strategy?type={FIXED|ADAPTIVE}`.
- **Related Frontend Components:** `TopBar.tsx` (Signal Strategy selector), `SceneRenderer.ts` (3-aspect signal head poles & optional phase indicators).
- **Status:** Completed.

### 11.5 Disruption Scenarios Module
- **Purpose:** Simulates Dhaka-specific weather, civic, and operational traffic disruptions that can be stacked dynamically at runtime.
- **Functionality & How It Works:**
  - `SimulationEngine` maintains an `EnumSet<ScenarioType>` and computes composite `ScenarioModifiers` each tick:

| Scenario (`ScenarioType`) | Class | Exact Effect in Code |
| :--- | :--- | :--- |
| **`NORMAL`** | `NormalScenario` | Resets active scenarios to baseline (`1.0x` multipliers, no closed roads) |
| **`RUSH_HOUR`** | `RushHourScenario` | `1.60x` spawn rate multiplier, `0.90x` speed multiplier |
| **`RAIN`** | `RainScenario` | `0.75x` speed multiplier, `0.70x` braking factor, `0.65x` motorbike spawn weight (riders sheltering) |
| **`HARTAL`** | `HartalScenario` | `0.35x` car weight, `0.25x` bus weight, `1.50x` rickshaw weight, `0.55x` overall spawn rate, closes `R_KB_W_IN` (Panthapath EB) |
| **`VIP_CLOSURE`** | `VipClosureScenario` | Closes `R_MAIN_SB_1` (Kazi Nazrul Islam Ave SB: Farmgate → Karwan Bazar) |
| **`BROKEN_DOWN_BUS`** | `BrokenDownBusScenario` | Immediately spawns a stalled bus (`BUS-STALL-*`) in lane 0 of `R_MAIN_SB_2` (Karwan Bazar → Bangla Motor) in `BrokenDownState` for `25.0 s` |
| **`WATERLOGGING`** | `WaterloggingScenario` | Slows `R_MAIN_SB_1` and `R_MAIN_NB_1` (Farmgate ↔ Karwan Bazar approaches) to `0.40x` speed |

- **Related Files:** `scenario/Scenario.java`, `scenario/ScenarioType.java`, `scenario/ScenarioModifiers.java`, `scenario/NormalScenario.java`, `scenario/RushHourScenario.java`, `scenario/RainScenario.java`, `scenario/HartalScenario.java`, `scenario/VipClosureScenario.java`, `scenario/BrokenDownBusScenario.java`, `scenario/WaterloggingScenario.java`.
- **Related APIs:** `POST /api/sim/scenarios/toggle?type={ScenarioType}`, `GET /api/sim/scenarios`.
- **Related Frontend Components:** `DashboardPanel.tsx` (Scenarios & Event Log section).
- **Status:** Completed.

### 11.6 Time-of-Day Profile & 24-Hour Headless Sweep Module
- **Purpose:** Models diurnal traffic demand and speed variations across `WEEKDAY`, `FRIDAY`, and `WEEKEND` day types and executes fast-forward 24-hour corridor sweeps.
- **Functionality & How It Works:**
  - `JsonTimeOfDayProfile` loads 24 hourly `(spawnMultiplier, speedMultiplier, label)` entries per `DayType` from `src/main/resources/profiles/time-of-day.json` (`baselineRushSpawnPerSecond = 8.5`) and linearly interpolates multipliers by minute of the hour.
  - `SimulationComparator.run24HourSweep(...)` runs 24 isolated headless simulations (`00:00` to `23:00`, `120.0 s` simulated duration each, `45.0 s` warmup, sampling every `15` ticks / `0.5 s`) and returns `DailySweepResult`.
- **Related Files:** `strategy/DayType.java`, `strategy/TimeOfDayProfile.java`, `strategy/JsonTimeOfDayProfile.java`, `simulation/SimulationComparator.java`, `resources/profiles/time-of-day.json`.
- **Related APIs:** `POST /api/sim/clock`, `POST /api/sim/profile`, `POST /api/sim/run24h`.
- **Related Frontend Components:** `SceneToolbar.tsx` (DayType & Time picker), `DashboardPanel.tsx` (24-Hour Run section & Chart.js band comparison chart).
- **Status:** Completed.

### 11.7 Real-World Reference Check & Auto-Match Module (H2)
- **Purpose:** Allows users to record empirical corridor speeds (e.g., from Google Maps or field observations) in H2, compare them against hour-matched headless runs, and auto-calibrate simulation parameters.
- **Functionality & How It Works:**
  - `RealWorldReferenceService` persists `RealWorldObservation` entities in H2 (`real_world_observations` table) and compares each entry against a cached `120.0 s` headless simulation (`seed = 42`) for that `DayType` and `hourOfDay`, computing `diffPct` and a `GREEN` (`<= 10%`), `YELLOW` (`<= 25%`), or `RED` (`> 25%`) badge.
  - `autoMatch()` performs a 36-run grid search across 6 spawn rates (`{1.4, 3.0, 5.0, 7.0, 8.5, 10.0}`) and 6 speed multipliers (`{0.45, 0.60, 0.72, 0.85, 0.98, 1.10}`), running `45.0 s` headless simulations for each pair, selecting the pair minimizing percentage error against the average observed speed, and applying it live to `SimulationEngine` as `TrafficProfile.REAL_MATCHED`.
- **Related Files:** `reference/RealWorldObservation.java`, `reference/RealWorldObservationRepository.java`, `reference/RealWorldReferenceService.java`, `reference/RealWorldReferenceController.java`.
- **Related APIs:** `GET /api/reference`, `POST /api/reference`, `DELETE /api/reference/{id}`, `POST /api/reference/auto-match`.
- **Related Frontend Components:** `DashboardPanel.tsx` (Real-World Check section).
- **Status:** Completed.

### 11.8 Scenario Setup Persistence (`ScenarioConfig`) & Headless What-If Comparator Module
- **Purpose:** Persists repeatable simulation setups in H2 and runs deterministic side-by-side signal strategy comparisons.
- **Functionality & How It Works:**
  - `ConfigController` saves, lists, loads, and deletes `ScenarioConfig` entities (`scenario_configs` table in H2) capturing `name`, `signalStrategy`, comma-separated `scenarios`, `spawnRate`, `trafficMix`, `driverStyleMix`, and `randomSeed`.
  - `SimulationComparator.compare(...)` runs two independent headless `SimulationEngine` instances (`Fixed` vs. `Adaptive`, default `120.0 s`, `seed = 42`) and generates a side-by-side `ComparisonResult` with an automated performance summary string.
- **Related Files:** `persistence/ScenarioConfig.java`, `persistence/ScenarioConfigRepository.java`, `web/ConfigController.java`, `simulation/SimulationComparator.java`, `web/SimulationController.java`.
- **Related APIs:** `GET /api/configs`, `POST /api/configs`, `POST /api/configs/{id}/load`, `DELETE /api/configs/{id}`, `POST /api/sim/compare`.
- **Related Frontend Components:** `DashboardPanel.tsx` (Save & Load Setup and What-If Comparison sections).
- **Status:** Completed.

### 11.9 PixiJS v8 WebGL Scene Renderer & Interactive UI Module
- **Purpose:** Provides a 60 FPS hardware-accelerated 2D visual simulation viewport and telemetry dashboard.
- **Functionality & How It Works:**
  - `SceneRenderer.ts` renders an offscreen `2048×2048` static canvas texture for the active scene's offline OSM GeoJSON features (`park`, `water`, `building` with drop shadows, `footway`, `other_road`), simulated roads (sidewalks, curbs, noise-textured asphalt, lane markings, stop lines, zebra crossings, Karwan Bazar roundabout fountain), elevated metro/flyover viaducts (`bridge_flyover`, `railway_metro`), and a scene border fade mask.
  - Dynamically renders 3-light traffic signal poles, optional curb-strip congestion lines and queue badges (`Q:n`), and smoothly interpolated (`45 ms` window) vehicle sprites with shadows, headlights, brake lights, and ambulance flashers.
  - Supports pointer drag panning (clamped to `85%` of scene radius), mouse-wheel / button zooming (`pxPerMeter` clamped to `[1.9–2.6, 8.5]`), click-to-select vehicle inspection card, camera follow mode, and a 5-stage (`175 s`) scripted **Demo Mode** (`TopBar.tsx`).
- **Related Files:** `frontend/src/pixi/SceneRenderer.ts`, `frontend/src/pixi/vehicleSprites.ts`, `frontend/src/components/MapStage.tsx`, `frontend/src/components/TopBar.tsx`, `frontend/src/components/SceneToolbar.tsx`, `frontend/src/components/DashboardPanel.tsx`.
- **Status:** Completed.

---

## 12. Backend Documentation

The backend is rooted in package `edu.uiu.aoop.traffic` (`src/main/java/edu/uiu/aoop/traffic/`) and organized into 13 focused subpackages, each documented with a `package-info.java`:

| Package | Classes / Interfaces / Records | Responsibility |
| :--- | :--- | :--- |
| `edu.uiu.aoop.traffic` | `DhakaTrafficSimulatorApplication` | `@SpringBootApplication` main entry point |
| `...config` | `CoordinateConverter`, `NetworkLoader`, `WebSocketConfig` | Equirectangular WGS84-to-meter projection, classpath JSON graph loader, `/ws/simulation` handler registration |
| `...model` | `RoadNetwork`, `RoadNetworkBuilder`, `Node`, `Road`, `RoadPoint`, `Intersection`, `ControlType`, `DataConfidence` | Immutable domain graph model and fluent validating builder |
| `...vehicle` | `Vehicle` (abstract), `VehicleType`, `Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, `Ambulance` | Vehicle kinematics, car-following, polyline spatial projection, gap filtering, ambulance yielding |
| `...state` | `VehicleState`, `VehicleStateType`, `MovingState`, `WaitingState`, `BrokenDownState`, `ParkedState` | Singleton State pattern objects governing movement eligibility |
| `...strategy` | `DriverStyleStrategy`, `AggressiveDriverStrategy`, `CautiousDriverStrategy`, `RuleFollowingDriverStrategy`, `ChaosProfile`, `SignalStrategy`, `FixedTimeStrategy`, `AdaptiveStrategy`, `DayType`, `TimeOfDayProfile`, `JsonTimeOfDayProfile` | Pluggable strategies for driver behavior, Dhaka chaos level, signal timing, and time-of-day demand curves |
| `...factory` | `VehicleFactory`, `VehicleSpawner`, `TrafficProfile` | Factory instantiation of vehicles, weighted route/type spawning (12 pre-validated corridor routes: 2 through-routes, 10 cross-turn routes), demand profiles |
| `...signal` | `TrafficSignal`, `SignalPhase` | Per-intersection 6-stage signal state machine, DMP hybrid police overrides, ambulance preemption |
| `...scenario` | `Scenario`, `ScenarioType`, `ScenarioModifiers`, `NormalScenario`, `RushHourScenario`, `RainScenario`, `HartalScenario`, `VipClosureScenario`, `BrokenDownBusScenario`, `WaterloggingScenario` | Pluggable environmental and operational disruptions |
| `...observer` | `SimulationListener`, `MetricsCollector`, `MetricsSnapshot` | Observer contract and live telemetry aggregator (speed, jam level `0–100`, queues, waits, completed count, ambulance travel time) |
| `...simulation` | `SimulationEngine`, `SimulationComparator`, `SimulationSnapshot` (`VehicleSnapshot`, `SignalSnapshot`) | 30 Hz real-time simulation loop, isolated headless engine factory, what-if comparator, 24h sweep runner |
| `...persistence` | `ScenarioConfig`, `ScenarioConfigRepository` | JPA entity and Spring Data repository for saved simulation configurations |
| `...reference` | `RealWorldObservation`, `RealWorldObservationRepository`, `RealWorldReferenceService`, `RealWorldReferenceController` | JPA entity, repository, headless hour-matching service, grid auto-matcher, and REST controller for real-world reference speeds |
| `...web` | `HealthController`, `NetworkController`, `SimulationController`, `ConfigController`, `WebSocketSimulationBroadcaster` | REST controllers and WebSocket broadcast observer |

### GoF Design Patterns Implemented
1. **Builder Pattern:** `RoadNetworkBuilder` validates node/road/intersection invariants and computes polyline lengths before constructing an immutable `RoadNetwork`.
2. **Factory Pattern:** `VehicleFactory.create(...)` centralizes creation of concrete `Vehicle` subclasses based on `VehicleType`.
3. **State Pattern:** `VehicleState` (`MovingState`, `WaitingState`, `BrokenDownState`, `ParkedState`) encapsulates vehicle lifecycle states without conditional sprawl.
4. **Strategy Pattern:** Applied across four orthogonal axes — `DriverStyleStrategy`, `SignalStrategy`, `Scenario`, and `TimeOfDayProfile` (modulated by `ChaosProfile`).
5. **Observer Pattern:** `SimulationListener` decouples `SimulationEngine` from `MetricsCollector` and `WebSocketSimulationBroadcaster`.

---

## 13. Frontend Documentation

The frontend (`frontend/`) is a strict TypeScript React 18 application bundled with Vite 6.

### Architecture & Key Files
- **`src/main.tsx` & `src/App.tsx`**: Mounts the React root, initializes `useSimulationSocket()`, and renders the shell layout (`TopBar`, `SceneToolbar`, and a 2-column `.workspace` grid containing `MapStage` and `DashboardPanel`).
- **`src/types/sim.ts`**: Defines TypeScript union types and interfaces mirroring backend Java records (`SimulationSnapshot`, `VehicleSnapshot`, `SignalSnapshot`, `MetricsSnapshot`, `RoadNetwork`, `SceneDef`, `SceneGeoJson`, `DailySweepResult`, `ComparisonResult`, `RealWorldRow`, `AutoMatchResult`, `ScenarioConfigDto`).
- **`src/api/client.ts`**: Typed `fetch` wrapper (`api`) exposing methods for all 24 backend REST operations.
- **`src/store/useSimStore.ts`**: Zustand global store holding connection status, road network, scene definitions, cached scene GeoJSON collections, latest `SimulationSnapshot`, view toggles (`showLanes`, `showCongestion`, `showTimers`, `showFps`), selected/followed vehicle IDs, per-scene mini metrics, rolling 35-point `chartHistory` (throttled to `900 ms`), 24h sweep results, H2 reference rows, H2 saved configs, and active demo captions.
- **`src/hooks/useSimulationSocket.ts`**: Reads `?scene=` or `?view=` URL query parameters (defaulting to `farmgate`), loads initial REST data, establishes a native `WebSocket` connection to `ws(s)://<host>/ws/simulation`, updates `useSimStore` on each JSON frame, and automatically reconnects after `1500 ms` on disconnect.
- **`src/pixi/vehicleSprites.ts`**: Generates high-resolution (`36 px/m`, `3x` scale) procedural Canvas 2D textures converted into PixiJS `Texture` objects (`6` car paint colors, `5` Dhaka bus liveries, `1` green CNG texture, `5` colourful rickshaw hoods, `4` motorbike rider helmet colors, `1` white/red-cross ambulance texture, plus radial headlight, brakelight, drop shadow, and red/blue flasher textures). Deterministic hashing (`hashVehicleIndex`) ensures each vehicle ID retains a consistent color/livery across ticks.
- **`src/pixi/SceneRenderer.ts`**: Manages the PixiJS v8 `Application` (`preference: "webgl"`, `antialias: true`, `resolution: Math.max(2, devicePixelRatio)`), layered scene containers (`staticBaseLayer`, `dynamicLayer`, `effectsLayer`), `45 ms` frame interpolation, camera pan/zoom clamping, vehicle hit-testing within `4.5 m`, and FPS measurement.
- **`src/components/TopBar.tsx`**: Displays backend connection status, playback controls (`Play`, `Pause`, `Reset`, `1x`, `2x`, `5x`), signal strategy selector (`Fixed`, `Adaptive`), `+ Ambulance` button, `Demo` / `Stop Demo` toggle (5-stage scripted sequence over `175 s`), and live tick telemetry.
- **`src/components/SceneToolbar.tsx`**: Renders the 8 scene selection buttons, simulated clock controls (`Weekday`/`Friday`/`Weekend` + time input + `Set` button), `Chaos` slider (`0–100`), and canvas overlay checkboxes (`Lanes`, `Show congestion`, `Timers`, `FPS`).
- **`src/components/MapStage.tsx`**: Hosts the PixiJS WebGL canvas, zoom buttons (`+`, `−`, `1:1`), top-left corridor schematic SVG & scene mini-metrics strip, optional FPS badge, selected vehicle inspection & `Follow`/`Unfollow` card, bottom-left vehicle/signal legend with dynamic meter scale bar (`10/25/50/100 m`), demo caption banner, and OSM attribution.
- **`src/components/DashboardPanel.tsx`**: Right-hand scrollable telemetry sidebar (`390px` wide) containing 6 KPI cards, 3 real-time Chart.js charts (Avg Speed line chart, Jam Level `0–100` line chart, Waiting Queue bar chart across the 4 intersections), and 6 collapsible `<details>` panels:
  1. *Calibration (vs Dhaka Research)*
  2. *24-Hour Run (Headless)*
  3. *Real-World Check (H2 Reference)*
  4. *Scenarios & Event Log*
  5. *Save & Load Setup (H2)*
  6. *What-If Comparison (120s Headless)*

---

## 14. Database Documentation

The application uses an embedded **H2 In-Memory Database** managed via **Spring Data JPA / Hibernate** (`spring.jpa.hibernate.ddl-auto=update`, `spring.jpa.open-in-view=false`).

### Database Configuration (`src/main/resources/application.properties`)
- **JDBC URL:** `jdbc:h2:mem:dhakatraffic;DB_CLOSE_DELAY=-1`
- **Driver:** `org.h2.Driver`
- **Username:** `sa`
- **Password:** *(empty)*
- **H2 Web Console:** Enabled at `http://localhost:8080/h2-console`

### Entities and Tables

#### 1. `scenario_configs` (`edu.uiu.aoop.traffic.persistence.ScenarioConfig`)
Stores user-saved simulation configurations for repeatable seeded experiments.

| Column / Field | Java Type | SQL / JPA Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `Long` | `@Id`, `IDENTITY` PK | Auto-increment primary key |
| `name` | `String` | `nullable = false` | Display name of the saved setup (e.g., `"Monsoon Adaptive Test"`) |
| `signalStrategy` | `String` | `nullable = false` | `"FIXED"` or `"ADAPTIVE"` |
| `scenarios` | `String` | `nullable = false` | Comma-separated `ScenarioType` values (e.g., `"RAIN,RUSH_HOUR"`) |
| `spawnRate` | `double` | `DOUBLE` | Vehicles spawned per second (e.g., `8.5`) |
| `trafficMix` | `String` | `length = 512` | Vehicle composition weights string (`"MOTORBIKE:27,RICKSHAW:22,..."`) |
| `driverStyleMix` | `String` | `length = 512` | Driver style distribution string (`"AGGRESSIVE:35,RULE_FOLLOWING:40,CAUTIOUS:25"`) |
| `randomSeed` | `long` | `BIGINT` | Deterministic PRNG seed (e.g., `42`) |

- **Repository:** `ScenarioConfigRepository extends JpaRepository<ScenarioConfig, Long>`

#### 2. `real_world_observations` (`edu.uiu.aoop.traffic.reference.RealWorldObservation`)
Stores user-entered real-world corridor speed observations by day type and hour of day.

| Column / Field | Java Type | SQL / JPA Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `Long` | `@Id`, `IDENTITY` PK | Auto-increment primary key |
| `dayType` | `DayType` | `@Enumerated(EnumType.STRING)` | `"WEEKDAY"`, `"FRIDAY"`, or `"WEEKEND"` |
| `hourOfDay` | `int` | Clamped `0..23` | Hour of the day (`0` to `23`) |
| `observedSpeedKmh` | `double` | Validated `0.1..120.0` | Observed average corridor speed in `km/h` |
| `note` | `String` | Optional text | User note (e.g., `"Morning office peak"`) |
| `source` | `String` | Optional text | Data source (e.g., `"Google Maps"`) |
| `createdAt` | `Instant` | `TIMESTAMP` | Creation timestamp (`Instant.now()`) |

- **Repository:** `RealWorldObservationRepository extends JpaRepository<RealWorldObservation, Long>` with custom query `findAllByOrderByDayTypeAscHourOfDayAsc()`.
- **Relationships:** Both tables are independent root entities with no foreign-key join relationships.

---

## 15. API Documentation

All endpoints are served from port `8080` without authentication requirements.

### 15.1 Health & Network Endpoints (`HealthController`, `NetworkController`)

| Method | Endpoint | Purpose | Parameters / Body | Response Format | Error Handling |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/health` | Service health check | None | `200 OK` — `{"status": "UP", "project": "Dhaka Traffic Chaos Simulator"}` | Standard Spring 500 on failure |
| `GET` | `/api/network` | Full road network graph (`nodes`, `roads`, `intersections`) | None | `200 OK` — `RoadNetwork` JSON (`14` nodes, `26` roads, `4` intersections) | Standard Spring error |
| `GET` | `/api/scenes` | Metadata for the 8 corridor scenes | None | `200 OK` — Contents of `network/scenes.json` | `404 NOT_FOUND` (`{}`) if resource missing |
| `GET` | `/api/scenes/{id}/geojson` | Offline OSM vector GeoJSON for scene `{id}` | Path: `id` (sanitized via `replaceAll("[^a-zA-Z0-9_-]", "")`) | `200 OK` — GeoJSON `FeatureCollection` | `404 NOT_FOUND` (empty `FeatureCollection`) if scene file missing |

### 15.2 Simulation Control & Headless Comparison Endpoints (`SimulationController`)

| Method | Endpoint | Purpose | Query Params / JSON Request Body | Response Format |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/sim/state` | Current simulation snapshot | None | `200 OK` — `SimulationSnapshot` JSON |
| `POST` | `/api/sim/start` | Resume/start 30 Hz simulation loop | None | `200 OK` — `SimulationSnapshot` JSON |
| `POST` | `/api/sim/pause` | Pause simulation loop | None | `200 OK` — `SimulationSnapshot` JSON |
| `POST` | `/api/sim/reset` | Reset vehicles, signals, metrics, and PRNG seed | None | `200 OK` — `SimulationSnapshot` JSON |
| `POST` | `/api/sim/speed` | Set playback speed multiplier | Query: `multiplier` (`1`, `2`, or `5`; default `1`) | `200 OK` — `SimulationSnapshot` JSON |
| `POST` | `/api/sim/strategy` | Switch traffic signal strategy | Query: `type` (`FIXED` or `ADAPTIVE`; default `FIXED`) | `200 OK` — `SimulationSnapshot` JSON |
| `POST` | `/api/sim/profile` | Set traffic demand profile | Query: `profile` (`RUSH_HOUR`, `OFF_PEAK`, `TIME_OF_DAY`, `REAL_MATCHED`; default `RUSH_HOUR`) | `200 OK` — `SimulationSnapshot` JSON |
| `POST` | `/api/sim/clock` | Set simulated day type and time (activates `TIME_OF_DAY`) | Query: `dayType` (`WEEKDAY`, `FRIDAY`, `WEEKEND`), `hour` (`0..23`), `minute` (`0..59`) | `200 OK` — `SimulationSnapshot` JSON |
| `POST` | `/api/sim/chaos` | Set Dhaka chaos level | Query: `level` (`0..100`; default `60`) | `200 OK` — `SimulationSnapshot` JSON |
| `POST` | `/api/sim/scenarios/toggle` | Toggle a disruption scenario on/off | Query: `type` (`NORMAL`, `RUSH_HOUR`, `RAIN`, `HARTAL`, `VIP_CLOSURE`, `BROKEN_DOWN_BUS`, `WATERLOGGING`) | `200 OK` — `SimulationSnapshot` JSON |
| `GET` | `/api/sim/scenarios` | List currently active scenarios | None | `200 OK` — `Set<ScenarioType>` JSON array |
| `POST` | `/api/sim/ambulance` | Dispatch an emergency ambulance on a main through-route | None | `200 OK` — `VehicleSnapshot` JSON |
| `POST` | `/api/sim/compare` | Run headless What-If comparison between two signal strategies | Optional JSON body `CompareRequest`: `{"strategyA": "FIXED", "strategyB": "ADAPTIVE", "scenariosA": ["RUSH_HOUR"], "scenariosB": ["RUSH_HOUR"], "durationSeconds": 120.0, "seed": 42}` (duration capped at `300.0 s`) | `200 OK` — `ComparisonResult` JSON (`labelA`, `metricsA`, `labelB`, `metricsB`, `durationSeconds`, `seed`, `summary`) |
| `POST` | `/api/sim/run24h` | Run 24-hour headless sweep (`00:00–23:00`) | Query: `dayType` (default `WEEKDAY`), `strategy` (default `FIXED`), `seed` (default `42`) | `200 OK` — `DailySweepResult` JSON (`dayType`, `seed`, `overallAvgSpeedKmh`, `hours[24]`) |

### 15.3 H2 Configuration Persistence Endpoints (`ConfigController`)

| Method | Endpoint | Purpose | Parameters / Request Body | Response & Error Handling |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/configs` | List all saved configurations | None | `200 OK` — `List<ScenarioConfig>` |
| `POST` | `/api/configs` | Save current or custom setup to H2 | Optional JSON `SaveConfigRequest`: `{"name", "signalStrategy", "scenarios", "spawnRate", "trafficMix", "driverStyleMix", "randomSeed"}` (defaults to live engine state if fields omitted) | `201 CREATED` — Saved `ScenarioConfig` JSON |
| `POST` | `/api/configs/{id}/load` | Load saved setup into live engine and reset | Path: `id` (`Long`) | `200 OK` — `SimulationSnapshot`; `404 NOT_FOUND` (`"Config not found"`) if ID does not exist |
| `DELETE` | `/api/configs/{id}` | Delete saved setup from H2 | Path: `id` (`Long`) | `204 NO_CONTENT`; `404 NOT_FOUND` (`"Config not found"`) if ID does not exist |

### 15.4 Real-World Reference & Auto-Match Endpoints (`RealWorldReferenceController`)

| Method | Endpoint | Purpose | Parameters / Request Body | Response & Error Handling |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/reference` | List all observations with hour-matched simulated speed comparisons | None | `200 OK` — `List<ComparisonRow>` (`id`, `dayType`, `hourOfDay`, `clock`, `observedSpeedKmh`, `simulatedSpeedKmh`, `diffPct`, `indicator`, `note`, `source`) |
| `POST` | `/api/reference` | Add an observed speed entry and compare against headless sim | JSON `AddObservationRequest`: `{"dayType": "WEEKDAY", "hourOfDay": 9, "observedSpeedKmh": 8.5, "note": "...", "source": "Google Maps"}` | `200 OK` — `ComparisonRow`; throws `IllegalArgumentException` if `observedSpeedKmh <= 0` or `> 120` |
| `DELETE` | `/api/reference/{id}` | Delete an observation from H2 | Path: `id` (`Long`) | `200 OK` (void) |
| `POST` | `/api/reference/auto-match` | Grid-search spawn & speed multipliers to match observations and apply `REAL_MATCHED` | None | `200 OK` — `AutoMatchResult` (`success`, `message`, `targetAvgSpeedKmh`, `matchedSimSpeedKmh`, `errorPct`, `matchedSpawnRate`, `matchedSpeedMultiplier`, `withinTenPercent`) |

### 15.5 WebSocket Endpoint (`WebSocketConfig`, `WebSocketSimulationBroadcaster`)
- **URL:** `ws://localhost:8080/ws/simulation` (or `wss://` over HTTPS)
- **Allowed Origins:** `*`
- **Direction:** Server-to-Client push (`TextMessage` JSON payload containing `SimulationSnapshot`).
- **Behavior:** Sends an immediate snapshot upon connection establishment (`afterConnectionEstablished`), followed by live broadcasts on every simulation tick (`30 Hz`).

---

## 16. Batch Scripts Documentation

The repository root contains four Windows batch scripts.

> **Important Note on Hardcoded Maven Path in Scripts:** `dev.bat`, `run.bat`, and `test.bat` invoke Maven via a developer-specific absolute path:
> `"C:\Users\mirri\AppData\Local\Programs\apache-maven-3.9.16\bin\mvn.cmd"`
> On machines where Maven is installed at a different location, run `mvn` directly from your terminal (see [Section 17](#17-maven-configuration) and [Section 20](#20-running-the-application)) or ensure Maven is available at that path.

### 16.1 `run.bat`
- **Purpose:** Starts the unified Spring Boot application (building the frontend into `target/classes/static` during the Maven lifecycle and launching Tomcat on port `8080`).
- **Actual Commands Executed:**
  ```bat
  @echo off
  cd /d "%~dp0"
  call "C:\Users\mirri\AppData\Local\Programs\apache-maven-3.9.16\bin\mvn.cmd" spring-boot:run
  if errorlevel 1 (
      echo.
      echo Application failed to start or exited with an error.
      pause
      exit /b %errorlevel%
  )
  ```
- **Prerequisites:** JDK 17+, Maven 3.9+.
- **Expected Result:** Compiles backend and frontend, warms up 25s of simulation traffic, and serves the application at `http://localhost:8080`.

### 16.2 `dev.bat`
- **Purpose:** Launches full-stack development mode with the Spring Boot backend on port `8080` and the Vite HMR frontend dev server on port `5173`.
- **Actual Execution Sequence:**
  1. Checks if `frontend\node\node.exe` exists; if not, runs `mvn.cmd frontend:install-node-and-npm` to download Node `v20.18.1` and npm `10.8.2` locally.
  2. Checks if `frontend\node_modules` exists; if not, prepends `%cd%\frontend\node` to `PATH` and runs `frontend\node\npm.cmd --prefix "%cd%\frontend" install`.
  3. Spawns a separate command window titled `"Dhaka Traffic Backend"` running `mvn.cmd spring-boot:run`.
  4. Prepends `%cd%\frontend\node` to `PATH` and executes `frontend\node\npm.cmd --prefix "%cd%\frontend" run dev` on `http://localhost:5173` (which proxies `/api` and `/ws` to `localhost:8080`).
- **Prerequisites:** JDK 17+, Maven 3.9+, internet connection on first run if `frontend/node` or `frontend/node_modules` are not yet installed.
- **Expected Result:** Live backend on `:8080` and instant hot-reloading React/PixiJS frontend on `http://localhost:5173`.

### 16.3 `test.bat`
- **Purpose:** Executes a clean Maven build (including frontend TypeScript typecheck + Vite production build) and runs all JUnit 5 test suites.
- **Actual Commands Executed:**
  ```bat
  @echo off
  cd /d "%~dp0"
  call "C:\Users\mirri\AppData\Local\Programs\apache-maven-3.9.16\bin\mvn.cmd" clean test
  exit /b %errorlevel%
  ```
- **Prerequisites:** JDK 17+, Maven 3.9+.
- **Expected Result:** Zero compilation errors, `frontend/dist` built and copied to `target/classes/static`, and all 9 JUnit test methods across 7 test classes passing with exit code `0`.

### 16.4 `verify-map.bat`
- **Purpose:** Verifies that a running simulator instance responds on `/api/health` and `/api/network` and captures a headless WebGL screenshot of a specified scene using Google Chrome or Microsoft Edge.
- **Arguments:**
  - `%~1` (`OUT_FILE`): Output screenshot path (default: `docs\screenshots\map.png`).
  - `%~2` (`SCENE`): Scene ID query parameter (default: `farmgate`).
  - `%~3` (`BASE`): Base mode variable (default: `vector`; parsed in script, while URL navigates to `http://localhost:8080/?scene=%SCENE%`).
- **Actual Execution Sequence:**
  1. Uses `curl.exe -s -o nul -w "%%{http_code}"` to verify `http://localhost:8080/api/health` returns HTTP `200`.
  2. Uses `curl.exe` to verify `http://localhost:8080/api/network` returns HTTP `200`.
  3. Searches standard Windows installation paths (`%ProgramFiles%`, `%ProgramFiles(x86)%`, `%LocalAppData%`) for `chrome.exe` or `msedge.exe`.
  4. Creates `docs\screenshots` if missing and runs headless browser with SwiftShader WebGL flags:
     `"%BROWSER%" --headless=new --use-gl=angle --use-angle=swiftshader --enable-webgl --enable-unsafe-swiftshader --user-data-dir="%TEMP%\dhaka-sim-browser" --virtual-time-budget=5000 --window-size=1400,900 --screenshot="%cd%\%OUT_FILE%" "http://localhost:8080/?scene=%SCENE%"`
  5. Verifies the output PNG file exists and exits with code `0`.
- **Prerequisites:** Application running on `http://localhost:8080`, `curl.exe` (included in Windows 10/11), and Chrome or Edge installed.

---

## 17. Maven Configuration

### Project Coordinates (`pom.xml`)
- **Parent POM:** `org.springframework.boot:spring-boot-starter-parent:3.5.3`
- **Group ID:** `edu.uiu.aoop`
- **Artifact ID:** `dhaka-traffic-simulator`
- **Version:** `0.0.1-SNAPSHOT`
- **Java Version:** `17` (`<java.version>17</java.version>`)

### Build Plugins & Lifecycle Integration
1. **`maven-compiler-plugin`**: Configures annotation processor path for `org.projectlombok:lombok`.
2. **`com.github.eirslett:frontend-maven-plugin:1.15.1`**: Bound to the `generate-resources` phase with `<workingDirectory>frontend</workingDirectory>` and `<installDirectory>frontend</installDirectory>`:
   - Execution `install node and npm`: Installs Node `v20.18.1` and npm `10.8.2` locally into `frontend/node/`.
   - Execution `npm install`: Runs `npm install` inside `frontend/`.
   - Execution `npm run build`: Runs `tsc --noEmit && vite build` inside `frontend/`, outputting to `frontend/dist/`.
3. **`maven-resources-plugin`**: Bound to the `process-resources` phase (`copy-frontend-build`); copies `frontend/dist` into `${project.build.outputDirectory}/static` (`target/classes/static`).
4. **`spring-boot-maven-plugin`**: Packages the executable Spring Boot fat JAR (excluding Lombok from the runtime bundle) and provides `spring-boot:run`.

### Verified Maven Commands
When `mvn` is on your system `PATH`:
```cmd
:: Run full frontend build + backend compilation + JUnit 5 test suite
mvn clean test

:: Start the application on http://localhost:8080
mvn spring-boot:run

:: Package a standalone executable JAR in target/dhaka-traffic-simulator-0.0.1-SNAPSHOT.jar
mvn clean package

:: Runbackend tests quickly without re-cleaning target/
mvn test
```

---

## 18. Installation and Setup

### 1. Prerequisites
- **Operating System:** Windows 10/11 (for `.bat` scripts), macOS, or Linux.
- **Java Development Kit (JDK):** Version **17** or newer (`java -version`).
- **Apache Maven:** Version **3.9+** (`mvn -version`).
- **Node.js & npm:** *Optional globally* — Maven's `frontend-maven-plugin` automatically downloads and uses an isolated Node `v20.18.1` and npm `10.8.2` binary inside `frontend/node/`.
- **Python 3:** *Optional* — Only required if you wish to re-fetch offline OpenStreetMap GeoJSON files using `tools/fetch_scenes_geojson.py` (all 8 scene `.geojson` files are already committed in `src/main/resources/network/scenes/`).

### 2. Project Setup
```cmd
git clone <repository-url>
cd dhaka-traffic-simulator
```

### 3. Dependency Installation
All backend Maven dependencies and local frontend Node/npm packages are installed automatically during the Maven `generate-resources` phase:
```cmd
mvn generate-resources
```
Or, to install frontend dependencies manually using the bundled local Node runtime:
```cmd
cd frontend
..\frontend\node\npm.cmd install
```

---

## 19. Environment Configuration

All application settings reside in `src/main/resources/application.properties`:

```properties
spring.application.name=dhaka-traffic-simulator
server.port=8080

# H2 In-Memory Database
spring.datasource.url=jdbc:h2:mem:dhakatraffic;DB_CLOSE_DELAY=-1
spring.datasource.driverClassName=org.h2.Driver
spring.datasource.username=sa
spring.datasource.password=

# H2 Console
spring.h2.console.enabled=true
spring.h2.console.path=/h2-console

# JPA / Hibernate
spring.jpa.hibernate.ddl-auto=update
spring.jpa.open-in-view=false
```

- **No External Secrets or API Keys Required:** The simulator runs 100% offline with bundled OSM vector GeoJSON and an embedded in-memory H2 database. No `.env` files, API tokens, or external database servers are needed.
- **Port Override (Optional):** To run on a different port, pass `-Dspring-boot.run.arguments="--server.port=9090"`.

---

## 20. Running the Application

### Mode A: Production Single-Server Mode (Port 8080)
Builds the React/PixiJS frontend into Spring Boot's static assets and serves both the UI and APIs on `http://localhost:8080`:
```cmd
mvn spring-boot:run
```
*(Or run `run.bat` if your Maven installation path matches the script).*

Open in your browser:
- **Main Simulator UI:** `http://localhost:8080`
- **Jump Directly to a Scene:** `http://localhost:8080/?scene=karwan-bazar` (supported IDs: `farmgate`, `karwan-bazar`, `bangla-motor`, `shahbag`, `farmgate-karwan`, `karwan-bangla`, `bangla-shahbag`, `panthapath-approach`)
- **H2 Database Console:** `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:dhakatraffic`, User: `sa`, Password: *blank*)

### Mode B: Full-Stack Hot-Reload Development Mode (Ports 8080 + 5173)
Run the backend on port `8080` and the Vite dev server on port `5173`:
1. Terminal 1 (Backend):
   ```cmd
   mvn spring-boot:run
   ```
2. Terminal 2 (Frontend):
   ```cmd
   cd frontend
   npm run dev
   ```
   Open `http://localhost:5173`. Vite automatically proxies `/api` to `http://localhost:8080` and `/ws` to `ws://localhost:8080`.

### Troubleshooting
- **`mvn.cmd` Not Found When Running `.bat` Files:** `run.bat`, `dev.bat`, and `test.bat` reference `"C:\Users\mirri\AppData\Local\Programs\apache-maven-3.9.16\bin\mvn.cmd"`. If your username or Maven path differs, run `mvn spring-boot:run` or `mvn clean test` directly in PowerShell/CMD.
- **Port 8080 Already in Use:** Stop any existing Java process occupying port `8080` (`netstat -ano | findstr :8080` and `taskkill /PID <pid> /F`).
- **WebGL Context Error in Headless/VM Environments:** Ensure hardware acceleration is enabled in your browser, or use `verify-map.bat` which passes `--use-gl=angle --use-angle=swiftshader --enable-webgl --enable-unsafe-swiftshader`.

---

## 21. Testing Guide

The test suite uses **JUnit 5 (Jupiter)** and **Spring Boot Test (`@SpringBootTest`, `@AutoConfigureMockMvc`, `MockMvc`)** under `src/test/java/edu/uiu/aoop/traffic/`.

### Existing Test Classes (7 Classes, 9 Test Methods)

| Test Class | Category | Test Methods & What They Verify |
| :--- | :--- | :--- |
| `DhakaTrafficSimulatorApplicationTests` | Integration / Web (`MockMvc`) | `contextLoadsAndHealthEndpointReturnsUp()`: Verifies Spring context loads and `GET /api/health` returns HTTP `200` with `status="UP"` and `project="Dhaka Traffic Chaos Simulator"`. |
| `CoordinateConverterTest` | Unit Test | `projectsOriginToZeroAndPlacesNorthAboveSouth()`: Verifies equirectangular projection places origin at `(0, 0)`, Farmgate north (`y` smaller) and west (`x` smaller) of Shahbag, and computes planar Euclidean distance within `2337.0 ± 40.0 m`. |
| `NetworkLoaderTest` | Integration Test (`@SpringBootTest`) | `corridorLoadsWithFourSignalizedIntersectionsAndAccurateCorridorLength()`: Verifies `RoadNetwork` bean loads 4 `HYBRID` signalized intersections (`Farmgate`, `Karwan Bazar (SAARC Fountain)`, `Bangla Motor`, `Shahbag`) with `MEDIUM` confidence and main southbound road length (`R_MAIN_SB_1 + R_MAIN_SB_2 + R_MAIN_SB_3`) within `<= 2%` of `2,352 m`. |
| `RoadNetworkBuilderTest` | Unit Test | 1. `rejectsDuplicateNodeRoadAndIntersectionIds()`<br>2. `rejectsRoadsAndIntersectionsWithMissingReferences()`<br>3. `buildsImmutableNetworkWithComputedLengthsAndLookups()` (verifies `300-400-500` triangle length calculation and `UnsupportedOperationException` on mutating collections). |
| `ScenarioConfigSmokeTest` | Integration / Persistence (`MockMvc`) | `saveListLoadAndDeleteScenarioConfig()`: Tests full lifecycle of `POST /api/configs` (`201 Created`), `GET /api/configs`, `POST /api/configs/{id}/load` (switches live strategy to `ADAPTIVE`), and `DELETE /api/configs/{id}` (`204 No Content`). |
| `SimulationEngineSmokeTest` | Integration & Calibration (`@SpringBootTest`) | 1. `runsOneHundredSimulationTicksWithoutExceptions()`: Steps `SimulationEngine` 100 ticks at `1/30 s` and verifies snapshot tick count `>= 100` and `4` active signals.<br>2. `verifiesCalibrationForRushHourAndOffPeakSeed42()`: Runs two `9,000`-tick (`300 s`) headless simulations with `seed = 42`, sampling post-60s speeds every 30 ticks, and asserts `RUSH_HOUR` falls in `[7.0, 15.0] km/h` and `OFF_PEAK` falls in `[20.0, 35.0] km/h`. |
| `NetworkControllerTest` | Integration / Web (`MockMvc`) | `getNetworkReturns200WithRealCorridorData()`: Asserts `GET /api/network` returns HTTP `200` with `14` nodes, `26` roads, and `4` intersections. |

### How to Execute Tests
```cmd
mvn clean test
```
*(Or run `test.bat` if your Maven binary path matches the script).*

### Missing or Incomplete Test Coverage
- **No Dedicated Unit Tests for `RealWorldReferenceService` / `RealWorldReferenceController`:** H2 reference speed CRUD and `/api/reference/auto-match` grid search are implemented in `src/main` but do not have a corresponding test class in `src/test`.
- **No Dedicated Unit Tests for `SimulationComparator` or `JsonTimeOfDayProfile`:** The 24-hour sweep (`POST /api/sim/run24h`) and `/api/sim/compare` endpoints are not directly covered by unit/MockMvc test classes.
- **No Automated Frontend Vitest/Jest Tests:** Frontend validation relies on strict TypeScript compilation (`tsc --noEmit` during `npm run build`) and headless browser screenshot verification (`verify-map.bat`).

---

## 22. Application Workflow

```mermaid
sequenceDiagram
    participant User as User / Browser
    participant UI as React + Zustand + Chart.js
    participant Pixi as PixiJS v8 SceneRenderer
    participant REST as Spring Boot REST Controllers
    participant WS as WebSocketBroadcaster (/ws/simulation)
    participant Engine as SimulationEngine (30 Hz)
    participant H2 as H2 In-Memory DB

    User->>UI: Open http://localhost:8080
    UI->>REST: GET /api/network, /api/scenes, /api/scenes/farmgate/geojson, /api/sim/state
    REST-->>UI: RoadNetwork + 8 Scenes + Vector GeoJSON + Initial Snapshot
    UI->>Pixi: Build 2048x2048 static base texture + procedural 3x vehicle textures
    UI->>WS: Connect ws://localhost:8080/ws/simulation
    UI->>REST: POST /api/sim/run24h (Initial 24h Weekday Sweep)
    REST-->>UI: DailySweepResult (24 hourly points)

    loop Every 33ms (30 Hz Tick)
        Engine->>Engine: step(1/30 s) — spawn, signals, ambulance preempt, move vehicles
        Engine->>WS: onSimulationTick(SimulationSnapshot)
        WS-->>UI: JSON SimulationSnapshot
        UI->>Pixi: Update vehicle targets (45ms smooth interpolation at 60 FPS)
        UI->>UI: Update KPI cards & Chart.js history (every 900ms)
    end

    User->>UI: Toggle Scenario / Drag Chaos Slider / Dispatch Ambulance
    UI->>REST: POST /api/sim/scenarios/toggle | /api/sim/chaos | /api/sim/ambulance
    REST->>Engine: Mutate live engine state & log event

    User->>UI: Add Real-World Speed & Click Auto-Match
    UI->>REST: POST /api/reference & POST /api/reference/auto-match
    REST->>H2: Save RealWorldObservation
    REST->>Engine: Run 36 headless grid simulations & apply REAL_MATCHED profile
```

---

## 23. Completed Tasks

### Project Setup & Build Configuration
- [x] **Maven Multi-Tool Build Pipeline** — Configured `pom.xml` with Spring Boot `3.5.3`, Java `17`, `frontend-maven-plugin` (`Node v20.18.1`, `npm 10.8.2`), and `maven-resources-plugin` to bundle `frontend/dist` into `target/classes/static`.
- [x] **Development & Verification Batch Scripts** — Created `run.bat`, `dev.bat`, `test.bat`, and `verify-map.bat` for Windows execution and headless WebGL screenshot capture.

### Backend Development
- [x] **Equirectangular Coordinate Projection** — Implemented `CoordinateConverter` converting between WGS84 `(lat, lon)` and local planar meters `(x, y)` with origin shifting.
- [x] **Immutable Road Network & Validating Builder** — Implemented `Node`, `Road`, `RoadPoint`, `Intersection`, `ControlType`, `DataConfidence`, `RoadNetwork`, and `RoadNetworkBuilder` with polyline length computation.
- [x] **OpenStreetMap Corridor Loader** — Created `NetworkLoader` loading 14 nodes, 26 directed roads, 4 hybrid intersections (`corridor.json`), and multi-vertex polylines (`geometry.json`).
- [x] **Heterogeneous Vehicle Hierarchy & Factory** — Implemented abstract `Vehicle` and 6 concrete subclasses (`Rickshaw`, `CNG`, `Bus`, `Car`, `Motorbike`, `Ambulance`) plus `VehicleFactory` and `VehicleSpawner` with 12 corridor routes.
- [x] **Vehicle Lifecycle State Pattern** — Implemented `VehicleState` (`MovingState`, `WaitingState`, `BrokenDownState`, `ParkedState`).
- [x] **Driver Style Strategies & Chaos Profile** — Implemented `AggressiveDriverStrategy`, `CautiousDriverStrategy`, `RuleFollowingDriverStrategy`, and `ChaosProfile` (`0–100`).
- [x] **Traffic Signal Controller & Signal Strategies** — Implemented 6-stage `TrafficSignal` with green-wave offsets, `FixedTimeStrategy` (`55s/35s`), `AdaptiveStrategy` (`15–80s`), random DMP police overrides, and ambulance preemption (`<= 90 m`).
- [x] **7 Dhaka Disruption Scenarios** — Implemented `NormalScenario`, `RushHourScenario`, `RainScenario`, `HartalScenario`, `VipClosureScenario`, `BrokenDownBusScenario`, and `WaterloggingScenario` with `ScenarioModifiers`.
- [x] **30 Hz Simulation Engine & Warmup** — Implemented `SimulationEngine` with 25-second startup warmup (`750` ticks), entry-lane spawn clearance check (`hasSpawnClearance`), lane overtaking, ambulance yielding, and headless factory methods.
- [x] **Observer Telemetry & WebSocket Broadcaster** — Implemented `SimulationListener`, `MetricsCollector`, and `WebSocketSimulationBroadcaster` (`/ws/simulation`).
- [x] **Time-of-Day Model & Headless Comparator** — Implemented `JsonTimeOfDayProfile` (`profiles/time-of-day.json` for `WEEKDAY`, `FRIDAY`, `WEEKEND`) and `SimulationComparator` (side-by-side strategy comparison, 24-hour sweep, and multiplier overrides).

### Database & API Development
- [x] **H2 Scenario Configuration Persistence** — Implemented `ScenarioConfig`, `ScenarioConfigRepository`, and `ConfigController` (`/api/configs` CRUD + live engine reload).
- [x] **H2 Real-World Reference Calibration & Auto-Match** — Implemented `RealWorldObservation`, `RealWorldObservationRepository`, `RealWorldReferenceService`, and `RealWorldReferenceController` (`/api/reference` CRUD + 36-combination headless `Auto-match`).
- [x] **REST Controllers for Health, Network, Scenes, and Simulation** — Implemented `HealthController`, `NetworkController`, and `SimulationController` (24 total HTTP endpoints across 5 controllers).

### Frontend & Tooling Development
- [x] **React 18 + TypeScript + Zustand Architecture** — Implemented typed API client (`client.ts`), central store (`useSimStore.ts`), and auto-reconnecting WebSocket hook (`useSimulationSocket.ts`).
- [x] **PixiJS v8 WebGL Scene Renderer & 3x Procedural Vehicle Sprites** — Implemented `SceneRenderer.ts` and `vehicleSprites.ts` rendering 8 offline OSM GeoJSON scenes, textured roads, 3-light signal poles, interpolated vehicles, headlights, brake lights, and ambulance flashers.
- [x] **Interactive Controls, Chart.js Dashboard & Scripted Demo Mode** — Implemented `TopBar.tsx`, `SceneToolbar.tsx`, `MapStage.tsx`, and `DashboardPanel.tsx` with 5 Chart.js charts, vehicle click-to-follow camera, and 5-stage guided Demo Mode.
- [x] **Offline Scene GeoJSON Fetcher Tool** — Created `tools/fetch_scenes_geojson.py` and generated all 8 `.geojson` scene files in `src/main/resources/network/scenes/`.

### Testing & Documentation
- [x] **Automated JUnit 5 & Calibration Test Suite** — Created 7 test classes verifying context startup, coordinate math, graph invariants, H2 CRUD, 30 Hz stability, and empirical Rush Hour (`8.58 km/h`) / Off-Peak (`23.13 km/h`) speed calibration.
- [x] **Comprehensive Research, UML & Academic Documentation** — Authored `docs/calibration.md`, `docs/demo-script.md`, `docs/oop-concepts.md`, `docs/research/*.md`, `docs/uml/*.mmd` + `.png`, `docs/report/Project_Report.md` + `.docx`, and `docs/presentation/Final_Presentation.pptx`.

---

## 24. In-Progress Tasks

The following items have partial implementations or minor discrepancies verified directly in the source code:

- [~] **Polymorphic `Bus` Curbside Dwell & `Ambulance` Red-Light Bypass in 8-Argument `Vehicle.move(...)`** — In `Bus.java` (lines 18–27) and `Ambulance.java` (lines 16–19), the overridden method signature is the 5-argument `move(double dt, Road currentRoad, Vehicle ahead, boolean signalRed, Random random)`. However, `SimulationEngine.step(double dt)` (line 476) calls the 8-argument overload `vehicle.move(dt, road, ahead, signalRed, effectiveSpeedMult, modifiers.getBrakingFactor(), chaosProfile, random)` defined on `Vehicle.java` (line 89), which does not delegate back to the 5-argument override. As a result, random mid-block bus `ParkedState` dwell stops and the `Ambulance` red-light bypass inside `move()` are bypassed during the main loop (ambulances still preempt signals to green within `90 m` via `TrafficSignal.preemptForApproach`, and broken-down buses still stall via `triggerBreakdown(25.0)`).
- [~] **Unconditional Overtake Trigger in `SimulationEngine.step(...)`** — In `SimulationEngine.java` (line 457), the overtake condition reads `if (random.nextDouble() < chaosProfile.getOvertakeBonus() || true)`, where `|| true` short-circuits the `ChaosProfile.getOvertakeBonus()` pre-check and delegates the probability roll solely to `Vehicle.overtake(...)` (`DriverStyleStrategy.getOvertakeProbability()`).
- [~] **Frontend vs. Backend `VehicleStateType` Enum Alignment** — Backend `VehicleStateType.java` defines `MOVING`, `WAITING`, `BROKEN_DOWN`, `PARKED`, whereas frontend `frontend/src/types/sim.ts` (line 2) declares `export type VehicleStateType = "MOVING" | "WAITING" | "YIELDING" | "COMPLETED"`. At runtime JSON strings render without error in the vehicle card, but the TypeScript union type does not list `"BROKEN_DOWN"` or `"PARKED"`.
- [~] **Saved `ScenarioConfig` Traffic & Driver Mix Reload** — `ConfigController.save(...)` persists `trafficMix` and `driverStyleMix` strings in H2, but `ConfigController.load(...)` (lines 74–97) only restores `signalStrategy`, `spawnRate`, `randomSeed`, and `scenarios` into `SimulationEngine` because `VehicleSpawner` weights (`WEIGHT_MOTORBIKE = 27.0`, etc.) are `static final` constants.
- [~] **`ChaosProfile.getJunctionBlockChance()` Integration** — `ChaosProfile.java` (line 39) defines `getJunctionBlockChance()` (`0.15 * normalized`), but it is not currently invoked inside `Vehicle.move(...)` or `SimulationEngine.step(...)`.
- [~] **Legacy Leaflet/Canvas References in `docs/`** — `docs/report/Project_Report.md`, `docs/demo-script.md`, and `docs/uml/architecture.mmd` still describe the earlier Leaflet + HTML5 Canvas frontend, whereas the actual application frontend (`frontend/`) has been migrated to React 18 + TypeScript + PixiJS v8 (WebGL) with offline vector GeoJSON scenes.

---

## 25. Pending Tasks

### Documented Data Gaps & Project Requirements (`docs/research/data-gaps.md` & `docs/report/Project_Report.md`)
- [ ] **Multi-Ring Roundabout Geometry for Karwan Bazar (SAARC Fountain)** — As noted in `corridor.json` and `Project_Report.md` Section 10, SAARC Sonargaon Circle is currently modeled as a single 4-arm signalized junction node (`N_KB`) with a visual roundabout island in `SceneRenderer.ts`, rather than a multi-node circular weaving ring.
- [ ] **Field-Verified Per-Intersection Signal Cycle Timings** — Replace assumed `55s/35s` static signal timings with field-measured or official DMP/DTCA/BUET phase tables if published (`docs/research/data-gaps.md` Item 1).
- [ ] **Pedestrian Crosswalk Demand Micro-Modeling** — Listed in `Project_Report.md` Section 10 as future corridor scope to model pedestrian jaywalking and zebra-crossing friction directly.

### Technical & Testing Gaps Identified in Codebase
- [ ] **Portable Maven Resolution in Root `.bat` Scripts** — Update `run.bat`, `dev.bat`, and `test.bat` to fall back to `mvn` on the system `PATH` when `"C:\Users\mirri\AppData\Local\Programs\apache-maven-3.9.16\bin\mvn.cmd"` is not present.
- [ ] **Automated Unit/Integration Tests for Reference & Comparator Endpoints** — Add JUnit 5 / MockMvc tests for `RealWorldReferenceController` (`/api/reference/*`), `SimulationComparator` (`/api/sim/compare`, `/api/sim/run24h`), and `JsonTimeOfDayProfile`.
- [ ] **Unused `spring-boot-starter-validation` Annotations** — `spring-boot-starter-validation` is declared in `pom.xml`, but request DTOs (`AddObservationRequest`, `SaveConfigRequest`, `CompareRequest`) currently rely on manual validation/defaults rather than `@Valid` / `@Min` / `@Max` annotations.

---

## 26. Known Issues and Limitations

1. **Simplified 1D-Along-Polyline Kinematics:** Vehicles track longitudinal distance (`positionAlongRoad`) along road polylines with continuous lateral lane offset (`laneOffset + lateralDriftMeters`), rather than full 2D rigid-body polygon collision physics.
2. **Assumed Empirical Parameters Where Dhaka Open Data Is Unpublished:** As documented in `docs/research/data-gaps.md` and `docs/research/time-of-day-data.md`, static signal cycle splits (`55s/35s`), missing OSM `maxspeed` tags (`"assumed": true` on 12 of 26 road segments), emergency vehicle share (`1%`), scenario multipliers, and the 24 hourly `spawnMultiplier`/`speedMultiplier` interpolation curves are engineering assumptions calibrated to match published IST/SCIRP/BUET anchor ranges.
3. **Karwan Bazar Roundabout Simplification:** SAARC Fountain is represented topologically as node `N_KB` rather than circulatory ring roads.
4. **In-Memory H2 Volatility:** Because H2 is configured with `jdbc:h2:mem:dhakatraffic`, saved `ScenarioConfig` setups and `RealWorldObservation` rows persist for the lifetime of the JVM process and reset when the Spring Boot server restarts.
5. **Hardcoded Developer Maven Path in Batch Files:** `run.bat`, `dev.bat`, and `test.bat` hardcode `C:\Users\mirri\AppData\Local\Programs\apache-maven-3.9.16\bin\mvn.cmd`.
6. **5-Arg vs. 8-Arg `Vehicle.move(...)` Overload Shadowing:** `Bus` random curbside stops and `Ambulance` red-light bypass inside `move(...)` are attached to the 5-argument overload rather than the 8-argument overload called by `SimulationEngine.step(...)`.
7. **Educational & Policy Scope:** Designed for interactive microscopic exploration and comparative what-if analysis (`MAX_VEHICLES = 550`), not city-wide macroscopic routing or real-time predictive traffic forecasting.

---

## 27. Development Roadmap

### Phase 1 — Completed
- [x] Ground-level OpenStreetMap corridor extraction (`Farmgate → Karwan Bazar → Bangla Motor → Shahbag`, `2,354.7 m`, 14 nodes, 26 roads, 4 intersections) and equirectangular projection.
- [x] Core OOP domain and 5 GoF design patterns (`Builder`, `Factory`, `State`, `Strategy`, `Observer`) in Java 17 / Spring Boot 3.5.3.
- [x] 6 Dhaka vehicle classes, 3 driver strategies, `ChaosProfile` (`0–100`), `Fixed` vs. `Adaptive` signals, DMP police overrides, ambulance preemption, and 7 disruption scenarios.
- [x] React 18 + TypeScript + Vite 6 + PixiJS v8 (WebGL) frontend with 8 offline vector GeoJSON scenes and procedural `3x` vehicle sprites.
- [x] Time-of-day clock (`WEEKDAY`, `FRIDAY`, `WEEKEND`), 24-hour headless sweep, H2 `ScenarioConfig` save/load, H2 `RealWorldObservation` reference checker, and 36-run grid `Auto-match` (`REAL_MATCHED`).
- [x] Automated JUnit 5 test suite and empirical calibration verification (`8.58 km/h` Rush Hour, `23.13 km/h` Off-Peak).

### Phase 2 — In Progress
- [~] Align `Bus` and `Ambulance` `move(...)` overrides with the 8-argument `Vehicle.move(...)` signature invoked by `SimulationEngine`.
- [~] Wire `ChaosProfile.getOvertakeBonus()` and `getJunctionBlockChance()` directly into vehicle movement and lane-changing rules.
- [~] Wire dynamic `trafficMix` and `driverStyleMix` restoration when loading a saved `ScenarioConfig` from H2.
- [~] Synchronize frontend `VehicleStateType` TypeScript union with backend `BROKEN_DOWN` and `PARKED` states.

### Phase 3 — Upcoming (Prioritized by Technical Dependency)
1. **Batch Script Portability Fix** *(Recommended)* — Detect `mvn` on system `PATH` in `run.bat`, `dev.bat`, and `test.bat` before falling back to local paths.
2. **Test Suite Expansion** *(Recommended)* — Add JUnit 5 tests for `RealWorldReferenceService`, `RealWorldReferenceController`, `SimulationComparator` (`run24HourSweep`, `compare`), and `JsonTimeOfDayProfile`.
3. **File-Backed H2 Option** *(Recommended)* — Support optional file-backed H2 persistence (`jdbc:h2:file:./data/dhakatraffic`) so user-entered reference observations and saved configs survive server restarts.

### Phase 4 — Future Enhancements (Documented in `docs/report/Project_Report.md`)
- Multi-node circular roundabout geometry for Karwan Bazar (SAARC Fountain).
- Pedestrian crosswalk demand and informal bus-bay friction modeling.
- Multi-corridor network expansion (e.g., Bijoy Sarani, Moghbazar, Science Lab, and Elevated Expressway ramp junctions).
- Live Dhaka traffic camera or GPS probe feed ingestion.

---

## 28. Future Improvements

- **2D Sub-Lane Lateral Physics:** Evolve from discrete lane index + `lateralDriftMeters` to continuous 2D sub-lane strip packing to model Dhaka's non-lane-based queues at intersections even more faithfully.
- **Per-Hour Dynamic Vehicle Mix:** Allow `profiles/time-of-day.json` to vary vehicle class weights by hour (e.g., late-night freight trucks, peak-hour office buses, restricted main-road rickshaw hours).
- **Signal Countdown Timers in WebGL Overlay:** Expose remaining phase seconds in `SignalSnapshot` so `SceneRenderer`'s `Timers` toggle displays numeric countdowns alongside the `G` / `Y` / `R` phase indicator.
- **CSV / JSON Export of Telemetry & 24h Sweeps:** Allow researchers to download 24-hour sweep results and live metrics history directly from `DashboardPanel.tsx`.

---

## 29. Contributing Guidelines

1. **Preserve Project Structure & Architectural Boundaries:** Keep domain logic inside `edu.uiu.aoop.traffic.*` decoupled from the Spring web layer (`edu.uiu.aoop.traffic.web`) and frontend rendering (`frontend/src/pixi/`).
2. **Maintain Deterministic Calibration (`seed = 42`):** Any changes to vehicle kinematics, signal timings, or `TrafficProfile` parameters must keep `SimulationEngineSmokeTest.verifiesCalibrationForRushHourAndOffPeakSeed42()` passing within the published research targets (`7–15 km/h` Rush Hour, `20–35 km/h` Off-Peak).
3. **Document Empirical Sources vs. Assumptions:** Every new corridor parameter must cite an OpenStreetMap or published Dhaka transport study source in `docs/research/` or be explicitly marked as an **ASSUMPTION** in code and `docs/research/data-gaps.md`.
4. **Verify Full Build Before Submitting Changes:**
   - Run `mvn clean test` (verifies both TypeScript strict compilation `tsc --noEmit` and all JUnit 5 tests).
   - Start the app and run `verify-map.bat` to confirm headless WebGL scene rendering.

---

## 30. License

- **Project Source Code:** Not identified in the existing codebase (developed as an academic project for **CSE 2118 — Advanced Object Oriented Programming Lab** at **United International University (UIU)**).
- **Map & Corridor Geometry Attribution:** Road polylines (`corridor.json`, `geometry.json`) and offline scene vector features (`src/main/resources/network/scenes/*.geojson`) are extracted from **© OpenStreetMap contributors** and licensed under the **Open Database License (ODbL)**.
