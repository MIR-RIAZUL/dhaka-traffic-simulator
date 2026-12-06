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
  const [startEmpty, setStartEmpty] = useState(false);
  const [warmStatus, setWarmStatus] = useState<{ warmingUp: boolean; progress: number }>({
    warmingUp: false,
    progress: 0,
  });
  const timersRef = useRef<number[]>([]);

  useEffect(() => {
    if (!warmStatus.warmingUp) return;
    const id = window.setInterval(() => {
      api
        .getWarmStartStatus()
        .then((s) => {
          setWarmStatus({ warmingUp: s.warmingUp, progress: s.progress });
          if (!s.warmingUp) {
            api.getSimState().then(setSimState).catch(() => {});
          }
        })
        .catch(() => {});
    }, 250);
    return () => window.clearInterval(id);
  }, [warmStatus.warmingUp, setSimState]);

  const handlePlay = () => {
    api
      .start()
      .then((snap) => {
        setSimState(snap);
        if (!startEmpty && snap.tickCount === 0) {
          setWarmStatus({ warmingUp: true, progress: 0 });
        }
      })
      .catch(() => {});
  };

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
          onClick={handlePlay}
        >
          {warmStatus.warmingUp ? `Warming ${warmStatus.progress}%` : "Play"}
        </button>
        <label style={{ display: "inline-flex", alignItems: "center", gap: 4, fontSize: "0.75rem", color: "#cbd5e1" }}>
          <input
            type="checkbox"
            checked={startEmpty}
            onChange={(e) => {
              const v = e.target.checked;
              setStartEmpty(v);
              api.setStartEmpty(v).catch(() => {});
            }}
          />
          Start empty
        </label>
        {warmStatus.warmingUp && (
          <div
            title={`Preloading steady state: ${warmStatus.progress}%`}
            style={{ width: 70, height: 8, background: "#1e293b", borderRadius: 4, overflow: "hidden" }}
          >
            <div style={{ width: `${warmStatus.progress}%`, height: "100%", background: "#38bdf8" }} />
          </div>
        )}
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
