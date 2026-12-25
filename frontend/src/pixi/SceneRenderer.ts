import {
  Application,
  Container,
  Graphics,
  Sprite,
  Text,
  TextStyle,
  Texture,
} from "pixi.js";
import type {
  JunctionConnector,
  NetworkNode,
  NetworkRoad,
  RoadNetwork,
  SceneDef,
  SceneGeoJson,
  SignalPhase,
  SimulationSnapshot,
  VehicleSnapshot,
} from "../types/sim";
import type { SceneMetrics } from "../store/useSimStore";
import { buildingLevels, darknessForHour, fnvHash, lightingModeForHour } from "../lib/simLogic";
import { createVehicleTextureBank, pickVehicleTexture, type VehicleTextureBank } from "./vehicleSprites";

interface InterpVehicle {
  data: VehicleSnapshot;
  prevX: number;
  prevY: number;
  prevHeading: number;
  targetX: number;
  targetY: number;
  targetHeading: number;
  lastUpdateMs: number;
  sprite: Sprite;
  shadow: Sprite;
  hlLeft: Sprite;
  hlRight: Sprite;
  blLeft: Sprite;
  blRight: Sprite;
  flasher?: Sprite;
}

export interface SceneRendererCallbacks {
  onSelectVehicle: (id: string | null) => void;
  onStopFollow: () => void;
  onSceneMetrics: (metrics: SceneMetrics) => void;
  onFps: (fps: number) => void;
  onCameraZoomChange: (pxPerMeter: number) => void;
  onWebGLError: (message: string) => void;
}

const INTERP_MS = 60;

function lerpAngle(a: number, b: number, t: number): number {
  let d = b - a;
  while (d > Math.PI) d -= Math.PI * 2;
  while (d < -Math.PI) d += Math.PI * 2;
  return a + d * t;
}

function offsetPolyline(pts: Array<{ x: number; y: number }>, offset: number): Array<{ x: number; y: number }> {
  const out: Array<{ x: number; y: number }> = [];
  for (let i = 0; i < pts.length; i++) {
    const p = pts[i];
    const dx = i < pts.length - 1 ? pts[i + 1].x - p.x : p.x - pts[i - 1].x;
    const dy = i < pts.length - 1 ? pts[i + 1].y - p.y : p.y - pts[i - 1].y;
    const len = Math.hypot(dx, dy) || 1;
    out.push({
      x: p.x + (dy / len) * offset,
      y: p.y + (-dx / len) * offset,
    });
  }
  return out;
}

function drawPolyline(g: Graphics, pts: Array<{ x: number; y: number }>): void {
  if (pts.length < 2) return;
  g.moveTo(pts[0].x, pts[0].y);
  for (let i = 1; i < pts.length; i++) {
    g.lineTo(pts[i].x, pts[i].y);
  }
}

const CORRIDOR_LAT = 23.748325;
const CORRIDOR_LON = 90.39292;
const CORRIDOR_COS_LAT = Math.cos((CORRIDOR_LAT * Math.PI) / 180);
const CORRIDOR_HALF_W = 1400;
const CORRIDOR_HALF_H = 1800;

export class SceneRenderer {
  private app: Application | null = null;
  private host: HTMLElement;
  private callbacks: SceneRendererCallbacks;
  private destroyed = false;

  private world = new Container();
  private staticBaseLayer = new Container();
  private labelsLayer = new Container();
  private labelEntries: Array<{ obj: Container; minZoom: number; baseScale: number }> = [];
  private dynamicLayer = new Container();
  private congestionLayer = new Graphics();
  private queueLabelsContainer = new Container();
  private signalsLayer = new Graphics();
  private pedestriansLayer = new Graphics();
  private signalTimersContainer = new Container();
  private shadowsContainer = new Container();
  private vehiclesContainer = new Container();
  private effectsLayer = new Container();
  private collisionBoxesLayer = new Graphics();
  private selectionRing = new Graphics();
  /** Schematic scenario overlays (flooding, barriers, stalls, bus stops, wet roads). */
  private scenarioLayer = new Graphics();
  /** Street-light glow, alpha driven by time-of-day darkness. */
  private streetLightLayer = new Graphics();
  /** Screen-space layers (not scaled by camera): lighting tint + rain. */
  private lightingOverlay = new Graphics();
  private rainLayer = new Graphics();
  private tileSprites: Array<{ sprite: Sprite; x0: number; y0: number; x1: number; y1: number }> = [];
  private timerTexts = new Map<string, Text>();
  private queueTexts = new Map<string, Text>();
  private overlayKey = "";
  private lightingBucket = "day";
  private streetLightPositions: Array<{ x: number; y: number }> | null = null;
  private geoHashCache = new WeakMap<object, string>();
  private resizeObserver: ResizeObserver | null = null;
  private detachInteractions: (() => void) | null = null;
  private activePointers = new Map<number, { x: number; y: number }>();
  private pinchDistance = 0;

  private textures: VehicleTextureBank | null = null;

  private scene: SceneDef | null = null;
  private geoJson: SceneGeoJson | null = null;
  private network: RoadNetwork | null = null;
  private simState: SimulationSnapshot | null = null;
  private staticBuiltKey = "";

  private showLanes = true;
  private showCongestion = false;
  private showTimers = false;
  private showCollisionBoxes = false;
  private selectedVehicleId: string | null = null;
  private followingVehicleId: string | null = null;

  private camX = 0;
  private camY = 0;
  private pxPerMeter = 4.5;
  private minPxPerMeter = 2.0;
  private maxPxPerMeter = 8.5;

  private dragging = false;
  private dragMoved = false;
  private lastPointerX = 0;
  private lastPointerY = 0;

  private vehicles = new Map<string, InterpVehicle>();
  private fpsFrames = 0;
  private fpsLastCheck = performance.now();

  constructor(host: HTMLElement, callbacks: SceneRendererCallbacks) {
    this.host = host;
    this.callbacks = callbacks;
  }

  async init(): Promise<void> {
    try {
      const app = new Application();
      await app.init({
        resizeTo: this.host,
        preference: "webgl",
        antialias: true,
        // Cap resolution for integrated GPUs; static tiles carry the detail.
        resolution: Math.min(1.75, Math.max(1, window.devicePixelRatio || 1)),
        autoDensity: true,
        backgroundColor: 0xe4e6e8,
      });
      if (this.destroyed) {
        app.destroy(true);
        return;
      }
      this.app = app;
      this.host.appendChild(app.canvas);
      app.canvas.style.display = "block";
      app.canvas.style.width = "100%";
      app.canvas.style.height = "100%";

      this.textures = createVehicleTextureBank();

      this.world.addChild(this.staticBaseLayer);
      this.world.addChild(this.labelsLayer);
      this.dynamicLayer.addChild(
        this.scenarioLayer,
        this.congestionLayer,
        this.queueLabelsContainer,
        this.signalsLayer,
        this.pedestriansLayer,
        this.signalTimersContainer,
        this.shadowsContainer,
        this.vehiclesContainer
      );
      this.world.addChild(this.dynamicLayer);
      this.effectsLayer.addChild(this.collisionBoxesLayer, this.selectionRing);
      this.world.addChild(this.effectsLayer);
      this.world.addChild(this.streetLightLayer);
      app.stage.addChild(this.world);
      app.stage.addChild(this.lightingOverlay);
      app.stage.addChild(this.rainLayer);

      this.attachInteractions(app.canvas);
      if (typeof ResizeObserver !== "undefined") {
        this.resizeObserver = new ResizeObserver(() => {
          this.updateCameraTransform();
          this.drawLightingOverlay();
        });
        this.resizeObserver.observe(this.host);
      }
      app.ticker.add(() => this.onTick());
      this.rebuildStaticBase();
      this.updateCameraTransform();
    } catch (err) {
      const msg = err instanceof Error ? err.message : "WebGL context initialization failed";
      this.callbacks.onWebGLError(msg);
    }
  }

  destroy(): void {
    this.destroyed = true;
    this.detachInteractions?.();
    this.detachInteractions = null;
    this.resizeObserver?.disconnect();
    this.resizeObserver = null;
    this.activePointers.clear();
    this.timerTexts.clear();
    this.queueTexts.clear();
    this.tileSprites = [];
    if (this.app) {
      this.app.destroy(true, { children: true });
      this.app = null;
    }
  }

  setSceneData(scene: SceneDef, geoJson: SceneGeoJson | null, network: RoadNetwork | null): void {
    const sceneChanged = this.scene?.id !== scene.id;
    if (network && network !== this.network) this.streetLightPositions = null;
    this.scene = scene;
    this.geoJson = geoJson;
    this.network = network;

    if (sceneChanged) {
      const target = this.latLonToMeters(scene.centerLat, scene.centerLon);
      this.camX = target.x;
      this.camY = target.y;
      this.minPxPerMeter = 0.35;
      this.maxPxPerMeter = 12.0;
      this.pxPerMeter = scene.id === "corridor" ? 0.55 : scene.type === "junction" ? 4.8 : 4.0;
      this.followingVehicleId = null;
      this.callbacks.onCameraZoomChange(this.pxPerMeter);
    }

    const nextKey = this.staticCacheKey();
    if (nextKey !== this.staticBuiltKey) {
      this.staticBuiltKey = nextKey;
      this.rebuildStaticBase();
    }
    this.clampCamera();
    this.updateCameraTransform();
    this.redrawScenarioOverlays();
    this.redrawSignalsAndCongestion();
  }

  private staticCacheKey(): string {
    let geoHash = "none";
    if (this.geoJson) {
      geoHash = this.geoHashCache.get(this.geoJson) || "";
      if (!geoHash) {
        // Sampled geometry hash: feature count alone missed geometry edits.
        const feats = this.geoJson.features;
        let acc = `${feats.length}|${this.geoJson.metadata?.sceneId || ""}|`;
        const step = Math.max(1, Math.floor(feats.length / 400));
        for (let i = 0; i < feats.length; i += step) {
          const f = feats[i];
          const c =
            f.geometry.type === "Point"
              ? f.geometry.coordinates
              : f.geometry.type === "LineString"
                ? f.geometry.coordinates[0]
                : f.geometry.coordinates[0]?.[0];
          acc += `${f.properties.category}:${f.properties.osmId || 0}:${c ? c[0].toFixed(5) + "," + c[1].toFixed(5) : ""};`;
        }
        geoHash = fnvHash(acc);
        this.geoHashCache.set(this.geoJson, geoHash);
      }
    }
    const netHash = this.network
      ? fnvHash(
          this.network.roads.map((r) => `${r.id}:${r.lanes}:${Math.round(r.lengthMeters)}`).join(";") +
            "|" +
            this.network.intersections.map((i) => i.id).join(";")
        )
      : "none";
    // Lighting mode is part of the key: building/tree shadow direction and
    // length in the static layer depend on it (dawn/day/dusk/night).
    return [
      this.scene?.id || "none",
      geoHash,
      netHash,
      this.showLanes ? "lanes" : "nolanes",
      this.lightingBucket || "day",
    ].join(":");
  }

  setToggles(opts: {
    showLanes: boolean;
    showCongestion: boolean;
    showTimers: boolean;
    showCollisionBoxes?: boolean;
  }): void {
    const lanesChanged = this.showLanes !== opts.showLanes;
    this.showLanes = opts.showLanes;
    this.showCongestion = opts.showCongestion;
    this.showTimers = opts.showTimers;
    this.showCollisionBoxes = Boolean(opts.showCollisionBoxes);
    if (!this.showCollisionBoxes) {
      this.collisionBoxesLayer.clear();
    }
    if (lanesChanged) {
      this.staticBuiltKey = this.staticCacheKey();
      this.rebuildStaticBase();
    }
    this.redrawSignalsAndCongestion();
  }

  setSelection(selectedId: string | null, followingId: string | null): void {
    this.selectedVehicleId = selectedId;
    this.followingVehicleId = followingId;
  }

  zoomBy(factor: number): void {
    this.pxPerMeter = Math.max(this.minPxPerMeter, Math.min(this.maxPxPerMeter, this.pxPerMeter * factor));
    this.clampCamera();
    this.updateCameraTransform();
    this.callbacks.onCameraZoomChange(this.pxPerMeter);
  }

  resetCamera(): void {
    if (this.scene) {
      const target = this.latLonToMeters(this.scene.centerLat, this.scene.centerLon);
      this.camX = target.x;
      this.camY = target.y;
      this.pxPerMeter = this.scene.id === "corridor" ? 0.55 : this.scene.type === "junction" ? 4.8 : 4.0;
    } else {
      this.camX = 0;
      this.camY = 0;
      this.pxPerMeter = 4.5;
    }
    this.followingVehicleId = null;
    this.clampCamera();
    this.updateCameraTransform();
    this.callbacks.onCameraZoomChange(this.pxPerMeter);
  }

  updateSimState(state: SimulationSnapshot): void {
    this.simState = state;
    if (!this.app || !this.textures || !this.scene) return;

    const now = performance.now();
    const seen = new Set<string>();
    const scCenter = this.latLonToMeters(this.scene.centerLat, this.scene.centerLon);
    const maxR = (this.scene.radiusMeters || 240) + 25;

    let inSceneCount = 0;
    let speedSum = 0;

    for (const v of state.vehicles) {
      const { x, y } = this.latLonToMeters(v.lat, v.lon);
      if (this.scene.id === "corridor" || Math.hypot(x - scCenter.x, y - scCenter.y) <= maxR) {
        inSceneCount++;
        speedSum += v.speedKmh;
      }
      seen.add(v.id);

      const existing = this.vehicles.get(v.id);
      if (existing) {
        let tx = x;
        let ty = y;
        const jumpDist = Math.hypot(x - existing.targetX, y - existing.targetY);
        if (jumpDist > 15) {
          existing.prevX = x;
          existing.prevY = y;
          existing.prevHeading = v.heading;
        } else {
          if (v.type === "MOTORBIKE" || v.type === "RICKSHAW") {
            const dx = x - existing.targetX;
            const dy = y - existing.targetY;
            const ch = Math.cos(v.heading);
            const sh = Math.sin(v.heading);
            const dLong = dx * ch + dy * sh;
            const dLat = -dx * sh + dy * ch;
            if (Math.abs(dLat) < 1.5) {
              const latGain = v.type === "MOTORBIKE" ? 0.22 : 0.35;
              tx = existing.targetX + dLong * ch - dLat * latGain * sh;
              ty = existing.targetY + dLong * sh + dLat * latGain * ch;
            }
          }
          const t = Math.min(1, (now - existing.lastUpdateMs) / INTERP_MS);
          existing.prevX = existing.prevX + (existing.targetX - existing.prevX) * t;
          existing.prevY = existing.prevY + (existing.targetY - existing.prevY) * t;
          existing.prevHeading = lerpAngle(existing.prevHeading, existing.targetHeading, t);
        }
        existing.targetX = tx;
        existing.targetY = ty;
        // Cap sudden heading snaps (> 18 deg per snapshot) unless jumping
        if (jumpDist <= 15) {
          let dh = v.heading - existing.targetHeading;
          while (dh > Math.PI) dh -= Math.PI * 2;
          while (dh < -Math.PI) dh += Math.PI * 2;
          const maxStep = 0.32;
          existing.targetHeading =
            Math.abs(dh) > maxStep ? existing.targetHeading + Math.sign(dh) * maxStep : v.heading;
        } else {
          existing.targetHeading = v.heading;
        }
        existing.data = v;
        existing.lastUpdateMs = now;
      } else {
        const sprite = new Sprite(pickVehicleTexture(this.textures, v.type, v.id));
        sprite.anchor.set(0.5);
        const minW = this.pxPerMeter < 2.8 ? 4.4 / this.pxPerMeter : 0;
        sprite.width = Math.max(minW, v.length);
        sprite.height = Math.max(minW * 0.55, v.width);

        const shadow = new Sprite(this.textures.shadow);
        shadow.anchor.set(0.5);
        shadow.width = sprite.width * 1.06;
        shadow.height = sprite.height * 1.08;

        const hlLeft = new Sprite(this.textures.headlight);
        const hlRight = new Sprite(this.textures.headlight);
        hlLeft.anchor.set(0.05, 0.5);
        hlRight.anchor.set(0.05, 0.5);
        hlLeft.width = 1.05;
        hlLeft.height = 0.52;
        hlRight.width = 1.05;
        hlRight.height = 0.52;

        const blLeft = new Sprite(this.textures.brakelight);
        const blRight = new Sprite(this.textures.brakelight);
        blLeft.anchor.set(0.5);
        blRight.anchor.set(0.5);
        blLeft.width = 1.0;
        blLeft.height = 0.9;
        blRight.width = 1.0;
        blRight.height = 0.9;

        this.shadowsContainer.addChild(shadow);
        this.vehiclesContainer.addChild(sprite);
        this.effectsLayer.addChild(hlLeft, hlRight, blLeft, blRight);

        let flasher: Sprite | undefined;
        if (v.type === "AMBULANCE") {
          flasher = new Sprite(this.textures.flashRed);
          flasher.anchor.set(0.5);
          flasher.width = 3.4;
          flasher.height = 3.4;
          this.effectsLayer.addChild(flasher);
        }

        this.vehicles.set(v.id, {
          data: v,
          prevX: x,
          prevY: y,
          prevHeading: v.heading,
          targetX: x,
          targetY: y,
          targetHeading: v.heading,
          lastUpdateMs: now,
          sprite,
          shadow,
          hlLeft,
          hlRight,
          blLeft,
          blRight,
          flasher,
        });
      }
    }

    for (const [id, item] of this.vehicles.entries()) {
      if (!seen.has(id)) {
        item.sprite.destroy();
        item.shadow.destroy();
        item.hlLeft.destroy();
        item.hlRight.destroy();
        item.blLeft.destroy();
        item.blRight.destroy();
        item.flasher?.destroy();
        this.vehicles.delete(id);
      }
    }

    const qMap = state.metrics?.queueLengthByIntersection || {};
    const jNameMap: Record<string, string> = {
      I_FARMGATE: "Farmgate",
      I_KARWAN_BAZAR: "Karwan Bazar (SAARC Fountain)",
      I_BANGLA_MOTOR: "Bangla Motor",
      I_SHAHBAG: "Shahbag",
    };
    const qVal =
      this.scene.id === "corridor"
        ? Object.values(qMap).reduce((sum, n) => sum + n, 0)
        : qMap[this.scene.junctionId] ??
          qMap[jNameMap[this.scene.junctionId]] ??
          qMap[this.scene.name] ??
          0;

    this.callbacks.onSceneMetrics({
      vehiclesInScene: inSceneCount,
      avgSpeedKmh: inSceneCount > 0 ? speedSum / inSceneCount : 0,
      junctionQueue: qVal,
    });

    // Time-of-day lighting: rebuild static shadows only when the mode
    // bucket changes; tint overlay + street-light alpha update cheaply.
    const mode = lightingModeForHour(state.simHour ?? 9);
    if (mode !== this.lightingBucket) {
      this.lightingBucket = mode;
      this.staticBuiltKey = this.staticCacheKey();
      this.rebuildStaticBase();
    }
    this.drawLightingOverlay();
    this.streetLightLayer.alpha = darknessForHour(state.simHour ?? 9) * 0.85;
    if (!this.streetLightPositions && this.network) this.buildStreetLights();

    const oKey = [...(state.activeScenarios || [])].sort().join(",");
    if (oKey !== this.overlayKey) {
      this.overlayKey = oKey;
      this.redrawScenarioOverlays();
    }

    this.redrawSignalsAndCongestion();
  }

  private latLonToMeters(lat: number, lon: number): { x: number; y: number } {
    const x = (lon - CORRIDOR_LON) * 111320 * CORRIDOR_COS_LAT;
    const y = -(lat - CORRIDOR_LAT) * 111320;
    return { x, y };
  }

  private getRoadMeterPoints(road: NetworkRoad, nodeById: Map<string, NetworkNode>): Array<{ x: number; y: number }> {
    if (road.shapePoints && road.shapePoints.length >= 2) {
      return road.shapePoints.map((pt) => this.latLonToMeters(pt.lat, pt.lon));
    }
    const fromNode = nodeById.get(road.fromNodeId);
    const toNode = nodeById.get(road.toNodeId);
    if (!fromNode || !toNode) return [];
    return [
      this.latLonToMeters(fromNode.lat, fromNode.lon),
      this.latLonToMeters(toNode.lat, toNode.lon),
    ];
  }

  private rebuildStaticBase(): void {
    if (!this.app || !this.scene) return;
    this.staticBaseLayer.removeChildren().forEach((c) => c.destroy({ children: true }));

    const rTotal = 2500;
    const tileW = 700;
    const tileH = 900;
    // 2.75 px/m => 1925x2475 per tile, 16 tiles ≈ 76 Mpx total (was 3.5 px/m
    // ≈ 123 Mpx). Caps GPU memory on integrated graphics; vector labels and
    // vehicles stay crisp, static base is only slightly softer at max zoom.
    const pxPerM = 2.75;
    this.tileSprites = [];

    const groundTile = document.createElement("canvas");
    groundTile.width = 128;
    groundTile.height = 128;
    const gctx = groundTile.getContext("2d")!;
    gctx.fillStyle = "#dbd9d2";
    gctx.fillRect(0, 0, 128, 128);
    let seed = 1337;
    const rand = () => {
      seed = (seed * 1664525 + 1013904223) >>> 0;
      return seed / 4294967296;
    };
    for (let i = 0; i < 650; i++) {
      gctx.fillStyle = i % 2 === 0 ? "rgba(255,255,255,0.035)" : "rgba(0,0,0,0.03)";
      gctx.fillRect(Math.floor(rand() * 128), Math.floor(rand() * 128), 2, 2);
    }

    const featureBounds = (this.geoJson?.features || []).map((f) => {
      const coords =
        f.geometry.type === "Polygon"
          ? f.geometry.coordinates[0]
          : f.geometry.type === "LineString"
          ? f.geometry.coordinates
          : f.geometry.type === "Point"
          ? [f.geometry.coordinates]
          : [];
      let minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
      for (const c of coords) {
        const p = this.latLonToMeters(c[1], c[0]);
        if (p.x < minX) minX = p.x;
        if (p.x > maxX) maxX = p.x;
        if (p.y < minY) minY = p.y;
        if (p.y > maxY) maxY = p.y;
      }
      return { f, minX, maxX, minY, maxY };
    });

    const xTiles = [-1400, -700, 0, 700];
    const yTiles = [-1800, -900, 0, 900];

    for (const x0 of xTiles) {
      for (const y0 of yTiles) {
        const x1 = x0 + tileW;
        const y1 = y0 + tileH;
        const off = document.createElement("canvas");
        off.width = Math.round(tileW * pxPerM);
        off.height = Math.round(tileH * pxPerM);
        const ctx = off.getContext("2d")!;
        ctx.scale(pxPerM, pxPerM);
        ctx.translate(-x0, -y0);

        // 1. Neutral grey ground with subtle tonal variation
        ctx.fillStyle = ctx.createPattern(groundTile, "repeat") || "#dfdfdc";
        ctx.fillRect(x0, y0, tileW, tileH);

        const tileFeatures = featureBounds
          .filter((b) => b.maxX >= x0 - 30 && b.minX <= x1 + 30 && b.maxY >= y0 - 30 && b.minY <= y1 + 30)
          .map((b) => b.f);

        // 2. Offline OSM Vector Features (parks, water, buildings, footways, other roads)
        if (tileFeatures.length > 0) {
          const traceGeo = (coords: Array<[number, number]>, dx = 0, dy = 0) => {
            ctx.beginPath();
            coords.forEach((c, i) => {
              const p = this.latLonToMeters(c[1], c[0]);
              if (i === 0) ctx.moveTo(p.x + dx, p.y + dy);
              else ctx.lineTo(p.x + dx, p.y + dy);
            });
          };

          // Urban landuse blocks (residential, commercial, campus, hospital)
          const landuseFill = (lu: string): string => {
            if (lu === "commercial" || lu === "retail" || lu === "marketplace") return "#d6d0c6";
            if (lu === "university" || lu === "college" || lu === "school" || lu === "education") return "#d6dbc8";
            if (lu === "hospital") return "#dcd3d2";
            if (lu === "industrial") return "#cecfd1";
            return "#d4d2cb";
          };
          ctx.strokeStyle = "#c4c2ba";
          ctx.lineWidth = 0.8;
          for (const f of tileFeatures) {
            if (f.properties.category === "landuse" && f.geometry.type === "Polygon") {
              ctx.fillStyle = landuseFill(f.properties.landuse || "");
              traceGeo(f.geometry.coordinates[0]);
              ctx.closePath();
              ctx.fill();
              ctx.stroke();
            }
          }

          // Parks + natural tree canopies
          for (const f of tileFeatures) {
            if (f.properties.category === "park" && f.geometry.type === "Polygon") {
              const ringCoords = f.geometry.coordinates[0];
              ctx.fillStyle = "#c3d8b8";
              ctx.strokeStyle = "#9fbc94";
              ctx.lineWidth = 0.8;
              traceGeo(ringCoords);
              ctx.closePath();
              ctx.fill();
              ctx.stroke();

              // Scatter realistic tree clusters inside large parks
              let minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
              for (const c of ringCoords) {
                const p = this.latLonToMeters(c[1], c[0]);
                if (p.x < minX) minX = p.x;
                if (p.x > maxX) maxX = p.x;
                if (p.y < minY) minY = p.y;
                if (p.y > maxY) maxY = p.y;
              }
              const areaApprox = (maxX - minX) * (maxY - minY);
              if (areaApprox > 450) {
                const step = 16;
                const treePal = ["#5a8f4d", "#4c7d40", "#6c9e5b"];
                ctx.save();
                traceGeo(ringCoords);
                ctx.closePath();
                ctx.clip();
                let ti = (f.properties.osmId || 17) >>> 0;
                for (let gx = minX + 6; gx < maxX - 4; gx += step) {
                  for (let gy = minY + 6; gy < maxY - 4; gy += step) {
                    ti = (ti * 1664525 + 1013904223) >>> 0;
                    if ((ti % 10) < 4) continue;
                    const jx = gx + ((ti % 9) - 4) * 1.1;
                    const jy = gy + (((ti >> 4) % 9) - 4) * 1.1;
                    const r = 2.6 + ((ti >> 8) % 3) * 0.9;
                    ctx.fillStyle = "rgba(18, 26, 18, 0.22)";
                    ctx.beginPath();
                    ctx.arc(jx + 1.0, jy + 1.2, r, 0, Math.PI * 2);
                    ctx.fill();
                    ctx.fillStyle = treePal[ti % treePal.length];
                    ctx.beginPath();
                    ctx.arc(jx, jy, r, 0, Math.PI * 2);
                    ctx.fill();
                  }
                }
                ctx.restore();
              }
            }
          }

          // Individual OSM trees (natural=tree)
          for (const f of tileFeatures) {
            if (f.properties.category === "tree" && f.geometry.type === "Point") {
              const p = this.latLonToMeters(f.geometry.coordinates[1], f.geometry.coordinates[0]);
              const r = 2.6 + ((f.properties.osmId || 0) % 3) * 0.6;
              ctx.fillStyle = "rgba(18, 24, 18, 0.22)";
              ctx.beginPath();
              ctx.arc(p.x + 0.9, p.y + 1.1, r, 0, Math.PI * 2);
              ctx.fill();
              ctx.fillStyle = "#568a49";
              ctx.beginPath();
              ctx.arc(p.x, p.y, r, 0, Math.PI * 2);
              ctx.fill();
            }
          }

          // Water with natural bank shoreline
          ctx.fillStyle = "#8fbcd4";
          ctx.strokeStyle = "#76a3bc";
          ctx.lineCap = "round";
          for (const f of tileFeatures) {
            if (f.properties.category !== "water") continue;
            if (f.geometry.type === "Polygon") {
              ctx.lineWidth = 1.6;
              traceGeo(f.geometry.coordinates[0]);
              ctx.closePath();
              ctx.fill();
              ctx.stroke();
            } else if (f.geometry.type === "LineString") {
              ctx.lineWidth = 3.2;
              ctx.strokeStyle = "#8fbcd4";
              traceGeo(f.geometry.coordinates);
              ctx.stroke();
            }
          }

          // Building drop shadows (south-east, scaled by building:levels or deterministic 3..7 levels)
          const buildingInfo = (f: typeof tileFeatures[number]) => {
            const coords = f.geometry.type === "Polygon" ? f.geometry.coordinates[0] : [];
            let h = f.properties.osmId ? Math.abs(Math.imul(f.properties.osmId, 2654435761)) : 0;
            if (!h && coords.length > 0) {
              h = Math.abs(Math.round(coords[0][0] * 1e5) * 31 + Math.round(coords[0][1] * 1e5));
            }
            const { levels, estimated } = buildingLevels(f.properties, h);
            return { h, levels, estimated };
          };

          // Sun position by lighting mode: dawn sun in east (long west
          // shadows), midday south-east short shadows, dusk sun in west
          // (long east shadows), night almost none.
          const shadowVec =
            this.lightingBucket === "dawn"
              ? { x: -1.15, y: 0.35, alpha: 0.17 }
              : this.lightingBucket === "dusk"
                ? { x: 1.15, y: 0.35, alpha: 0.17 }
                : this.lightingBucket === "night"
                  ? { x: 0.3, y: 0.3, alpha: 0.06 }
                  : { x: 0.55, y: 0.62, alpha: 0.15 };
          ctx.fillStyle = `rgba(16, 18, 20, ${shadowVec.alpha})`;
          for (const f of tileFeatures) {
            if (f.properties.category === "building" && f.geometry.type === "Polygon") {
              const { levels } = buildingInfo(f);
              const offD = 0.8 + levels * 0.48;
              traceGeo(f.geometry.coordinates[0], shadowVec.x * offD, shadowVec.y * offD);
              ctx.closePath();
              ctx.fill();
            }
          }

          // Buildings: weathered Dhaka roof tones, soft outlines, inner parapet rim, rooftop details
          const roofPalette = ["#c4c3be", "#b8b6b0", "#cec4b2", "#b88972", "#9da6ae", "#aeb4ba"];
          for (const f of tileFeatures) {
            if (f.properties.category === "building" && f.geometry.type === "Polygon") {
              const ringCoords = f.geometry.coordinates[0];
              const { h, levels } = buildingInfo(f);
              ctx.fillStyle = roofPalette[h % roofPalette.length];
              ctx.strokeStyle = "#8a8984";
              ctx.lineWidth = 0.45;
              traceGeo(ringCoords);
              ctx.closePath();
              ctx.fill();
              ctx.stroke();

              // Rooftop parapet & details when polygon is large enough
              if (ringCoords.length >= 4) {
                let minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
                for (const c of ringCoords) {
                  const p = this.latLonToMeters(c[1], c[0]);
                  if (p.x < minX) minX = p.x;
                  if (p.x > maxX) maxX = p.x;
                  if (p.y < minY) minY = p.y;
                  if (p.y > maxY) maxY = p.y;
                }
                const bw = maxX - minX;
                const bh = maxY - minY;
                if (bw > 8 && bh > 8) {
                  ctx.save();
                  traceGeo(ringCoords);
                  ctx.closePath();
                  ctx.clip();
                  ctx.strokeStyle = "rgba(255, 255, 255, 0.22)";
                  ctx.lineWidth = 1.6;
                  traceGeo(ringCoords);
                  ctx.closePath();
                  ctx.stroke();
                  ctx.restore();

                  const cx = (minX + maxX) / 2 + ((h % 3) - 1) * 0.9;
                  const cy = (minY + maxY) / 2 + (((h >> 2) % 3) - 1) * 0.9;
                  ctx.fillStyle = "rgba(24, 26, 28, 0.2)";
                  ctx.fillRect(cx - 0.8 + 0.35, cy - 0.6 + 0.35, 1.8, 1.4);
                  ctx.fillStyle = levels >= 5 ? "#8b8f94" : "#a3a6a1";
                  ctx.fillRect(cx - 0.8, cy - 0.6, 1.8, 1.4);
                  if (h % 2 === 0) {
                    ctx.fillStyle = "#62666b";
                    ctx.beginPath();
                    ctx.arc(cx + 1.5, cy + 0.4, 0.55, 0, Math.PI * 2);
                    ctx.fill();
                  }
                }
              }
            }
          }

          // Footways (paved paths)
          ctx.lineCap = "round";
          ctx.lineJoin = "round";
          ctx.strokeStyle = "#b3b1aa";
          ctx.lineWidth = 2.1;
          for (const f of tileFeatures) {
            if (f.properties.category === "footway" && f.geometry.type === "LineString") {
              traceGeo(f.geometry.coordinates);
              ctx.stroke();
            }
          }
          ctx.strokeStyle = "#cbc9c2";
          ctx.lineWidth = 1.5;
          for (const f of tileFeatures) {
            if (f.properties.category === "footway" && f.geometry.type === "LineString") {
              traceGeo(f.geometry.coordinates);
              ctx.stroke();
            }
          }

          // Other OSM roads: realistic street hierarchy (kerb casing + asphalt + subtle center dashes)
          const roadStyle = (f: typeof tileFeatures[number]) => {
            const hw = f.properties.highway || "";
            const parsedLanes = parseInt(f.properties.lanes || "", 10);
            const hasLanes = Number.isFinite(parsedLanes) && parsedLanes >= 1;
            if (hw === "motorway" || hw === "trunk" || hw === "primary") {
              return { w: hasLanes ? Math.min(14, parsedLanes * 2.9) : 9.2, kerb: 2.4, fill: "#505256", casing: "#b5b3ac", dashed: true };
            }
            if (hw === "secondary" || hw.endsWith("_link")) {
              return { w: hasLanes ? Math.min(11, parsedLanes * 2.8) : 7.4, kerb: 2.0, fill: "#54565a", casing: "#b8b6af", dashed: true };
            }
            if (hw === "tertiary") {
              return { w: hasLanes ? Math.min(9.5, parsedLanes * 2.7) : 6.0, kerb: 1.6, fill: "#585a5e", casing: "#bcbab3", dashed: true };
            }
            if (hw === "service") {
              return { w: 3.2, kerb: 0.8, fill: "#6b6d72", casing: "#c4c2bb", dashed: false };
            }
            return { w: hasLanes ? Math.min(7.5, parsedLanes * 2.5) : 4.6, kerb: 1.2, fill: "#606266", casing: "#c0beb7", dashed: false };
          };

          const otherRoads = tileFeatures.filter(
            (f) => f.properties.category === "other_road" && f.geometry.type === "LineString"
          );
          // Pass 1: Kerb / shoulder casing
          for (const f of otherRoads) {
            const st = roadStyle(f);
            ctx.strokeStyle = st.casing;
            ctx.lineWidth = st.w + st.kerb;
            traceGeo((f.geometry as { type: "LineString"; coordinates: [number, number][] }).coordinates);
            ctx.stroke();
          }
          // Pass 2: Asphalt fill
          for (const f of otherRoads) {
            const st = roadStyle(f);
            ctx.strokeStyle = st.fill;
            ctx.lineWidth = st.w;
            traceGeo((f.geometry as { type: "LineString"; coordinates: [number, number][] }).coordinates);
            ctx.stroke();
          }
          // Pass 3: Subtle dashed centerlines on major side roads
          ctx.save();
          ctx.strokeStyle = "rgba(242, 240, 232, 0.48)";
          ctx.lineWidth = 0.22;
          ctx.setLineDash([3.0, 5.5]);
          for (const f of otherRoads) {
            const st = roadStyle(f);
            if (!st.dashed) continue;
            traceGeo((f.geometry as { type: "LineString"; coordinates: [number, number][] }).coordinates);
            ctx.stroke();
          }
          ctx.restore();
        }

    // 3. Simulated Roads, Junction Unions, Connectors & Roundabout Ring
    if (this.network) {
      const nodeById = new Map(this.network.nodes.map((n) => [n.id, n]));
      const roadById = new Map(this.network.roads.map((r) => [r.id, r]));
      const laneW = 3.05; // aligned with backend 3.0 m lanes so vehicles sit in painted lanes
      const shoulder = 0.6;
      const kerbW = 0.25;
      const sidewalk = 2.5;
      const minMarkingW = (meters: number) => Math.max(meters, 1.5 / Math.max(2.0, this.pxPerMeter));

      const tracePts = (pts: Array<{ x: number; y: number }>, close = false) => {
        if (pts.length < 2) return;
        ctx.beginPath();
        ctx.moveTo(pts[0].x, pts[0].y);
        for (let i = 1; i < pts.length; i++) ctx.lineTo(pts[i].x, pts[i].y);
        if (close) ctx.closePath();
      };

      const trimPolyline = (pts: Array<{ x: number; y: number }>, startTrim: number, endTrim: number) => {
        if (pts.length < 2) return pts;
        const total = pts.reduce((sum, p, i) => i === 0 ? 0 : sum + Math.hypot(p.x - pts[i - 1].x, p.y - pts[i - 1].y), 0);
        const from = Math.min(startTrim, total * 0.45);
        const to = Math.max(from, total - Math.min(endTrim, total * 0.45));
        const out: Array<{ x: number; y: number }> = [];
        let walked = 0;
        for (let i = 0; i < pts.length - 1; i++) {
          const a = pts[i]; const b = pts[i + 1];
          const seg = Math.hypot(b.x - a.x, b.y - a.y);
          const s0 = Math.max(from, walked); const s1 = Math.min(to, walked + seg);
          if (s1 >= s0 && seg > 1e-6) {
            if (out.length === 0) out.push({ x: a.x + (b.x - a.x) * ((s0 - walked) / seg), y: a.y + (b.y - a.y) * ((s0 - walked) / seg) });
            out.push({ x: a.x + (b.x - a.x) * ((s1 - walked) / seg), y: a.y + (b.y - a.y) * ((s1 - walked) / seg) });
          }
          walked += seg;
        }
        return out.length >= 2 ? out : pts;
      };
      const sampleAtDist = (pts: Array<{ x: number; y: number }>, dist: number) => {
        let walked = 0;
        for (let i = 0; i < pts.length - 1; i++) {
          const a = pts[i]; const b = pts[i + 1];
          const seg = Math.hypot(b.x - a.x, b.y - a.y);
          if (walked + seg >= dist || i === pts.length - 2) {
            const t = seg > 1e-6 ? Math.max(0, Math.min(1, (dist - walked) / seg)) : 0;
            return { x: a.x + (b.x - a.x) * t, y: a.y + (b.y - a.y) * t,
                     ux: seg > 1e-6 ? (b.x - a.x) / seg : 1, uy: seg > 1e-6 ? (b.y - a.y) / seg : 0 };
          }
          walked += seg;
        }
        const last = pts[pts.length - 1];
        return { x: last.x, y: last.y, ux: 1, uy: 0 };
      };

      const visibleRoads = this.network.roads.filter((r) => {
        const pts = this.getRoadMeterPoints(r, nodeById);
        return pts.some((p) => Math.hypot(p.x, p.y) <= rTotal + 80);
      });

      const roadPtsMap = new Map<string, Array<{ x: number; y: number }>>();
      for (const r of visibleRoads) {
        roadPtsMap.set(r.id, this.getRoadMeterPoints(r, nodeById));
      }

      const visibleConnectors = this.getConnectors().filter((c) => {
        if (!c.points || c.points.length < 2) return false;
        const pts = c.points.map((pt) => this.latLonToMeters(pt.lat, pt.lon));
        return pts.some((p) => Math.hypot(p.x, p.y) <= rTotal + 80);
      });
      const connectorPtsMap = new Map<string, Array<{ x: number; y: number }>>();
      for (const c of visibleConnectors) {
        connectorPtsMap.set(
          c.id,
          c.points.map((pt) => this.latLonToMeters(pt.lat, pt.lon))
        );
      }

      const ring = this.network.roundaboutRing;
      const ringPts =
        ring && ring.points.length >= 3
          ? ring.points.map((pt) => this.latLonToMeters(pt.lat, pt.lon))
          : [];
      const ringVisible = ringPts.some((p) => Math.hypot(p.x, p.y) <= rTotal + 80);

      // Identify open network endpoints so they never terminate with a round cap inside the view
      const connectedNodes = new Set<string>();
      const nodeDegree = new Map<string, number>();
      for (const r of this.network.roads) {
        nodeDegree.set(r.fromNodeId, (nodeDegree.get(r.fromNodeId) || 0) + 1);
        nodeDegree.set(r.toNodeId, (nodeDegree.get(r.toNodeId) || 0) + 1);
      }
      for (const inter of this.network.intersections) {
        connectedNodes.add(inter.nodeId);
      }

      const plainContinuations: Array<{ pts: Array<{ x: number; y: number }>; width: number }> = [];
      for (const road of visibleRoads) {
        const pts = roadPtsMap.get(road.id) || [];
        if (pts.length < 2) continue;
        const w = road.lanes * laneW + shoulder * 2;
        if (!connectedNodes.has(road.fromNodeId) && (nodeDegree.get(road.fromNodeId) || 0) <= 1) {
          const p0 = pts[0];
          const p1 = pts[1];
          if (Math.hypot(p0.x, p0.y) <= rTotal + 30) {
            const dx = p0.x - p1.x;
            const dy = p0.y - p1.y;
            const len = Math.hypot(dx, dy) || 1;
            plainContinuations.push({
              pts: [p0, { x: p0.x + (dx / len) * (rTotal + 120), y: p0.y + (dy / len) * (rTotal + 120) }],
              width: w,
            });
          }
        }
        if (!connectedNodes.has(road.toNodeId) && (nodeDegree.get(road.toNodeId) || 0) <= 1) {
          const pn = pts[pts.length - 1];
          const pp = pts[pts.length - 2];
          if (Math.hypot(pn.x, pn.y) <= rTotal + 30) {
            const dx = pn.x - pp.x;
            const dy = pn.y - pp.y;
            const len = Math.hypot(dx, dy) || 1;
            plainContinuations.push({
              pts: [pn, { x: pn.x + (dx / len) * (rTotal + 120), y: pn.y + (dy / len) * (rTotal + 120) }],
              width: w,
            });
          }
        }
      }

      // 3a. Footpaths (#c9c8c3, 2.5 m) with faint paving grid, and concrete kerbs (#9a9a96, 0.25 m)
      ctx.lineCap = "round";
      ctx.lineJoin = "round";

      const strokeFootpath = (pts: Array<{ x: number; y: number }>, roadW: number, close = false) => {
        ctx.strokeStyle = "#c9c8c3";
        ctx.lineWidth = roadW + (kerbW + sidewalk) * 2;
        tracePts(pts, close);
        ctx.stroke();

        // Faint paving grid lines along footpath edges
        ctx.save();
        ctx.strokeStyle = "rgba(110, 110, 104, 0.18)";
        ctx.lineWidth = 0.14;
        ctx.setLineDash([0.12, 1.13]);
        ctx.stroke();
        ctx.restore();
      };

      const strokeKerb = (pts: Array<{ x: number; y: number }>, roadW: number, close = false) => {
        ctx.strokeStyle = "#9a9a96";
        ctx.lineWidth = roadW + kerbW * 2;
        tracePts(pts, close);
        ctx.stroke();
      };

      for (const cont of plainContinuations) strokeFootpath(cont.pts, cont.width);
      for (const road of visibleRoads) {
        const pts = roadPtsMap.get(road.id) || [];
        if (pts.length >= 2) strokeFootpath(pts, road.lanes * laneW + shoulder * 2);
      }
      for (const conn of visibleConnectors) {
        const pts = connectorPtsMap.get(conn.id) || [];
        if (pts.length >= 2) strokeFootpath(pts, conn.lanes * laneW + shoulder * 2);
      }
      if (ring && ringVisible) strokeFootpath(ringPts, ring.lanes * laneW + shoulder * 2, true);

      for (const cont of plainContinuations) strokeKerb(cont.pts, cont.width);
      for (const road of visibleRoads) {
        const pts = roadPtsMap.get(road.id) || [];
        if (pts.length >= 2) strokeKerb(pts, road.lanes * laneW + shoulder * 2);
      }
      for (const conn of visibleConnectors) {
        const pts = connectorPtsMap.get(conn.id) || [];
        if (pts.length >= 2) strokeKerb(pts, conn.lanes * laneW + shoulder * 2);
      }
      if (ring && ringVisible) strokeKerb(ringPts, ring.lanes * laneW + shoulder * 2, true);

      // 3b. Neutral dark grey asphalt (#4b4d50) with subtle noise & darker wheel-track bands
      const noiseCanvas = document.createElement("canvas");
      noiseCanvas.width = 32;
      noiseCanvas.height = 32;
      const nctx = noiseCanvas.getContext("2d")!;
      nctx.fillStyle = "#4b4d50";
      nctx.fillRect(0, 0, 32, 32);
      for (let i = 0; i < 140; i++) {
        nctx.fillStyle = i % 2 === 0 ? "rgba(255,255,255,0.032)" : "rgba(0,0,0,0.055)";
        nctx.fillRect((i * 11) % 32, (i * 19) % 32, 1, 1);
      }
      const asphaltPat = ctx.createPattern(noiseCanvas, "repeat");

      // Plain asphalt continuations beyond simulated endpoints (no markings)
      ctx.lineCap = "butt";
      ctx.lineJoin = "round";
      for (const cont of plainContinuations) {
        ctx.strokeStyle = "#585a5e";
        ctx.lineWidth = cont.width;
        tracePts(cont.pts);
        ctx.stroke();
      }

      ctx.lineCap = "round";
      ctx.lineJoin = "round";
      for (const road of visibleRoads) {
        const pts = roadPtsMap.get(road.id) || [];
        if (pts.length < 2) continue;
        ctx.strokeStyle = asphaltPat || "#4b4d50";
        ctx.lineWidth = road.lanes * laneW + shoulder * 2;
        tracePts(pts);
        ctx.stroke();
      }
      for (const conn of visibleConnectors) {
        const pts = connectorPtsMap.get(conn.id) || [];
        if (pts.length < 2) continue;
        ctx.strokeStyle = asphaltPat || "#4b4d50";
        ctx.lineWidth = conn.lanes * laneW + shoulder * 2;
        tracePts(pts);
        ctx.stroke();
      }
      if (ring && ringVisible) {
        ctx.strokeStyle = asphaltPat || "#4b4d50";
        ctx.lineWidth = ring.lanes * laneW + shoulder * 2;
        tracePts(ringPts, true);
        ctx.stroke();
      }

      // Smooth rounded junction asphalt apron (corner radii 8 m) for signalized junctions
      for (const inter of this.network.intersections) {
        if (inter.id === "I_KARWAN_BAZAR") continue;
        const node = nodeById.get(inter.nodeId);
        if (!node) continue;
        const cp = this.latLonToMeters(node.lat, node.lon);
        if (Math.hypot(cp.x, cp.y) > rTotal) continue;
        ctx.fillStyle = asphaltPat || "#4b4d50";
        ctx.beginPath();
        ctx.roundRect(cp.x - 14, cp.y - 14, 28, 28, 8);
        ctx.fill();
      }

      // Slightly darker wheel-track bands in each lane
      ctx.lineCap = "butt";
      ctx.strokeStyle = "rgba(32, 34, 36, 0.24)";
      ctx.lineWidth = 0.55;
      for (const road of visibleRoads) {
        const pts = roadPtsMap.get(road.id) || [];
        if (pts.length < 2) continue;
        for (let l = 0; l < road.lanes; l++) {
          const laneCenter = (l + 0.5 - road.lanes / 2) * laneW;
          tracePts(offsetPolyline(pts, laneCenter - 0.65));
          ctx.stroke();
          tracePts(offsetPolyline(pts, laneCenter + 0.65));
          ctx.stroke();
        }
      }
      if (ring && ringVisible) {
        for (let l = 0; l < ring.lanes; l++) {
          const laneCenter = (l + 0.5 - ring.lanes / 2) * laneW;
          tracePts(offsetPolyline(ringPts, laneCenter - 0.65), true);
          ctx.stroke();
          tracePts(offsetPolyline(ringPts, laneCenter + 0.65), true);
          ctx.stroke();
        }
      }

      // 3c. Lane markings on simulated roads, connectors, and roundabout ring
      const setbackByRoadId = new Map<string, number>();
      const movementsByRoadId = new Map<string, Set<string>>();
      for (const c of this.getConnectors()) {
        if (!setbackByRoadId.has(c.from)) {
          setbackByRoadId.set(c.from, c.fromSetbackMeters);
        }
        let set = movementsByRoadId.get(c.from);
        if (!set) {
          set = new Set<string>();
          movementsByRoadId.set(c.from, set);
        }
        set.add(c.movement);
      }

      // Divider/marking trim at a junction end: scan from the geometry
      // end until clear of crossing carriageways by zebra + gap (5.3 m),
      // mirroring the backend stop-line buffer. Fixed 17 m trims left
      // divider and yellow lines running through the junction box and
      // across the zebra where geometry overshoots into the box.
      const junctionTrim = (road: NetworkRoad, atStart: boolean): number => {
        const nodeId = atStart ? road.fromNodeId : road.toNodeId;
        const pts = roadPtsMap.get(road.id) || this.getRoadMeterPoints(road, nodeById);
        if (pts.length < 2) return 17.0;
        const total = pts.reduce((s, p, i) => i === 0 ? 0 : s + Math.hypot(p.x - pts[i - 1].x, p.y - pts[i - 1].y), 0);
        const dirAt = (r: NetworkRoad, end: boolean) => {
          const rp = roadPtsMap.get(r.id) || this.getRoadMeterPoints(r, nodeById);
          if (rp.length < 2) return { ux: 1, uy: 0 };
          const a = end ? rp[rp.length - 2] : rp[0];
          const b = end ? rp[rp.length - 1] : rp[1];
          const len = Math.max(1e-6, Math.hypot(b.x - a.x, b.y - a.y));
          return { ux: (b.x - a.x) / len, uy: (b.y - a.y) / len };
        };
        const myDir = dirAt(road, !atStart);
        const cross = (this.network?.roads || []).filter((o) => {
          if (o.id === road.id) return false;
          if (o.fromNodeId !== nodeId && o.toNodeId !== nodeId) return false;
          const od = dirAt(o, o.toNodeId === nodeId);
          return Math.abs(myDir.ux * od.ux + myDir.uy * od.uy) < 0.65;
        });
        if (cross.length === 0) return 3.0;
        const distTo = (px: number, py: number, rp: Array<{ x: number; y: number }>) => {
          let best = Infinity;
          for (let i = 0; i < rp.length - 1; i++) {
            const a = rp[i]; const b = rp[i + 1];
            const dx = b.x - a.x; const dy = b.y - a.y;
            const len2 = dx * dx + dy * dy;
            const t = len2 > 1e-9 ? Math.max(0, Math.min(1, ((px - a.x) * dx + (py - a.y) * dy) / len2)) : 0;
            best = Math.min(best, Math.hypot(px - (a.x + t * dx), py - (a.y + t * dy)));
          }
          return best;
        };
        for (let d = 6.0; d <= 60.0; d += 1.0) {
          const sp = sampleAtDist(pts, atStart ? d : total - d);
          let clearance = Infinity;
          for (const o of cross) {
            const rp = roadPtsMap.get(o.id) || this.getRoadMeterPoints(o, nodeById);
            clearance = Math.min(clearance, distTo(sp.x, sp.y, rp) - (o.lanes * laneW / 2 + shoulder));
          }
          if (clearance >= 5.3) return d;
        }
        return 60.0;
      };

      if (this.showLanes) {
        ctx.lineCap = "butt";
        ctx.lineJoin = "round";
        for (const road of visibleRoads) {
          const pts = roadPtsMap.get(road.id) || [];
          if (pts.length < 2) continue;
          const innerW = road.lanes * laneW;

          // Solid white edge lines (0.15 m)
          ctx.strokeStyle = road.assumed ? "rgba(245, 158, 11, 0.82)" : "rgba(248, 250, 252, 0.82)";
          ctx.lineWidth = minMarkingW(0.15);
          ctx.setLineDash(road.assumed ? [2.5, 2.0] : []);
          tracePts(offsetPolyline(pts, -innerW / 2));
          ctx.stroke();
          tracePts(offsetPolyline(pts, innerW / 2));
          ctx.stroke();

          // Yellow double centre line (0.12 m each) on two-way roads without a median
          // Cross arms (_IN/_OUT pairs) are divided too: the concrete
          // divider below replaces a yellow centre line, which otherwise
          // ran through the junction box and across the zebra.
          const isDividedCorridor = road.id.includes("_MAIN_") || road.id.includes("_CROSS_")
            || road.id.endsWith("_IN") || road.id.endsWith("_OUT");
          if (!isDividedCorridor && (road.id.endsWith("_IN") || road.id.endsWith("_OUT"))) {
            ctx.strokeStyle = "rgba(234, 179, 8, 0.88)";
            ctx.lineWidth = minMarkingW(0.12);
            ctx.setLineDash([]);
            tracePts(offsetPolyline(pts, -innerW / 2 - 0.14));
            ctx.stroke();
            tracePts(offsetPolyline(pts, -innerW / 2 + 0.14));
            ctx.stroke();
          }

          // Simple worn Dhaka concrete divider (not fancy): raised grey
          // strip with yellow/black kerb blocks and a plain railing on the
          // main corridor. Gap at junctions so turning traffic/zebra are
          // never covered. Drawn once per divided pair (NB / cross IN).
          const isDividerRoad = road.id.includes("_MAIN_") && road.id.includes("_NB")
            || (road.id.endsWith("_IN") && !road.id.includes("_MAIN_"));
          if (isDividerRoad) {
            const junctionNodes = new Set(this.network.intersections.map((i) => i.nodeId));
            const startTrim = junctionNodes.has(road.fromNodeId) ? junctionTrim(road, true) : 3.0;
            const endTrim = junctionNodes.has(road.toNodeId)
              ? Math.max(junctionTrim(road, false), (road.stopLineBufferMeters ?? 0) - 0.5)
              : 3.0;
            const medPts = trimPolyline(offsetPolyline(pts, -innerW / 2 - 0.95), startTrim, endTrim);
            if (medPts.length >= 2) {
              ctx.setLineDash([]);
              ctx.lineCap = "butt";
              // shadow edge + worn concrete body
              ctx.strokeStyle = "rgba(30,32,34,0.45)";
              ctx.lineWidth = 1.85;
              tracePts(medPts.map((p) => ({ x: p.x + 0.22, y: p.y + 0.24 })));
              ctx.stroke();
              ctx.strokeStyle = "#8f8f89";
              ctx.lineWidth = 1.7;
              tracePts(medPts);
              ctx.stroke();
              ctx.strokeStyle = "#a3a29b";
              ctx.lineWidth = 1.15;
              tracePts(medPts);
              ctx.stroke();
              // yellow/black kerb blocks along both edges
              for (const edgeOff of [-0.78, 0.78]) {
                const edge = offsetPolyline(medPts, edgeOff);
                ctx.lineWidth = 0.34;
                ctx.strokeStyle = "#c9a227";
                ctx.setLineDash([1.3, 1.3]);
                ctx.lineDashOffset = 0;
                tracePts(edge); ctx.stroke();
                ctx.strokeStyle = "#2b2b2b";
                ctx.lineDashOffset = 1.3;
                tracePts(edge); ctx.stroke();
              }
              ctx.setLineDash([]);
              ctx.lineDashOffset = 0;
              // plain railing on main corridor only: centre rail + posts
              if (road.id.includes("_MAIN_")) {
                ctx.strokeStyle = "rgba(70,74,78,0.9)";
                ctx.lineWidth = 0.16;
                tracePts(medPts); ctx.stroke();
                ctx.fillStyle = "#55595e";
                const medLen = medPts.reduce((sum, p, i) => i === 0 ? 0 : sum + Math.hypot(p.x - medPts[i - 1].x, p.y - medPts[i - 1].y), 0);
                for (let d = 3; d < medLen; d += 6) {
                  const sp = sampleAtDist(medPts, d);
                  ctx.beginPath(); ctx.arc(sp.x, sp.y, 0.17, 0, Math.PI * 2); ctx.fill();
                }
              }
              ctx.lineCap = "round";
            }
          }

          // White lane dashes (0.15 m wide, 3 m long, 6 m gap)
          if (road.lanes > 1) {
            ctx.strokeStyle = "rgba(248, 250, 252, 0.78)";
            ctx.lineWidth = minMarkingW(0.15);
            ctx.setLineDash([3.0, 6.0]);
            for (let l = 1; l < road.lanes; l++) {
              const shift = (l - road.lanes / 2) * laneW;
              tracePts(offsetPolyline(pts, shift));
              ctx.stroke();
            }
          }
        }

        // Thin dotted guides along connector paths
        for (const conn of visibleConnectors) {
          const pts = connectorPtsMap.get(conn.id) || [];
          if (pts.length < 2) continue;
          ctx.strokeStyle = "rgba(248, 250, 252, 0.42)";
          ctx.lineWidth = minMarkingW(0.1);
          ctx.setLineDash([0.7, 1.4]);
          if (conn.lanes > 1) {
            for (let l = 1; l < conn.lanes; l++) {
              const shift = (l - conn.lanes / 2) * laneW;
              tracePts(offsetPolyline(pts, shift));
              ctx.stroke();
            }
          } else {
            tracePts(pts);
            ctx.stroke();
          }
        }

        // Roundabout circulating lane markings (0.15 m, 3 m dash, 6 m gap)
        if (ring && ringVisible && ring.lanes > 1) {
          ctx.strokeStyle = "rgba(248, 250, 252, 0.72)";
          ctx.lineWidth = minMarkingW(0.15);
          ctx.setLineDash([3.0, 6.0]);
          for (let l = 1; l < ring.lanes; l++) {
            const shift = (l - ring.lanes / 2) * laneW;
            tracePts(offsetPolyline(ringPts, shift), true);
            ctx.stroke();
          }
        }
        ctx.setLineDash([]);
      }

      // 3d. Intersections: Karwan Bazar central island, stop lines, zebra crossings, lane arrows & refuge noses
      for (const inter of this.network.intersections) {
        const node = nodeById.get(inter.nodeId);
        if (!node) continue;
        const cp = this.latLonToMeters(node.lat, node.lon);
        if (Math.hypot(cp.x, cp.y) > rTotal) continue;

        if (inter.id === "I_KARWAN_BAZAR") {
          let islandCenter = cp;
          let innerR = 13.5;
          if (ringVisible && ringPts.length >= 3) {
            const cx = ringPts.reduce((s, p) => s + p.x, 0) / ringPts.length;
            const cy = ringPts.reduce((s, p) => s + p.y, 0) / ringPts.length;
            const avgR = ringPts.reduce((s, p) => s + Math.hypot(p.x - cx, p.y - cy), 0) / ringPts.length;
            islandCenter = { x: cx, y: cy };
            const ringHalfW = ((ring?.lanes || 3) * laneW + shoulder * 2) / 2;
            innerR = Math.max(8.0, avgR - ringHalfW - 0.8);
          }

          ctx.fillStyle = "#9a9a96";
          ctx.beginPath();
          ctx.arc(islandCenter.x, islandCenter.y, innerR + 0.5, 0, Math.PI * 2);
          ctx.fill();

          ctx.fillStyle = "#9db89d";
          ctx.beginPath();
          ctx.arc(islandCenter.x, islandCenter.y, innerR, 0, Math.PI * 2);
          ctx.fill();

          ctx.fillStyle = "#9a9a96";
          ctx.beginPath();
          ctx.arc(islandCenter.x, islandCenter.y, Math.max(4.5, innerR * 0.44), 0, Math.PI * 2);
          ctx.fill();

          ctx.fillStyle = "#bfd6e8";
          ctx.beginPath();
          ctx.arc(islandCenter.x, islandCenter.y, Math.max(3.8, innerR * 0.38), 0, Math.PI * 2);
          ctx.fill();
        }

        for (const roadId of inter.incomingRoadIds || []) {
          const road = roadById.get(roadId);
          if (!road) continue;
          const pts = roadPtsMap.get(road.id) || this.getRoadMeterPoints(road, nodeById);
          if (pts.length < 2) continue;
          const segLen = road.lengthMeters;
          if (segLen < 1) continue;
          // Painted stop line at the exact backend stop point (arc length
          // along the road polyline, backend setback), so a vehicle stopped
          // before the signal is visually before the zebra too.
          const stopDist = road.stopLineBufferMeters ?? setbackByRoadId.get(roadId) ?? 12.0;
          const sp = sampleAtDist(pts, Math.max(0, segLen - stopDist));
          const ux = sp.ux;
          const uy = sp.uy;
          const nx = -uy;
          const ny = ux;
          const sx = sp.x;
          const sy = sp.y;
          const rw = road.lanes * laneW;

          // Refuge island painted nose at stop line on divided roads
          if (road.id.includes("_MAIN_") || road.id.includes("_CROSS_")) {
            ctx.fillStyle = "#eab308";
            ctx.beginPath();
            ctx.arc(sx - nx * (rw / 2 + 0.9), sy - ny * (rw / 2 + 0.9), 0.75, 0, Math.PI * 2);
            ctx.fill();
          }

          // Clear white stop bar before the zebra (dark underlay so it
          // reads on pale junction concrete as well as dark asphalt).
          ctx.lineCap = "butt";
          ctx.strokeStyle = "rgba(18, 20, 22, 0.38)";
          ctx.lineWidth = minMarkingW(0.85);
          ctx.beginPath();
          ctx.moveTo(sx - nx * (rw / 2 + 0.15), sy - ny * (rw / 2 + 0.15));
          ctx.lineTo(sx + nx * (rw / 2 + 0.15), sy + ny * (rw / 2 + 0.15));
          ctx.stroke();
          ctx.strokeStyle = "rgba(255, 255, 255, 0.98)";
          ctx.lineWidth = minMarkingW(0.8);
          ctx.beginPath();
          ctx.moveTo(sx - nx * (rw / 2 + 0.15), sy - ny * (rw / 2 + 0.15));
          ctx.lineTo(sx + nx * (rw / 2 + 0.15), sy + ny * (rw / 2 + 0.15));
          ctx.stroke();

          // Zebra crossing: ONE continuous band across the whole arm —
          // incoming carriageway, divider gap/refuge, outgoing
          // carriageway — in a single straight arm frame. White bars are
          // parallel to traffic flow (standard zebra), band perpendicular
          // to the road, starting 1.2 m downstream of the stop bar.
          // Drawing two halves from each carriageway's own geometry put
          // stripes offset in the middle between lanes, because OSM
          // carriageway endpoints do not meet at the junction node.
          let bestOut: { pts: Array<{ x: number; y: number }>; width: number; dot: number } | null = null;
          for (const out of this.network.roads) {
            if (out.fromNodeId !== inter.nodeId) continue;
            const outPts = roadPtsMap.get(out.id) || this.getRoadMeterPoints(out, nodeById);
            if (outPts.length < 2) continue;
            const os = sampleAtDist(outPts, 2.0);
            const dot = os.ux * ux + os.uy * uy;
            if (dot < -0.65 && (!bestOut || dot < bestOut.dot)) {
              bestOut = { pts: outPts, width: out.lanes * laneW, dot };
            }
          }
          // Lateral span in the incoming arm frame (normal n). Outgoing
          // centre offset is clamped to a sane divided-arm width so bad
          // geometry endpoints cannot stretch the crossing across the map.
          let latMin = -rw / 2;
          let latMax = rw / 2;
          if (bestOut) {
            const os = sampleAtDist(bestOut.pts, Math.max(1.0, stopDist - 3.0));
            const rawOff = (os.x - sx) * nx + (os.y - sy) * ny;
            const maxOff = rw / 2 + bestOut.width / 2 + 4.0;
            const off = Math.max(-maxOff, Math.min(maxOff, rawOff));
            latMin = Math.min(latMin, off - bestOut.width / 2);
            latMax = Math.max(latMax, off + bestOut.width / 2);
          }
          const zx = sx + ux * 1.2;
          const zy = sy + uy * 1.2;
          let stripe = 0;
          for (let y = latMin + 0.45; y < latMax - 0.25; y += 1.1, stripe++) {
            const x0 = zx + nx * y;
            const y0 = zy + ny * y;
            ctx.strokeStyle = "rgba(18, 20, 22, 0.34)";
            ctx.lineWidth = minMarkingW(0.82);
            ctx.beginPath();
            ctx.moveTo(x0, y0);
            ctx.lineTo(x0 + ux * 3.6, y0 + uy * 3.6);
            ctx.stroke();
            // Slight per-stripe wear, still clearly white.
            const alpha = 0.90 + ((stripe * 37) % 10) / 125;
            ctx.strokeStyle = `rgba(255, 255, 255, ${alpha.toFixed(2)})`;
            ctx.lineWidth = minMarkingW(0.65);
            ctx.beginPath();
            ctx.moveTo(x0, y0);
            ctx.lineTo(x0 + ux * 3.6, y0 + uy * 3.6);
            ctx.stroke();
          }
          ctx.lineCap = "round";

          // Painted lane arrows (left, straight, right) 20 m before stop line
          if (this.showLanes && segLen > 24) {
            const allowed = movementsByRoadId.get(roadId) || new Set(["THROUGH"]);
            const axBase = sx - ux * 20.0;
            const ayBase = sy - uy * 20.0;
            ctx.strokeStyle = "rgba(248, 250, 252, 0.72)";
            ctx.fillStyle = "rgba(248, 250, 252, 0.72)";
            ctx.lineWidth = minMarkingW(0.18);
            for (let l = 0; l < road.lanes; l++) {
              const laneOff = (l + 0.5 - road.lanes / 2) * laneW;
              const cx = axBase + nx * laneOff;
              const cy = ayBase + ny * laneOff;
              const isLeftLane = l === 0 && allowed.has("LEFT");
              const isRightLane = l === road.lanes - 1 && allowed.has("RIGHT");

              // Straight shaft
              ctx.beginPath();
              ctx.moveTo(cx - ux * 1.1, cy - uy * 1.1);
              ctx.lineTo(cx + ux * 1.1, cy + uy * 1.1);
              ctx.stroke();

              // Straight arrowhead
              if (!isLeftLane && !isRightLane || allowed.has("THROUGH")) {
                ctx.beginPath();
                ctx.moveTo(cx + ux * 1.5, cy + uy * 1.5);
                ctx.lineTo(cx + ux * 0.7 + nx * 0.45, cy + uy * 0.7 + ny * 0.45);
                ctx.lineTo(cx + ux * 0.7 - nx * 0.45, cy + uy * 0.7 - ny * 0.45);
                ctx.closePath();
                ctx.fill();
              }
              if (isLeftLane) {
                ctx.beginPath();
                ctx.moveTo(cx, cy);
                ctx.lineTo(cx - nx * 0.9 + ux * 0.4, cy - ny * 0.9 + uy * 0.4);
                ctx.stroke();
              }
              if (isRightLane) {
                ctx.beginPath();
                ctx.moveTo(cx, cy);
                ctx.lineTo(cx + nx * 0.9 + ux * 0.4, cy + ny * 0.9 + uy * 0.4);
                ctx.stroke();
              }
            }
          }
        }
      }

      // 3e. Trees along footpaths and in medians + street light poles with SE shadows
      const interCenters = this.network.intersections
        .map((inter) => nodeById.get(inter.nodeId))
        .filter((n): n is NetworkNode => Boolean(n))
        .map((n) => this.latLonToMeters(n.lat, n.lon));
      const nearInter = (px: number, py: number) =>
        interCenters.some((ic) => Math.hypot(px - ic.x, py - ic.y) < 30);
      // A tree/pole must never sit in any carriageway (crossing arms near
      // junctions put footpath trees of one road inside another road).
      const clearOfCarriageway = (px: number, py: number, margin: number, exceptRoadId?: string) => {
        for (const r of visibleRoads) {
          if (r.id === exceptRoadId) continue;
          const rpts = roadPtsMap.get(r.id) || [];
          const half = (r.lanes * laneW) / 2 + shoulder + margin;
          for (let i = 0; i < rpts.length - 1; i++) {
            const a = rpts[i]; const b = rpts[i + 1];
            const dx = b.x - a.x; const dy = b.y - a.y;
            const len2 = dx * dx + dy * dy;
            const t = len2 > 1e-9 ? Math.max(0, Math.min(1, ((px - a.x) * dx + (py - a.y) * dy) / len2)) : 0;
            if (Math.hypot(px - (a.x + dx * t), py - (a.y + dy * t)) < half) return false;
          }
        }
        return true;
      };

      const drawTree = (tx: number, ty: number, r: number) => {
        ctx.fillStyle = "rgba(20, 22, 24, 0.22)";
        ctx.beginPath();
        ctx.arc(tx + 0.85, ty + 0.95, r, 0, Math.PI * 2);
        ctx.fill();

        ctx.fillStyle = "#5c8c54";
        ctx.beginPath();
        ctx.arc(tx, ty, r, 0, Math.PI * 2);
        ctx.fill();

        ctx.fillStyle = "#74a66a";
        ctx.beginPath();
        ctx.arc(tx - r * 0.18, ty - r * 0.22, r * 0.68, 0, Math.PI * 2);
        ctx.fill();
      };

      const drawLightPole = (lx: number, ly: number) => {
        ctx.strokeStyle = "rgba(20, 22, 24, 0.22)";
        ctx.lineWidth = 0.24;
        ctx.beginPath();
        ctx.moveTo(lx, ly);
        ctx.lineTo(lx + 2.2, ly + 2.4);
        ctx.stroke();

        ctx.fillStyle = "#71717a";
        ctx.beginPath();
        ctx.arc(lx, ly, 0.28, 0, Math.PI * 2);
        ctx.fill();
        ctx.fillStyle = "#e4e4e7";
        ctx.beginPath();
        ctx.arc(lx, ly, 0.16, 0, Math.PI * 2);
        ctx.fill();
      };

      for (const road of visibleRoads) {
        const pts = roadPtsMap.get(road.id) || [];
        if (pts.length < 2) continue;
        const innerW = road.lanes * laneW;
        const outerOff = innerW / 2 + shoulder + kerbW + 1.4;
        const poleOff = innerW / 2 + shoulder + kerbW + 0.55;
        const isDivided = road.id.includes("_MAIN_") || road.id.includes("_CROSS_");
        let accumTree = 0;
        let accumPole = 12;
        for (let i = 0; i < pts.length - 1; i++) {
          const a = pts[i];
          const b = pts[i + 1];
          const dx = b.x - a.x;
          const dy = b.y - a.y;
          const segLen = Math.hypot(dx, dy);
          if (segLen < 1) continue;
          const nx = -dy / segLen;
          const ny = dx / segLen;

          for (let d = (26 - (accumTree % 26)) % 26; d < segLen; d += 26) {
            const t = d / segLen;
            const bx = a.x + dx * t;
            const by = a.y + dy * t;
            if (Math.hypot(bx, by) > rTotal || nearInter(bx, by)) continue;
            const r = 1.15 + ((i + Math.round(d)) % 3) * 0.18;
            if (clearOfCarriageway(bx + nx * outerOff, by + ny * outerOff, r * 0.55)) {
              drawTree(bx + nx * outerOff, by + ny * outerOff, r);
            }
            if (!isDivided) {
              if (clearOfCarriageway(bx - nx * outerOff, by - ny * outerOff, r * 0.55)) {
                drawTree(bx - nx * outerOff, by - ny * outerOff, r);
              }
            } else if (road.id.includes("_NB") && Math.round(d) % 2 === 0) {
              // Small tree centred on the divider, canopy off the lanes.
              const tx = bx - nx * (innerW / 2 + 0.95);
              const ty = by - ny * (innerW / 2 + 0.95);
              if (clearOfCarriageway(tx, ty, 0.2, road.id)) drawTree(tx, ty, 0.8);
            }
          }
          accumTree += segLen;

          for (let d = (32 - (accumPole % 32)) % 32; d < segLen; d += 32) {
            const t = d / segLen;
            const bx = a.x + dx * t;
            const by = a.y + dy * t;
            if (Math.hypot(bx, by) > rTotal || nearInter(bx, by)) continue;
            if (clearOfCarriageway(bx + nx * poleOff, by + ny * poleOff, 0.3)) {
              drawLightPole(bx + nx * poleOff, by + ny * poleOff);
            }
          }
          accumPole += segLen;
        }
      }
    }

    // 4. Elevated Metro Viaduct, MRT Stations & Flyovers (translucent deck + concrete barriers + median piers)
    if (tileFeatures.length > 0) {
      const traceElev = (coords: Array<[number, number]>, dx = 0, dy = 0) => {
        ctx.beginPath();
        coords.forEach((c, i) => {
          const p = this.latLonToMeters(c[1], c[0]);
          if (i === 0) ctx.moveTo(p.x + dx, p.y + dy);
          else ctx.lineTo(p.x + dx, p.y + dy);
        });
      };

      const drawMedianPiers = (coords: Array<[number, number]>) => {
        let accum = 0;
        for (let i = 0; i < coords.length - 1; i++) {
          const a = this.latLonToMeters(coords[i][1], coords[i][0]);
          const b = this.latLonToMeters(coords[i + 1][1], coords[i + 1][0]);
          const segLen = Math.hypot(b.x - a.x, b.y - a.y);
          if (segLen < 1) continue;
          for (let d = (28 - (accum % 28)) % 28; d < segLen; d += 28) {
            const t = d / segLen;
            const px = a.x + (b.x - a.x) * t;
            const py = a.y + (b.y - a.y) * t;
            ctx.fillStyle = "rgba(24, 26, 28, 0.25)";
            ctx.fillRect(px - 0.7, py - 0.7, 1.8, 1.8);
            ctx.fillStyle = "#9a9a96";
            ctx.fillRect(px - 0.9, py - 0.9, 1.8, 1.8);
          }
          accum += segLen;
        }
      };

      ctx.lineCap = "butt";
      ctx.lineJoin = "round";
      for (const f of tileFeatures) {
        if (f.geometry.type !== "LineString") continue;
        const cat = f.properties.category;
        if (cat === "bridge_flyover" || cat === "railway_metro") {
          drawMedianPiers(f.geometry.coordinates);

          const deckW = cat === "railway_metro" ? 9.0 : 8.2;
          // Ground shadow of the elevated deck (offset south-east): sells
          // the height without hiding the carriageway underneath.
          ctx.strokeStyle = "rgba(20, 22, 24, 0.20)";
          ctx.lineWidth = deckW + 1.4;
          traceElev(f.geometry.coordinates, 2.2, 2.6);
          ctx.stroke();

          ctx.save();
          // Deck fill stays faint: vehicles and lane markings below the
          // flyover must remain clearly readable and must not look like
          // they are driving on the deck. Structure is carried by the
          // edge barriers, piers and shadow instead of an opaque band.
          ctx.globalAlpha = 0.16;
          ctx.strokeStyle = "#a5a9ae";
          ctx.lineWidth = deckW + 0.9;
          traceElev(f.geometry.coordinates);
          ctx.stroke();

          ctx.globalAlpha = 0.13;
          ctx.strokeStyle = cat === "railway_metro" ? "#8b9096" : "#6b6e73";
          ctx.lineWidth = deckW;
          traceElev(f.geometry.coordinates);
          ctx.stroke();

          // Concrete edge barriers: two offset rails along the deck edges.
          ctx.globalAlpha = 0.85;
          ctx.strokeStyle = "#c8cbc9";
          ctx.lineWidth = 0.55;
          for (const side of [-1, 1]) {
            ctx.beginPath();
            const coords = f.geometry.coordinates;
            for (let i = 0; i < coords.length; i++) {
              const p = this.latLonToMeters(coords[i][1], coords[i][0]);
              const q = this.latLonToMeters(
                coords[Math.min(i + 1, coords.length - 1)][1],
                coords[Math.min(i + 1, coords.length - 1)][0]
              );
              const r = this.latLonToMeters(
                coords[Math.max(i - 1, 0)][1],
                coords[Math.max(i - 1, 0)][0]
              );
              let dx = q.x - r.x;
              let dy = q.y - r.y;
              const dl = Math.hypot(dx, dy) || 1;
              dx /= dl;
              dy /= dl;
              const ex = p.x + -dy * side * (deckW / 2);
              const ey = p.y + dx * side * (deckW / 2);
              if (i === 0) ctx.moveTo(ex, ey);
              else ctx.lineTo(ex, ey);
            }
            ctx.stroke();
          }

          if (cat === "railway_metro") {
            ctx.strokeStyle = "#4b4d50";
            ctx.lineWidth = 1.2;
            ctx.setLineDash([1.4, 1.4]);
            traceElev(f.geometry.coordinates);
            ctx.stroke();
            ctx.setLineDash([]);
          } else {
            ctx.strokeStyle = "rgba(245, 243, 232, 0.75)";
            ctx.lineWidth = 0.25;
            ctx.setLineDash([3.0, 5.0]);
            traceElev(f.geometry.coordinates);
            ctx.stroke();
            ctx.setLineDash([]);
          }
          ctx.restore();
        }
      }

      // MRT Line 6 station roofs
      for (const f of tileFeatures) {
        if (f.properties.category === "metro_station" && f.geometry.type === "Polygon") {
          ctx.save();
          ctx.globalAlpha = 0.58;
          ctx.fillStyle = "#d4d9df";
          ctx.strokeStyle = "#64748b";
          ctx.lineWidth = 0.9;
          traceElev(f.geometry.coordinates[0]);
          ctx.closePath();
          ctx.fill();
          ctx.stroke();
          ctx.restore();
        }
      }
    }

        // 5. Pseudo-3D building extrusion (drawn over roads, under vehicles):
        // south/east walls in darker shades + roof raised north by height.
        // Heights: OSM building:levels where tagged, else deterministic
        // ESTIMATE of 3-7 levels (labelled as estimated in the legend).
        if (tileFeatures.length > 0) {
          const roofPalette2 = ["#c9c8c2", "#bdbbb4", "#d3c9b8", "#c08f76", "#a7b0b8", "#b5bbc1"];
          const wallSouth = ["#6f6d67", "#655f57", "#776a55", "#6b4a39", "#55606a", "#5d646c"];
          const wallEast = ["#8b897f", "#807d74", "#91836b", "#85614c", "#6d767f", "#787f87"];
          const tracePts2 = (pts: Array<{ x: number; y: number }>, dx = 0, dy = 0) => {
            ctx.beginPath();
            pts.forEach((pt, i) => {
              if (i === 0) ctx.moveTo(pt.x + dx, pt.y + dy);
              else ctx.lineTo(pt.x + dx, pt.y + dy);
            });
            ctx.closePath();
          };
          for (const f of tileFeatures) {
            if (f.properties.category !== "building" || f.geometry.type !== "Polygon") continue;
            const ring = f.geometry.coordinates[0];
            if (!ring || ring.length < 4) continue;
            const pts = ring.map((c) => this.latLonToMeters(c[1], c[0]));
            let seedH = f.properties.osmId ? Math.abs(Math.imul(f.properties.osmId, 2654435761)) : 0;
            if (!seedH) seedH = Math.abs(Math.round(ring[0][0] * 1e5) * 31 + Math.round(ring[0][1] * 1e5));
            const { levels } = buildingLevels(f.properties, seedH);
            const raise = Math.min(11.0, 1.4 + levels * 0.95); // metres of visual lift
            // Signed area decides outward-normal orientation.
            let area2 = 0;
            for (let i = 0; i < pts.length - 1; i++) {
              area2 += pts[i].x * pts[i + 1].y - pts[i + 1].x * pts[i].y;
            }
            const orient = area2 >= 0 ? 1 : -1;
            for (let i = 0; i < pts.length - 1; i++) {
              const a = pts[i];
              const b = pts[i + 1];
              const ex = b.x - a.x;
              const ey = b.y - a.y;
              const elen = Math.hypot(ex, ey);
              if (elen < 0.4) continue;
              const nx = (orient * ey) / elen;
              const ny = (-orient * ex) / elen;
              const isSouth = ny > 0.18;
              const isEast = !isSouth && nx > 0.18;
              if (!isSouth && !isEast) continue;
              ctx.fillStyle = isSouth
                ? wallSouth[seedH % wallSouth.length]
                : wallEast[seedH % wallEast.length];
              ctx.beginPath();
              ctx.moveTo(a.x, a.y);
              ctx.lineTo(b.x, b.y);
              ctx.lineTo(b.x, b.y - raise);
              ctx.lineTo(a.x, a.y - raise);
              ctx.closePath();
              ctx.fill();
              // Faint floor lines on taller walls
              if (levels >= 5) {
                ctx.strokeStyle = "rgba(30,32,36,0.16)";
                ctx.lineWidth = 0.14;
                for (let fl = 1; fl < Math.min(levels, 8); fl++) {
                  const fy = (raise * fl) / Math.min(levels, 8);
                  ctx.beginPath();
                  ctx.moveTo(a.x, a.y - fy);
                  ctx.lineTo(b.x, b.y - fy);
                  ctx.stroke();
                }
              }
            }
            ctx.fillStyle = roofPalette2[seedH % roofPalette2.length];
            ctx.strokeStyle = "#5c5b55";
            ctx.lineWidth = 0.55;
            tracePts2(pts, 0, -raise);
            ctx.fill();
            ctx.stroke();
            // Parapet rim: inset roof outline so the raised roof reads as
            // a slab above the walls even at junction zoom.
            let cxSum = 0;
            let cySum = 0;
            for (const pt of pts) {
              cxSum += pt.x;
              cySum += pt.y;
            }
            const bcx = cxSum / pts.length;
            const bcy = cySum / pts.length - raise;
            ctx.strokeStyle = "rgba(40,42,46,0.35)";
            ctx.lineWidth = 0.35;
            ctx.beginPath();
            pts.forEach((pt, i) => {
              const ix = bcx + (pt.x - bcx) * 0.92;
              const iy = bcy + (pt.y - raise - bcy) * 0.92;
              if (i === 0) ctx.moveTo(ix, iy);
              else ctx.lineTo(ix, iy);
            });
            ctx.closePath();
            ctx.stroke();
          }
        }

        const baseSprite = new Sprite(Texture.from(off));
        baseSprite.anchor.set(0, 0);
        baseSprite.position.set(x0, y0);
        baseSprite.width = tileW;
        baseSprite.height = tileH;
        this.staticBaseLayer.addChild(baseSprite);
        this.tileSprites.push({ sprite: baseSprite, x0, y0, x1: x0 + tileW, y1: y0 + tileH });
      }
    }

    // 6. Crisp WebGL Junction Labels, Street Names & Landmark POIs (Google-Maps-style)
    this.labelsLayer.removeChildren().forEach((c) => c.destroy({ children: true }));
    this.labelEntries = [];
    const placedLabels: Array<{ x: number; y: number; r: number }> = [];
    const canPlaceLabel = (x: number, y: number, r: number) => {
      for (const p of placedLabels) {
        if (Math.hypot(p.x - x, p.y - y) < p.r + r) return false;
      }
      placedLabels.push({ x, y, r });
      return true;
    };

    if (this.network) {
      const nodeById = new Map(this.network.nodes.map((n) => [n.id, n]));
      for (const inter of this.network.intersections) {
        const node = nodeById.get(inter.nodeId);
        if (!node) continue;
        const cp = this.latLonToMeters(node.lat, node.lon);
        placedLabels.push({ x: cp.x, y: cp.y, r: 55 });
        const txt = new Text({
          text: inter.name || inter.id,
          style: new TextStyle({
            fontFamily: "Inter, system-ui, sans-serif",
            fontSize: 13,
            fontWeight: "700",
            fill: 0xf8fafc,
            stroke: { color: 0x0f172a, width: 3.8 },
          }),
        });
        txt.anchor.set(0, 0.5);
        if (inter.id === "I2" || inter.id === "I_KARWAN_BAZAR") {
          txt.position.set(cp.x + 28, cp.y - 26);
        } else {
          txt.position.set(cp.x + 8, cp.y - 8);
        }
        this.labelsLayer.addChild(txt);
        this.labelEntries.push({ obj: txt, minZoom: 0, baseScale: 1.0 });
      }
    }

    if (this.geoJson?.features) {
      // 6a. Landmark & MRT Station POI Badges
      const poiMeta: Record<string, { color: number; glyph: string; minZoom: number; prio: number }> = {
        metro: { color: 0x0284c7, glyph: "M", minZoom: 0, prio: 1 },
        park: { color: 0x16a34a, glyph: "P", minZoom: 0, prio: 2 },
        hospital: { color: 0xdc2626, glyph: "H", minZoom: 0.85, prio: 3 },
        edu: { color: 0x7c3aed, glyph: "U", minZoom: 1.05, prio: 4 },
        mall: { color: 0xd97706, glyph: "S", minZoom: 1.15, prio: 5 },
        landmark: { color: 0x334155, glyph: "★", minZoom: 1.0, prio: 4 },
      };

      const pois = this.geoJson.features
        .filter((f) => f.properties.category === "poi" && f.geometry.type === "Point" && f.properties.name)
        .sort((a, b) => {
          const pa = poiMeta[a.properties.poiType || "landmark"]?.prio ?? 9;
          const pb = poiMeta[b.properties.poiType || "landmark"]?.prio ?? 9;
          return pa - pb;
        });

      for (const f of pois) {
        const coords = (f.geometry as { type: "Point"; coordinates: [number, number] }).coordinates;
        const p = this.latLonToMeters(coords[1], coords[0]);
        const pt = f.properties.poiType || "landmark";
        const meta = poiMeta[pt] || poiMeta.landmark;
        const minGap = pt === "metro" || pt === "park" ? 65 : 48;
        if (!canPlaceLabel(p.x, p.y, minGap)) continue;

        const grp = new Container();
        grp.position.set(p.x, p.y);

        const badge = new Graphics();
        badge.circle(0, 0, 7.5).fill(meta.color).stroke({ width: 1.5, color: 0xffffff });
        grp.addChild(badge);

        const glyphTxt = new Text({
          text: meta.glyph,
          style: new TextStyle({
            fontFamily: "Inter, system-ui, sans-serif",
            fontSize: 9,
            fontWeight: "700",
            fill: 0xffffff,
          }),
        });
        glyphTxt.anchor.set(0.5);
        grp.addChild(glyphTxt);

        const nameTxt = new Text({
          text: f.properties.name || "",
          style: new TextStyle({
            fontFamily: "Inter, system-ui, sans-serif",
            fontSize: 11,
            fontWeight: "600",
            fill: pt === "park" ? 0x14532d : pt === "metro" ? 0x0369a1 : 0x1e293b,
            stroke: { color: 0xf8fafc, width: 3.4 },
          }),
        });
        nameTxt.anchor.set(0, 0.5);
        nameTxt.position.set(10, 0);
        grp.addChild(nameTxt);

        this.labelsLayer.addChild(grp);
        this.labelEntries.push({ obj: grp, minZoom: meta.minZoom, baseScale: 0.92 });
      }

      // 6b. Street Name Labels along major OSM roads
      const bestRoadByName = new Map<string, { name: string; hw: string; len: number; mx: number; my: number; angle: number }>();
      for (const f of this.geoJson.features) {
        if (f.properties.category !== "other_road" || f.geometry.type !== "LineString") continue;
        const nm = (f.properties.name || "").trim();
        const hw = f.properties.highway || "";
        if (!nm || nm.length > 32) continue;
        if (hw === "service" || hw.endsWith("_link")) continue;
        const coords = f.geometry.coordinates;
        if (coords.length < 2) continue;
        let totalLen = 0;
        for (let i = 0; i < coords.length - 1; i++) {
          const a = this.latLonToMeters(coords[i][1], coords[i][0]);
          const b = this.latLonToMeters(coords[i + 1][1], coords[i + 1][0]);
          totalLen += Math.hypot(b.x - a.x, b.y - a.y);
        }
        if (totalLen < 55) continue;
        const midIdx = Math.floor((coords.length - 1) / 2);
        const ma = this.latLonToMeters(coords[midIdx][1], coords[midIdx][0]);
        const mb = this.latLonToMeters(coords[midIdx + 1][1], coords[midIdx + 1][0]);
        let angle = Math.atan2(mb.y - ma.y, mb.x - ma.x);
        if (angle > Math.PI / 2) angle -= Math.PI;
        if (angle < -Math.PI / 2) angle += Math.PI;
        const prev = bestRoadByName.get(nm);
        if (!prev || totalLen > prev.len) {
          bestRoadByName.set(nm, { name: nm, hw, len: totalLen, mx: (ma.x + mb.x) / 2, my: (ma.y + mb.y) / 2, angle });
        }
      }

      const hwPrio = (hw: string) =>
        hw === "trunk" || hw === "primary" ? 1 : hw === "secondary" ? 2 : hw === "tertiary" ? 3 : 4;
      const sortedStreets = Array.from(bestRoadByName.values()).sort((a, b) => hwPrio(a.hw) - hwPrio(b.hw) || b.len - a.len);

      for (const st of sortedStreets) {
        const p = hwPrio(st.hw);
        const minZoom = p <= 2 ? 0.45 : p === 3 ? 1.15 : 2.1;
        if (!canPlaceLabel(st.mx, st.my, p <= 2 ? 75 : 55)) continue;
        const sTxt = new Text({
          text: st.name,
          style: new TextStyle({
            fontFamily: "Inter, system-ui, sans-serif",
            fontSize: p <= 2 ? 11 : 10,
            fontWeight: p <= 2 ? "700" : "600",
            fill: 0xf8fafc,
            stroke: { color: 0x1e293b, width: 3.2 },
          }),
        });
        sTxt.anchor.set(0.5);
        sTxt.position.set(st.mx, st.my);
        sTxt.rotation = st.angle;
        this.labelsLayer.addChild(sTxt);
        this.labelEntries.push({ obj: sTxt, minZoom, baseScale: 0.9 });
      }
    }
    this.updateCameraTransform();
  }


  /** Single screen-space tint rect: dawn warm, dusk orange, night deep blue. */
  private drawLightingOverlay(): void {
    const g = this.lightingOverlay;
    g.clear();
    const hour = this.simState?.simHour ?? 9;
    const darkness = darknessForHour(hour);
    const mode = lightingModeForHour(hour);
    if (darkness <= 0.01 && mode === "day") return;
    const w = this.host.clientWidth || 800;
    const h = this.host.clientHeight || 600;
    const color = mode === "dawn" ? 0xffb37a : mode === "dusk" ? 0xff8c4a : 0x0b1e3f;
    const alpha = mode === "night" ? 0.42 : 0.10 + darkness * 0.30;
    g.rect(0, 0, w, h).fill({ color, alpha });
  }

  private buildStreetLights(): void {
    if (!this.network) return;
    const nodeById = new Map(this.network.nodes.map((n) => [n.id, n]));
    const positions: Array<{ x: number; y: number }> = [];
    for (const road of this.network.roads) {
      const pts = this.getRoadMeterPoints(road, nodeById);
      if (pts.length < 2) continue;
      const poleOff = (road.lanes * 3.0) / 2 + 1.15;
      let accum = 12;
      for (let i = 0; i < pts.length - 1; i++) {
        const a = pts[i];
        const b = pts[i + 1];
        const dx = b.x - a.x;
        const dy = b.y - a.y;
        const segLen = Math.hypot(dx, dy);
        if (segLen < 1) continue;
        const nx = -dy / segLen;
        const ny = dx / segLen;
        for (let d = (32 - (accum % 32)) % 32; d < segLen; d += 32) {
          const t = d / segLen;
          positions.push({ x: a.x + dx * t + nx * poleOff, y: a.y + dy * t + ny * poleOff });
          if (positions.length > 900) break;
        }
        accum += segLen;
      }
    }
    this.streetLightPositions = positions;
    const g = this.streetLightLayer;
    g.clear();
    for (const pos of positions) {
      g.circle(pos.x, pos.y, 5.2).fill({ color: 0xffd98a, alpha: 0.16 });
      g.circle(pos.x, pos.y, 1.15).fill({ color: 0xffe9b0, alpha: 0.75 });
    }
  }

  /**
   * Schematic scenario overlays driven by activeScenarios. Locations are
   * illustrative markers for the scenario (labelled as such in the legend),
   * not surveyed data; vehicle counts/speeds still come from the backend.
   */
  private redrawScenarioOverlays(): void {
    const g = this.scenarioLayer;
    g.clear();
    if (!this.network || !this.simState) return;
    const active = new Set(this.simState.activeScenarios || []);
    if (active.size === 0) return;
    const nodeById = new Map(this.network.nodes.map((n) => [n.id, n]));
    const roadById = new Map(this.network.roads.map((r) => [r.id, r]));

    const alongRoad = (
      road: NetworkRoad,
      everyM: number,
      startM: number,
      cb: (x: number, y: number, ux: number, uy: number, idx: number) => void
    ) => {
      const pts = this.getRoadMeterPoints(road, nodeById);
      let accum = 0;
      let idx = 0;
      let nextAt = startM;
      for (let i = 0; i < pts.length - 1; i++) {
        const a = pts[i];
        const b = pts[i + 1];
        const dx = b.x - a.x;
        const dy = b.y - a.y;
        const segLen = Math.hypot(dx, dy);
        if (segLen < 0.5) continue;
        while (nextAt <= accum + segLen) {
          const t = (nextAt - accum) / segLen;
          cb(a.x + dx * t, a.y + dy * t, dx / segLen, dy / segLen, idx++);
          nextAt += everyM;
        }
        accum += segLen;
      }
    };

    // Wet-road sheen for rain / waterlogging
    if (active.has("RAIN") || active.has("WATERLOGGING")) {
      for (const road of this.network.roads) {
        const pts = this.getRoadMeterPoints(road, nodeById);
        if (pts.length < 2) continue;
        drawPolyline(g, pts);
        g.stroke({ width: road.lanes * 3.0, color: 0x1e3a5f, alpha: 0.20, cap: "round" });
        drawPolyline(g, pts);
        g.stroke({ width: 1.1, color: 0xbfdbfe, alpha: 0.13, cap: "round" });
      }
    }

    // Waterlogging: flooded patches around Karwan Bazar (known hotspot)
    if (active.has("WATERLOGGING")) {
      const inter =
        this.network.intersections.find((i) => i.id === "I_KARWAN_BAZAR") ||
        this.network.intersections[0];
      const node = inter ? nodeById.get(inter.nodeId) : null;
      if (node) {
        const c = this.latLonToMeters(node.lat, node.lon);
        const patches: Array<[number, number, number, number]> = [
          [0, 0, 52, 34], [-34, 58, 38, 24], [28, 96, 34, 22],
          [-18, -74, 32, 20], [40, -40, 26, 17], [-52, -18, 24, 16],
        ];
        for (const [ox, oy, rx, ry] of patches) {
          g.ellipse(c.x + ox, c.y + oy, rx, ry).fill({ color: 0x2563eb, alpha: 0.40 });
          g.ellipse(c.x + ox, c.y + oy, rx, ry).stroke({ width: 0.5, color: 0x93c5fd, alpha: 0.65 });
          g.ellipse(c.x + ox, c.y + oy, rx * 0.55, ry * 0.55).stroke({ width: 0.35, color: 0xdbeafe, alpha: 0.5 });
        }
      }
    }

    // Closure barriers: VIP = main-corridor approaches; hartal = corridor
    // gateways (Farmgate + Shahbag main approaches).
    const drawBarrier = (road: NetworkRoad) => {
      const pts = this.getRoadMeterPoints(road, nodeById);
      if (pts.length < 2) return;
      const pEnd = pts[pts.length - 1];
      const pPrev = pts[pts.length - 2];
      const dx = pEnd.x - pPrev.x;
      const dy = pEnd.y - pPrev.y;
      const len = Math.hypot(dx, dy) || 1;
      const ux = dx / len;
      const uy = dy / len;
      const nx = -uy;
      const ny = ux;
      const bx = pEnd.x - ux * 13;
      const by = pEnd.y - uy * 13;
      const halfW = (road.lanes * 3.0) / 2;
      const segs = Math.max(4, Math.round(halfW));
      for (let i = 0; i < segs; i++) {
        const t0 = -halfW + (2 * halfW * i) / segs;
        const t1 = -halfW + (2 * halfW * (i + 1)) / segs;
        g.poly([
          bx + nx * t0 - ux * 0.45, by + ny * t0 - uy * 0.45,
          bx + nx * t1 - ux * 0.45, by + ny * t1 - uy * 0.45,
          bx + nx * t1 + ux * 0.45, by + ny * t1 + uy * 0.45,
          bx + nx * t0 + ux * 0.45, by + ny * t0 + uy * 0.45,
        ]).fill(i % 2 === 0 ? 0xdc2626 : 0xf8fafc);
      }
      // Red X above the barrier
      const xr = 2.4;
      g.moveTo(bx - xr, by - xr).lineTo(bx + xr, by + xr)
        .moveTo(bx + xr, by - xr).lineTo(bx - xr, by + xr)
        .stroke({ width: 0.65, color: 0xef4444, cap: "round" });
    };
    if (active.has("VIP_CLOSURE") || active.has("HARTAL")) {
      for (const inter of this.network.intersections) {
        const isGateway = inter.id === "I_FARMGATE" || inter.id === "I_SHAHBAG";
        if (active.has("HARTAL") && !active.has("VIP_CLOSURE") && !isGateway) continue;
        for (const roadId of inter.incomingRoadIds || []) {
          const road = roadById.get(roadId);
          if (road && road.id.includes("_MAIN_")) drawBarrier(road);
        }
      }
    }

    // Encroachment: roadside stalls with umbrellas on main-road edges
    if (active.has("ENCROACHMENT")) {
      const stallColors = [0xd97706, 0x0d9488, 0xdb2777, 0x65a30d, 0x7c3aed];
      for (const road of this.network.roads) {
        if (!road.id.includes("_MAIN_")) continue;
        const edge = (road.lanes * 3.0) / 2 + 0.9;
        alongRoad(road, 52, 26, (x, y, ux, uy, idx) => {
          const side = idx % 2 === 0 ? 1 : -1;
          const nx = -uy * side;
          const ny = ux * side;
          const cx = x + nx * edge;
          const cy = y + ny * edge;
          const color = stallColors[idx % stallColors.length];
          g.poly([
            cx - ux * 1.5 - nx * 0.9, cy - uy * 1.5 - ny * 0.9,
            cx + ux * 1.5 - nx * 0.9, cy + uy * 1.5 - ny * 0.9,
            cx + ux * 1.5 + nx * 0.9, cy + uy * 1.5 + ny * 0.9,
            cx - ux * 1.5 + nx * 0.9, cy - uy * 1.5 + ny * 0.9,
          ]).fill({ color: 0x78716c, alpha: 0.95 });
          g.circle(cx, cy, 1.35).fill({ color, alpha: 0.92 });
          g.circle(cx, cy, 0.28).fill(0xf8fafc);
        });
      }
    }

    // Bus stops: sign + shelter line + waiting-passenger dots (schematic)
    if (active.has("BUS_STOPS")) {
      for (const road of this.network.roads) {
        if (!road.id.includes("_MAIN_")) continue;
        const edge = (road.lanes * 3.0) / 2 + 1.7;
        alongRoad(road, 185, 70, (x, y, ux, uy, idx) => {
          const nx = -uy;
          const ny = ux;
          const cx = x + nx * edge;
          const cy = y + ny * edge;
          // Shelter
          g.moveTo(cx - ux * 4.2, cy - uy * 4.2).lineTo(cx + ux * 4.2, cy + uy * 4.2)
            .stroke({ width: 1.5, color: 0x0ea5e9, alpha: 0.85, cap: "round" });
          // Sign pole + board
          g.circle(cx + ux * 4.8, cy + uy * 4.8, 0.32).fill(0x334155);
          g.roundRect(cx + ux * 4.8 - 0.95, cy + uy * 4.8 - 0.95, 1.9, 1.9, 0.35)
            .fill(0x0284c7).stroke({ width: 0.22, color: 0xf8fafc });
          g.circle(cx + ux * 4.8, cy + uy * 4.8, 0.42).fill(0xf8fafc);
          // Waiting passengers (deterministic schematic dots)
          const count = 3 + (idx % 3);
          for (let i = 0; i < count; i++) {
            const off = -3 + i * 1.5;
            const jitter = ((idx * 7 + i * 3) % 5) * 0.16;
            g.circle(cx + ux * off + nx * (0.9 + jitter), cy + uy * off + ny * (0.9 + jitter), 0.34)
              .fill(0x1f2937).stroke({ width: 0.1, color: 0xf8fafc });
          }
        });
      }
    }
  }

  /** Animated rain streaks in screen space; cheap (~130 lines/frame). */
  private drawRain(now: number): void {
    const g = this.rainLayer;
    g.clear();
    if (!this.simState?.activeScenarios?.includes("RAIN")) return;
    const w = this.host.clientWidth || 800;
    const h = this.host.clientHeight || 600;
    const drops = 130;
    for (let i = 0; i < drops; i++) {
      const seed = i * 2654435761 % 10000;
      const speed = 620 + (seed % 260);
      const x = ((seed * 37) % Math.max(1, Math.floor(w))) + ((now * 0.06 + seed) % 40) - 20;
      const y = (seed * 91 + now * speed / 1000) % (h + 30) - 15;
      g.moveTo(x, y).lineTo(x - 3.5, y + 13);
    }
    g.stroke({ width: 1, color: 0xdbeafe, alpha: 0.38, cap: "round" });
  }

  private redrawSignalsAndCongestion(): void {
    if (!this.network || !this.scene) return;
    const nodeById = new Map(this.network.nodes.map((n) => [n.id, n]));
    const roadById = new Map(this.network.roads.map((r) => [r.id, r]));
    const sr = 2000;

    // 1. Signals. Timer/queue Text objects are pooled and updated in place
    // (no per-snapshot destroy/create churn).
    this.signalsLayer.clear();
    const seenTimers = new Set<string>();

    const signalMap = new Map<string, { phases: Record<string, SignalPhase>; pedPhases?: Record<string, SignalPhase>; remainingSeconds?: number; phase?: SignalPhase; policeOverride?: boolean; ambulancePreempt?: boolean }>();
    if (this.simState?.signals) {
      for (const s of this.simState.signals) {
        signalMap.set(s.intersectionId, {
          phases: s.approachPhases,
          pedPhases: s.pedestrianPhases,
          remainingSeconds: s.remainingSeconds,
          phase: s.phase,
          policeOverride: s.policeOverride,
          ambulancePreempt: s.ambulancePreempt,
        });
      }
    }

    const setbackByRoadId = new Map<string, number>();
    for (const c of this.network.connectors || []) {
      if (!setbackByRoadId.has(c.from)) {
        setbackByRoadId.set(c.from, c.fromSetbackMeters);
      }
    }

    for (const inter of this.network.intersections) {
      const node = nodeById.get(inter.nodeId);
      if (!node) continue;
      const cp = this.latLonToMeters(node.lat, node.lon);
      if (Math.hypot(cp.x, cp.y) > sr) continue;

      const sigInfo = signalMap.get(inter.id);
      const phases = sigInfo?.phases || {};
      const lampR = Math.max(0.30, Math.min(0.50, 1.7 / Math.max(2.0, this.pxPerMeter)));
      const lampGap = lampR * 2.25;

      // Head faces its approach: housing elongated along the approach axis
      // (ux, uy = direction of travel), lamps stacked along that axis.
      const drawSignalHead = (
        hx: number, hy: number, phase: SignalPhase, ux: number, uy: number, turnPhase?: SignalPhase
      ) => {
        const boxW = lampR * 2.55; // across approach
        const boxH = lampGap * 3 + lampR * 0.85; // along approach
        const px = -uy;
        const py = ux;
        const corner = (along: number, across: number) => [
          hx + ux * along + px * across,
          hy + uy * along + py * across,
        ];
        const housing = [
          ...corner(-boxH / 2, -boxW / 2), ...corner(boxH / 2, -boxW / 2),
          ...corner(boxH / 2, boxW / 2), ...corner(-boxH / 2, boxW / 2),
        ];
        this.signalsLayer.poly(housing.map((v, i) => v + (i % 2 === 0 ? 0.16 : 0.18)))
          .fill({ color: 0x09090b, alpha: 0.35 });
        this.signalsLayer.poly(housing).fill(0x18181b).stroke({ width: 0.14, color: 0x52525b });

        const bulbs: Array<{ k: SignalPhase; dy: number; on: number; off: number }> = [
          { k: "RED", dy: -lampGap, on: 0xef4444, off: 0x27272a },
          { k: "YELLOW", dy: 0, on: 0xfacc15, off: 0x27272a },
          { k: "GREEN", dy: lampGap, on: 0x22c55e, off: 0x27272a },
        ];
        for (const b of bulbs) {
          const lx2 = hx + ux * b.dy;
          const ly2 = hy + uy * b.dy;
          const active = phase === b.k;
          if (active) {
            this.signalsLayer.circle(lx2, ly2, lampR * 1.55).fill({ color: b.on, alpha: 0.28 });
          }
          this.signalsLayer.circle(lx2, ly2, lampR).fill(active ? b.on : b.off);
        }
        if (turnPhase) {
          const tColor = turnPhase === "GREEN" ? 0x22c55e : turnPhase === "YELLOW" ? 0xfacc15 : 0xef4444;
          const ax = hx + px * (boxW / 2 + lampR * 0.85) + ux * lampGap;
          const ay = hy + py * (boxW / 2 + lampR * 0.85) + uy * lampGap;
          this.signalsLayer.circle(ax, ay, lampR * 0.78).fill(0x18181b).stroke({ width: 0.12, color: 0x52525b });
          this.signalsLayer.circle(ax, ay, lampR * 0.50).fill(tColor);
        }
      };

      const drawPedHead = (px: number, py: number, pedGreen: boolean) => {
        const pw = lampR * 1.95;
        const ph = lampR * 2.55;
        this.signalsLayer
          .roundRect(px - pw + 0.12, py - ph + 0.14, pw * 2, ph * 2, lampR * 0.45)
          .fill({ color: 0x09090b, alpha: 0.30 });
        this.signalsLayer
          .roundRect(px - pw, py - ph, pw * 2, ph * 2, lampR * 0.45)
          .fill(0x18181b)
          .stroke({ width: 0.12, color: 0x52525b });
        const pedColor = pedGreen ? 0x22c55e : 0xef4444;
        const s = lampR * 2.2;
        this.signalsLayer.circle(px, py - 0.52 * s, 0.24 * s).fill(pedColor);
        if (pedGreen) {
          this.signalsLayer
            .moveTo(px, py - 0.24 * s)
            .lineTo(px, py + 0.32 * s)
            .moveTo(px - 0.28 * s, py + 0.05 * s)
            .lineTo(px + 0.28 * s, py - 0.08 * s)
            .moveTo(px, py + 0.32 * s)
            .lineTo(px - 0.28 * s, py + 0.76 * s)
            .moveTo(px, py + 0.32 * s)
            .lineTo(px + 0.28 * s, py + 0.76 * s)
            .stroke({ width: Math.max(0.12, 0.20 * s), color: pedColor, cap: "round" });
        } else {
          this.signalsLayer
            .moveTo(px, py - 0.24 * s)
            .lineTo(px, py + 0.32 * s)
            .moveTo(px - 0.24 * s, py + 0.05 * s)
            .lineTo(px + 0.24 * s, py + 0.05 * s)
            .moveTo(px - 0.12 * s, py + 0.32 * s)
            .lineTo(px - 0.12 * s, py + 0.76 * s)
            .moveTo(px + 0.12 * s, py + 0.32 * s)
            .lineTo(px + 0.12 * s, py + 0.76 * s)
            .stroke({ width: Math.max(0.12, 0.20 * s), color: pedColor, cap: "round" });
        }
      };

      for (const roadId of inter.incomingRoadIds || []) {
        const road = roadById.get(roadId);
        if (!road) continue;
        const pts = this.getRoadMeterPoints(road, nodeById);
        if (pts.length < 2) continue;
        const pEnd = pts[pts.length - 1];
        const pPrev = pts[pts.length - 2];
        const dx = pEnd.x - pPrev.x;
        const dy = pEnd.y - pPrev.y;
        const segLen = Math.hypot(dx, dy);
        if (segLen < 1) continue;

        const ux = dx / segLen;
        const uy = dy / segLen;
        // Left-hand kerb normal in LHT Dhaka traffic (screen Y is South)
        const lx = uy;
        const ly = -ux;
        // Signal at the exact backend stop line (arc-length sample).
        const stopDist = road.stopLineBufferMeters ?? setbackByRoadId.get(roadId) ?? 12.0;
        let walked = 0; let sx = pEnd.x; let sy = pEnd.y;
        const targetDist = Math.max(0, road.lengthMeters - stopDist);
        for (let i = 0; i < pts.length - 1; i++) {
          const a = pts[i]; const b = pts[i + 1];
          const seg = Math.hypot(b.x - a.x, b.y - a.y);
          if (walked + seg >= targetDist || i === pts.length - 2) {
            const t = seg > 1e-6 ? Math.max(0, Math.min(1, (targetDist - walked) / seg)) : 0;
            sx = a.x + (b.x - a.x) * t; sy = a.y + (b.y - a.y) * t;
            break;
          }
          walked += seg;
        }
        const rw = road.lanes * 3.05;

        const phase = phases[roadId] || "RED";
        const turnPhase = phases[`${roadId}_TURN`] || phases[`${roadId}_RIGHT`];

        // Primary pole + 3-lamp head on the left kerb at the stop line (outside junction box)
        const poleX = sx + lx * (rw / 2 + 1.7);
        const poleY = sy + ly * (rw / 2 + 1.7);
        const head1X = poleX - lx * 1.1;
        const head1Y = poleY - ly * 1.1;
        this.signalsLayer.circle(poleX, poleY, 0.42).fill(0x27272a);
        this.signalsLayer.moveTo(poleX, poleY).lineTo(head1X, head1Y).stroke({ width: 0.38, color: 0x3f3f46 });
        drawSignalHead(head1X, head1Y, phase, ux, uy, turnPhase);

        // Pedestrian head: backend parallel-safe phase (green only on arms
        // parallel to moving traffic, never across a vehicle green).
        // Fallback for older backends uses the same parallel rule.
        const activeRoad = Object.keys(phases).find((id) => phases[id] === "GREEN");
        const pedGreen = sigInfo?.pedPhases
          ? sigInfo.pedPhases[roadId] === "GREEN"
          : !!activeRoad && activeRoad.startsWith("R_MAIN_") !== roadId.startsWith("R_MAIN_");
        const zx = sx + ux * 3.0;
        const zy = sy + uy * 3.0;
        drawPedHead(zx + lx * (rw / 2 + 1.7), zy + ly * (rw / 2 + 1.7), pedGreen);

        // Timer label only on the active (green/yellow) approach; red arms
        // show just the red lamp, not a big R on every arm.
        if (this.showTimers && phase !== "RED") {
          const c = phase === "GREEN" ? 0x22c55e : phase === "YELLOW" ? 0xfacc15 : 0xef4444;
          // remainingSeconds is time until the MAIN phase changes: show it
          // only on approaches currently in that main phase (or green/yellow
          // when the backend does not send the main phase). Never invent it.
          const isMainPhase = phase === "GREEN" || phase === "YELLOW";
          // Prefix makes a justified timer change clear: P = police
          // override countdown, A = ambulance preemption hold.
          const prefix = sigInfo?.policeOverride ? "P" : sigInfo?.ambulancePreempt ? "A" : phase[0];
          const label =
            isMainPhase && typeof sigInfo?.remainingSeconds === "number"
              ? `${prefix} ${Math.max(0, Math.ceil(sigInfo.remainingSeconds))}s`
              : prefix;
          const key = `${inter.id}:${roadId}`;
          seenTimers.add(key);
          let t = this.timerTexts.get(key);
          if (!t) {
            t = new Text({
              text: label,
              style: new TextStyle({
                fontFamily: "Inter, system-ui, sans-serif",
                fontSize: 10,
                fontWeight: "700",
                fill: c,
                stroke: { color: 0x0f172a, width: 2.5 },
              }),
            });
            t.anchor.set(0.5, 1);
            t.scale.set(0.28);
            this.timerTexts.set(key, t);
            this.signalTimersContainer.addChild(t);
          }
          if (t.text !== label) t.text = label;
          t.style.fill = c;
          t.visible = true;
          t.position.set(head1X, head1Y - 2.6);
        }
      }
    }

    for (const [key, t] of this.timerTexts) {
      if (!seenTimers.has(key)) t.visible = false;
    }

    // 2. Curb Congestion Strip + Queue Labels (off by default)
    this.congestionLayer.clear();
    const seenQueues = new Set<string>();
    if (this.showCongestion) {
      const queuedByRoad = new Map<string, number>();
      if (this.simState?.vehicles) {
        for (const v of this.simState.vehicles) {
          if (v.state === "WAITING") {
            queuedByRoad.set(v.roadId, (queuedByRoad.get(v.roadId) || 0) + 1);
          }
        }
      }

      for (const road of this.network.roads) {
        const pts = this.getRoadMeterPoints(road, nodeById);
        if (pts.length < 2) continue;
        if (!pts.some((p) => Math.hypot(p.x, p.y) <= sr)) continue;

        const q = queuedByRoad.get(road.id) || 0;
        const color = q >= 7 ? 0xef4444 : q >= 3 ? 0xf59e0b : 0x22c55e;
        const curbPts = offsetPolyline(pts, (road.lanes * 3.0) / 2 + 0.45);
        drawPolyline(this.congestionLayer, curbPts);
        this.congestionLayer.stroke({ width: 0.75, color, cap: "round" });

        if (q > 0) {
          const mid = pts[Math.floor(pts.length * 0.72)];
          seenQueues.add(road.id);
          let lbl = this.queueTexts.get(road.id);
          if (!lbl) {
            lbl = new Text({
              text: `Q:${q}`,
              style: new TextStyle({
                fontFamily: "Inter, system-ui, sans-serif",
                fontSize: 10,
                fontWeight: "700",
                fill: color,
                stroke: { color: 0x0f172a, width: 3 },
              }),
            });
            lbl.anchor.set(0.5);
            lbl.scale.set(0.32);
            this.queueTexts.set(road.id, lbl);
            this.queueLabelsContainer.addChild(lbl);
          }
          const label = `Q:${q}`;
          if (lbl.text !== label) lbl.text = label;
          lbl.style.fill = color;
          lbl.visible = true;
          lbl.position.set(mid.x, mid.y);
        }
      }
    }

    for (const [key, t] of this.queueTexts) {
      if (!seenQueues.has(key)) t.visible = false;
    }

    // 3. Pedestrians (top-down human shapes: shoulders ~0.5 m wide + head + walking sway, no blue dots)
    this.pedestriansLayer.clear();
    if (this.simState?.pedestrians && this.pxPerMeter >= 0.45) {
      const shirtColors = [
        0xe11d48, 0x16a34a, 0xd97706, 0x7c3aed, 0x0d9488,
        0xdb2777, 0xca8a04, 0xdc2626, 0x059669, 0xea580c,
      ];
      const nowSec = performance.now() * 0.006;
      const pedScale = Math.max(1.15, Math.min(2.6, 3.2 / Math.max(0.45, this.pxPerMeter))); // recognisable people, not dots
      for (const ped of this.simState.pedestrians) {
        const { x, y } = this.latLonToMeters(ped.lat, ped.lon);
        if (Math.hypot(x, y) > sr) continue;
        let hash = 0;
        for (let i = 0; i < ped.id.length; i++) {
          hash = (hash * 31 + ped.id.charCodeAt(i)) | 0;
        }
        const idx = Math.abs(hash);
        const shirt = shirtColors[idx % shirtColors.length];
        const sway = Math.sin(nowSec + (idx % 17)) * 0.22;
        const cosS = Math.cos(sway);
        const sinS = Math.sin(sway);

        // Soft ground shadow
        this.pedestriansLayer.circle(x + 0.2 * pedScale, y + 0.22 * pedScale, 0.42 * pedScale).fill({ color: 0x141618, alpha: 0.28 });

        // Shoulders (~0.56 m wide capsule)
        const s1x = x - cosS * 0.34 * pedScale;
        const s1y = y - sinS * 0.34 * pedScale;
        const s2x = x + cosS * 0.34 * pedScale;
        const s2y = y + sinS * 0.34 * pedScale;
        this.pedestriansLayer
          .moveTo(s1x, s1y)
          .lineTo(s2x, s2y)
          .stroke({ width: 0.5 * pedScale, color: shirt, cap: "round" });
        if (ped.jaywalking) {
          this.pedestriansLayer
            .moveTo(s1x, s1y)
            .lineTo(s2x, s2y)
            .stroke({ width: 0.62 * pedScale, color: 0xf59e0b, cap: "round", alpha: 0.50 });
        }

        // Walking legs (swing opposite each other around the body centre)
        const legSwing = Math.sin(nowSec * 1.7 + (idx % 17)) * 0.30;
        this.pedestriansLayer
          .moveTo(x, y)
          .lineTo(x + (-sinS * 0.34 + cosS * legSwing) * pedScale, y + (cosS * 0.34 + sinS * legSwing) * pedScale)
          .stroke({ width: 0.2 * pedScale, color: 0x334155, cap: "round" });
        this.pedestriansLayer
          .moveTo(x, y)
          .lineTo(x + (sinS * 0.34 - cosS * legSwing) * pedScale, y + (-cosS * 0.34 - sinS * legSwing) * pedScale)
          .stroke({ width: 0.2 * pedScale, color: 0x475569, cap: "round" });

        // Head
        this.pedestriansLayer
          .circle(x, y, 0.24 * pedScale)
          .fill(0x2c221e)
          .stroke({ width: 0.14, color: 0xf5f5f4 });
      }
    }
  }

  private onTick(): void {
    const now = performance.now();
    this.fpsFrames++;
    if (now - this.fpsLastCheck >= 500) {
      const fps = Math.round((this.fpsFrames * 1000) / (now - this.fpsLastCheck));
      this.fpsFrames = 0;
      this.fpsLastCheck = now;
      this.callbacks.onFps(fps);
    }

    this.drawRain(now);
    const flashRed = Math.floor(now / 180) % 2 === 0;
    const darkness = darknessForHour(this.simState?.simHour ?? 9);
    const raining = this.simState?.activeScenarios?.includes("RAIN") ?? false;
    const headlightAlpha = Math.min(1, 0.22 + darkness * 0.78 + (raining ? 0.25 : 0));
    this.selectionRing.clear();
    this.collisionBoxesLayer.clear();
    const minW = this.pxPerMeter < 2.8 ? 4.8 / this.pxPerMeter : 0; // recognisable vehicles at junction zoom

    for (const [id, item] of this.vehicles.entries()) {
      const t = Math.min(1, (now - item.lastUpdateMs) / INTERP_MS);
      const x = item.prevX + (item.targetX - item.prevX) * t;
      const y = item.prevY + (item.targetY - item.prevY) * t;
      const heading = lerpAngle(item.prevHeading, item.targetHeading, t);
      const cos = Math.cos(heading);
      const sin = Math.sin(heading);

      const halfL = item.data.length / 2;
      const halfW = item.data.width * 0.28;
      // Exact footprint at junction zoom; only slightly enlarged at
      // corridor zoom, with centre offset by the sprite's own half length
      // so the rendered front never passes the backend front bumper
      // (the old 1.3x sprite put stopped buses visually on the zebra).
      item.sprite.width = Math.max(item.data.length, Math.min(minW, item.data.length * 1.12));
      item.sprite.height = Math.max(item.data.width, Math.min(minW * 0.45, item.data.width * 1.12));
      const cx = x - cos * (item.sprite.width / 2);
      const cy = y - sin * (item.sprite.width / 2);

      // Distinct states: broken-down = amber tint + hazard blink (below),
      // parked = desaturated/dimmed at the kerb.
      if (item.data.state === "BROKEN_DOWN") {
        item.sprite.tint = 0xfbbf24;
        item.sprite.alpha = 1;
      } else if (item.data.state === "PARKED") {
        item.sprite.tint = 0x9ca3af;
        item.sprite.alpha = 0.82;
      } else {
        item.sprite.tint = 0xffffff;
        item.sprite.alpha = 1;
      }
      item.sprite.position.set(cx, cy);
      item.sprite.rotation = heading;

      item.shadow.width = item.sprite.width * 1.04;
      item.shadow.height = item.sprite.height * 1.06;
      item.shadow.position.set(cx + 0.35, cy + 0.35);
      item.shadow.rotation = heading;

      if (this.showCollisionBoxes) {
        const hw = item.data.width / 2;
        const c1x = cx + cos * halfL - sin * (-hw);
        const c1y = cy + sin * halfL + cos * (-hw);
        const c2x = cx + cos * halfL - sin * hw;
        const c2y = cy + sin * halfL + cos * hw;
        const c3x = cx - cos * halfL - sin * hw;
        const c3y = cy - sin * halfL + cos * hw;
        const c4x = cx - cos * halfL - sin * (-hw);
        const c4y = cy - sin * halfL + cos * (-hw);
        this.collisionBoxesLayer
          .poly([c1x, c1y, c2x, c2y, c3x, c3y, c4x, c4y])
          .stroke({ width: 0.16, color: 0x38bdf8, alpha: 0.9 });
      }

      // Headlights at front bumper (x, y)
      item.hlLeft.alpha = headlightAlpha;
      item.hlRight.alpha = headlightAlpha;
      const hlLen = raining || darkness > 0.4 ? 1.7 : 1.05;
      item.hlLeft.width = hlLen;
      item.hlRight.width = hlLen;
      item.hlLeft.position.set(x - sin * (-halfW), y + cos * (-halfW));
      item.hlLeft.rotation = heading;
      item.hlRight.position.set(x - sin * halfW, y + cos * halfW);
      item.hlRight.rotation = heading;

      // Brake lights at rear bumper
      const braking = item.data.braking;
      item.blLeft.visible = braking;
      item.blRight.visible = braking;
      if (braking) {
        const rx = x - cos * item.data.length;
        const ry = y - sin * item.data.length;
        item.blLeft.position.set(rx - sin * (-halfW), ry + cos * (-halfW));
        item.blRight.position.set(rx - sin * halfW, ry + cos * halfW);
      }

      // Hazard flashers for broken-down vehicles (both sides, amber ring)
      if (item.data.state === "BROKEN_DOWN" && Math.floor(now / 380) % 2 === 0) {
        for (const lat of [-item.data.width * 0.46, item.data.width * 0.46]) {
          this.selectionRing
            .circle(x - cos * 0.3 - sin * lat, y - sin * 0.3 + cos * lat, 0.34)
            .fill(0xf59e0b);
        }
        this.selectionRing.circle(cx, cy, Math.max(item.data.length, item.data.width) * 0.66).stroke({
          width: 0.3,
          color: 0xf59e0b,
          alpha: 0.8,
        });
      }

      // Turn indicator blinker (LEFT / RIGHT)
      if ((item.data.indicator === "LEFT" || item.data.indicator === "RIGHT") && Math.floor(now / 320) % 2 === 0) {
        const indLat = item.data.indicator === "LEFT" ? -item.data.width * 0.44 : item.data.width * 0.44;
        const ix = x - cos * 0.35 - sin * indLat;
        const iy = y - sin * 0.35 + cos * indLat;
        this.selectionRing.circle(ix, iy, 0.28).fill(0xf59e0b);
      }

      if (item.flasher && this.textures) {
        item.flasher.position.set(cx + cos * (halfL * 0.25), cy + sin * (halfL * 0.25));
        item.flasher.texture = flashRed ? this.textures.flashRed : this.textures.flashBlue;
      }

      if (id === this.selectedVehicleId) {
        this.selectionRing.circle(cx, cy, Math.max(item.data.length, item.data.width) * 0.72).stroke({
          width: 0.45,
          color: 0x38bdf8,
        });
      }

      if (id === this.followingVehicleId) {
        this.camX = x;
        this.camY = y;
        this.clampCamera();
        this.updateCameraTransform();
      }
    }
  }

  private clampCamera(): void {
    this.camX = Math.max(-CORRIDOR_HALF_W, Math.min(CORRIDOR_HALF_W, this.camX));
    this.camY = Math.max(-CORRIDOR_HALF_H, Math.min(CORRIDOR_HALF_H, this.camY));
  }

  private updateCameraTransform(): void {
    const w = this.host.clientWidth || 800;
    const h = this.host.clientHeight || 600;
    this.world.scale.set(this.pxPerMeter);
    this.world.position.set(w / 2 - this.camX * this.pxPerMeter, h / 2 - this.camY * this.pxPerMeter);

    // Cull static tiles outside the viewport (with a small margin).
    const halfWm = w / 2 / this.pxPerMeter + 60;
    const halfHm = h / 2 / this.pxPerMeter + 60;
    for (const t of this.tileSprites) {
      t.sprite.visible =
        t.x1 >= this.camX - halfWm && t.x0 <= this.camX + halfWm &&
        t.y1 >= this.camY - halfHm && t.y0 <= this.camY + halfHm;
    }
    const invScale = 1 / Math.max(0.45, this.pxPerMeter);
    for (const entry of this.labelEntries) {
      entry.obj.visible = this.pxPerMeter >= entry.minZoom;
      if (entry.obj.visible) {
        entry.obj.scale.set(invScale * entry.baseScale);
      }
    }
  }

  private attachInteractions(canvas: HTMLCanvasElement): void {
    const onPointerDown = (e: PointerEvent) => {
      this.activePointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (this.activePointers.size === 2) {
        const [a, b] = [...this.activePointers.values()];
        this.pinchDistance = Math.hypot(a.x - b.x, a.y - b.y);
        this.dragMoved = true; // suppress click-select after a pinch
        this.callbacks.onStopFollow();
      }
      this.dragging = true;
      if (this.activePointers.size === 1) this.dragMoved = false;
      this.lastPointerX = e.clientX;
      this.lastPointerY = e.clientY;
    };

    const onPointerMove = (e: PointerEvent) => {
      if (!this.dragging || !this.activePointers.has(e.pointerId)) return;
      this.activePointers.set(e.pointerId, { x: e.clientX, y: e.clientY });

      if (this.activePointers.size === 2) {
        // Pinch zoom anchored at the pinch midpoint.
        const [a, b] = [...this.activePointers.values()];
        const dist = Math.hypot(a.x - b.x, a.y - b.y);
        if (this.pinchDistance > 0 && dist > 0) {
          const rect = canvas.getBoundingClientRect();
          this.zoomAtPoint((a.x + b.x) / 2 - rect.left, (a.y + b.y) / 2 - rect.top, dist / this.pinchDistance);
        }
        this.pinchDistance = dist;
        this.lastPointerX = e.clientX;
        this.lastPointerY = e.clientY;
        return;
      }

      const dx = e.clientX - this.lastPointerX;
      const dy = e.clientY - this.lastPointerY;
      if (Math.hypot(dx, dy) > 3) {
        this.dragMoved = true;
        this.callbacks.onStopFollow();
      }
      this.lastPointerX = e.clientX;
      this.lastPointerY = e.clientY;
      this.camX -= dx / this.pxPerMeter;
      this.camY -= dy / this.pxPerMeter;
      this.clampCamera();
      this.updateCameraTransform();
    };

    const endPointer = (e: PointerEvent, cancelled: boolean) => {
      const wasPinching = this.activePointers.size >= 2;
      this.activePointers.delete(e.pointerId);
      if (this.activePointers.size < 2) this.pinchDistance = 0;
      if (!this.dragging) return;
      if (this.activePointers.size > 0) {
        // One finger remains: continue dragging from it without a jump.
        const [remaining] = [...this.activePointers.values()];
        this.lastPointerX = remaining.x;
        this.lastPointerY = remaining.y;
        return;
      }
      this.dragging = false;
      if (!cancelled && !wasPinching && !this.dragMoved) {
        const rect = canvas.getBoundingClientRect();
        const sx = e.clientX - rect.left;
        const sy = e.clientY - rect.top;
        const wx = (sx - (this.host.clientWidth || 800) / 2) / this.pxPerMeter + this.camX;
        const wy = (sy - (this.host.clientHeight || 600) / 2) / this.pxPerMeter + this.camY;
        let bestId: string | null = null;
        let bestDist = 4.5;
        for (const [id, item] of this.vehicles.entries()) {
          const d = Math.hypot(item.targetX - wx, item.targetY - wy);
          if (d < bestDist) {
            bestDist = d;
            bestId = id;
          }
        }
        this.callbacks.onSelectVehicle(bestId);
      }
    };
    const onPointerUp = (e: PointerEvent) => endPointer(e, false);
    const onPointerCancel = (e: PointerEvent) => endPointer(e, true);

    const onWheel = (e: WheelEvent) => {
      e.preventDefault();
      const rect = canvas.getBoundingClientRect();
      // Cursor-anchored zoom: the world point under the cursor stays put.
      this.zoomAtPoint(e.clientX - rect.left, e.clientY - rect.top, e.deltaY < 0 ? 1.12 : 0.89);
    };

    canvas.addEventListener("pointerdown", onPointerDown);
    window.addEventListener("pointermove", onPointerMove);
    window.addEventListener("pointerup", onPointerUp);
    window.addEventListener("pointercancel", onPointerCancel);
    canvas.addEventListener("wheel", onWheel, { passive: false });

    this.detachInteractions = () => {
      canvas.removeEventListener("pointerdown", onPointerDown);
      window.removeEventListener("pointermove", onPointerMove);
      window.removeEventListener("pointerup", onPointerUp);
      window.removeEventListener("pointercancel", onPointerCancel);
      canvas.removeEventListener("wheel", onWheel);
    };
  }

  private zoomAtPoint(screenX: number, screenY: number, factor: number): void {
    const w = this.host.clientWidth || 800;
    const h = this.host.clientHeight || 600;
    const worldX = (screenX - w / 2) / this.pxPerMeter + this.camX;
    const worldY = (screenY - h / 2) / this.pxPerMeter + this.camY;
    this.pxPerMeter = Math.max(
      this.minPxPerMeter,
      Math.min(this.maxPxPerMeter, this.pxPerMeter * factor)
    );
    this.camX = worldX - (screenX - w / 2) / this.pxPerMeter;
    this.camY = worldY - (screenY - h / 2) / this.pxPerMeter;
    this.clampCamera();
    this.updateCameraTransform();
    this.callbacks.onCameraZoomChange(this.pxPerMeter);
  }

  private getConnectors(): JunctionConnector[] {
    if (!this.network) return [];
    if (this.network.connectors && this.network.connectors.length > 0) {
      return this.network.connectors;
    }
    const paths = this.network.junctionPaths || [];
    if (paths.length === 0) return [];

    const roadById = new Map(this.network.roads.map((r) => [r.id, r]));
    const interByNode = new Map(this.network.intersections.map((i) => [i.nodeId, i.id]));

    return paths.map((jp) => {
      const fromRoad = roadById.get(jp.fromRoadId);
      const toRoad = roadById.get(jp.toRoadId);
      const interId = (fromRoad && interByNode.get(fromRoad.toNodeId)) || "I1";
      let movement: JunctionConnector["movement"] = "THROUGH";
      if (jp.points.length >= 2) {
        const p0 = this.latLonToMeters(jp.points[0].lat, jp.points[0].lon);
        const p1 = this.latLonToMeters(jp.points[1].lat, jp.points[1].lon);
        const pPrev = this.latLonToMeters(jp.points[jp.points.length - 2].lat, jp.points[jp.points.length - 2].lon);
        const pN = this.latLonToMeters(jp.points[jp.points.length - 1].lat, jp.points[jp.points.length - 1].lon);
        const ang1 = Math.atan2(p1.y - p0.y, p1.x - p0.x);
        const ang2 = Math.atan2(pN.y - pPrev.y, pN.x - pPrev.x);
        let dAng = ang2 - ang1;
        while (dAng > Math.PI) dAng -= 2 * Math.PI;
        while (dAng < -Math.PI) dAng += 2 * Math.PI;
        const deg = (dAng * 180) / Math.PI;
        if (Math.abs(deg) > 135) movement = "U_TURN";
        else if (deg < -30) movement = "LEFT";
        else if (deg > 30) movement = "RIGHT";
      }
      const setback = interId === "I2" ? 24.4 : 12.0;
      return {
        id: jp.id,
        from: jp.fromRoadId,
        to: jp.toRoadId,
        intersectionId: interId,
        movement,
        fromSetbackMeters: setback,
        toSetbackMeters: setback,
        lengthMeters: jp.length,
        lanes: Math.min(fromRoad?.lanes || 2, toRoad?.lanes || 2),
        speedLimitKmh: 30,
        points: jp.points,
      };
    });
  }
}
