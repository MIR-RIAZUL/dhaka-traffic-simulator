# Dhaka Corridor Traffic Demand & Vehicle Composition Data

Target corridor: **Kazi Nazrul Islam Avenue** (`Farmgate – Karwan Bazar – Bangla Motor – Shahbag`) and its 8 intersecting cross-road entry arms.

---

## 1. Published Corridor & Arterial Volumes

| Metric / Segment | Reported Value | Source | URL | Could Page Be Opened? | Confidence | Limits & Notes |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Kazi Nazrul Islam Ave link volumes** | **2,500 – 7,500 veh/h** (depending on segment: Farmgate, Panthapath, Karwan Bazar, Bangla Motor) | BUET Civil Engineering / Urban Arterial Studies | [buet.ac.bd](https://www.buet.ac.bd/) (via search summary; exact thesis PDF not directly downloadable) | Search summary only | Medium | Reported as range across segments rather than an hour-by-hour 24h table per arm. |
| **Critical bottlenecks & spillover** | Farmgate, Karwan Bazar, Bangla Motor flagged as LOS E/F bottlenecks with severe spillover | DTCA / SciTePress / Prothom Alo | [scitepress.org](https://www.scitepress.org/), [prothomalo.com](https://www.prothomalo.com/) | Search summary only | Medium | Qualitative bottleneck confirmation; no per-arm turning-count matrix published. |
| **Vehicle composition (general arterial)** | Private Cars `20–35%`, Motorbikes `15–30%`, CNG `8–15%`, Buses `3–8%`, Rickshaws `10–25%` (higher on side roads) | BUET / RSTP (JICA/DTCA) / Bonik Barta / IST | [jica.go.jp](https://www.jica.go.jp/), [adb.org](https://www.adb.org/) | Search summary only | Medium | City-wide arterial ranges; our baseline uses `Motorbike 27%, Rickshaw 22%, Car 20%, CNG 13%, Bus 3%, Ambulance/Other 1%` (normalized). |

---

## 2. Entry Arm Hourly Demand Table (`src/main/resources/profiles/demand.json`)

Because open-access studies do not publish a complete 24-hour × 10-arm × 6-class matrix, **peak hourly entry volumes** (`veh/h`) below are anchored to the BUET `2,500–7,500 veh/h` arterial range on the main corridor and scaled by the hourly `spawnMultiplier` from `src/main/resources/profiles/time-of-day.json` (`WEEKDAY`, `FRIDAY`, `WEEKEND`). Every per-arm split and hourly interpolation is clearly labeled as **ASSUMPTION**.

| Entry Road ID | Corridor Arm | Peak Volume (`veh/h`, `1.0x`) | Off-Peak `04:00` (`veh/h`, `0.08x`) | Vehicle Mix (MB / Rk / Car / CNG / Bus / Amb %) | Basis |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `R_MAIN_SB_0` | Kazi Nazrul Islam Ave SB (North of Farmgate) | `3,800` | `304` | `30 / 8 / 32 / 18 / 11 / 1` | BUET arterial range (`2.5k–7.5k veh/h`); lower rickshaw share on VIP Rd (**ASSUMPTION**) |
| `R_MAIN_NB_4` | Kazi Nazrul Islam Ave NB (South of Shahbag) | `3,500` | `280` | `30 / 8 / 32 / 18 / 11 / 1` | BUET arterial range; lower rickshaw share on VIP Rd (**ASSUMPTION**) |
| `R_FG_W_IN` | Farmgate West (Indira / Khamarbari Rd) | `1,650` | `132` | `26 / 26 / 23 / 18 / 6 / 1` | **ASSUMPTION** (major feeder arm) |
| `R_FG_SW_IN` | Farmgate SW (Green Rd) | `1,050` | `84` | `25 / 34 / 19 / 18 / 3 / 1` | **ASSUMPTION** (secondary arm, heavy rickshaw share) |
| `R_KB_W_IN` | Karwan Bazar West (Panthapath) | `1,850` | `148` | `27 / 24 / 25 / 18 / 5 / 1` | **ASSUMPTION** (high-demand commercial feeder) |
| `R_KB_E_IN` | Karwan Bazar East (FDC Rd) | `1,500` | `120` | `26 / 28 / 22 / 19 / 4 / 1` | **ASSUMPTION** (wholesale market feeder) |
| `R_BM_W_IN` | Bangla Motor West (C.R. Datta Rd) | `1,150` | `92` | `26 / 30 / 21 / 19 / 3 / 1` | **ASSUMPTION** (secondary cross-arm) |
| `R_BM_E_IN` | Bangla Motor East (New Eskaton Rd) | `1,250` | `100` | `27 / 26 / 24 / 18 / 4 / 1` | **ASSUMPTION** (Eskaton feeder) |
| `R_SB_W_IN` | Shahbag West (Shahbag Rd) | `1,700` | `136` | `28 / 22 / 25 / 17 / 7 / 1` | **ASSUMPTION** (hospital/university feeder) |
| `R_SB_E_IN` | Shahbag East (Mawlana Bhashani Rd) | `1,650` | `132` | `28 / 22 / 25 / 17 / 7 / 1` | **ASSUMPTION** (major eastern arterial feeder) |
| **Total Corridor Entry** | **All 10 Entry Arms** | **`19,100 veh/h`** (`5.31 veh/s` at `1.0x`, `6.10 veh/s` at `09:00` `1.15x`) | **`1,528 veh/h`** (`0.42 veh/s`) | Weighted mix across corridor | Emergent queue & saturation via `hasSpawnClearance` |
