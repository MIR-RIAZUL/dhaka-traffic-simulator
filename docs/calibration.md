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

## Emergent Demand & Friction Calibration (Global Speed Multipliers Removed)

All artificial peak-hour global speed slowdowns have been removed and replaced with explicit demand (`src/main/resources/profiles/demand.json`, [demand-data.md](research/demand-data.md)) and physical friction mechanisms:

### Global Speed Multipliers (Before → After)

| Multiplier | Before | After | Status / Basis |
| :--- | :--- | :--- | :--- |
| `TrafficProfile.RUSH_HOUR` | `0.94` | **`1.00`** | Removed; speed emerges from `5.31 veh/s` (`19,100 veh/h`) demand & friction |
| `TrafficProfile.OFF_PEAK` | `1.28` | **`1.00`** | Removed; off-peak speed emerges at `0.75 veh/s` demand |
| `time-of-day.json` (`WEEKDAY` peak `08–10, 17–20`) | `0.48–0.51` | **`1.00`** (all 24h) | Removed forced peak slowdown; hourly `spawnMultiplier` drives congestion |
| `RushHourScenario.SPEED_MULTIPLIER` | `0.90` | **`1.00`** | Removed; scenario adds `+30%` demand only |
| `IdmModel.NIGHT_SPEED_MULTIPLIER` (`20:00–05:59`) | `0.92` | **`0.92`** | Retained as labeled **ASSUMPTION** (reduced nighttime visibility) |
| `RainScenario.RAIN_SPEED_MULTIPLIER` | `0.75` | **`0.75`** | Weather scenario modifier (**ASSUMPTION**) |
| `WaterloggingScenario` (6 Karwan Bazar links) | `0.40` | **`0.40`** | Localized link drainage failure (**ASSUMPTION**) |

### Explicit Friction Mechanisms & Labeled Assumptions
- **Entry Demand (`profiles/demand.json`):** `19,100 veh/h` (`5.31 veh/s` at `1.0x`) across 10 entry arms anchored to BUET Kazi Nazrul Islam Ave (`2,500–7,500 veh/h`) and RSTP/IST vehicle composition, scaled by `time-of-day.json` (`1.15x` at `09:00`).
- **Pedestrians (`PedestrianManager`):** Karwan Bazar `7,404 ped/h` (BUET), Shahbag `7,140 ped/h` (BUET), Farmgate `6,500 ped/h` (**ASSUMPTION**), Bangla Motor `3,800 ped/h` (**ASSUMPTION**), `1.2–1.4 m/s`, `12%` baseline jaywalking.
- **Side Friction & Turning:** Baseline bus stop dwell (`35%` chance, `5–10 s`; `100%` `8–15 s` in `BUS_STOPS`), curbside encroachment & rickshaw stands (`0.90 m` baseline, `1.4–2.2 m` in `ENCROACHMENT`), informal rickshaw/CNG stops (`2.5–5.0 s`), signal cycle losses (`140 s` fixed cycle + `HYBRID` police override), junction blocking, and turning speed cap (`20.2 km/h` within `18 m` of junction).
- **IDM defaults (`IdmModel`):** `RICKSHAW` (`11 km/h`, `T=0.82s`, `s0=0.80m`), `MOTORBIKE` (`52 km/h`, `T=0.72s`, `s0=0.70m`), `CNG` (`42 km/h`, `T=0.85s`, `s0=1.00m`), `CAR` (`45 km/h`, `T=0.96s`, `s0=1.45m`), `BUS` (`38 km/h`, `T=1.25s`, `s0=1.90m`), `AMBULANCE` (`55 km/h`, `T=0.95s`, `s0=1.40m` + `1.35 m/s` lateral filtering **ASSUMPTION**).
- **Emergent vs. Tuned vs. Assumptions:** Corridor peak (`7–10 km/h` target) and off-peak (`20–35 km/h`) speeds, queue spillback, shockwaves, and chaos conflicts are **emergent**; `IdmModel` time headways and `RushHourScenario` demand (`1.30x`) are **tuned**; see [sources.md](sources.md) and [validation.md](validation.md).

## Unified Validation Protocol (`ExperimentRunner`) & Post-Connector Re-Validation

- **Protocol:** `ExperimentRunner` enforces one steady-state protocol across every multi-seed validation check (Peak, Off-Peak, Pedestrian Delay, Chaos Sweep, Sensitivity, Ambulance, Environment): start from an empty network, warm up until the corridor vehicle count stabilizes (`< 5%` change over `5` simulated minutes, minimum `15` min, max `30` min), then measure for `20` simulated minutes across `10` seeds (`42-51`) in parallel.
- **10-Seed Steady-State Results (Post-Connector Re-Validation, `12/17 PASS`):**
  - **Weekday Peak (`09:00`):** `0.17 +/- 0.10 km/h` (**FAIL** vs `7.0-10.0 km/h` IST/SCIRP target).
  - **Weekday Off-Peak (`04:00`):** `0.10 +/- 0.05 km/h` (**FAIL** vs `20.0-35.0 km/h` BUET target).
  - **Saturation Flow / Discharge Headway:** `0.00 s/ln` (`n=0`, **FAIL** vs `1.2-2.8 s/ln` target).
  - **Live Engine Invariants (4 min / 7,200 ticks):** `0` overlaps (`6a PASS`), `0` teleports (`6b PASS`), `15` completed & `11.7 km/h` avg (`7 PASS`).
- **Remaining Missing Mechanisms for Steady-State Flow:** Under 30m warm-up + 20m measurement, two-way simultaneous greens (`MAIN_SB`+`MAIN_NB` / `KB_E`+`KB_W` with `2 s` all-red on `130-187 m` Karwan Bazar roundabout connectors) and `step6LatMargin = 10.0` on curved connectors still cause late-stage junction lockups.
- **Chaos Evidence (`0 -> 100`, 10 seeds, episode onset with `3.0 s` cooldown, `/10m`):** Total conflicts `89 -> 3071`; lateral squeezes `0.0 -> 2019.3 /10m`; blocked-box `0.0 -> 451.8 /10m`.
- **Tuned:** `IdmModel` time headways, `TrafficProfile` demand scalars, `STOP_LINE_BUFFER` per-approach `exitThreshold`, `!downstreamClear` hold trigger (`2.5 m`), `prepareTurnLane` window (`24-75 m`), `3.0 s` chaos episode cooldown.
- **Emergent:** Peak/off-peak speeds, queue spillback, shockwaves (`-9.8 km/h`), and chaos conflict rates from demand, signal plans, crossing reservations, pedestrians, and turning friction.
- **Assumed:** Pre-dawn `00:00-05:59` `3.0x` signal speed & `0.15x` arterial rickshaw weight, `IdmModel.NIGHT_SPEED_MULTIPLIER` (`0.92`), `RainScenario` (`0.75`), `WaterloggingScenario` (`0.40`), Farmgate/Bangla Motor ped counts, and `24h` demand curve (`time-of-day.json`).
- **Warm Start (UI & API):** Clicking **Play** from an empty network (`tickCount == 0`) runs a background `15`-minute (`27,000`-tick) headless warmup before streaming unless the **Start empty** toggle (`POST /api/sim/start-empty?enabled=true|false`) is enabled, with live progress polled via `GET /api/sim/warm-start/status`.
- **Verified vs. Assumed Sources:** Directly verified primary URLs (`HTTP 200`, e.g., OSM ways `235293033`/`367207873`, BUET DSpace handle `123456789/387`, Wikipedia Traffic Wave) and unverified numbers marked `ASSUMPTION` are catalogued in [sources.md](sources.md).
