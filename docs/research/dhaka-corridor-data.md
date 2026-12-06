# Dhaka Corridor Research Data: Farmgate – Karwan Bazar – Bangla Motor – Shahbag

Target corridor: **Kazi Nazrul Islam Avenue** (formerly VIP Road) and its major intersecting cross-roads in central Dhaka, Bangladesh, from **Farmgate** (north) to **Shahbag** (south).

> **Note on Sources & Assumptions:** Every empirical number below is paired with a source URL (OpenStreetMap / Overpass API queries or published reports/studies). Where no published number could be verified, the cell is marked **ASSUMPTION** with explicit engineering reasoning, and the missing empirical data is logged in [data-gaps.md](data-gaps.md).

---

## 1. Road Geometry (OpenStreetMap)

Data extracted from OpenStreetMap via the Overpass API (`https://overpass-api.de/api/interpreter`, bounding box `23.736,90.386,23.760,90.398`). Straight-line (Haversine) distances are computed between OSM junction coordinates.

### 1.1 Connected Intersection Chain (North to South)

| Order | Intersection Name | Approx. Lat, Lon | Arms | Corridor Directionality | Distance to Next Intersection | Source URL | Confidence |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | **Farmgate** (Kazi Nazrul Islam Ave × Indira Rd / Khamarbari Rd / Green Rd) | `23.75847, 90.38994` | 4 main arms (N, S, W split carriageway, SW Green Rd) | Two-way divided (`oneway=yes` per carriageway) | **1,011 m** (to Karwan Bazar) | [OSM Way 26642183](https://www.openstreetmap.org/way/26642183), [OSM Map](https://www.openstreetmap.org/#map=17/23.75847/90.38994) | High |
| 2 | **Karwan Bazar / SAARC Fountain** (Kazi Nazrul Islam Ave × Panthapath × Karwan Bazar FDC Rd) | `23.74989, 90.39323` | 4 arms (N, S, E, W around roundabout) | Two-way divided (`oneway=yes` per carriageway; roundabout `Saarc Shonargaon Circle`) | **486 m** (to Bangla Motor) | [OSM Way 565194019](https://www.openstreetmap.org/way/565194019), [OSM Map](https://www.openstreetmap.org/#map=17/23.74989/90.39323) | High |
| 3 | **Bangla Motor** (Kazi Nazrul Islam Ave × New Eskaton Rd × Bir Uttam C.R. Datta Rd) | `23.74582, 90.39497` | 4 arms (N, S, E, W) | Two-way divided (`oneway=yes` per carriageway) | **855 m** (to Shahbag) | [OSM Node 225181943](https://www.openstreetmap.org/node/225181943), [OSM Map](https://www.openstreetmap.org/#map=17/23.74582/90.39497) | High |
| 4 | **Shahbag** (Kazi Nazrul Islam Ave × Mawlana Bhashani Rd × Shahbag Rd) | `23.73818, 90.39590` | 4 arms (N, S, E, W) | Two-way divided (`oneway=yes` per carriageway) | *End of chain* (Total: **2,352 m**) | [OSM Way 691209732](https://www.openstreetmap.org/way/691209732), [OSM Map](https://www.openstreetmap.org/#map=17/23.73818/90.39590) | High |

### 1.2 Arm & Lane Details per Intersection (OpenStreetMap)

| Intersection | Arm / Road Name | OSM Class (`highway`) | Lanes (per direction) | One-Way / Two-Way | Posted/OSM `maxspeed` | Source URL | Confidence |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Farmgate** | Kazi Nazrul Islam Sarani (N–S main) | `trunk` | 4 lanes each way | Divided one-way carriageways | Not tagged (**ASSUMPTION: 50 km/h** urban arterial) | [OSM Way 528310083](https://www.openstreetmap.org/way/528310083), [OSM Way 528310084](https://www.openstreetmap.org/way/528310084) | High |
| **Farmgate** | Indira Rd / Khamar Bari Rd (W) | `trunk` | 2 lanes each way | Divided one-way pair | Not tagged (**ASSUMPTION: 40 km/h**) | [OSM Way 26642183](https://www.openstreetmap.org/way/26642183), [OSM Way 343016048](https://www.openstreetmap.org/way/343016048) | High |
| **Farmgate** | Green Rd (SW) | `secondary` | 1 lane each way (at junction) | Divided one-way pair | `40` km/h | [OSM Way 511980876](https://www.openstreetmap.org/way/511980876), [OSM Way 511980874](https://www.openstreetmap.org/way/511980874) | Medium |
| **Karwan Bazar** | Kazi Nazrul Islam Ave (N / S) | `trunk` | 4 lanes (N approach) / 3 lanes (S approach) each way | Divided one-way carriageways | `60` km/h (south segment) | [OSM Way 528310083](https://www.openstreetmap.org/way/528310083), [OSM Way 235293033](https://www.openstreetmap.org/way/235293033) | High |
| **Karwan Bazar** | SAARC Sonargaon Circle (Roundabout) | `trunk` | 2 lanes | Circular | Not tagged | [OSM Way 565194019](https://www.openstreetmap.org/way/565194019) | High |
| **Karwan Bazar** | Karwan Bazar FDC Rd (E) | `primary` | 3 lanes each way | Divided one-way pair | Not tagged (**ASSUMPTION: 40 km/h**) | [OSM Way 188459714](https://www.openstreetmap.org/way/188459714), [OSM Way 33791740](https://www.openstreetmap.org/way/33791740) | High |
| **Karwan Bazar** | Panthapath (W) | `secondary` | 2 lanes each way | Divided one-way pair | Not tagged (**ASSUMPTION: 40 km/h**) | [OSM Way 511980877](https://www.openstreetmap.org/way/511980877), [OSM Way 402366745](https://www.openstreetmap.org/way/402366745) | High |
| **Bangla Motor** | Kazi Nazrul Islam Ave (N–S) | `trunk` | 3 lanes each way | Divided one-way carriageways | `60` km/h | [OSM Way 691209729](https://www.openstreetmap.org/way/691209729), [OSM Way 235293033](https://www.openstreetmap.org/way/235293033) | High |
| **Bangla Motor** | New Eskaton Rd (E) | `primary` | 2 lanes each way | Divided one-way pair | `50` km/h | [OSM Way 367207873](https://www.openstreetmap.org/way/367207873), [OSM Way 343245804](https://www.openstreetmap.org/way/343245804) | High |
| **Bangla Motor** | Bir Uttam C.R. Datta Rd / Link Rd (W) | `secondary` | 2 lanes each way | Divided one-way pair | `40`–`50` km/h | [OSM Way 528314136](https://www.openstreetmap.org/way/528314136), [OSM Way 156019127](https://www.openstreetmap.org/way/156019127) | High |
| **Shahbag** | Kazi Nazrul Islam Ave (N) | `trunk` | 3 lanes each way | Divided one-way carriageways | `60` km/h | [OSM Way 235293033](https://www.openstreetmap.org/way/235293033), [OSM Way 691209729](https://www.openstreetmap.org/way/691209729) | High |
| **Shahbag** | Kazi Nazrul Islam Ave (S, toward TSC) | `secondary` | 2 lanes each way | Divided one-way pair | `40` km/h | [OSM Way 24403714](https://www.openstreetmap.org/way/24403714), [OSM Way 142214388](https://www.openstreetmap.org/way/142214388) | High |
| **Shahbag** | Mawlana Bhashani Rd (E) | `trunk` | 3 lanes each way | Divided one-way pair | `40` km/h | [OSM Way 691209737](https://www.openstreetmap.org/way/691209737), [OSM Way 691209734](https://www.openstreetmap.org/way/691209734) | High |
| **Shahbag** | Shahbag Rd (W) | `trunk` | 3 lanes each way | Divided one-way pair | `40` km/h | [OSM Way 691209732](https://www.openstreetmap.org/way/691209732), [OSM Way 691209726](https://www.openstreetmap.org/way/691209726) | High |

---

## 2. Signal Behavior & Control Mode

| Intersection | Control Mode in Practice | Phase / Cycle Timing | Source URL | Confidence |
| :--- | :--- | :--- | :--- | :--- |
| **Farmgate, Karwan Bazar, Bangla Motor, Shahbag** | **Hybrid:** BUET/DTCA/DNCC/DSCC semi-automatic / AI-assisted pilot traffic signals installed on this exact corridor, with **Dhaka Metropolitan Police (DMP) manual hand-control / override** heavily used in practice during peak congestion and VIP movements. | Exact per-intersection red/green seconds are not statically published (dynamic/manual). Nearby BUET-assisted pilot junctions (e.g., Bijoy Sarani) use **50–80 s** per phase green time in 3- or 4-phase cycles to prevent 8–10 min manual gridlock delays. | *TBS News / The Daily Star (Not directly verified — see [docs/sources.md](../sources.md))* | Medium |
| **Simulation Default (ASSUMPTION)** | Signalized 4-phase (main N–S priority + cross E–W) with manual-override option | **ASSUMPTION:** 140 s total cycle at major 4-arm junctions — Main corridor green **55 s** (amber **3 s**), Cross-road green **35 s** (amber **3 s**), All-red clearance **2 s** per switch. *Reasoning:* Matches the 50–80 s major-phase range reported for BUET pilot signals while giving 60%+ green split to the heavier Kazi Nazrul Islam Ave arterial. | *Assumption derived from TBS News 50–80 s phase range* | Low |

---

## 3. Traffic Composition for Dhaka

Published studies report both **person-trip modal share** (how commuters travel) and **vehicular traffic composition** (physical vehicle counts on roads). For a road-traffic simulator, **vehicular composition** is the primary input.

### 3.1 Vehicular Composition (Roadside / Traffic Count Share)

| Vehicle Type | Share (%) | Notes | Source URL | Confidence |
| :--- | :--- | :--- | :--- | :--- |
| **Motorbike** | ~**27%** | Rapidly expanded due to ride-sharing services | *Bonik Barta / RSTP-BRTA summary (Not directly verified — see [docs/sources.md](../sources.md))* | Medium |
| **Rickshaw (NMT)** | ~**22%** | City-wide roadside share (rickshaws & vans); restricted on main Kazi Nazrul Islam Ave carriageway but active on side roads/fringes | *Bonik Barta / RSTP-BRTA summary (Not directly verified — see [docs/sources.md](../sources.md))* | Medium |
| **Car** (Private car / jeep / taxi) | ~**20%** | Plus ~3%–7% microbus/utility vehicles in mixed arterial streams | *Bonik Barta / RSTP-BRTA summary (Not directly verified — see [docs/sources.md](../sources.md))* | Medium |
| **CNG Auto-Rickshaw** | **11%–14%** | Three-wheeler para-transit | *IST Study / Bonik Barta (Not directly verified — see [docs/sources.md](../sources.md))* | Medium |
| **Bus** (Public bus / minibus) | ~**3%** | Low vehicle count share, but carries ~28%–30% of person-trips | *Bonik Barta / DTCA (Not directly verified — see [docs/sources.md](../sources.md))* | Medium |
| **Ambulance / Other** | **ASSUMPTION: 1%** (Ambulance ~0.5%, utility/other ~0.5%) | Not separately reported in open-access summaries; **ASSUMPTION** allocates residual share after rounding major classes to 100% | *Assumption (gap logged in data-gaps.md)* | Low |

*(Reference person-trip modal share from DTCA/JICA baseline: Rickshaw ~38–40%, Bus ~28–30%, Walking ~19–20%, CNG ~6–7%, Car ~5%, Motorcycle ~3% — DTCA/JICA, not directly verified — see [docs/sources.md](../sources.md).)*

---

## 4. Speed and Congestion on the Corridor

| Metric | Observed Value | Context / Notes | Source URL | Confidence |
| :--- | :--- | :--- | :--- | :--- |
| **Peak-hour average speed** | **7–10 km/h** (drops to **<5–7 km/h** or standstill in bottlenecks) | Measured on Kazi Nazrul Islam Ave / central Dhaka corridors (Farmgate, Karwan Bazar, Shahbag) | *IST Study / SCIRP Study (Not directly verified — see [docs/sources.md](../sources.md))* | High |
| **Off-peak average speed** | **20–35 km/h** | Fluid conditions on Kazi Nazrul Islam Ave | *BUET Study (Not directly verified — see [docs/sources.md](../sources.md))* | Medium |
| **Baseline delay (moderate traffic)** | **<50 s/veh-km** | BUET corridor performance baseline | *BUET Study (Not directly verified — see [docs/sources.md](../sources.md))* | Medium |
| **Peak-hour corridor travel time / queue spillback** | **45–60+ min** for 3–4 km; **block-to-block spillback** | Queues at Shahbag/Karwan Bazar spill back along Kazi Nazrul Islam Ave; Farmgate experiences tailbacks from Khamarbari & Expressway ramps | *Prothom Alo (Not directly verified — see [docs/sources.md](../sources.md))* | Medium |

---

## 5. Vehicle Characteristics (Dhaka Heterogeneous Traffic)

| Vehicle Type | Typical Length (m) | Realistic Top Speed (km/h) | Max Acceleration (m/s²) | Source URL | Confidence |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Rickshaw** | **2.1–2.4 m** | **8–12 km/h** (observed operational speed) | **0.5–1.0 m/s²** | *IST Study / VISSIM Dhaka Calibration (Not directly verified — see [docs/sources.md](../sources.md))* | High (length/accel) / Medium (speed) |
| **CNG Auto-Rickshaw** | **2.6–3.0 m** | **ASSUMPTION: 40–45 km/h** (*Reasoning: urban arterial free-flow 40–50 km/h, 3-wheeler stability limit*) | **1.2–2.0 m/s²** | *VISSIM Dhaka Calibration (Not directly verified — see [docs/sources.md](../sources.md))* | High (length/accel) / Low (top speed) |
| **Motorbike** | **1.8–2.0 m** | **ASSUMPTION: 50–60 km/h** (*Reasoning: OSM `maxspeed=40–60 km/h` on Kazi Nazrul Islam Ave; agile gap-filtering*) | **2.0–3.0 m/s²** | [OSM Way 235293033](https://www.openstreetmap.org/way/235293033) (Verified); *VISSIM Dhaka Calibration (Not directly verified — see [docs/sources.md](../sources.md))* | High (length/accel) / Low (top speed) |
| **Car** | **4.0–4.8 m** | **40–50 km/h** (theoretical free-flow on Dhaka arterials; OSM `maxspeed=60 km/h`) | **1.5–2.5 m/s²** | *VISSIM Dhaka Calibration / IST Study (Not directly verified — see [docs/sources.md](../sources.md))* | High (length/accel) / Medium (speed) |
| **Bus** | **8.0–12.0 m** | **ASSUMPTION: 35–45 km/h** (*Reasoning: heavy vehicle mass and frequent curbside dwell stops along corridor*) | **0.8–1.5 m/s²** | *VISSIM Dhaka Calibration (Not directly verified — see [docs/sources.md](../sources.md))* | High (length/accel) / Low (top speed) |

---

## 6. Environment & Disruption Effects

| Factor | Documented Effect on Dhaka Traffic Speed / Volume | Source URL | Confidence |
| :--- | :--- | :--- | :--- |
| **Rain & Waterlogging** | Rainfall reduces average traffic speed (**1.2% to >18%** in general precipitation studies); in Dhaka, monsoon downpours and drainage failure cause chronic waterlogging (explicitly documented at **Karwan Bazar**). Submerged potholes/manholes force lane-crown hugging and stall motorcycles/CNGs, collapsing corridor speeds. **ASSUMPTION for simulator:** −25% speed multiplier during light rain, −50% during waterlogging. | *ResearchGate / Prothom Alo / TBS News (Not directly verified — see [docs/sources.md](../sources.md))* | Medium (qualitative) / Low (Dhaka % drop) |
| **Hartal (Political Strike)** | Strict hartals cause sharp drops in private motorized and inter-district volume and near-total halts of public buses, leaving streets dominated by rickshaws; recent intra-city hartals show partial daytime volume recovery. **ASSUMPTION for simulator:** −60% motorized spawn rate, +50% rickshaw share on side roads. | *The Daily Star / TBS News (Not directly verified — see [docs/sources.md](../sources.md))* | Medium (qualitative) / Low (% volume) |
| **VIP Road Closures** | Rigid security halts on VIP Road (Kazi Nazrul Islam Ave / Airport Rd) freeze corridor approaches, break signal coordination, and trigger cascading gridlock into Eskaton, Bailey Rd, and Moghbazar. **ASSUMPTION for simulator:** 5–15 min all-red hold on main corridor approaches. | *TBS News (Not directly verified — see [docs/sources.md](../sources.md))* | Medium (qualitative) / Low (duration) |
