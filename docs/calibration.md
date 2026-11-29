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

## Time-of-Day Model & Real-World Reference Calibration

Because no usable free live traffic API exists for Dhaka, calibration combines published corridor speed anchors with a user-entered real-world reference table:

- **Hourly pattern source (`src/main/resources/profiles/time-of-day.json`, documented in [time-of-day-data.md](research/time-of-day-data.md)):**
  - **Real published data:** Peak-hour corridor speeds (`7–10 km/h`), off-peak speeds (`20–35 km/h`), weekday morning (`08:00–11:00`) and evening (`17:00–21:00`) peak windows, and Friday's lighter overall flow with a localized Jummah dip (`12:30–14:30`) from BUET, IST, SCIRP, and DTCA studies. The University of Dhaka `Dhaka_Traffic_Data` Mendeley repository (`10.17632/phkvy2xwrt.1`) provides city-wide spatial graph matrices and congestion indices (`traffic_mci_2026.csv`), but does not publish a Farmgate–Shahbag hourly `km/h` table.
  - **Assumptions:** The 24 hourly `spawnMultiplier` and `speedMultiplier` values for `WEEKDAY`, `FRIDAY`, and `WEEKEND` are **ASSUMPTIONS** interpolated to match the published anchor windows. Signal phase timings (`Fixed` 55s/35s or `Adaptive`) and vehicle mix percentages also remain static assumptions across all hours.
- **Manual Real-World Check (H2) & Auto-Match (`REAL_MATCHED`):**
  - In the **Real-World Check** panel, users enter observed corridor speeds (e.g., from Google Maps typical traffic) by day type and hour, stored in H2 (`real_world_observations`).
  - Each entry is compared against a deterministic headless simulation (`seed = 42`) for that same day type and hour, showing `%` difference and a `GREEN` (`≤10%`), `YELLOW` (`≤25%`), or `RED` (`>25%`) indicator.
  - Clicking **Auto-match** runs headless simulations via `SimulationComparator` (`seed = 42`) to find the spawn and speed multipliers that best match the entered real-world speeds and applies them as the `REAL_MATCHED` profile.
