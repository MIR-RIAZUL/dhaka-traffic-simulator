import { useEffect, useState } from "react";
import { TopBar } from "./components/TopBar";
import { SceneToolbar } from "./components/SceneToolbar";
import { MapStage } from "./components/MapStage";
import { DashboardPanel } from "./components/DashboardPanel";
import { useSimulationSocket } from "./hooks/useSimulationSocket";
import { useSimStore } from "./store/useSimStore";
import styles from "./App.module.css";

function Toasts() {
  const toasts = useSimStore((s) => s.toasts);
  const dismissToast = useSimStore((s) => s.dismissToast);
  if (!toasts.length) return null;
  return (
    <div className={styles.toastStack} role="status" aria-live="polite">
      {toasts.map((t) => (
        <div
          key={t.id}
          className={`${styles.toast} ${t.kind === "error" ? styles.toastError : t.kind === "success" ? styles.toastSuccess : ""}`}
        >
          <span style={{ flex: 1 }}>{t.message}</span>
          <button type="button" aria-label="Dismiss" onClick={() => dismissToast(t.id)}>
            x
          </button>
        </div>
      ))}
    </div>
  );
}

function StaleBanner() {
  const connected = useSimStore((s) => s.connected);
  const lastSnapshotAt = useSimStore((s) => s.lastSnapshotAt);
  const [, setNow] = useState(Date.now());
  useEffect(() => {
    const id = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, []);
  const ageSec = lastSnapshotAt ? Math.floor((Date.now() - lastSnapshotAt) / 1000) : null;
  if (connected && (ageSec === null || ageSec < 5)) return null;
  return (
    <div className={styles.staleBanner} role="alert">
      {!connected
        ? "Backend disconnected — reconnecting… Numbers on screen may be stale."
        : `No fresh simulation data for ${ageSec}s — numbers on screen may be stale.`}
      {ageSec !== null ? ` Last update ${ageSec}s ago.` : " No snapshot received yet."}
    </div>
  );
}

export function App() {
  useSimulationSocket();

  return (
    <div className={styles.shell}>
      <TopBar />
      <StaleBanner />
      <SceneToolbar />
      <main className={styles.workspace}>
        <MapStage />
        <DashboardPanel />
      </main>
      <Toasts />
    </div>
  );
}
