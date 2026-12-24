import type {
  AutoMatchResult,
  ComparisonResult,
  DailySweepResult,
  DayType,
  RealWorldRow,
  RoadNetwork,
  ApplyRecommendationPayload,
  PredictionException,
  PredictionResult,
  RecommendationResult,
  ScenarioConfigDto,
  ScenarioType,
  SceneGeoJson,
  ScenesConfig,
  SimulationSnapshot,
  TrafficProfile,
} from "../types/sim";

async function checkedFetch(url: string, init?: RequestInit): Promise<Response> {
  let res: Response;
  try {
    res = await fetch(url, init);
  } catch {
    throw new Error(`Cannot reach backend (${url}). Is it running on :8080?`);
  }
  if (!res.ok) {
    let detail = "";
    try {
      const body = await res.text();
      detail = body ? ` — ${body.slice(0, 180)}` : "";
    } catch {
      /* body unreadable; status alone is enough */
    }
    throw new Error(`HTTP ${res.status} on ${url}${detail}`);
  }
  return res;
}

async function jsonFetch<T>(url: string, init?: RequestInit): Promise<T> {
  const res = await checkedFetch(url, init);
  return (await res.json()) as T;
}

/** For endpoints with no JSON body (deletes). Still checks HTTP status. */
async function voidFetch(url: string, init?: RequestInit): Promise<void> {
  await checkedFetch(url, init);
}

function predictionQuery(date: string, time: string, exceptions: PredictionException[]): string {
  const q = new URLSearchParams({ date, time });
  if (exceptions.length) q.set("exceptions", exceptions.join(","));
  return q.toString();
}

export const api = {
  getNetwork: () => jsonFetch<RoadNetwork>("/api/network"),
  getScenes: () => jsonFetch<ScenesConfig>("/api/scenes"),
  getSceneGeoJson: (id: string) => jsonFetch<SceneGeoJson>(`/api/scenes/${encodeURIComponent(id)}/geojson`),
  getSimState: () => jsonFetch<SimulationSnapshot>("/api/sim/state"),

  start: () => jsonFetch<SimulationSnapshot>("/api/sim/start", { method: "POST" }),
  pause: () => jsonFetch<SimulationSnapshot>("/api/sim/pause", { method: "POST" }),
  reset: () => jsonFetch<SimulationSnapshot>("/api/sim/reset", { method: "POST" }),
  setStartEmpty: (enabled: boolean) =>
    jsonFetch<SimulationSnapshot>(`/api/sim/start-empty?enabled=${enabled}`, { method: "POST" }),
  getWarmStartStatus: () =>
    jsonFetch<{ warmingUp: boolean; progress: number; startEmpty: boolean }>("/api/sim/warm-start/status"),
  setSpeed: (multiplier: number) =>
    jsonFetch<SimulationSnapshot>(`/api/sim/speed?multiplier=${multiplier}`, { method: "POST" }),
  setStrategy: (type: string) =>
    jsonFetch<SimulationSnapshot>(`/api/sim/strategy?type=${encodeURIComponent(type)}`, { method: "POST" }),
  setProfile: (profile: TrafficProfile) =>
    jsonFetch<SimulationSnapshot>(`/api/sim/profile?profile=${profile}`, { method: "POST" }),
  setClock: (dayType: DayType, hour: number, minute: number) =>
    jsonFetch<SimulationSnapshot>(`/api/sim/clock?dayType=${dayType}&hour=${hour}&minute=${minute}`, {
      method: "POST",
    }),
  setChaos: (level: number) =>
    jsonFetch<SimulationSnapshot>(`/api/sim/chaos?level=${level}`, { method: "POST" }),
  toggleScenario: (type: ScenarioType) =>
    jsonFetch<SimulationSnapshot>(`/api/sim/scenarios/toggle?type=${type}`, { method: "POST" }),
  spawnAmbulance: () =>
    jsonFetch<{ status: string; message: string }>("/api/sim/ambulance", { method: "POST" }),

  compare: (strategyA = "FIXED", strategyB = "ADAPTIVE", durationSeconds = 120, seed = 42) =>
    jsonFetch<ComparisonResult>("/api/sim/compare", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ strategyA, strategyB, durationSeconds, seed }),
    }),

  run24h: (dayType: DayType, strategy: string, seed = 42) =>
    jsonFetch<DailySweepResult>(`/api/sim/run24h?dayType=${dayType}&strategy=${encodeURIComponent(strategy)}&seed=${seed}`, {
      method: "POST",
    }),

  listConfigs: () => jsonFetch<ScenarioConfigDto[]>("/api/configs"),
  saveConfig: (name: string) =>
    jsonFetch<ScenarioConfigDto>("/api/configs", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name }),
    }),
  loadConfig: (id: number) => jsonFetch<SimulationSnapshot>(`/api/configs/${id}/load`, { method: "POST" }),
  deleteConfig: (id: number) => voidFetch(`/api/configs/${id}`, { method: "DELETE" }),

  listReferences: () => jsonFetch<RealWorldRow[]>("/api/reference"),
  addReference: (payload: {
    dayType: DayType;
    hourOfDay: number;
    observedSpeedKmh: number;
    note: string;
    source: string;
  }) =>
    jsonFetch<RealWorldRow>("/api/reference", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    }),
  deleteReference: (id: number) => voidFetch(`/api/reference/${id}`, { method: "DELETE" }),
  autoMatch: () => jsonFetch<AutoMatchResult>("/api/reference/auto-match", { method: "POST" }),

  getPrediction: (date: string, time: string, exceptions: PredictionException[]) =>
    jsonFetch<PredictionResult>(`/api/prediction?${predictionQuery(date, time, exceptions)}`),
  getRecommendation: (date: string, time: string, exceptions: PredictionException[]) =>
    jsonFetch<RecommendationResult>(`/api/recommendation?${predictionQuery(date, time, exceptions)}`),
  applyRecommendation: (payload: ApplyRecommendationPayload) =>
    jsonFetch<SimulationSnapshot>("/api/simulation/apply-recommendation", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    }),
};

/** Short user-facing message for a failed API call. */
export function apiErrorMessage(err: unknown): string {
  return err instanceof Error ? err.message : "Unexpected error talking to the backend.";
}
