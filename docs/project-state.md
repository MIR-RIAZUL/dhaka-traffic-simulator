# Project State Report (`visual-junctions` @ `3151c59`)

## 1. Standing Agent Rules (`docs/agent-rules.md`)

```markdown
# Standing Agent Rules — Dhaka Traffic Simulator

- Work on the branch the task names. Never force push, never rewrite history.
- Commit messages: plain sentence, no prefix like feat or chore. Small task: 1 commit. Medium: 2 commits. Large: 3 commits. Each commit must compile and describe only its part.
- Do not use the chrome_devtools MCP tool.
- Read only the files and line ranges you need. Do not re-read or re-summarize the whole project.
- Run test.bat at most once per task. Run the long validation suite (--validate) only when the task says so. Redirect long logs to a file under logs/ (git-ignored) and show only the last 20 lines or the summary.
- At most one screenshot per task, only when the task asks for it.
- Keep REST and WebSocket contracts backward compatible unless the task says otherwise.
- Do not invent data or sources; mark unknowns as ASSUMPTION.
- Final answer: at most 25 lines: commits (hash and message), files changed (names only), test result, and anything I must decide. No long explanations.
```

---

## 2. Git State

- **`git branch -a -vv`:**
  - `junctions              4540137 Model Karwan Bazar as one shared ring road and stop tracking logs`
  - `main                   6b9d353 [origin/main] add scene screenshots for Karwan Bazar, Shahbag, and stretch 1`
  - `realism                629260a [origin/realism] Add standing agent rules`
  - `* visual-junctions     3151c59 Add direction and demand-share audit`
  - `remotes/origin/main    6b9d353 add scene screenshots for Karwan Bazar, Shahbag, and stretch 1`
  - `remotes/origin/realism 629260a Add standing agent rules`
- **`git tag`:** `(none)`
- **`git stash list`:** `stash@{0}: On visual-junctions: prompt32-discarded`
- **`git status --short`:** `?? logs/` (git-ignored/untracked logs only)
- **`git remote -v`:** `origin https://github.com/MIR-RIAZUL/dhaka-traffic-simulator.git` (fetch & push)

### Branch Table

| Branch | Head | Date | Subject | vs `main` (B/A) | vs `realism` (B/A) | vs `visual-junctions` (B/A) | Unpushed |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `main` | `6b9d353` | `2026-12-02` | add scene screenshots for Karwan Bazar, Shahbag, and stretch 1 | `0/0` | `7/0` | `15/0` | `0` |
| `realism` | `629260a` | `2026-12-07` | Add standing agent rules | `0/7` | `0/0` | `8/0` | `0` |
| `junctions` | `4540137` | `2026-12-12` | Model Karwan Bazar as one shared ring road and stop tracking logs | `0/24` | `0/17` | `8/17` | `NO_REMOTE_BRANCH` |
| `visual-junctions` | `3151c59` | `2026-12-12` | Add direction and demand-share audit | `0/15` | `0/8` | `0/0` | `NO_REMOTE_BRANCH` |

*(B/A = behind / ahead of the comparison branch.)*

### Commits Since Merge-Base with `main` (`6b9d353`)

#### `realism`
- `629260a` | `2026-12-07` | Add standing agent rules
- `4c4a4a0` | `2026-12-07` | Unify validation protocol, fix failing checks, verify sources and add warm start
- `77b73ab` | `2026-12-06` | Make congestion emerge from demand and friction, add conflict metrics and sources
- `86b96fe` | `2026-12-06` | Strengthen validation, pedestrian density and sensitivity analysis
- `14ed382` | `2026-12-02` | Upgrade traffic behavior with IDM, lateral movement, pedestrians and validation suite
- `bafce7e` | `2026-12-02` | add traffic metrics collector, scenarios, spatial grid, and driver behavior strategies
- `60ed17a` | `2026-12-02` | add pedestrian simulation, driver strategies, and scenario modifiers

#### `junctions`
- `4540137` | `2026-12-12` | Model Karwan Bazar as one shared ring road and stop tracking logs
- `8101204` | `2026-12-11` | Add long-run gridlock gate
- `89692d7` | `2026-12-08` | Remove unused imports, fields, variables, and helper methods
- `2046663` | `2026-12-08` | Fix validation labels and chaos counters and re-validate
- `f526eac` | `2026-12-08` | Relax over-conservative junction rules
- `8880aaf` | `2026-12-08` | Add steady-state junction flow diagnosis
- `cb8cd19` | `2026-12-08` | Buildings, trees and ground detail
- `b1da44b` | `2026-12-08` | Proper signals, pedestrian signals and pedestrians
- `1b6459a` | `2026-12-08` | Realistic roads, markings, kerbs and junction shapes.- Set each junction scene's default zoom so that a car is at least 14 px long, keep the + and - controls, and keep the stretch scenes one zoom level lower.
- `33f12ba` | `2026-12-07` | Add cross-segment overlap and turning tests
- `e0fd784` | `2026-12-07` | Realistic turning and left-hand traffic
- `10db142` | `2026-12-07` | Check overlaps in world space across all segments
- `895b408` | `2026-12-07` | Complete signals and clean vehicle sprites
- `958a2c8` | `2026-12-07` | Draw complete junctions, roundabout and extended roads
- `e70a5e1` | `2026-12-07` | Add live overlap and teleport checks
- `b912288` | `2026-12-07` | Add junction connector paths and roundabout
- `36271e6` | `2026-12-07` | Extend entry and exit roads beyond the scene borders
- *(plus the 7 `realism` commits `629260a..60ed17a`)*

#### `visual-junctions`
- `3151c59` | `2026-12-12` | Add direction and demand-share audit
- `82529b9` | `2026-12-12` | Add OSM transition audit
- `b2308ce` | `2026-12-12` | Undo geometry extensions that made side arms zigzag
- `b304a48` | `2026-12-12` | Match junction path windows to the stop line
- `8964f75` | `2026-12-12` | Move the Karwan Bazar stop line outside the ring
- `2e27cb7` | `2026-12-12` | Close geometry gaps between connected roads
- `ca6b512` | `2026-12-12` | Add visual junction paths to the network API
- `a76cddd` | `2026-12-12` | Add long-run gridlock gate to the realism base
- *(plus the 7 `realism` commits `629260a..60ed17a`)*

---

## 3. Branch Diffs (`realism..visual-junctions` & `visual-junctions..junctions`)

### `git diff --stat realism..visual-junctions` (12 files, +965 / -2)
- **`model` / `config`:** `NetworkLoader.java` (+13), `JunctionPath.java` (+17), `JunctionPathBuilder.java` (+275), `Road.java` (+26), `RoadNetwork.java` (+28), `RoadNetworkBuilder.java` (+41/-), `RoundaboutRing.java` (+56).
- **`simulation`:** none.
- **`vehicle`:** `Vehicle.java` (+2/-1, per-road `stopLinePos` reading `road.getStopLineBufferMeters()`).
- **`frontend`:** none.
- **`docs`:** `docs/transition-audit.md` (+168).
- **`tests`:** `JunctionPathBuilderTest.java` (+104), `GridlockGateTest.java` (+119).
- **`resources`:** `src/main/resources/network/geometry.json` (+118, `ROUNDABOUT_I2` ring geometry).

### In `junctions` but not in `visual-junctions` (17 commits)
- `4540137` | Model Karwan Bazar as one shared ring road and stop tracking logs | `SIM`
- `8101204` | Add long-run gridlock gate | `FRONTEND` (test-only: `GridlockGateTest.java`)
- `89692d7` | Remove unused imports, fields, variables, and helper methods | `SIM`
- `2046663` | Fix validation labels and chaos counters and re-validate | `SIM`
- `f526eac` | Relax over-conservative junction rules | `SIM`
- `8880aaf` | Add steady-state junction flow diagnosis | `SIM`
- `cb8cd19` | Buildings, trees and ground detail | `FRONTEND`
- `b1da44b` | Proper signals, pedestrian signals and pedestrians | `FRONTEND`
- `1b6459a` | Realistic roads, markings, kerbs and junction shapes... | `FRONTEND`
- `33f12ba` | Add cross-segment overlap and turning tests | `SIM`
- `e0fd784` | Realistic turning and left-hand traffic | `MIXED` (frontend + `RoadNetworkBuilder` + `SimulationEngine` + `Vehicle`)
- `10db142` | Check overlaps in world space across all segments | `SIM`
- `895b408` | Complete signals and clean vehicle sprites | `FRONTEND`
- `958a2c8` | Draw complete junctions, roundabout and extended roads | `FRONTEND`
- `e70a5e1` | Add live overlap and teleport checks | `SIM`
- `b912288` | Add junction connector paths and roundabout | `SIM`
- `36271e6` | Extend entry and exit roads beyond the scene borders | `GEOMETRY`

### Realistic-Look Frontend Commits on `visual-junctions`?
- `1b6459a` (Realistic roads, markings, kerbs and junction shapes): **NO**
- `b1da44b` (Proper signals, pedestrian signals and pedestrians): **NO**
- `cb8cd19` (Buildings, trees and ground detail): **NO**
- `895b408` (Complete signals and clean vehicle sprites): **NO**
- `958a2c8` (Draw complete junctions, roundabout and extended roads): **NO**

---

## 4. Code Map (`visual-junctions` @ `3151c59`)

### `src/main/java` Packages
| Package | Classes | Lines |
| :--- | ---: | ---: |
| `edu.uiu.aoop.traffic` | 1 | 12 |
| `edu.uiu.aoop.traffic.config` | 4 | 282 |
| `edu.uiu.aoop.traffic.factory` | 4 | 378 |
| `edu.uiu.aoop.traffic.model` | 12 | 1166 |
| `edu.uiu.aoop.traffic.observer` | 4 | 280 |
| `edu.uiu.aoop.traffic.pedestrian` | 2 | 329 |
| `edu.uiu.aoop.traffic.persistence` | 3 | 126 |
| `edu.uiu.aoop.traffic.reference` | 5 | 344 |
| `edu.uiu.aoop.traffic.scenario` | 14 | 460 |
| `edu.uiu.aoop.traffic.signal` | 3 | 187 |
| `edu.uiu.aoop.traffic.simulation` | 5 | 1449 |
| `edu.uiu.aoop.traffic.state` | 7 | 88 |
| `edu.uiu.aoop.traffic.strategy` | 14 | 592 |
| `edu.uiu.aoop.traffic.validation` | 2 | 1299 |
| `edu.uiu.aoop.traffic.vehicle` | 9 | 762 |
| `edu.uiu.aoop.traffic.web` | 6 | 408 |

### `frontend/src` Files
- `frontend/src/App.module.css` (464), `App.tsx` (21), `main.tsx` (10), `vite-env.d.ts` (1)
- `frontend/src/api/client.ts` (90)
- `frontend/src/components/DashboardPanel.tsx` (704), `MapStage.tsx` (267), `SceneToolbar.tsx` (142), `TopBar.tsx` (182)
- `frontend/src/hooks/useSimulationSocket.ts` (66)
- `frontend/src/pixi/SceneRenderer.ts` (1044), `vehicleSprites.ts` (246)
- `frontend/src/store/useSimStore.ts` (145)
- `frontend/src/styles/theme.css` (37)
- `frontend/src/types/sim.ts` (234)

### `src/test` Classes
- `DhakaTrafficSimulatorApplicationTests` (1 `@Test`)
- `CoordinateConverterTest` (1 `@Test`)
- `NetworkLoaderTest` (1 `@Test`)
- `JunctionPathBuilderTest` (1 `@Test`)
- `RoadNetworkBuilderTest` (3 `@Test`)
- `ScenarioConfigSmokeTest` (1 `@Test`)
- `GridlockGateTest` (1 `@Test`)
- `RealismModelTest` (3 `@Test`)
- `SimulationEngineSmokeTest` (2 `@Test`)
- `NetworkControllerTest` (1 `@Test`)

### `src/main/resources` JSON & Root Scripts
- `network/corridor.json` (7755 B), `network/geometry.json` (12189 B), `network/scenes.json` (3965 B), `profiles/demand.json` (2653 B), `profiles/time-of-day.json` (7299 B).
- `run.bat` (244 B), `test.bat` (133 B), `dev.bat` (860 B), `verify-map.bat` (2486 B).

### `docs/` Files (Last Commit)
- `docs/agent-rules.md` (`629260a`, 2026-12-07)
- `docs/calibration.md` (`4c4a4a0`, 2026-12-07)
- `docs/demo-script.md`, `docs/oop-concepts.md`, `docs/presentation/Final_Presentation.pptx`, `docs/report/Project_Report.docx`, `docs/report/Project_Report.md`, `docs/uml/*`, early `docs/screenshots/*` (`703d431`, 2026-11-29)
- `docs/sources.md` (`b2308ce`, 2026-12-12)
- `docs/transition-audit.md` (`3151c59`, 2026-12-12)
- `docs/validation.md`, `docs/research/dhaka-corridor-data.md`, `docs/validation/*.png` (`4c4a4a0`, 2026-12-07)
- `docs/research/data-gaps.md` (`4298ca1`, 2026-11-29), `docs/research/demand-data.md` (`77b73ab`, 2026-12-06), `docs/research/time-of-day-data.md` (`59e3149`, 2026-11-30)

---

## 5. Feature Matrix

| Feature | `realism` | `junctions` | `visual-junctions` |
| :--- | :--- | :--- | :--- |
| `VehicleFactory` | PRESENT | PRESENT | PRESENT |
| `SignalStrategy` | PRESENT | PRESENT | PRESENT |
| `FixedTimeStrategy` | PRESENT | PRESENT | PRESENT |
| `AdaptiveStrategy` | PRESENT | PRESENT | PRESENT |
| `DriverStyleStrategy` | PRESENT | PRESENT | PRESENT |
| `ChaosProfile` | PRESENT | PRESENT | PRESENT |
| `TimeOfDayProfile` | PRESENT | PRESENT | PRESENT |
| `PedestrianManager` | PRESENT | PRESENT | PRESENT |
| `IdmModel` | PRESENT | PRESENT | PRESENT |
| `SpatialGrid` | PRESENT | PRESENT | PRESENT |
| `SimulationComparator` | PRESENT | PRESENT | PRESENT |
| `ExperimentRunner` | PRESENT | PRESENT | PRESENT |
| `ValidationRunner` | PRESENT | PRESENT | PRESENT |
| `FlowDiagnosisRunner` | ABSENT | PRESENT | ABSENT |
| `RealWorldReferenceService` | PRESENT | PRESENT | PRESENT |
| `JunctionPathBuilder` | ABSENT | ABSENT | PRESENT |
| `RoundaboutRing` | ABSENT | PRESENT | PRESENT |
| `GridlockGateTest` | ABSENT | PRESENT | PRESENT |
| `JunctionAndOverlapTest` | ABSENT | PRESENT | ABSENT |
| `SimulationEngineSmokeTest` | PRESENT | PRESENT | PRESENT |
| `GeometryGapTest` | ABSENT | ABSENT | ABSENT |
| `Show collision boxes` (frontend) | ABSENT | PRESENT | ABSENT |
| Pedestrian signal heads (frontend) | ABSENT | PRESENT | ABSENT |
| Building shadows (frontend) | ABSENT | PRESENT | ABSENT |
| Demo mode | PRESENT | PRESENT | PRESENT |

---

## 6. Tests and Logs

- **`mvn test-compile` (current `visual-junctions` `3151c59`):** **PASS** (`logs/project-state-compile.log`).

| Test Class | Latest Log | Timestamp | Result |
| :--- | :--- | :--- | :--- |
| `DhakaTrafficSimulatorApplicationTests` | `test-bat-cleanup.log` | `2026-12-08 20:21:10` | PASS (1) |
| `CoordinateConverterTest` | `test-bat-cleanup.log` | `2026-12-08 20:21:10` | PASS (1) |
| `NetworkLoaderTest` | `test-bat-cleanup.log` | `2026-12-08 20:21:10` | PASS (1) |
| `JunctionPathBuilderTest` | `revert-tests.log` | `2026-12-12 04:54:23` | PASS (1) |
| `RoadNetworkBuilderTest` | `vg-c2-2.log` | `2026-12-12 04:07:43` | PASS (3) |
| `ScenarioConfigSmokeTest` | `test-bat-cleanup.log` | `2026-12-08 20:21:10` | PASS (1) |
| `GridlockGateTest` | `revert-tests.log` | `2026-12-12 04:54:23` | PASS (1) |
| `RealismModelTest` | `test-bat-cleanup.log` | `2026-12-08 20:21:10` | PASS (3) |
| `SimulationEngineSmokeTest` | `vg-c2-2.log` | `2026-12-12 04:07:43` | PASS (2) |
| `NetworkControllerTest` | `vj-c1-3.log` | `2026-12-12 03:46:34` | PASS (1) |
| `GeometryGapTest` *(removed in `b2308ce`)* | `smooth-run8.log` | `2026-12-12 04:51:11` | PASS (1) |
| `GeometryContinuityTest` *(stashed)* | `smooth-run8.log` | `2026-12-12 04:51:11` | FAIL (F=1, E=0) |
| `JunctionAndOverlapTest` *(on `junctions`)* | `c2-run14.log` | `2026-12-12 03:08:53` | FAIL (F=1, E=0) |

---

## 7. Docs vs Reality

- **`docs/validation.md`** (`4c4a4a0`, `realism`): Reports `5a` Peak `9.65 ± 0.45 km/h`, `5b` Off-Peak `22.92 ± 1.81 km/h`, `2` Per-lane headway `2.66 s`, `4d` shockwave `-11.8 km/h` (marked PASS vs `-12 to -25 km/h` target). Produced on `realism` with the known geometry defects (swapped carriageways and junction gaps).
- **`docs/calibration.md`** (`4c4a4a0`, `realism`): Documents removal of global peak speed multipliers (`1.00` in `TrafficProfile`, `time-of-day.json`, `RushHourScenario`) and retention of `NIGHT_SPEED_MULTIPLIER = 0.92`, `Rain = 0.75`, `Waterlogging = 0.40`. Produced on `realism` with the same geometry defects.
- **`docs/sources.md`** (`b2308ce`, `visual-junctions`): Lists directly verified OSM/BUET/Wikipedia URLs and unverified `ASSUMPTION` parameters. Reflects `visual-junctions` after reverting `2e27cb7` (still has swapped carriageways and gaps in `geometry.json`).
- **`docs/geometry-gaps.md`** (*absent on `visual-junctions`*; created in `2e27cb7`, deleted in `b2308ce`): Audited the 48 gap pairs (largest `116.08 m`) on the pre-revert `geometry.json`.
- **`docs/transition-audit.md`** (`82529b9`, `3151c59`, `visual-junctions`): Audits all 48 transitions, 26 road directions, 24 `N_FG` unmatched ways, and `demand.json` shares against OSM XML on the current `b2308ce` geometry (exposing the swapped carriageways, `NO_CONNECTION` pairs, gaps, and `R_FG_SW_OUT` stub).

---

## 8. Known Defects List (from Repo Docs & Logs Only)

1. **Swapped carriageways (`docs/transition-audit.md`):** `R_MAIN_SB_0`/`R_MAIN_NB_0` (`142049043`/`13848342`) and `R_BM_W_IN`/`R_BM_W_OUT` (`156019127`/`223077997`) run opposite to their matched OSM `oneway=yes` ways.
2. **Impossible / disconnected routes (`docs/transition-audit.md`):** 17 of 48 allowed transitions are `NO_CONNECTION` in OSM (including `R_MAIN_SB_0 -> R_MAIN_SB_1` at `3,800 veh/h` with `39.94 m` sim gap / `110.10 m` real route, and `R_MAIN_NB_1 -> R_MAIN_NB_0` at `3,250 veh/h` with `64.08 m` gap / `84.03 m` route; 6 carry `0.0 veh/h`).
3. **`R_FG_SW_OUT` stub (`docs/transition-audit.md`):** Unmatched to any OSM way (`50%` on `26642183`); synthetic 2-point line `N_FG -> N_FG_SW`; 0 of 24 unmatched ways within 150 m of `N_FG` are Green Road (`গ্রীন রোড`).
4. **Junction geometry gaps (`docs/transition-audit.md`):** Modeling junctions as single `N_*` nodes leaves gaps up to `116.08 m` at `N_FG` and `22–45 m` around the `N_KB` ring (`565194019`).
5. **`I2` stop-line change effect (`8964f75`, `logs/revert-tests.log`, `logs/smooth-run8.log`):** Setting `I2` stop-line buffer to `ringRadius + 1.5 m = 24.4 m` (`a_in = 20.40 m`) leaves `1,938` stopped samples `< a_in` at `I2` (5-min seed 42) and shifts `ExperimentRunner` `09:00` to `10.01 ± 0.62 km/h`.
6. **Gate speed `11.22 km/h` at `09:00` (`logs/revert-tests.log`):** `GridlockGateTest` (`09:00`, min 30–40) measures `11.22 km/h` (`0.8%` stuck, `645` completed), above the `7–10 km/h` published peak band (`GridlockGateTest` threshold is `>= 3.0 km/h`).
7. **Headway definition (`docs/validation.md`):** Saturation check 2 reports per-lane discharge headway (`2.66 s/ln` mean, `n=202`, heavily weighted to `Lane 0` `n=148` at `2.44 s` vs `Lane 1..3` `3.22–3.31 s`) and approach-wide mixed discharge (`2.20 s`).
8. **Tuned parameters & assumptions (`docs/calibration.md`, `docs/sources.md`, `docs/validation.md`):** `NIGHT_SPEED_MULTIPLIER = 0.92`, `RainScenario = 0.75`, `WaterloggingScenario = 0.40`, `MAX_VEHICLES = 550`, `chaosLevel = 60`, `STOP_LINE_BUFFER_METERS = 12.0 m`, plus `ASSUMPTION` demand/mix/friction/signal parameters.
