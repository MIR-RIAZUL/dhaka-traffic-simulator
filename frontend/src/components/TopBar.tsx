import { useEffect, useRef, useState } from "react";
import { api, apiErrorMessage } from "../api/client";
import { planScenarioToggles } from "../lib/simLogic";
import { useSimStore } from "../store/useSimStore";
import type { ScenarioType, SimulationSnapshot } from "../types/sim";
import styles from "../App.module.css";

interface DemoPriorState {
  speedMultiplier: number;
  strategyName: string;
  activeScenarios: ScenarioType[];
  running: boolean;
}

const sleep = (ms: number) => new Promise<void>((r) => window.setTimeout(r, ms));

export function TopBar() {
  const connected = useSimStore((s) => s.connected);
  const simState = useSimStore((s) => s.simState);
  const setSimState = useSimStore((s) => s.setSimState);
  const setDemoCaption = useSimStore((s) => s.setDemoCaption);
  const pushToast = useSimStore((s) => s.pushToast);

  const [demoRunning, setDemoRunning] = useState(false);
  const [startEmpty, setStartEmpty] = useState(false);
  const [warmStatus, setWarmStatus] = useState<{ warmingUp: boolean; progress: number }>({
    warmingUp: false,
    progress: 0,
  });
  // Generation counter: stopping the demo invalidates in-flight steps.
  const demoGenRef = useRef(0);
  const priorRef = useRef<DemoPriorState | null>(null);

  const fail = (what: string) => (err: unknown) =>
    pushToast("error", `${what} failed: ${apiErrorMessage(err)}`);

  useEffect(() => {
    if (!warmStatus.warmingUp) return;
    const id = window.setInterval(() => {
      api
        .getWarmStartStatus()
        .then((s) => {
          setWarmStatus({ warmingUp: s.warmingUp, progress: s.progress });
          if (!s.warmingUp) {
            api.getSimState().then(setSimState).catch(fail("Refreshing simulation state"));
          }
        })
        .catch(fail("Warm-start status"));
    }, 250);
    return () => window.clearInterval(id);
    // eslint-disable-next-line react-hooks/exhaustive-deps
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
      .catch(fail("Play"));
  };

  /** Set scenarios to exactly `target`, toggling only what differs from the
   *  latest snapshot (backend exposes only a toggle endpoint). */
  const setScenariosExact = async (
    current: SimulationSnapshot,
    target: ScenarioType[]
  ): Promise<SimulationSnapshot> => {
    let snap = current;
    for (const type of planScenarioToggles(snap.activeScenarios || [], target)) {
      snap = await api.toggleScenario(type);
      setSimState(snap);
    }
    return snap;
  };

  const restorePrior = async () => {
    const prior = priorRef.current;
    priorRef.current = null;
    if (!prior) return;
    // Restore runs under its own generation: a newer demo/stop invalidates
    // it mid-restore instead of fighting the new state.
    const gen = demoGenRef.current;
    const alive = () => demoGenRef.current === gen;
    try {
      let snap = await api.getSimState();
      if (!alive()) return;
      snap = await setScenariosExact(snap, prior.activeScenarios);
      if (!alive()) return;
      if (snap.strategyName !== prior.strategyName) {
        // Backend remembers the last Green Light plan, so RECOMMENDED
        // restores for real instead of silently staying on FIXED.
        snap = await api.setStrategy(prior.strategyName);
        if (!alive()) return;
      }
      if (snap.speedMultiplier !== prior.speedMultiplier) {
        snap = await api.setSpeed(prior.speedMultiplier);
        if (!alive()) return;
      }
      snap = prior.running ? await api.start() : await api.pause();
      if (!alive()) return;
      setSimState(snap);
    } catch (err) {
      pushToast("error", `Restoring pre-demo state failed: ${apiErrorMessage(err)}`);
    }
  };

  const stopDemo = () => {
    demoGenRef.current++;
    setDemoRunning(false);
    setDemoCaption(null);
    void restorePrior();
  };

  useEffect(
    () => () => {
      demoGenRef.current++;
    },
    []
  );

  /** Poll warm-start until done (demo must not narrate over warmup). */
  const waitWarmup = async (alive: () => boolean) => {
    for (let i = 0; i < 240 && alive(); i++) {
      const status = await api.getWarmStartStatus();
      setWarmStatus({ warmingUp: status.warmingUp, progress: status.progress });
      if (!status.warmingUp) return;
      await sleep(250);
    }
  };

  const runDemo = async () => {
    const gen = ++demoGenRef.current;
    const alive = () => demoGenRef.current === gen;
    setDemoRunning(true);
    try {
      const priorSnap = await api.getSimState();
      if (!alive()) return;
      priorRef.current = {
        speedMultiplier: priorSnap.speedMultiplier,
        strategyName: priorSnap.strategyName,
        activeScenarios: [...(priorSnap.activeScenarios || [])],
        running: priorSnap.running,
      };

      // Step 1: clean normal flow. Each step is awaited before the next.
      setDemoCaption("Demo (1/5): Normal weekday flow with Fixed signals.");
      let snap = await api.reset();
      if (!alive()) return;
      snap = await setScenariosExact(snap, []);
      if (!alive()) return;
      snap = await api.setStrategy("FIXED");
      if (!alive()) return;
      snap = await api.setSpeed(2);
      if (!alive()) return;
      snap = await api.start();
      if (!alive()) return;
      setSimState(snap);
      // Reset+start warms up asynchronously; wait for steady state
      // before the step-1 narration clock starts.
      await waitWarmup(alive);
      if (!alive()) return;
      setSimState(await api.getSimState());
      if (!alive()) return;
      await sleep(30000);
      if (!alive()) return;

      setDemoCaption("Demo (2/5): Peak Rush Hour surge — queues building at Farmgate & Karwan Bazar.");
      snap = await setScenariosExact(await api.getSimState(), ["RUSH_HOUR"]);
      if (!alive()) return;
      setSimState(snap);
      await sleep(35000);
      if (!alive()) return;

      setDemoCaption("Demo (3/5): Switched to Adaptive queue-responsive signal control.");
      snap = await api.setStrategy("ADAPTIVE");
      if (!alive()) return;
      setSimState(snap);
      await sleep(35000);
      if (!alive()) return;

      setDemoCaption("Demo (4/5): Emergency Ambulance dispatched — priority signal preemption.");
      await api.spawnAmbulance();
      if (!alive()) return;
      await sleep(40000);
      if (!alive()) return;

      setDemoCaption("Demo (5/5): Broken-Down Bus near Karwan Bazar — lane blockage & upstream jam.");
      snap = await setScenariosExact(await api.getSimState(), ["RUSH_HOUR", "BROKEN_DOWN_BUS"]);
      if (!alive()) return;
      setSimState(snap);
      await sleep(35000);
      if (!alive()) return;

      setDemoCaption(null);
      setDemoRunning(false);
      if (alive()) await restorePrior();
    } catch (err) {
      if (alive()) {
        pushToast("error", `Demo stopped: ${apiErrorMessage(err)}`);
        setDemoCaption(null);
        setDemoRunning(false);
        await restorePrior();
      }
    }
  };

  const speed = simState?.speedMultiplier ?? 1;
  const strategy = simState?.strategyName ?? "FIXED";

  return (
    <header className={styles.header}>
      <div className={styles.titleGroup}>
        <h1 className={styles.title}>Dhaka Traffic Chaos Simulator</h1>
        <span className={styles.status}>
          Backend: {connected ? "UP (WebSocket live)" : "DISCONNECTED — reconnecting…"}
        </span>
      </div>
      <div className={styles.controls}>
        <button type="button" className={simState?.running ? styles.btnActive : ""} onClick={handlePlay}>
          {warmStatus.warmingUp ? `Warming ${warmStatus.progress}%` : "Play"}
        </button>
        <label style={{ display: "inline-flex", alignItems: "center", gap: 4, fontSize: "0.75rem", color: "#cbd5e1" }}>
          <input
            type="checkbox"
            checked={startEmpty}
            onChange={(e) => {
              const v = e.target.checked;
              setStartEmpty(v);
              api
                .setStartEmpty(v)
                .then(setSimState)
                .catch((err) => {
                  setStartEmpty(!v);
                  fail("Start-empty setting")(err);
                });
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
        <button type="button" onClick={() => api.pause().then(setSimState).catch(fail("Pause"))}>
          Pause
        </button>
        <button type="button" onClick={() => api.reset().then(setSimState).catch(fail("Reset"))}>
          Reset
        </button>
        {[1, 2, 5].map((m) => (
          <button
            key={m}
            type="button"
            className={speed === m ? styles.btnActive : ""}
            onClick={() => api.setSpeed(m).then(setSimState).catch(fail("Speed change"))}
          >
            {m}x
          </button>
        ))}
        <select
          aria-label="Signal Strategy"
          value={strategy}
          onChange={(e) => api.setStrategy(e.target.value).then(setSimState).catch(fail("Strategy change"))}
        >
          <option value="FIXED">Signal: Fixed</option>
          <option value="ADAPTIVE">Signal: Adaptive</option>
          <option value="RECOMMENDED" disabled={strategy !== "RECOMMENDED"}>
            Signal: Recommended (Green Light)
          </option>
        </select>
        <button
          type="button"
          className={styles.btnDanger}
          onClick={() =>
            api
              .spawnAmbulance()
              .then((r) => pushToast("info", r.message))
              .catch(fail("Ambulance dispatch"))
          }
        >
          + Ambulance
        </button>
        <button
          type="button"
          className={demoRunning ? styles.btnDemoActive : ""}
          onClick={() => (demoRunning ? stopDemo() : void runDemo())}
        >
          {demoRunning ? "Stop Demo" : "Demo"}
        </button>
        <span className={styles.telemetry}>
          t={(simState?.simTimeSeconds ?? 0).toFixed(1)}s | Vehicles: {simState?.vehicles.length ?? 0} |{" "}
          {strategy}
        </span>
      </div>
    </header>
  );
}
