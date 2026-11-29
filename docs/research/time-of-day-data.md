# Dhaka Time-of-Day Traffic Pattern Research

This document records the sources examined to construct a 24-hour traffic demand and speed profile for the **Farmgate – Karwan Bazar – Bangla Motor – Shahbag** corridor (Kazi Nazrul Islam Avenue, Dhaka), explicitly distinguishing between published empirical findings and engineering assumptions.

---

## 1. Datasets & Studies Examined

| Source | What It Actually Contains | Covers Farmgate–Shahbag? | Confidence | URL / DOI |
| :--- | :--- | :--- | :--- | :--- |
| **Mendeley Data: `Dhaka_Traffic_Data`** (Sadia Tabassum, University of Dhaka, 2026) | Spatial graph matrices (`adjacency_matrix.csv`, `connectivity_matrix.csv`), `sample_points.json`, categorized traffic state (`traffic_class_2026.csv`), and Mobility/Congestion Index (`traffic_mci_2026.csv`) for Dhaka road links. | **No direct hourly km/h table** for Farmgate–Shahbag is exposed in the dataset summary; provides city-level spatiotemporal congestion indices. | **Medium** (dataset exists, CC BY 4.0) / **Low** for corridor-specific hourly km/h | [doi:10.17632/phkvy2xwrt.1](https://doi.org/10.17632/phkvy2xwrt.1) |
| **BUET / DTCA Corridor Studies** | Published arterial benchmarks for Kazi Nazrul Islam Ave: off-peak motorized speeds **20–35 km/h**, arterial volumes 2,500–7,500 veh/h, weekday multi-peak curve (morning 08:00–11:00, midday lull 11:00–16:00, evening peak 17:00–21:00) vs. Friday all-day lull with **12:30–14:30** Jummah spike. | **Yes** (Kazi Nazrul Islam Ave / central Dhaka arterials) | **Medium–High** (windows & speed bands) | [BUET](https://www.buet.ac.bd), [DTCA](https://www.dtca.gov.bd) |
| **IST / SCIRP / BRACU / World Bank Studies** | Central Dhaka peak-hour corridor speeds average **7–10 km/h**, collapsing to **4.8–7 km/h** during severe evening/morning bottlenecks; up to 60% of daily active vehicles are on road during peak commuter windows. | **Yes** (central Dhaka arterials incl. Farmgate–Shahbag) | **High** (peak speed range) | [SCIRP](https://www.scirp.org), [The Daily Star](https://www.thedailystar.net) |
| **Prothom Alo / Dhaka Elevated Expressway Impact Reports** | Documents queue spillbacks at Farmgate & Khamarbari from Elevated Expressway off-ramps during evening peak (16:00–20:00). | **Yes** (Farmgate / Khamarbari / Kazi Nazrul Islam Ave) | **Medium** (qualitative bottleneck timing) | [Prothom Alo](https://www.prothomalo.com) |

---

## 2. What Is Real Data vs. What Is Assumed

- **Real Published Anchor Values:**
  - **Weekday Peak Speed:** `7–10 km/h` (morning `08:00–11:00`, evening `17:00–20:30`).
  - **Weekday Off-Peak / Night Speed:** `20–35 km/h` (early morning `<07:30`, late night `>21:30`).
  - **Friday Pattern:** Significantly lighter commuter demand; primary localized dip around Jummah prayers (`12:30–14:30`) and mild evening leisure traffic.
- **ASSUMPTION (Hourly Interpolation):**
  - Because no open-access dataset publishes an exact 24-bin (`00:00`–`23:00`) speed and arrival-rate table specifically for the Farmgate–Shahbag corridor, the **24 hourly `spawnRateMultiplier` and `speedMultiplier` values** in `src/main/resources/profiles/time-of-day.json` are **ASSUMPTIONS** calibrated to reproduce the published anchor bands (`~8–10 km/h` in weekday peak hours, `~22–28 km/h` in off-peak hours, and lighter Friday/Weekend curves with a `12:00–14:00` Friday Jummah dip).
  - Baseline reference (`1.0` spawn multiplier = `8.5 veh/s` rush-hour reference; `speedMultiplier` scales free-flow speed factor around `0.68–1.05`).

---

## 3. Hourly Pattern Summary (`WEEKDAY`, `FRIDAY`, `WEEKEND`)

- **Weekday (`WEEKDAY`):**
  - `00:00–05:59`: Night/early morning free-flow (`spawnMult 0.08–0.14`, `speedMult 1.02–1.05`).
  - `06:00–07:59`: Morning ramp-up (`spawnMult 0.25–0.55`, `speedMult 0.92–0.98`).
  - `08:00–10:59`: **Morning Peak** (`spawnMult 0.92–1.00`, `speedMult 0.68–0.72`).
  - `11:00–15:59`: **Midday Lull** (`spawnMult 0.55–0.70`, `speedMult 0.78–0.84`).
  - `16:00–20:59`: **Evening Peak** (strongest wave; `spawnMult 0.95–1.05`, `speedMult 0.64–0.70`).
  - `21:00–23:59`: Late evening wind-down (`spawnMult 0.20–0.65`, `speedMult 0.80–0.98`).
- **Friday (`FRIDAY`):**
  - Low morning commuter load (`06:00–11:59`: `spawnMult 0.15–0.32`, `speedMult 0.94–1.02`).
  - **Jummah Window (`12:00–14:59`):** Localized spike (`spawnMult 0.52–0.60`, `speedMult 0.78–0.82`).
  - Evening social/shopping (`17:00–21:59`: `spawnMult 0.45–0.62`, `speedMult 0.80–0.86`).
- **Weekend / Saturday (`WEEKEND`):**
  - Moderate commercial/market traffic (`10:00–20:59`: `spawnMult 0.45–0.72`, `speedMult 0.76–0.88`), avoiding extreme weekday office peaks.

---

## 4. Limits

1. `Dhaka_Traffic_Data` (`10.17632/phkvy2xwrt.1`) provides city-wide MCI/classification artifacts rather than a ready-made Farmgate–Shahbag hourly speed CSV, so corridor-specific hourly curves remain an assumption until users enter local reference speeds (e.g., from Google Maps typical traffic) in the **Real-World Check** panel.
2. Signal phase timings (`Fixed` 55s/35s or `Adaptive`) and vehicle mix percentages remain static across hours in this model.
