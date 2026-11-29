import { TopBar } from "./components/TopBar";
import { SceneToolbar } from "./components/SceneToolbar";
import { MapStage } from "./components/MapStage";
import { DashboardPanel } from "./components/DashboardPanel";
import { useSimulationSocket } from "./hooks/useSimulationSocket";
import styles from "./App.module.css";

export function App() {
  useSimulationSocket();

  return (
    <div className={styles.shell}>
      <TopBar />
      <SceneToolbar />
      <main className={styles.workspace}>
        <MapStage />
        <DashboardPanel />
      </main>
    </div>
  );
}
