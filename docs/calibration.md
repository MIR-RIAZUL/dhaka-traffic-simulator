# Calibration Notes — Dhaka Corridor Simulator

This document records the tuned simulation parameters calibrated against [dhaka-corridor-data.md](research/dhaka-corridor-data.md).

## Target Ranges

| Profile | Research Target Speed | Sources |
| :--- | :--- | :--- |
| **Rush Hour** | **7–15 km/h** (7–10 km/h on Kazi Nazrul Islam Ave, 7–15 km/h central Dhaka) | IST Study, SCIRP Study |
| **Off-Peak** | **20–35 km/h** | BUET Corridor Study |

## Tuned Parameters

| Parameter | Rush Hour (`RUSH_HOUR`) | Off-Peak (`OFF_PEAK`) | Rationale |
| :--- | :--- | :--- | :--- |
| `spawnsPerSecond` (`TrafficProfile`) | `8.5 veh/s` | `2.0 veh/s` | Builds 400–550 vehicles across the 2.35 km corridor & side arms during rush hour while respecting physical entry-lane clearance (`hasSpawnClearance`). |
| `baseSpeedMultiplier` (`TrafficProfile`) | `0.68` | `0.92` | Captures unmodeled curbside friction (pedestrians, informal stops, lane-less weaving) on Kazi Nazrul Islam Ave. |
| `MAX_VEHICLES` (`SimulationEngine`) | `550` | `550` | Prevents unbounded memory/CPU growth while maintaining realistic rush-hour saturation. |
| `chaosLevel` (`ChaosProfile` default) | `60` | `60` | Models moderate-high Dhaka lane drift (`0.33 m`), motorbike/rickshaw gap squeezing, overtaking bonus (`+0.27`), and red-light creep (`13.2%`). |
| `STOP_LINE_BUFFER_METERS` | `12.0 m` | `12.0 m` | Realistic stop-line setback behind intersection zebra crossings. |
