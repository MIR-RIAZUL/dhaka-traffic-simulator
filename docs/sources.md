# Sources, Direct Verification Status, and Documented Assumptions

This document lists every external numerical value used in `dhaka-traffic-simulator` with its canonical URL, whether the primary page could be directly opened and verified via HTTP fetch, what it states, and whether it matches the code. **Any number that could not be directly confirmed from an opened primary page/table is listed under "Not Verified" and treated as an `ASSUMPTION` in code comments, JSON, and docs.**

---

## 1. Directly Verified Primary Sources

| Parameter | Value Used in Code | Canonical URL | HTTP Fetch Status | Exact Page / Tag / Value | Matches Code? |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Kazi Nazrul Islam Ave S `maxspeed` | `60 km/h` | `https://www.openstreetmap.org/api/0.6/way/235293033` | **Opened (`200 OK`)** | XML tag `<tag k="maxspeed" v="60"/>` | **Yes** |
| Corridor node/way geometry & arm lanes | `2,352 m` chain; `1–4` lanes | `https://www.openstreetmap.org/api/0.6/way/367207873` (and Overpass API) | **Opened (`200 OK`)** | OSM way/node coordinates & `lanes` tags | **Yes** |
| Dhaka pedestrian study record | Karwan Bazar & Shahbag crossing hub study | `http://lib.buet.ac.bd:8080/xmlui/handle/123456789/387` | **Opened (`200 OK`)** | BUET DSpace record: Hasina-e-Jannat (April 2013), *"Pedestrian road crossing behavior at signalized intersections and mid block sections in Dhaka city"* (exact `7,404`/`7,140` table inside PDF attachment) | **Handle verified; PDF table not parsed** |
| Kinematic traffic shockwave theory | Backward negative wave $u_{sw}$ | `https://en.wikipedia.org/wiki/Traffic_wave` | **Opened (`200 OK`)** | Explains backward-propagating stop-and-go waves against traffic direction | **Yes (qualitative)** |

---

## 2. Not Verified (Primary PDF/Table Not Directly Opened — Marked `ASSUMPTION`)

The following values were obtained from search summaries or secondary citations whose full primary PDF/journal tables could not be directly opened and parsed. Every one of them is marked **ASSUMPTION** in code comments, JSON profiles, and documentation:

| Parameter | Value Used in Code (`ASSUMPTION`) | Cited Reference (Summary Only) | Reason Not Directly Verified |
| :--- | :--- | :--- | :--- |
| Peak corridor speed band | `7–10 km/h` target | World Bank (*Toward Great Dhaka*, `< 7 km/h`), JICA RSTP (`6.4 km/h`), IST/SCIRP (`7–10 km/h`) | Report PDFs (`openjicareport.jica.go.jp`, `worldbank.org`, `scirp.org`) not directly parsed |
| Off-peak corridor speed band | `20–35 km/h` target | BUET corridor study summary | Thesis PDF not directly accessible |
| Kazi Nazrul Islam Ave hourly volume | `3,800` SB / `3,500` NB / `19,100` total (`veh/h`, `1.0x`) | BUET arterial studies (`2,500–7,500 veh/h` summary) | Per-arm 24h count table not published in open HTML |
| Vehicle mix shares | `27%` MB, `22%` Rk (`8%` main), `20%` Car, `13%` CNG, `3%` Bus, `1%` Amb | JICA RSTP / Bonik Barta / IST summaries | Primary classified count table not opened |
| Peak pedestrian volumes | KB `7,404`, SB `7,140`, FG `6,500`, BM `3,800 ped/h` | BUET DSpace handle `123456789/387` PDF & NIH summary | Full PDF attachment not parsed; FG/BM interpolated |
| Mixed-traffic saturation headway | `1.2–2.8 s/lane` target (`1.0–1.5 s` mixed) | South Asian / Dhaka saturation summaries | Paywalled / non-HTML journal PDFs |
| Backward shockwave speed range | `-12 to -25 km/h` target | LWR kinematic wave literature | Textbook/preprint range, not Dhaka-measured |
| Vehicle sizes & max accelerations | Lengths `1.8–12.0 m`, accel `0.5–3.0 m/s²` | Dhaka VISSIM calibration & IST summaries | Primary calibration table not opened |
| Nighttime visibility factor | `NIGHT_SPEED_MULTIPLIER = 0.92`, `NIGHT_HEADWAY_MULTIPLIER = 1.12` (`20:00–05:59`) | *Engineering baseline* | **ASSUMPTION**: represents reduced nighttime street-lighting visibility |
| Ambulance lateral filtering | `1.35 m/s` lateral weaving + `130 m` preemption + `48 m` yielding | *Engineering baseline* | **ASSUMPTION**: represents siren-assisted corridor clearing |
| Side friction, turning & weather | `35%` bus stops (`5–10s`), `0.90m` curb stand, `2.5–5s` informal stops, `20.2 km/h` turn cap, Rain `0.75x`, Waterlogging `0.40x` | *Engineering baseline* | **ASSUMPTION**: explicit local friction mechanisms |


## Geometry Arm Extensions (`geometry.json`)

Every extension below is an **ASSUMPTION** (OSM way ends short of the junction/stub node, straight segment assumed to close the polyline gap to `0.00 m` without moving `N_*` nodes; see `docs/geometry-gaps.md`):

- `R_MAIN_SB_0` (start -> `N_FG_N`): `+16.48 m`
- `R_MAIN_NB_0` (start -> `N_FG`): `+64.44 m`; (end -> `N_FG_N`): `+25.07 m`
- `R_MAIN_SB_1` (start -> `N_FG`): `+40.32 m`; (end -> `N_KB`): `+22.94 m`
- `R_MAIN_NB_1` (start -> `N_KB`): `+23.33 m`
- `R_MAIN_SB_2` (start -> `N_KB`): `+22.27 m`; (end -> `N_BM`): `+27.41 m`
- `R_MAIN_NB_2` (start -> `N_BM`): `+35.93 m`; (end -> `N_KB`): `+22.64 m`
- `R_MAIN_SB_3` (start -> `N_BM`): `+20.89 m`; (end -> `N_SB`): `+6.06 m`
- `R_MAIN_NB_3` (start -> `N_SB`): `+6.28 m`; (end -> `N_BM`): `+35.93 m`
- `R_MAIN_SB_4` (start -> `N_SB`): `+8.64 m`; (end -> `N_SB_S`): `+19.02 m`
- `R_MAIN_NB_4` (start -> `N_SB_S`): `+47.51 m`; (end -> `N_SB`): `+9.39 m`
- `R_FG_W_IN` (start -> `N_FG_W`): `+65.37 m`; (end -> `N_FG`): `+70.42 m`
- `R_FG_W_OUT` (end -> `N_FG_W`): `+29.43 m`
- `R_FG_SW_IN` (start -> `N_FG_SW`): `+66.64 m`; (end -> `N_FG`): `+52.70 m`
- `R_KB_E_IN` (start -> `N_KB_E`): `+35.92 m`; (end -> `N_KB`): `+22.49 m`
- `R_KB_E_OUT` (start -> `N_KB`): `+22.66 m`; (end -> `N_KB_E`): `+48.21 m`
- `R_KB_W_IN` (start -> `N_KB_W`): `+80.11 m`; (end -> `N_KB`): `+23.44 m`
- `R_KB_W_OUT` (start -> `N_KB`): `+23.35 m`; (end -> `N_KB_W`): `+23.20 m`
- `R_BM_E_IN` (start -> `N_BM_E`): `+60.59 m`; (end -> `N_BM`): `+13.40 m`
- `R_BM_E_OUT` (start -> `N_BM`): `+22.33 m`; (end -> `N_BM_E`): `+61.97 m`
- `R_BM_W_IN` (start -> `N_BM_W`): `+13.05 m`; (end -> `N_BM`): `+20.89 m`
- `R_BM_W_OUT` (start -> `N_BM`): `+27.41 m`; (end -> `N_BM_W`): `+5.73 m`
- `R_SB_E_IN` (start -> `N_SB_E`): `+15.57 m`; (end -> `N_SB`): `+12.63 m`
- `R_SB_E_OUT` (end -> `N_SB_E`): `+7.77 m`
- `R_SB_W_IN` (start -> `N_SB_W`): `+73.47 m`
- `R_SB_W_OUT` (start -> `N_SB`): `+12.63 m`; (end -> `N_SB_W`): `+70.72 m`
