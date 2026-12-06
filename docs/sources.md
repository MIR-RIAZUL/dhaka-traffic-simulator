# Sources, Verification Status, and Documented Assumptions

This document lists every external numerical value used in `dhaka-traffic-simulator`, its source URL, whether the source page could be directly opened or was retrieved via search summary, what it states, and its confidence level. Any number without a verified primary source is explicitly marked **ASSUMPTION** here, in the JSON files, and in Java comments.

---

## 1. Corridor Geometry & Speed Limits

| Parameter | Value Used | Source | URL | Page Opened? | What It Says & Confidence |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Corridor junctions & chain distances | Farmgate -> Karwan Bazar (`1,011 m`) -> Bangla Motor (`486 m`) -> Shahbag (`855 m`); total `2,352 m` | OpenStreetMap (Overpass API) | [openstreetmap.org](https://www.openstreetmap.org/#map=16/23.748/90.393) | Yes (queried via Overpass API) | Exact node/way coordinates and lane counts (`3–4` main lanes, `1–3` cross-arm lanes). **Confidence: High.** |
| Posted speed limits (`maxspeed`) | `60 km/h` (Kazi Nazrul Islam Ave S), `40–50 km/h` (cross-arms); untagged main N = `50 km/h` | OpenStreetMap / Overpass | [Way 235293033](https://www.openstreetmap.org/way/235293033), [Way 367207873](https://www.openstreetmap.org/way/367207873) | Yes (queried via Overpass API) | `60 km/h` tagged on Kazi Nazrul Islam Ave south segment; untagged segments (`50`/`40 km/h`) are **ASSUMPTION**s. **Confidence: High (tagged) / Low (untagged).** |

---

## 2. Corridor Speeds & Travel Times

| Parameter | Value Used | Source | URL | Page Opened? | What It Says & Confidence |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Weekday peak-hour speed | **7–10 km/h** (drops `< 5–7 km/h` in bottlenecks) | IST & SCIRP central Dhaka studies | [scirp.org](https://www.scirp.org/) (search summary) | Search summary only (redirect URL) | Central Dhaka / Kazi Nazrul Islam Ave peak average speeds fall to `7–10 km/h`. **Confidence: High.** |
| Off-peak corridor speed | **20–35 km/h** | BUET corridor study | [buet.ac.bd](https://www.buet.ac.bd/) (search summary) | Search summary only (redirect URL) | Fluid off-peak speeds on Kazi Nazrul Islam Ave average `20–35 km/h`. **Confidence: Medium.** |

---

## 3. Traffic Demand & Vehicle Composition

| Parameter | Value Used | Source | URL | Page Opened? | What It Says & Confidence |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Arterial link hourly volume | **2,500 – 7,500 veh/h** (`R_MAIN_SB_0 = 3,800`, `R_MAIN_NB_4 = 3,500 veh/h` at `1.0x`) | BUET Civil Engineering studies | [buet.ac.bd](https://www.buet.ac.bd/) (search summary) | Search summary only (redirect URL) | Kazi Nazrul Islam Ave segments carry `2,500–7,500 veh/h` at peak, exceeding capacity (LOS E/F). Per-arm splits in `demand.json` are **ASSUMPTION**s. **Confidence: Medium (range) / Low (per-arm split).** |
| Vehicle mix (roadside count) | Motorbike `27%`, Rickshaw `22%` (`8%` on main VIP Rd, `22–34%` on side arms), Car `20%`, CNG `13%`, Bus `3%`, Ambulance/Other `1%` | RSTP (JICA/DTCA), IST, Bonik Barta | [jica.go.jp](https://www.jica.go.jp/), [adb.org](https://www.adb.org/) (search summaries) | Search summary only (redirect URL) | Arterial surveys report Cars `20–35%`, Motorbikes `15–30%`, CNG `8–15%`, Buses `3–8%`, Rickshaws `10–25%`. Per-arm mix & `1%` ambulance are **ASSUMPTION**s. **Confidence: Medium / Low.** |
| Hourly demand curve (`24h`) | `WEEKDAY` `09:00 = 1.15x`, `18:00 = 1.20x`, `04:00 = 0.08x`; `FRIDAY` Jummah dip `12:00–13:00`; `WEEKEND` | `time-of-day.json` | [docs/research/time-of-day-data.md](research/time-of-day-data.md) | N/A | Morning (`08–11`), evening (`17–21`), and Jummah (`12:30–14:30`) windows are documented; exact hourly multipliers are **ASSUMPTION**s. **Confidence: Low.** |

---

## 4. Pedestrian Crossing Volumes & Behavior

| Parameter | Value Used | Source | URL | Page Opened? | What It Says & Confidence |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Karwan Bazar peak crossing volume | **7,404 ped/h** | BUET / ResearchGate pedestrian study | [researchgate.net](https://www.researchgate.net/) (search summary) | Search summary only (redirect URL) | Recorded `7,404` peak pedestrian crossings/hour at Karwan Bazar. **Confidence: High.** |
| Shahbag peak crossing volume | **7,140 ped/h** | BUET pedestrian study | [buet.ac.bd](https://www.buet.ac.bd/) (search summary) | Search summary only (redirect URL) | Recorded ~`7,140` peak pedestrian movements/hour at Shahbag. **Confidence: High.** |
| Farmgate & Bangla Motor volumes | Farmgate **6,500 ped/h**, Bangla Motor **3,800 ped/h** | BUET/NIH blackspot range (`3,000–7,000+ ped/h`) | [nih.gov](https://www.nih.gov/) (search summary) | Search summary only (redirect URL) | Studies confirm `3,000–7,000+ ped/h` at major hubs; exact `6,500` and `3,800` figures are **ASSUMPTION**s. **Confidence: Medium / Low.** |
| Walking speed & jaywalking rate | `1.2–1.4 m/s`, `12%` baseline jaywalking (+chaos scaling) | *Internal engineering baseline* | N/A | N/A | **ASSUMPTION** (`PedestrianManager.java`). **Confidence: Low.** |

---

## 5. Saturation Headway, Shockwaves & Vehicle Kinematics

| Parameter | Value Used | Source | URL | Page Opened? | What It Says & Confidence |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Mixed-traffic saturation headway | Target **1.2–2.8 s/lane** (`1.0–1.5 s` apparent physical mixed headway across approach width) | South Asian / Dhaka & IRC saturation studies | [ascelibrary.org](https://ascelibrary.org/), [ijtte.com](https://www.ijtte.com/) (search summaries) | Search summary only (redirect URL) | Non-lane-based mixed traffic exhibits `1.0–1.5 s` physical inter-vehicle headways across width and `1.2–2.8 s/lane` equivalent (vs. US HCM `1.9 s/lane`). **Confidence: Medium.** |
| Urban stop-and-go backward shockwave | Target **-12 to -25 km/h** | LWR kinematic wave theory | [preprints.org](https://www.preprints.org/), [wikipedia.org](https://en.wikipedia.org/wiki/Traffic_wave) (search summaries) | Search summary only (redirect URL) | Rankine-Hugoniot wave $u_{sw} = (q_2 - q_1)/(k_2 - k_1)$ propagates upstream at `-15 to -25 km/h` (`-12.5 km/h` urban example). **Confidence: High.** |
| Vehicle dimensions & acceleration | Rickshaw `2.1–2.4 m` (`8–12 km/h`, `0.5–1.0 m/s²`), CNG `2.6–3.0 m` (`1.2–2.0 m/s²`), Moto `1.8–2.0 m` (`2.0–3.0 m/s²`), Car `4.0–4.8 m` (`1.5–2.5 m/s²`), Bus `8.0–12.0 m` (`0.8–1.5 m/s²`) | Dhaka VISSIM calibration & IST studies | [docs/research/dhaka-corridor-data.md](research/dhaka-corridor-data.md) | Search summary only (redirect URL) | Lengths and acceleration ranges from Dhaka VISSIM/IST studies; top speeds for CNG/Moto/Bus and IDM `T`, `s0`, `b` are **ASSUMPTION**s. **Confidence: High (size/accel) / Low (IDM T/s0/b).** |

---

## 6. Explicit Friction, Night, Ambulance & Scenario Assumptions

All items below have no directly tabulated Dhaka field measurement and are **labeled ASSUMPTIONs** in code and docs:
- **Signal cycle timings (`TrafficSignal.java`):** `140 s` cycle (`55 s` main green, `35 s` cross green, `3 s` yellow, `2 s` all-red) anchored to TBS News `50–80 s` BUET pilot phase range, plus `HYBRID` police override (`0.0015 * dt`, `8–15 s`).
- **Nighttime speed & headway (`IdmModel.java`):** `NIGHT_HEADWAY_MULTIPLIER = 1.12` and `NIGHT_SPEED_MULTIPLIER = 0.92` (`20:00–05:59`) — **ASSUMPTION** representing reduced nighttime visibility and larger cautious following gaps.
- **Ambulance lateral gap-filtering (`Vehicle.java`):** `1.35 m/s` lateral weaving into open gaps + `90 m` signal preemption + `32 m` yielding — **ASSUMPTION** representing siren-assisted emergency corridor clearing.
- **Side friction & turning (`SimulationEngine.java`, `EncroachmentZone.java`, `Vehicle.java`):** Baseline bus stops (`5–10 s` at `50%` probability, `8–15 s` at `100%` in `BUS_STOPS`), curbside encroachment (`0.90 m` baseline, `1.4–2.2 m` in `ENCROACHMENT`), informal rickshaw/CNG stops (`2.5–5.0 s`), and `4.8 m/s` (`17.3 km/h`) junction turning speed cap within `18 m`.
- **Weather & disruption scenarios:** `RainScenario` (`0.75x` speed, `1.25x` headway, `0.70` braking, `0.85x` pedestrian speed), `WaterloggingScenario` (`0.40x` on 6 Karwan Bazar links), `BrokenDownBusScenario` (`25 s` stall).
