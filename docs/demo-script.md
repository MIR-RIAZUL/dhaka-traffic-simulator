# 5-Minute Live Demo Script — Dhaka Traffic Chaos Simulator

**Backup Plan (If Internet / Satellite Tiles Fail):**
In the top toolbar, click **Light map** or **Street map** (or open `http://localhost:8080/?base=light`). If CDN tiles are unreachable, the transparent canvas overlay still renders all real-scale roads, zebra crossings, signal lights, and live vehicles cleanly.

---

### Minute 0:00 – 0:45 | Introduction & Real Dhaka Corridor
- **Action:** Start with `run.bat`, open `http://localhost:8080`.
- **Say:** *"This is the Dhaka Traffic Chaos Simulator modeling the 2.35 km Kazi Nazrul Islam Avenue corridor from Farmgate through Karwan Bazar (SAARC Fountain) and Bangla Motor to Shahbag. The geometry comes from OpenStreetMap ground-level ways, overlaid on real satellite imagery."*
- **Click:** Click **Farmgate**, then **Bangla Motor** in the Camera toolbar (zoom 19) so the audience sees zebra crossings, thin stop-line signal heads, and detailed top-down sprites (rickshaws, CNGs, buses, cars, motorbikes) following real curved lanes.

### Minute 0:45 – 1:45 | Calibration, Chaos Slider & Vehicle Follow
- **Action:** Click **Corridor** to zoom back out (or stay zoomed at Bangla Motor).
- **Say:** *"Our Rush Hour profile is calibrated to Dhaka research (8.58 km/h vs 7–15 km/h target), and Off-Peak calibrates to 23.13 km/h vs 20–35 km/h."*
- **Click:** Drag the **Chaos** slider from `60` down to `0`, then up to `100` to show orderly lanes vs Dhaka lateral drift and gap-squeezing.
- **Click:** Click any moving vehicle on the map to open its info card, then click **Follow** to track it smoothly, and drag the map to release the camera.

### Minute 1:45 – 3:30 | Scripted Demo Mode (Fixed vs Adaptive, Rain, Ambulance, Broken Bus)
- **Click:** Click **Demo** in the top control bar (or demonstrate manually if short on time).
- **Say:** *"Demo Mode runs a scripted sequence: first Rush Hour with Fixed-Time signals (55s/35s), then Adaptive signals extending green for the longest queues, then Monsoon Rain (-25% speed, longer braking, riders sheltering), then an Emergency Ambulance with signal preemption and lane yielding, and finally a Broken-Down Bus causing an upstream jam."*
- **Note:** Point out the live caption banner at the bottom of the map and the **Avg Speed / Jam Level / Waiting Queue** Chart.js charts updating in real time. Click **Stop Demo** when ready to move on.

### Minute 3:30 – 4:30 | Save/Load (H2) & What-If Comparison
- **Click:** Expand **Save & Load Setup (H2)**, type `"Rain Adaptive"`, and click **Save**, then click **Load** to show repeatable seeded runs (`seed=42`).
- **Click:** Expand **What-If Comparison (120s Headless)** and click **Compare Fixed vs Adaptive**.
- **Say:** *"This runs two headless 120-second simulations with the same random seed faster than real time and compares average speed, waiting time, jam level, and throughput side-by-side."*

### Minute 4:30 – 5:00 | Wrap-Up & Questions
- **Say:** *"The system demonstrates Builder, Factory, State, Strategy, and Observer patterns in Spring Boot with WebSocket streaming and H2 persistence. Thank you — happy to take questions."*
