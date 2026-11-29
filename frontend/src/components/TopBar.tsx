import { useEffect, useRef, useState } from "react";
import { api } from "../api/client";
import { useSimStore } from "../store/useSimStore";
import styles from "../App.module.css";

export function TopBar() {
  const connected = useSimStore((s) => s.connected);
  const simState = useSimStore((s) => s.simState);
  const setSimState = useSimStore((s) => s.setSimState);
  const setDemoCaption = useSimStore((s) => s.setDemoCaption);

  const [demoRunning, setDemoRunning] = useState(false);
  const timersRef = useRef<number[]>([]);

  const stopDemo = () => {
    timersRef.current.forEach((id) => window.clearTimeout(id));
    timersRef.current = [];
    setDemoRunning(false);
    setDemoCaption(null);
  };

  useEffect(() => () => stopDemo(), []);

  const toggleDemo = () => {
    if (demoRunning) {
      stopDemo();
      return;
    }
    setDemoRunning(true);
    setDemoCaption("Demo (1/5): Normal weekday flow with Fixed 55s/35s signals.");
    api.reset().then(setSimState).catch(() => {});
    api.setStrategy("FIXED").then(setSimState).catch(() => {});
    api.setSpeed(2).then(setSimState).catch(() => {});
    api.start().then(setSimState).catch(() => {});

    const schedule = (ms: number, fn: () => void) => {
      timersRef.current.push(window.setTimeout(fn, ms));
    };

    schedule(30000, () => {
      api.toggleScenario("RUSH_HOUR").then(setSimState).catch(() => {});
      setDemoCaption("Demo (2/5): Peak Rush Hour surge — queues building at Farmgate & Karwan Bazar.");
    });
    schedule(65000, () => {
      api.setStrategy("ADAPTIVE").then(setSimState).catch(() => {});
      setDemoCaption("Demo (3/5): Switched to Adaptive queue-responsive signal control.");
    });
    schedule(100000, () => {
      api.spawnAmbulance().catch(() => {});
      setDemoCaption("Demo (4/5): Emergency Ambulance dispatched — priority signal preemption & yielding.");
    });
    schedule(140000, () => {
      api.toggleScenario("BROKEN_DOWN_BUS").then(setSimState).catch(() => {});
      setDemoCaption("Demo (5/5): Broken-Down Bus near Karwan Bazar — lane blockage & upstream jam.");
    });
    schedule(175000, stopDemo);
  };

  const speed = simState?.speedMultiplier ?? 1;
  const strategy = simState?.strategyName ?? "FIXED";

  return (
    <header className={styles.header}>
      <div className={styles.titleGroup}>
        <h1 className={styles.title}>Dhaka Traffic Chaos Simulator</h1>
        <span className={styles.status}>
          Backend: {connected ? "UP (WebSocket live)" : "connecting..."}
        </span>
      </div>
      <div className={styles.controls}>
        <button
          type="button"
          className={simState?.running ? styles.btnActive : ""}
          onClick={() => api.start().then(setSimState).catch(() => {})}
        >
          Play
        </button>
        <button
          type="button"
          onClick={() => api.pause().then(setSimState).catch(() => {})}
        >
          Pause
        </button>
        <button
          type="button"
          onClick={() => api.reset().then(setSimState).catch(() => {})}
        >
          Reset
        </button>
        {[1, 2, 5].map((m) => (
          <button
            key={m}
            type="button"
            className={speed === m ? styles.btnActive : ""}
            onClick={() => api.setSpeed(m).then(setSimState).catch(() => {})}
          >
            {m}x
          </button>
        ))}
        <select
          aria-label="Signal Strategy"
          value={strategy}
          onChange={(e) => api.setStrategy(e.target.value).then(setSimState).catch(() => {})}
        >
          <option value="FIXED">Signal: Fixed</option>
          <option value="ADAPTIVE">Signal: Adaptive</option>
        </select>
        <button
          type="button"
          className={styles.btnDanger}
          onClick={() => api.spawnAmbulance().catch(() => {})}
        >
          + Ambulance
        </button>
        <button
          type="button"
          className={demoRunning ? styles.btnDemoActive : ""}
          onClick={toggleDemo}
        >
          {demoRunning ? "Stop Demo" : "Demo"}
        </button>
        <span className={styles.telemetry}>
          t={(simState?.simTimeSeconds ?? 0).toFixed(1)}s | Vehicles:{" "}
          {simState?.vehicles.length ?? 0} | {strategy}
        </span>
      </div>
    </header>
  );
}
