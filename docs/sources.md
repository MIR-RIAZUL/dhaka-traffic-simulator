# Sources, Direct Verification Status, and Documented Assumptions

This document lists every external numerical value used in `dhaka-traffic-simulator` with its canonical URL, whether the primary page could be directly opened and verified via HTTP fetch, what it states, and whether it matches the code. **Any number that could not be directly confirmed from an opened primary page/table is listed under "Not Verified" and treated as an `ASSUMPTION` in code comments, JSON, and docs.**

---

## 1. Directly Verified Primary Sources

| Parameter | Value Used in Code | Canonical URL | HTTP Fetch Status | Exact Page / Tag / Value | Matches Code? |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Kazi Nazrul Islam Ave S `maxspeed` | `60 km/h` | `https://www.openstreetmap.org/api/0.6/way/235293033` | **Opened (`200 OK`)** | XML tag `<tag k="maxspeed" v="60"/>` | **Yes** |
| Corridor node/way geometry & arm lanes | `2,352 m` chain; `1–4` lanes | `https://www.openstreetmap.org/api/0.6/way/367207873` (and Overpass API) | **Opened (`200 OK`)** | OSM way/node coordinates & `lanes` tags | **Yes** |
| Junction OSM XML extracts (`data/osm/N_FG.osm`, `N_KB.osm`, `N_BM.osm`, `N_SB.osm`) | Real OSM ways/nodes around `I1–I4`; `R_MAIN_SB_0`/`NB_0` (`13848342`/`142049043`) & `R_BM_W_IN`/`OUT` (`223077997`/`156019127`) rebuilt from OSM nodes | `https://api.openstreetmap.org/api/0.6/map?bbox=...` (fetched `2026-12-12`) | **Opened (`200 OK`)** | `(c) OpenStreetMap contributors (ODbL)` — saved XML ways & node IDs | **Yes** |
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
