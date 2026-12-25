export type VehicleType = "RICKSHAW" | "CNG" | "BUS" | "CAR" | "MOTORBIKE" | "AMBULANCE";
export type VehicleStateType = "MOVING" | "WAITING" | "BROKEN_DOWN" | "PARKED";
export type SignalPhase = "GREEN" | "YELLOW" | "RED";
export type DayType = "WEEKDAY" | "FRIDAY" | "WEEKEND";
export type TrafficProfile = "RUSH_HOUR" | "OFF_PEAK" | "TIME_OF_DAY" | "REAL_MATCHED";
export type ScenarioType =
  | "NORMAL"
  | "RUSH_HOUR"
  | "RAIN"
  | "HARTAL"
  | "VIP_CLOSURE"
  | "BROKEN_DOWN_BUS"
  | "WATERLOGGING"
  | "BUS_STOPS"
  | "ENCROACHMENT";

export interface VehicleSnapshot {
  id: string;
  type: VehicleType;
  state: VehicleStateType;
  driverStyle: string;
  lat: number;
  lon: number;
  heading: number;
  speedKmh: number;
  length: number;
  width: number;
  braking: boolean;
  roadId: string;
  lane: number;
  waitSeconds: number;
  indicator?: "NONE" | "LEFT" | "RIGHT";
}

export interface SignalSnapshot {
  intersectionId: string;
  nodeId: string;
  policeOverride: boolean;
  /** Ambulance preemption pending/holding green (absent on older backends). */
  ambulancePreempt?: boolean;
  approachPhases: Record<string, SignalPhase>;
  /** Backend pedestrian phase per arm (parallel-safe; absent on older backends). */
  pedestrianPhases?: Record<string, SignalPhase>;
  /** Real seconds until the main phase changes (backend-provided; absent on older backends). */
  remainingSeconds?: number;
  /** Current main-road phase, when the backend provides it. */
  phase?: SignalPhase;
}

export interface MetricsSnapshot {
  avgSpeedKmh: number;
  vehiclesInSystem: number;
  vehiclesByType: Partial<Record<VehicleType, number>>;
  jamLevel: number;
  avgWaitSeconds: number;
  queueLengthByIntersection: Record<string, number>;
  vehiclesCompleted: number;
  ambulanceTravelSeconds: number;
  activePedestrians?: number;
  nearMissCount?: number;
  hardBrakingCount?: number;
  lateralSqueezeCount?: number;
  redLightViolationCount?: number;
  blockedJunctionCount?: number;
  delayVarianceSec2?: number;
  spaceUtilizationPercent?: number;
  overlapCount?: number;
}

export interface PedestrianSnapshot {
  id: string;
  lat: number;
  lon: number;
  jaywalking: boolean;
}

export interface SimulationSnapshot {
  tickCount: number;
  simTimeSeconds: number;
  running: boolean;
  speedMultiplier: number;
  strategyName: string;
  trafficProfile: TrafficProfile;
  dayType: DayType;
  simClock: string;
  simHour: number;
  chaosLevel: number;
  activeScenarios: ScenarioType[];
  eventLog: string[];
  metrics: MetricsSnapshot;
  vehicles: VehicleSnapshot[];
  signals: SignalSnapshot[];
  pedestrians?: PedestrianSnapshot[];
}

export interface NetworkNode {
  id: string;
  name?: string;
  lat: number;
  lon: number;
}

export interface NetworkPoint {
  lat: number;
  lon: number;
}

export interface NetworkRoad {
  id: string;
  name?: string;
  fromNodeId: string;
  toNodeId: string;
  lanes: number;
  lengthMeters: number;
  stopLineBufferMeters?: number;
  assumed: boolean;
  shapePoints?: NetworkPoint[];
}

export interface NetworkIntersection {
  id: string;
  name?: string;
  nodeId: string;
  incomingRoadIds: string[];
}

export interface JunctionConnector {
  id: string;
  from: string;
  to: string;
  intersectionId: string;
  movement: "THROUGH" | "LEFT" | "RIGHT" | "U_TURN";
  fromSetbackMeters: number;
  toSetbackMeters: number;
  lengthMeters: number;
  lanes: number;
  speedLimitKmh: number;
  points: NetworkPoint[];
}

export interface RoundaboutRing {
  id: string;
  intersectionId: string;
  name?: string;
  lanes: number;
  lengthMeters: number;
  points: NetworkPoint[];
}

export interface JunctionPathDto {
  id: string;
  fromRoadId: string;
  toRoadId: string;
  points: NetworkPoint[];
  length: number;
}

export interface RoadNetwork {
  nodes: NetworkNode[];
  roads: NetworkRoad[];
  intersections: NetworkIntersection[];
  connectors?: JunctionConnector[];
  junctionPaths?: JunctionPathDto[];
  roundaboutRing?: RoundaboutRing | null;
}

export interface SceneDef {
  id: string;
  name: string;
  type: "junction" | "stretch";
  centerLat: number;
  centerLon: number;
  radiusMeters: number;
  borderMeters: number;
  zoom: number;
  minZoom: number;
  maxZoom: number;
  junctionId: string;
  reason: string;
}

export interface ScenesConfig {
  scenes: SceneDef[];
}

export type GeoCategory =
  | "building"
  | "park"
  | "landuse"
  | "water"
  | "footway"
  | "other_road"
  | "bridge_flyover"
  | "railway_metro"
  | "metro_station"
  | "tree"
  | "poi";

export interface GeoFeature {
  type: "Feature";
  properties: {
    osmId?: number;
    category: GeoCategory;
    name?: string;
    poiType?: "metro" | "hospital" | "edu" | "park" | "mall" | "landmark";
    highway?: string;
    railway?: string;
    landuse?: string;
    layer?: string;
    bridge?: string;
    lanes?: string;
    "building:levels"?: string;
    levels?: string;
  };
  geometry:
    | { type: "Polygon"; coordinates: [number, number][][] }
    | { type: "LineString"; coordinates: [number, number][] }
    | { type: "Point"; coordinates: [number, number] };
}

export interface SceneGeoJson {
  type: "FeatureCollection";
  metadata?: {
    sceneId: string;
    name: string;
    bbox: [number, number, number, number];
    attribution: string;
    featureCount: number;
  };
  features: GeoFeature[];
}

export interface HourlyPoint {
  hour: number;
  clock: string;
  label: string;
  avgSpeedKmh: number;
  jamLevel: number;
}

export interface DailySweepResult {
  dayType: DayType;
  seed: number;
  overallAvgSpeedKmh: number;
  hours: HourlyPoint[];
}

export interface ComparisonResult {
  labelA: string;
  metricsA: MetricsSnapshot;
  labelB: string;
  metricsB: MetricsSnapshot;
  durationSeconds: number;
  seed: number;
  summary: string;
}

export interface RealWorldRow {
  id: number;
  dayType: DayType;
  hourOfDay: number;
  clock: string;
  observedSpeedKmh: number;
  simulatedSpeedKmh: number;
  diffPct: number;
  indicator: "GREEN" | "YELLOW" | "RED";
  note?: string;
  source?: string;
}

export interface AutoMatchResult {
  success: boolean;
  message: string;
  targetAvgSpeedKmh: number;
  matchedSimSpeedKmh: number;
  errorPct: number;
  matchedSpawnRate: number;
  matchedSpeedMultiplier: number;
  withinTenPercent: boolean;
}

export interface ScenarioConfigDto {
  id: number;
  name: string;
  signalStrategy: string;
  scenarios: string;
  spawnRate: number;
  randomSeed: number;
}

export type PredictionException =
  | "RAIN"
  | "WATERLOGGING"
  | "HARTAL"
  | "VIP_CLOSURE"
  | "ACCIDENT"
  | "ROADWORK";

export interface PredictionWeather {
  available: boolean;
  temperatureC?: number | null;
  precipitationMm?: number | null;
  precipitationProbabilityPercent?: number | null;
  description?: string | null;
  source?: string | null;
}

export interface PredictionResult {
  predictionId?: string;
  date: string;
  time: string;
  dayType?: string;
  holidayName?: string | null;
  congestionLevel: string;
  predictedAvgSpeedKmh: number;
  predictedTravelTimeMinutes: number;
  predictedQueueVehicles: number;
  confidencePercent: number;
  confidenceLabel?: string;
  insufficientData?: boolean;
  reasons?: string[];
  dataSources?: string[];
  weather?: PredictionWeather | null;
  baseline?: { source?: string; sampleCount?: number; avgSpeedKmh?: number } | null;
}

export interface RecommendationIntersection {
  intersectionId: string;
  name?: string;
  currentMainGreenSeconds: number;
  currentCrossGreenSeconds: number;
  recommendedMainGreenSeconds: number;
  recommendedCrossGreenSeconds: number;
  offsetSeconds: number;
  reason?: string;
}

export interface RecommendationResult {
  date: string;
  time: string;
  method?: string;
  candidatesTested?: number;
  confidencePercent?: number;
  explanation?: string;
  intersections: RecommendationIntersection[];
  predictedImpact?: {
    travelTimeMinutesBefore: number;
    travelTimeMinutesAfter: number;
    delayReductionPercent: number;
    stopsReductionPercent: number;
    emissionsReductionPercent: number;
    basis?: string;
  } | null;
  comparison?: Array<{
    strategy: string;
    avgSpeedKmh: number;
    avgWaitSeconds: number;
    vehiclesCompleted: number;
    jamLevel: number;
  }>;
}

export interface ApplyRecommendationPayload {
  intersections: Array<{
    intersectionId: string;
    mainGreenSeconds: number;
    crossGreenSeconds: number;
    offsetSeconds: number;
  }>;
}
