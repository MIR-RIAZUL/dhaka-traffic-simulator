# Viva Questions and Answers

Simple-English answers for the CSE 2118 presentation. Say the honest
limitation when asked; do not claim more than the data supports.

## Problem and purpose

**What problem does your project solve?**
Dhaka congestion on the Farmgate to Shahbag corridor. The system simulates
traffic, predicts traffic for tomorrow and the day after, and recommends
better signal timing. Engineers can test a timing change in simulation
before applying it on the real road.

**Why this corridor?**
Farmgate, Karwan Bazar, Bangla Motor and Shahbag are four major
intersections on one busy corridor, with buses, cars, CNGs, rickshaws,
motorbikes, pedestrians, metro and flyovers in a short distance.

**How is it different from Google Maps?**
Maps shows current traffic. Our system models vehicle behaviour, tests
scenarios like rain or hartal, predicts a future date and time, and
recommends signal timing with measured impact inside the simulation.

**Why not use Google Green Light directly?**
Google offers Green Light only to partner city authorities. There is no
public model or API for students. So we built our own Green Light-style
engine: pattern analysis, timing recommendation, green-wave coordination,
and before/after impact measurement.

**What is the real-life use?**
A traffic authority can test signal timing safely before applying it,
plan police deployment for rain or events, estimate travel time for
commuters, plan ambulance priority, and estimate fuel and emission saving
from less stop-and-go traffic. No new hardware is needed for timing
changes, but real deployment needs the city authority to accept and apply
the recommendation.

## OOP

**Where is inheritance and polymorphism?**
Abstract `Vehicle` with `Bus`, `Car`, `CNG`, `Rickshaw`, `Motorbike` and
`Ambulance`. The engine works with the abstract type.

**Which design patterns did you use?**
Factory for vehicle creation, Strategy for driver style and signal
strategy (Fixed, Adaptive, Recommended), State for moving, waiting,
broken-down and parked vehicles, Observer for metrics and WebSocket
broadcasting, and Builder for the road network.

**Why interfaces and abstract classes?**
A new vehicle type or signal strategy can be added without rewriting the
simulation engine. This is open-closed design.

## Threading

**Where is threading used?**
One simulation loop thread, one WebSocket broadcaster thread with a queue,
a worker pool for heavy jobs (comparison, 24-hour sweep, calibration,
prediction, optimisation), and a scheduled data-collector thread.

**Why not one thread per vehicle?**
Hundreds of threads cause overhead, race conditions and non-deterministic
results. Vehicles are data updated by one engine thread; parallelism is
used where work is independent, such as testing many signal timings.

**How do you avoid race conditions?**
Engine state is guarded, snapshots sent to clients are immutable, queues
and concurrent collections are used between threads, and a slow WebSocket
client cannot block the engine because broadcasting is a separate thread
that drops stale frames.

## Realism and data

**Where did the data come from?**
OpenStreetMap geometry and buildings, published Dhaka traffic studies for
speed and demand ranges, real Open-Meteo weather forecast for Dhaka, the
Bangladesh weekend and holiday calendar, and stored observations.
Assumed values are labelled ASSUMPTION in the data and docs.

**How do you know behaviour is realistic?**
Calibration against published Dhaka peak and off-peak speed ranges,
validation checks (queue discharge, shockwave, determinism, overlap measurement),
and prediction-versus-actual tracking. This shows plausibility, not proof;
demand per entry arm is still partly assumed.

**Are building heights real?**
Where OpenStreetMap has levels, we use them. Where it does not, height is
a deterministic estimate for visual realism only, and the legend says so.

## Prediction and recommendation

**How does prediction work?**
Baseline from stored observations for the same weekday and hour, or the
calibrated time-of-day profile when observations are few. Then adjustments
for real weather forecast, Friday/Saturday weekend, public holiday,
Jummah time, and user-selected exceptions such as rain, waterlogging,
hartal, VIP closure, accident or roadwork. Output includes congestion,
speed, travel time, queue estimate, confidence, reasons and data sources.

**Is it AI or dummy data?**
No dummy data is presented as real. It starts as a transparent statistical
model. The data collector stores real weather and, if a TomTom key is
provided, real segment speeds, so a machine-learning model can later be
trained on our own collected Dhaka dataset. When data is thin, the system
says insufficient data and lowers confidence.

**How does the recommendation work?**
The optimiser tests signal timing candidates (main green, cross green,
offset per intersection) in parallel headless simulations on the worker
pool, scores delay, stops and travel time, coordinates offsets for a
green wave, and recommends the best plan with plain-language reasons.

**How much improvement?**
Measured live in the same simulation: Fixed versus Adaptive versus
Recommended. We report the measured numbers from that run, not a fixed
promised percentage.

## Hard questions

**What are the limitations?**
One corridor, partly assumed demand and signal timings, manual police
control in real Dhaka, and a small real dataset at the start. Prediction
confidence grows as collected data grows. In saturated rush hour, vehicle
overlap and stop-line spillback are reduced and measured, not zero; we do
not claim a bug-free or zero-overlap simulation.

**What is the signal cycle?**
84 seconds: main road 22s green per direction, cross road 14s per
direction, 2s yellow and 1s all-red between directions. Pedestrian green
runs parallel to moving traffic, never against it. Police override and
applying a recommended plan also pass through yellow and all-red.

**Does compare use my live settings?**
Yes. The Fixed versus Adaptive comparison uses your live chaos level,
traffic-mix override and active scenarios, so both sides are tested under
the conditions you see on screen.

**What if the internet or weather API fails?**
Cached or no weather is used, confidence is reduced, and the UI states
that weather was unavailable. The simulator itself works offline with the
bundled OpenStreetMap data.

**Future work?**
More corridors, larger collected dataset and ML model, bus priority,
ambulance green corridor, and a proposal for the city authority.
