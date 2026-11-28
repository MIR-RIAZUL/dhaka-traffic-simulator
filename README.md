# Dhaka Traffic Chaos Simulator

A Spring Boot 3.x + plain HTML/CSS/JS simulation project for modeling Dhaka traffic dynamics.

## Tech Stack
- **Backend:** Java 17, Maven, Spring Boot 3.5.3 (Web, WebSocket, Data JPA, H2, Lombok, Validation, DevTools, Test)
- **Frontend:** Plain HTML, CSS, and JavaScript served from `src/main/resources/static`

## How to Run

1. Run tests:
   ```bash
   mvn clean test
   ```
2. Start the application:
   ```bash
   mvn spring-boot:run
   ```
3. Open in your browser:
   - Frontend: `http://localhost:8080`
   - Health API: `http://localhost:8080/api/health`
   - H2 Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:dhakatraffic`, user: `sa`, empty password)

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
