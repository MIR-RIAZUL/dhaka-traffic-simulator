# Threading, Prediction and Green Light Design

## Threading

- Simulation loop thread: advances the engine at a fixed timestep and
  publishes immutable snapshots. Vehicles are not threads.
- WebSocket broadcaster thread (`ws-broadcaster`): takes snapshots from a
  bounded queue, coalesces stale frames, serialises and sends. A slow or
  broken client cannot stall the engine, and one client failure does not
  skip the others.
- Worker pool (`SimulationJobService`, named `sim-worker-*` threads):
  comparison, 24-hour sweep, calibration, prediction and optimisation run
  as jobs with status, progress and cancellation (`/api/jobs`).
- Scheduled data collector: periodically stores real Dhaka weather from
  Open-Meteo and, only if `TOMTOM_API_KEY` is set, real traffic segment
  speeds. Disabled in tests.

## Prediction

`GET /api/prediction?date=YYYY-MM-DD&time=HH:mm&exceptions=RAIN,HARTAL`

- Baseline: stored observations for the same weekday/hour; fallback is the
  calibrated time-of-day profile, labelled as such.
- Adjustments: Open-Meteo forecast for Dhaka (cached, timeout, offline
  fallback with reduced confidence), Bangladesh Friday/Saturday weekend,
  public holidays, Jummah window, and selected exceptions (rain,
  waterlogging, hartal, VIP closure, accident, roadwork). Exception effect
  sizes are engineering ASSUMPTIONs documented in code, not measured facts.
- Output: congestion level, predicted speed, Farmgate to Shahbag travel
  time, queue estimate, confidence, reasons, data sources, weather,
  baseline sample count, and an explicit insufficient-data flag when the
  baseline has fewer than 3 samples.
- Every prediction is stored. `POST /api/prediction/{id}/actual` records
  the real outcome and `GET /api/prediction/history` shows error, so
  accuracy is measured honestly and a future ML model can train on this
  collected Dhaka dataset.

## Green Light-style recommendation

`GET /api/recommendation?date=&time=&exceptions=` and
`POST /api/simulation/apply-recommendation`.

Google Green Light itself is only available to partner city authorities,
so this is our own engine with the same idea: analyse the predicted
pattern, test timing candidates (main/cross green and offset for each of
the four intersections) in parallel headless simulations, coordinate
offsets for a green wave, and recommend the plan with the best measured
delay, stops and travel time. Impact and emissions figures are estimates
from those simulation runs and are labelled with their basis. Applying a
plan installs the Recommended signal strategy in the live simulation.

## Storage

File-based H2 (`./data/dhaka-traffic`) so configs, observations, weather
snapshots and prediction history survive restarts. Tests use in-memory H2.
