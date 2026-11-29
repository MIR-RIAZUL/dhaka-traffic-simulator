# Calibration Notes — Dhaka Corridor Simulator

This document records the tuned simulation parameters calibrated against [dhaka-corridor-data.md](research/dhaka-corridor-data.md) using deterministic `seed = 42` over a 5-simulated-minute (`300 s`) headless run, averaging speed after the first `60 s` warmup (`t = 60 s` to `300 s`).

## Target Ranges & Measured Results

| Profile | Research Target Speed | Measured Simulated Speed (`seed = 42`) | Status | Sources |
| :--- | :--- | :--- | :--- | :--- |
| **Rush Hour (`RUSH_HOUR`)** | **7–15 km/h** (`7–10 km/h` on Kazi Nazrul Islam Ave) | **8.58 km/h** | IN RANGE | IST Study, SCIRP Study |
| **Off-Peak (`OFF_PEAK`)** | **20–35 km/h** | **23.13 km/h** | IN RANGE | BUET Corridor Study |

## Tuned Parameters

| Parameter | Rush Hour (`RUSH_HOUR`) | Off-Peak (`OFF_PEAK`) | Rationale |
| :--- | :--- | :--- | :--- |
| `spawnsPerSecond` (`TrafficProfile`) | `8.5 veh/s` | `1.4 veh/s` | Rush hour saturates the 2.35 km corridor and side arms while respecting entry-lane clearance (`hasSpawnClearance`); off-peak keeps signal queues light so corridor speeds average `23.13 km/h`. |
| `baseSpeedMultiplier` (`TrafficProfile`) | `0.68` | `1.00` | Captures unmodeled rush-hour curbside friction (pedestrians, informal stops, lane-less weaving) while allowing nominal free-flow speeds off-peak. |
| `MAX_VEHICLES` (`SimulationEngine`) | `550` | `550` | Caps active vehicles for smooth 30 Hz WebSocket/canvas performance. |
| `chaosLevel` (`ChaosProfile` default) | `60` | `60` | Models Dhaka lane drift (`0.33 m`), motorbike/rickshaw gap squeezing, overtaking bonus (`+0.27`), and red-light creep (`13.2%`). |
| `STOP_LINE_BUFFER_METERS` | `12.0 m` | `12.0 m` | Stop-line setback behind intersection zebra crossings. |
