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

## 24-Hour Weekday Peak & Off-Peak Tuning (`seed = 42`, `FIXED`)

Initially, `SimulationComparator.runHeadlessForHour` ran `60.0 s` and took a single-tick snapshot at `t = 60 s`, which produced weekday peak speeds of `13.2–16.7 km/h` (above the published `7–10 km/h` range) and single-tick red-light dips at `02:00`/`03:00` (`15.6 km/h`).

1. **Sweep window update (`SimulationComparator.java` & `RealWorldReferenceService.java`):**
   - **Before:** `60.0 s` run (`45.0 s` in `RealWorldReferenceService`), single final-tick `MetricsSnapshot`.
   - **After:** `120.0 s` run, averaging `avgSpeedKmh` and `jamLevel` every `15` ticks (`0.5 s`) after a `45.0 s` warmup.

2. **Weekday multiplier tuning (`src/main/resources/profiles/time-of-day.json`):**

| Hour | `spawnMultiplier` (Before → After) | `speedMultiplier` (Before → After) | Sim Speed Before (km/h) | Sim Speed After (km/h) | Published / Assumed Band (km/h) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `06:00` | `0.25 → 0.18` | `0.98 → 1.04` | `20.1` | `25.2` | `20–35` (Published off-peak) |
| `07:00` | `0.55 → 0.55` | `0.92 → 0.72` | `23.2` | `16.3` | `12–22` (ASSUMPTION) |
| `08:00` | `0.92 → 1.00` | `0.72 → 0.40` | `16.7` | `8.6` | `7–10` (Published peak) |
| `09:00` | `1.00 → 1.15` | `0.68 → 0.38` | `14.4` | `7.7` | `7–10` (Published peak) |
| `10:00` | `0.95 → 1.05` | `0.70 → 0.42` | `13.2` | `8.6` | `7–10` (Published peak) |
| `11:00` | `0.70 → 0.75` | `0.78 → 0.58` | `14.4` | `11.2` | `10–18` (ASSUMPTION) |
| `12:00` | `0.62 → 0.65` | `0.82 → 0.68` | `15.5` | `17.6` | `14–24` (ASSUMPTION) |
| `13:00` | `0.58 → 0.60` | `0.84 → 0.72` | `18.4` | `14.8` | `14–24` (ASSUMPTION) |
| `14:00` | `0.55 → 0.58` | `0.84 → 0.74` | `21.4` | `15.5` | `14–24` (ASSUMPTION) |
| `15:00` | `0.65 → 0.68` | `0.80 → 0.65` | `18.1` | `15.1` | `14–24` (ASSUMPTION) |
| `16:00` | `0.85 → 0.90` | `0.74 → 0.50` | `14.9` | `11.5` | `10–18` (ASSUMPTION) |
| `17:00` | `1.00 → 1.10` | `0.68 → 0.40` | `14.4` | `7.9` | `7–10` (Published peak) |
| `18:00` | `1.05 → 1.20` | `0.64 → 0.36` | `14.6` | `8.6` | `7–10` (Published peak) |
| `19:00` | `1.02 → 1.15` | `0.66 → 0.38` | `13.8` | `7.4` | `7–10` (Published peak) |
| `20:00` | `0.90 → 1.05` | `0.70 → 0.38` | `14.3` | `9.0` | `7–10` (Published peak) |
| `21:00` | `0.65 → 0.65` | `0.80 → 0.68` | `18.1` | `17.3` | `12–22` (ASSUMPTION) |
| `22:00` | `0.35 → 0.30` | `0.92 → 0.94` | `26.0` | `21.7` | `20–35` (Published off-peak) |
| `23:00` | `0.18 → 0.16` | `0.98 → 1.00` | `21.2` | `27.9` | `20–35` (Published off-peak) |

Result: **24 of 24 hours in range** (`24h` weekday average: `16.8 km/h`; morning peak `7.7–8.6 km/h`, evening peak `7.4–9.0 km/h`, off-peak `21.7–27.9 km/h`).

## Realism Model Upgrade (IDM, Continuous Lateral, Pedestrians & `--validate`)

After upgrading car-following to the **Intelligent Driver Model (IDM)** (`IdmParams`, `IdmModel`), continuous lateral gap-filtering, crossing/jaywalking pedestrians (`PedestrianManager`), bus stop dwell (`BUS_STOPS`), and curbside encroachment (`ENCROACHMENT`), parameters were re-calibrated and verified across 10 random seeds (`42–51`) via `ValidationRunner` (`--validate`):

- **`TrafficProfile.RUSH_HOUR` & `OFF_PEAK`:** `RUSH_HOUR` `baseSpeedMultiplier` `0.68 → 0.94` (to keep 300s `seed=42` rush-hour average inside `7–10 km/h` with realistic Dhaka pedestrian crossing volumes); `OFF_PEAK` `spawnsPerSecond` `1.4 → 0.75 veh/s`, `baseSpeedMultiplier` `1.00 → 1.28`, and off-peak pedestrian demand multiplier `0.25` (**ASSUMPTION**) to keep off-peak speeds inside `20–35 km/h` alongside `11 km/h` rickshaws.
- **Weekday peak `speedMultiplier` (`time-of-day.json`, tuned for realistic Dhaka pedestrian density):** `08:00` (`0.44 → 0.50`), `09:00` (`0.43 → 0.50`), `10:00` (`0.45 → 0.51`), `17:00` (`0.44 → 0.50`), `18:00` (`0.41 → 0.48`), `19:00` (`0.43 → 0.50`), `20:00` (`0.43 → 0.50`). Note: these multipliers are **tuned** rather than directly measured from a field table so that weekday peak averages stay inside the published `7–10 km/h` band under realistic pedestrian crossing loads.
- **Published Data vs. Tuned vs. Assumptions:**
  - **Published Data:** Peak corridor speed (`7–10 km/h`, IST/SCIRP), off-peak speed (`20–35 km/h`, BUET), Karwan Bazar (`7,404 ped/h`) and Shahbag (`7,140 ped/h`) peak pedestrian crossing volumes (BUET/ResearchGate), South Asian mixed-traffic discharge headways (`1.0–1.5 s` physical mixed, `1.2–2.8 s/lane`), and LWR urban stop-and-go shockwave range (`-12 to -25 km/h`).
  - **Tuned Parameters:** `TrafficProfile.RUSH_HOUR(8.5, 0.94)`, `TrafficProfile.OFF_PEAK(0.75, 1.28)`, and `time-of-day.json` hourly multipliers.
  - **Labeled Assumptions:**
    - IDM defaults per class (`IdmParams`): `RICKSHAW` (`11 km/h`, `T=0.95s`, `s0=0.85m`), `MOTORBIKE` (`52 km/h`, `T=0.85s`, `s0=0.75m`), `CNG` (`42 km/h`, `T=0.98s`, `s0=1.10m`), `CAR` (`45 km/h`, `T=1.20s`, `s0=1.60m`), `BUS` (`38 km/h`, `T=1.55s`, `s0=2.20m`), `AMBULANCE` (`55 km/h`, `T=0.95s`, `s0=1.40m`).
    - Pedestrians (`PedestrianManager`): Farmgate (`6,500 ped/h`, MEDIUM confidence within BUET `3k–7k+` range) and Bangla Motor (`3,800 ped/h`, LOW assumption), `1.2–1.4 m/s` walking speed, `12%` baseline jaywalking (scaled by `ChaosProfile`), `0.85x` speed in rain.
    - Environment: Rain (`0.75x` speed, `1.25x` headway, `0.70` braking), Waterlogging (`0.40x` on 6 Karwan Bazar links), Night (`1.12x` headway and `0.92x` visibility speed for `20:00–05:59`), Bus Stops (`8–15s` dwell), Encroachment (`1.4–2.2 m` right-curb narrowing).
- **Honest Peak Margin (`docs/validation.md`):** Across 10 seeds (`42–51`), Weekday Peak (`09:00`) averages `7.59 ± 0.52 km/h` (a `+0.59 km/h` margin above the `7.0 km/h` lower bound and `-2.41 km/h` below `10.0 km/h`), achieved with tuned `time-of-day.json` multipliers.
