import { create } from "zustand";
import type {
  DailySweepResult,
  RealWorldRow,
  RoadNetwork,
  ScenarioConfigDto,
  SceneDef,
  SceneGeoJson,
  SimulationSnapshot,
} from "../types/sim";

export interface SceneMetrics {
  vehiclesInScene: number;
  avgSpeedKmh: number;
  junctionQueue: number;
}

export interface ChartHistoryPoint {
  label: string;
  avgSpeed: number;
  jamLevel: number;
}

export interface Toast {
  id: number;
  kind: "error" | "success" | "info";
  message: string;
}

interface SimStoreState {
  connected: boolean;
  /** Wall-clock ms of the last snapshot received (REST or WebSocket). */
  lastSnapshotAt: number | null;
  toasts: Toast[];
  pushToast: (kind: Toast["kind"], message: string) => void;
  dismissToast: (id: number) => void;
  network: RoadNetwork | null;
  scenes: SceneDef[];
  activeSceneId: string;
  geoJsonCache: Record<string, SceneGeoJson>;
  simState: SimulationSnapshot | null;

  showLanes: boolean;
  showCongestion: boolean;
  showTimers: boolean;
  showFps: boolean;
  showCollisionBoxes: boolean;
  fps: number;

  selectedVehicleId: string | null;
  followingVehicleId: string | null;
  sceneMetrics: SceneMetrics;

  chartHistory: ChartHistoryPoint[];
  sweep24h: DailySweepResult | null;
  references: RealWorldRow[];
  configs: ScenarioConfigDto[];
  demoCaption: string | null;

  setConnected: (connected: boolean) => void;
  setNetwork: (network: RoadNetwork) => void;
  setScenes: (scenes: SceneDef[], initialId: string) => void;
  setActiveSceneId: (id: string) => void;
  cacheGeoJson: (id: string, data: SceneGeoJson) => void;
  setSimState: (state: SimulationSnapshot) => void;

  setShowLanes: (v: boolean) => void;
  setShowCongestion: (v: boolean) => void;
  setShowTimers: (v: boolean) => void;
  setShowFps: (v: boolean) => void;
  setShowCollisionBoxes: (v: boolean) => void;
  setFps: (fps: number) => void;

  setSelectedVehicleId: (id: string | null) => void;
  setFollowingVehicleId: (id: string | null) => void;
  setSceneMetrics: (m: SceneMetrics) => void;

  setSweep24h: (r: DailySweepResult) => void;
  setReferences: (rows: RealWorldRow[]) => void;
  setConfigs: (cfgs: ScenarioConfigDto[]) => void;
  setDemoCaption: (caption: string | null) => void;
}

let lastChartPushMs = 0;

export const useSimStore = create<SimStoreState>((set) => ({
  connected: false,
  network: null,
  scenes: [],
  activeSceneId: "farmgate",
  geoJsonCache: {},
  simState: null,

  showLanes: true,
  showCongestion: false,
  showTimers: false,
  showFps: false,
  showCollisionBoxes: false,
  fps: 0,

  selectedVehicleId: null,
  followingVehicleId: null,
  sceneMetrics: { vehiclesInScene: 0, avgSpeedKmh: 0, junctionQueue: 0 },

  chartHistory: [],
  sweep24h: null,
  references: [],
  configs: [],
  demoCaption: null,

  lastSnapshotAt: null,
  toasts: [],
  pushToast: (kind, message) =>
    set((s) => {
      // Dedupe identical recent toasts (e.g. backend down firing many calls).
      if (s.toasts.some((t) => t.kind === kind && t.message === message)) return s;
      const toast: Toast = { id: Date.now() + Math.random(), kind, message };
      window.setTimeout(() => useSimStore.getState().dismissToast(toast.id), kind === "error" ? 8000 : 4500);
      return { toasts: [...s.toasts.slice(-4), toast] };
    }),
  dismissToast: (id) => set((s) => ({ toasts: s.toasts.filter((t) => t.id !== id) })),
  setConnected: (connected) => set({ connected }),
  setNetwork: (network) => set({ network }),
  setScenes: (scenes, initialId) => set({ scenes, activeSceneId: initialId }),
  setActiveSceneId: (activeSceneId) => set({ activeSceneId, followingVehicleId: null }),
  cacheGeoJson: (id, data) =>
    set((s) => ({ geoJsonCache: { ...s.geoJsonCache, [id]: data } })),

  setSimState: (simState) =>
    set((s) => {
      const now = performance.now();
      let chartHistory = s.chartHistory;
      if (simState.metrics && now - lastChartPushMs >= 900) {
        lastChartPushMs = now;
        const nextPoint: ChartHistoryPoint = {
          label: `${Math.round(simState.simTimeSeconds)}s`,
          avgSpeed: Number(simState.metrics.avgSpeedKmh.toFixed(1)),
          jamLevel: simState.metrics.jamLevel,
        };
        chartHistory = [...s.chartHistory.slice(-34), nextPoint];
      }
      const selectedStillExists =
        s.selectedVehicleId && simState.vehicles.some((v) => v.id === s.selectedVehicleId);
      return {
        simState,
        lastSnapshotAt: Date.now(),
        chartHistory,
        selectedVehicleId: selectedStillExists ? s.selectedVehicleId : null,
        followingVehicleId: selectedStillExists ? s.followingVehicleId : null,
      };
    }),

  setShowLanes: (showLanes) => set({ showLanes }),
  setShowCongestion: (showCongestion) => set({ showCongestion }),
  setShowTimers: (showTimers) => set({ showTimers }),
  setShowFps: (showFps) => set({ showFps }),
  setShowCollisionBoxes: (showCollisionBoxes) => set({ showCollisionBoxes }),
  setFps: (fps) => set({ fps }),

  setSelectedVehicleId: (selectedVehicleId) =>
    set((s) => ({
      selectedVehicleId,
      followingVehicleId: selectedVehicleId ? s.followingVehicleId : null,
    })),
  setFollowingVehicleId: (followingVehicleId) => set({ followingVehicleId }),
  setSceneMetrics: (sceneMetrics) => set({ sceneMetrics }),

  setSweep24h: (sweep24h) => set({ sweep24h }),
  setReferences: (references) => set({ references }),
  setConfigs: (configs) => set({ configs }),
  setDemoCaption: (demoCaption) => set({ demoCaption }),
}));
