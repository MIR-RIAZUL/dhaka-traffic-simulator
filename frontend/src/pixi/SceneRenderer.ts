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

const INTERP_MS = 45;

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

export class SceneRenderer {
  private app: Application | null = null;
  private host: HTMLElement;
  private callbacks: SceneRendererCallbacks;
  private destroyed = false;

  private world = new Container();
  private staticBaseLayer = new Container();
  private dynamicLayer = new Container();
  private congestionLayer = new Graphics();
  private queueLabelsContainer = new Container();
  private signalsLayer = new Graphics();
  private pedestriansLayer = new Graphics();
  private signalTimersContainer = new Container();
  private vehiclesContainer = new Container();
  private effectsLayer = new Container();
  private selectionRing = new Graphics();

  private textures: VehicleTextureBank | null = null;

  private scene: SceneDef | null = null;
  private geoJson: SceneGeoJson | null = null;
  private network: RoadNetwork | null = null;
  private simState: SimulationSnapshot | null = null;

  private showLanes = true;
  private showCongestion = false;
  private showTimers = false;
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
        resolution: Math.max(2, window.devicePixelRatio || 1),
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
      this.dynamicLayer.addChild(
        this.congestionLayer,
        this.queueLabelsContainer,
        this.signalsLayer,
        this.pedestriansLayer,
        this.signalTimersContainer,
        this.vehiclesContainer
      );
      this.world.addChild(this.dynamicLayer);
      this.effectsLayer.addChild(this.selectionRing);
      this.world.addChild(this.effectsLayer);
      app.stage.addChild(this.world);

      this.attachInteractions(app.canvas);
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
    if (this.app) {
      this.app.destroy(true, { children: true });
      this.app = null;
    }
  }

  setSceneData(scene: SceneDef, geoJson: SceneGeoJson | null, network: RoadNetwork | null): void {
    const sceneChanged = this.scene?.id !== scene.id;
    this.scene = scene;
    this.geoJson = geoJson;
    this.network = network;

    if (sceneChanged) {
      this.camX = 0;
      this.camY = 0;
      this.minPxPerMeter = scene.type === "junction" ? 2.6 : 1.9;
      this.maxPxPerMeter = 8.5;
      this.pxPerMeter = scene.zoom >= 20 ? 4.8 : 3.2;
      this.followingVehicleId = null;
      this.clearVehicles();
      this.callbacks.onCameraZoomChange(this.pxPerMeter);
    }

    this.rebuildStaticBase();
    this.updateCameraTransform();
  }

  setToggles(opts: { showLanes: boolean; showCongestion: boolean; showTimers: boolean }): void {
    const lanesChanged = this.showLanes !== opts.showLanes;
    this.showLanes = opts.showLanes;
    this.showCongestion = opts.showCongestion;
    this.showTimers = opts.showTimers;
    if (lanesChanged) {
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
    this.camX = 0;
    this.camY = 0;
    this.pxPerMeter = this.scene && this.scene.zoom >= 20 ? 4.8 : 3.2;
    this.followingVehicleId = null;
    this.updateCameraTransform();
    this.callbacks.onCameraZoomChange(this.pxPerMeter);
  }

  updateSimState(state: SimulationSnapshot): void {
    this.simState = state;
    if (!this.app || !this.textures || !this.scene) return;

    const now = performance.now();
    const seen = new Set<string>();
    const maxR = (this.scene.radiusMeters || 240) + 25;

    let inSceneCount = 0;
    let speedSum = 0;

    for (const v of state.vehicles) {
      const { x, y } = this.latLonToMeters(v.lat, v.lon);
      if (Math.hypot(x, y) > maxR) continue;

      inSceneCount++;
      speedSum += v.speedKmh;
      seen.add(v.id);

      const existing = this.vehicles.get(v.id);
      if (existing) {
        const t = Math.min(1, (now - existing.lastUpdateMs) / INTERP_MS);
        existing.prevX = existing.prevX + (existing.targetX - existing.prevX) * t;
        existing.prevY = existing.prevY + (existing.targetY - existing.prevY) * t;
        existing.prevHeading = lerpAngle(existing.prevHeading, existing.targetHeading, t);
        existing.targetX = x;
        existing.targetY = y;
        existing.targetHeading = v.heading;
        existing.data = v;
        existing.lastUpdateMs = now;
      } else {
        const sprite = new Sprite(pickVehicleTexture(this.textures, v.type, v.id));
        sprite.anchor.set(0.5);
        sprite.width = Math.max(1.2, v.length);
        sprite.height = Math.max(0.7, v.width);

        const shadow = new Sprite(this.textures.shadow);
        shadow.anchor.set(0.5);
        shadow.width = sprite.width * 1.1;
        shadow.height = sprite.height * 1.15;

        const hlLeft = new Sprite(this.textures.headlight);
        const hlRight = new Sprite(this.textures.headlight);
        hlLeft.anchor.set(0.15, 0.5);
        hlRight.anchor.set(0.15, 0.5);
        hlLeft.width = 1.8;
        hlLeft.height = 0.9;
        hlRight.width = 1.8;
        hlRight.height = 0.9;

        const blLeft = new Sprite(this.textures.brakelight);
        const blRight = new Sprite(this.textures.brakelight);
        blLeft.anchor.set(0.5);
        blRight.anchor.set(0.5);
        blLeft.width = 1.0;
        blLeft.height = 0.9;
        blRight.width = 1.0;
        blRight.height = 0.9;

        this.vehiclesContainer.addChild(sprite);
        this.effectsLayer.addChild(shadow, hlLeft, hlRight, blLeft, blRight);

        let flasher: Sprite | undefined;
        if (v.type === "AMBULANCE") {
          flasher = new Sprite(this.textures.flashRed);
          flasher.anchor.set(0.5);
          flasher.width = 2.6;
          flasher.height = 2.6;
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
      I_KARWAN_BAZAR: "Karwan Bazar",
      I_BANGLA_MOTOR: "Bangla Motor",
      I_SHAHBAG: "Shahbag",
    };
    const qVal =
      qMap[this.scene.junctionId] ??
      qMap[jNameMap[this.scene.junctionId]] ??
      qMap[this.scene.name] ??
      0;

    this.callbacks.onSceneMetrics({
      vehiclesInScene: inSceneCount,
      avgSpeedKmh: inSceneCount > 0 ? speedSum / inSceneCount : 0,
      junctionQueue: qVal,
    });

    this.redrawSignalsAndCongestion();
  }

  private clearVehicles(): void {
    for (const item of this.vehicles.values()) {
      item.sprite.destroy();
      item.shadow.destroy();
      item.hlLeft.destroy();
      item.hlRight.destroy();
      item.blLeft.destroy();
      item.blRight.destroy();
      item.flasher?.destroy();
    }
    this.vehicles.clear();
  }

  private latLonToMeters(lat: number, lon: number): { x: number; y: number } {
    if (!this.scene) return { x: 0, y: 0 };
    const x = (lon - this.scene.centerLon) * 111320 * Math.cos((this.scene.centerLat * Math.PI) / 180);
    const y = -(lat - this.scene.centerLat) * 111320;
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

    const rTotal = (this.scene.radiusMeters || 240) + (this.scene.borderMeters || 70) + 40;
    const texSize = 2048;
    const pxPerM = texSize / (rTotal * 2);

    const off = document.createElement("canvas");
    off.width = texSize;
    off.height = texSize;
    const ctx = off.getContext("2d")!;
    ctx.translate(texSize / 2, texSize / 2);
    ctx.scale(pxPerM, pxPerM);

    // 1. Light grey ground
    ctx.fillStyle = "#e4e6e8";
    ctx.fillRect(-rTotal, -rTotal, rTotal * 2, rTotal * 2);

    // 2. Offline OSM Vector Features (parks, water, buildings, footways, other roads)
    if (this.geoJson?.features) {
      const traceGeo = (coords: Array<[number, number]>, dx = 0, dy = 0) => {
        ctx.beginPath();
        coords.forEach((c, i) => {
          const p = this.latLonToMeters(c[1], c[0]);
          if (i === 0) ctx.moveTo(p.x + dx, p.y + dy);
          else ctx.lineTo(p.x + dx, p.y + dy);
        });
      };

      // Parks
      ctx.fillStyle = "#cfe1cf";
      ctx.strokeStyle = "#b4ccb4";
      ctx.lineWidth = 0.6;
      for (const f of this.geoJson.features) {
        if (f.properties.category === "park" && f.geometry.type === "Polygon") {
          traceGeo(f.geometry.coordinates[0]);
          ctx.closePath();
          ctx.fill();
          ctx.stroke();
        }
      }

      // Water
      ctx.fillStyle = "#bfd6e8";
      ctx.strokeStyle = "#9abdd8";
      ctx.lineCap = "round";
      for (const f of this.geoJson.features) {
        if (f.properties.category !== "water") continue;
        if (f.geometry.type === "Polygon") {
          ctx.lineWidth = 0.8;
          traceGeo(f.geometry.coordinates[0]);
          ctx.closePath();
          ctx.fill();
          ctx.stroke();
        } else {
          ctx.lineWidth = 2.5;
          ctx.strokeStyle = "#bfd6e8";
          traceGeo(f.geometry.coordinates);
          ctx.stroke();
        }
      }

      // Building drop shadows
      ctx.fillStyle = "rgba(15, 23, 42, 0.14)";
      for (const f of this.geoJson.features) {
        if (f.properties.category === "building" && f.geometry.type === "Polygon") {
          traceGeo(f.geometry.coordinates[0], 1.4, 1.4);
          ctx.closePath();
          ctx.fill();
        }
      }

      // Buildings
      ctx.fillStyle = "#d5d1c8";
      ctx.strokeStyle = "#beb9ae";
      ctx.lineWidth = 0.5;
      for (const f of this.geoJson.features) {
        if (f.properties.category === "building" && f.geometry.type === "Polygon") {
          traceGeo(f.geometry.coordinates[0]);
          ctx.closePath();
          ctx.fill();
          ctx.stroke();
        }
      }

      // Footways
      ctx.strokeStyle = "#cbd5e1";
      ctx.lineWidth = 1.5;
      ctx.lineCap = "round";
      for (const f of this.geoJson.features) {
        if (f.properties.category === "footway" && f.geometry.type === "LineString") {
          traceGeo(f.geometry.coordinates);
          ctx.stroke();
        }
      }

      // Other roads (plain asphalt, no markings)
      ctx.strokeStyle = "#9ca3af";
      ctx.lineCap = "round";
      ctx.lineJoin = "round";
      for (const f of this.geoJson.features) {
        if (f.properties.category === "other_road" && f.geometry.type === "LineString") {
          const lanes = Math.max(1, Math.min(4, parseInt(f.properties.lanes || "2", 10) || 2));
          ctx.lineWidth = lanes * 2.6;
          traceGeo(f.geometry.coordinates);
          ctx.stroke();
        }
      }
    }

    // 3. Simulated Roads (sidewalks, curbs, textured asphalt, lane dividers, zebra, stop lines)
    if (this.network) {
      const nodeById = new Map(this.network.nodes.map((n) => [n.id, n]));
      const roadById = new Map(this.network.roads.map((r) => [r.id, r]));
      const laneW = 3.0;
      const shoulder = 0.55;
      const sidewalk = 2.0;

      const visibleRoads = this.network.roads.filter((r) => {
        const pts = this.getRoadMeterPoints(r, nodeById);
        return pts.some((p) => Math.hypot(p.x, p.y) <= rTotal + 80);
      });

      const tracePts = (pts: Array<{ x: number; y: number }>) => {
        if (pts.length < 2) return;
        ctx.beginPath();
        ctx.moveTo(pts[0].x, pts[0].y);
        for (let i = 1; i < pts.length; i++) ctx.lineTo(pts[i].x, pts[i].y);
      };

      // Sidewalks & curbs
      ctx.lineCap = "round";
      ctx.lineJoin = "round";
      for (const road of visibleRoads) {
        const pts = this.getRoadMeterPoints(road, nodeById);
        if (pts.length < 2) continue;
        const w = road.lanes * laneW + shoulder * 2;
        ctx.strokeStyle = "#cbd5e1";
        ctx.lineWidth = w + sidewalk * 2;
        tracePts(pts);
        ctx.stroke();

        ctx.strokeStyle = "#64748b";
        ctx.lineWidth = w + 1.0;
        tracePts(pts);
        ctx.stroke();
      }

      // Asphalt with subtle noise pattern
      const noiseCanvas = document.createElement("canvas");
      noiseCanvas.width = 32;
      noiseCanvas.height = 32;
      const nctx = noiseCanvas.getContext("2d")!;
      nctx.fillStyle = "#374151";
      nctx.fillRect(0, 0, 32, 32);
      for (let i = 0; i < 140; i++) {
        nctx.fillStyle = i % 2 === 0 ? "rgba(255,255,255,0.035)" : "rgba(0,0,0,0.065)";
        nctx.fillRect((i * 11) % 32, (i * 19) % 32, 1, 1);
      }
      const asphaltPat = ctx.createPattern(noiseCanvas, "repeat");

      for (const road of visibleRoads) {
        const pts = this.getRoadMeterPoints(road, nodeById);
        if (pts.length < 2) continue;
        ctx.strokeStyle = asphaltPat || "#374151";
        ctx.lineWidth = road.lanes * laneW + shoulder * 2;
        tracePts(pts);
        ctx.stroke();
      }

      // Lane markings
      if (this.showLanes) {
        ctx.lineCap = "butt";
        ctx.lineJoin = "round";
        for (const road of visibleRoads) {
          const pts = this.getRoadMeterPoints(road, nodeById);
          if (pts.length < 2) continue;
          const innerW = road.lanes * laneW;
          ctx.strokeStyle = road.assumed ? "rgba(245, 158, 11, 0.78)" : "rgba(248, 250, 252, 0.74)";
          ctx.lineWidth = 0.22;
          ctx.setLineDash(road.assumed ? [2.5, 2.0] : []);
          tracePts(offsetPolyline(pts, -innerW / 2));
          ctx.stroke();
          tracePts(offsetPolyline(pts, innerW / 2));
          ctx.stroke();

          if (road.id.includes("_MAIN_") || road.id.includes("_CROSS_")) {
            ctx.strokeStyle = "rgba(251, 191, 36, 0.78)";
            ctx.lineWidth = 0.26;
            ctx.setLineDash([]);
            tracePts(offsetPolyline(pts, -innerW / 2 - shoulder * 0.5));
            ctx.stroke();
          }

          if (road.lanes > 1) {
            ctx.strokeStyle = "rgba(248, 250, 252, 0.72)";
            ctx.lineWidth = 0.2;
            ctx.setLineDash([3.0, 4.5]);
            for (let l = 1; l < road.lanes; l++) {
              const shift = (l - road.lanes / 2) * laneW;
              tracePts(offsetPolyline(pts, shift));
              ctx.stroke();
            }
          }
        }
        ctx.setLineDash([]);
      }

      // Intersections: Karwan Bazar roundabout, stop lines, zebra crossings
      for (const inter of this.network.intersections) {
        const node = nodeById.get(inter.nodeId);
        if (!node) continue;
        const cp = this.latLonToMeters(node.lat, node.lon);
        if (Math.hypot(cp.x, cp.y) > rTotal) continue;

        if (inter.id === "I_KARWAN_BAZAR") {
          ctx.fillStyle = "#64748b";
          ctx.beginPath();
          ctx.arc(cp.x, cp.y, 15.2, 0, Math.PI * 2);
          ctx.fill();
          ctx.fillStyle = "#9db89d";
          ctx.beginPath();
          ctx.arc(cp.x, cp.y, 14.0, 0, Math.PI * 2);
          ctx.fill();
          ctx.fillStyle = "#93c5fd";
          ctx.beginPath();
          ctx.arc(cp.x, cp.y, 5.8, 0, Math.PI * 2);
          ctx.fill();
        }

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
          const nx = -uy;
          const ny = ux;
          const stopDist = Math.min(segLen * 0.45, 12.0);
          const sx = pEnd.x - ux * stopDist;
          const sy = pEnd.y - uy * stopDist;
          const rw = road.lanes * laneW;

          ctx.strokeStyle = "rgba(248, 250, 252, 0.92)";
          ctx.lineWidth = 0.5;
          ctx.beginPath();
          ctx.moveTo(sx - nx * (rw / 2), sy - ny * (rw / 2));
          ctx.lineTo(sx + nx * (rw / 2), sy + ny * (rw / 2));
          ctx.stroke();

          ctx.strokeStyle = "rgba(248, 250, 252, 0.72)";
          ctx.lineWidth = 0.65;
          for (let y = -rw / 2 + 0.4; y < rw / 2 - 0.4; y += 1.25) {
            const z0x = sx + ux * 1.1 + nx * y;
            const z0y = sy + uy * 1.1 + ny * y;
            ctx.beginPath();
            ctx.moveTo(z0x, z0y);
            ctx.lineTo(z0x + ux * 3.4, z0y + uy * 3.4);
            ctx.stroke();
          }
        }
      }
    }

    // 4. Elevated Metro Viaduct & Flyovers (decoration only, drawn above ground roads)
    if (this.geoJson?.features) {
      const traceElev = (coords: Array<[number, number]>, dx = 0, dy = 0) => {
        ctx.beginPath();
        coords.forEach((c, i) => {
          const p = this.latLonToMeters(c[1], c[0]);
          if (i === 0) ctx.moveTo(p.x + dx, p.y + dy);
          else ctx.lineTo(p.x + dx, p.y + dy);
        });
      };

      ctx.lineCap = "butt";
      ctx.lineJoin = "round";
      for (const f of this.geoJson.features) {
        if (f.geometry.type !== "LineString") continue;
        const cat = f.properties.category;
        if (cat === "bridge_flyover") {
          ctx.strokeStyle = "rgba(15, 23, 42, 0.24)";
          ctx.lineWidth = 8.5;
          traceElev(f.geometry.coordinates, 2.2, 2.6);
          ctx.stroke();

          ctx.strokeStyle = "rgba(100, 116, 139, 0.78)";
          ctx.lineWidth = 7.5;
          traceElev(f.geometry.coordinates);
          ctx.stroke();
        } else if (cat === "railway_metro") {
          ctx.strokeStyle = "rgba(15, 23, 42, 0.26)";
          ctx.lineWidth = 10.5;
          traceElev(f.geometry.coordinates, 2.2, 2.6);
          ctx.stroke();

          ctx.strokeStyle = "rgba(148, 163, 184, 0.82)";
          ctx.lineWidth = 9.0;
          traceElev(f.geometry.coordinates);
          ctx.stroke();

          ctx.strokeStyle = "rgba(71, 85, 105, 0.85)";
          ctx.lineWidth = 1.4;
          ctx.setLineDash([1.4, 1.4]);
          traceElev(f.geometry.coordinates);
          ctx.stroke();
          ctx.setLineDash([]);
        }
      }
    }

    // 5. Scene Border Fade Mask
    const sr = this.scene.radiusMeters || 240;
    ctx.fillStyle = "rgba(15, 23, 42, 0.45)";
    ctx.beginPath();
    ctx.rect(-rTotal, -rTotal, rTotal * 2, rTotal * 2);
    ctx.rect(-sr, -sr, sr * 2, sr * 2);
    ctx.fill("evenodd");
    ctx.strokeStyle = "rgba(148, 163, 184, 0.55)";
    ctx.lineWidth = 1.0;
    ctx.strokeRect(-sr, -sr, sr * 2, sr * 2);

    const baseSprite = new Sprite(Texture.from(off));
    baseSprite.anchor.set(0.5);
    baseSprite.width = rTotal * 2;
    baseSprite.height = rTotal * 2;
    this.staticBaseLayer.addChild(baseSprite);

    // 6. Crisp WebGL Junction Labels
    if (this.network) {
      const nodeById = new Map(this.network.nodes.map((n) => [n.id, n]));
      for (const inter of this.network.intersections) {
        const node = nodeById.get(inter.nodeId);
        if (!node) continue;
        const cp = this.latLonToMeters(node.lat, node.lon);
        if (Math.hypot(cp.x, cp.y) > sr) continue;
        const txt = new Text({
          text: inter.name || inter.id,
          style: new TextStyle({
            fontFamily: "Inter, system-ui, sans-serif",
            fontSize: 13,
            fontWeight: "600",
            fill: 0xf8fafc,
            stroke: { color: 0x0f172a, width: 3.5 },
          }),
        });
        txt.scale.set(0.32);
        txt.position.set(cp.x + 6, cp.y - 8);
        this.staticBaseLayer.addChild(txt);
      }
    }
  }

  private redrawSignalsAndCongestion(): void {
    if (!this.network || !this.scene) return;
    const nodeById = new Map(this.network.nodes.map((n) => [n.id, n]));
    const roadById = new Map(this.network.roads.map((r) => [r.id, r]));
    const sr = (this.scene.radiusMeters || 240) + 40;

    // 1. Signals
    this.signalsLayer.clear();
    this.signalTimersContainer.removeChildren().forEach((c) => c.destroy());

    const signalMap = new Map<string, Record<string, SignalPhase>>();
    if (this.simState?.signals) {
      for (const s of this.simState.signals) {
        signalMap.set(s.intersectionId, s.approachPhases);
      }
    }

    for (const inter of this.network.intersections) {
      const node = nodeById.get(inter.nodeId);
      if (!node) continue;
      const cp = this.latLonToMeters(node.lat, node.lon);
      if (Math.hypot(cp.x, cp.y) > sr) continue;

      const phases = signalMap.get(inter.id) || {};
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
        const nx = -uy;
        const ny = ux;
        const stopDist = Math.min(segLen * 0.45, 12.0);
        const sx = pEnd.x - ux * stopDist;
        const sy = pEnd.y - uy * stopDist;
        const rw = road.lanes * 3.0;
        const hx = sx + nx * (rw / 2 + 2.2);
        const hy = sy + ny * (rw / 2 + 2.2);

        const phase = phases[roadId] || "RED";

        // Pole + 3-light housing
        this.signalsLayer.moveTo(hx, hy + 1.5).lineTo(hx, hy - 3.2).stroke({ width: 0.55, color: 0x1e293b });
        this.signalsLayer
          .roundRect(hx - 1.05, hy - 6.8, 2.1, 4.6, 0.5)
          .fill(0x0f172a)
          .stroke({ width: 0.25, color: 0x475569 });

        const bulbs: Array<{ k: SignalPhase; cy: number; on: number; off: number }> = [
          { k: "RED", cy: hy - 5.8, on: 0xef4444, off: 0x450a0a },
          { k: "YELLOW", cy: hy - 4.5, on: 0xfacc15, off: 0x422006 },
          { k: "GREEN", cy: hy - 3.2, on: 0x22c55e, off: 0x052e16 },
        ];
        for (const b of bulbs) {
          const active = phase === b.k;
          if (active) {
            this.signalsLayer.circle(hx, b.cy, 1.15).fill({ color: b.on, alpha: 0.35 });
          }
          this.signalsLayer.circle(hx, b.cy, 0.55).fill(active ? b.on : b.off);
        }

        if (this.showTimers) {
          const c = phase === "GREEN" ? 0x22c55e : phase === "YELLOW" ? 0xfacc15 : 0xef4444;
          const t = new Text({
            text: phase[0],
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
          t.position.set(hx, hy - 7.3);
          this.signalTimersContainer.addChild(t);
        }
      }
    }

    // 2. Curb Congestion Strip + Queue Labels (off by default)
    this.congestionLayer.clear();
    this.queueLabelsContainer.removeChildren().forEach((c) => c.destroy());
    if (!this.showCongestion) return;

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
        const lbl = new Text({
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
        lbl.position.set(mid.x, mid.y);
        this.queueLabelsContainer.addChild(lbl);
      }
    }

    // 3. Pedestrians (small crisp figures: cyan/white at zebra, amber if jaywalking)
    this.pedestriansLayer.clear();
    if (this.simState?.pedestrians) {
      for (const ped of this.simState.pedestrians) {
        const { x, y } = this.latLonToMeters(ped.lat, ped.lon);
        if (Math.hypot(x, y) > sr) continue;
        this.pedestriansLayer.circle(x + 0.15, y + 0.15, 0.55).fill({ color: 0x0f172a, alpha: 0.35 });
        this.pedestriansLayer
          .circle(x, y, 0.52)
          .fill(ped.jaywalking ? 0xf59e0b : 0x38bdf8)
          .stroke({ width: 0.18, color: 0xf8fafc });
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

    const flashRed = Math.floor(now / 180) % 2 === 0;
    this.selectionRing.clear();

    for (const [id, item] of this.vehicles.entries()) {
      const t = Math.min(1, (now - item.lastUpdateMs) / INTERP_MS);
      const x = item.prevX + (item.targetX - item.prevX) * t;
      const y = item.prevY + (item.targetY - item.prevY) * t;
      const heading = lerpAngle(item.prevHeading, item.targetHeading, t);
      const cos = Math.cos(heading);
      const sin = Math.sin(heading);

      item.sprite.position.set(x, y);
      item.sprite.rotation = heading;

      item.shadow.position.set(x + 0.35, y + 0.35);
      item.shadow.rotation = heading;

      const halfL = item.data.length / 2;
      const halfW = item.data.width * 0.28;

      // Headlights
      item.hlLeft.position.set(x + cos * halfL - sin * (-halfW), y + sin * halfL + cos * (-halfW));
      item.hlLeft.rotation = heading;
      item.hlRight.position.set(x + cos * halfL - sin * halfW, y + sin * halfL + cos * halfW);
      item.hlRight.rotation = heading;

      // Brake lights
      const braking = item.data.braking;
      item.blLeft.visible = braking;
      item.blRight.visible = braking;
      if (braking) {
        item.blLeft.position.set(x - cos * halfL - sin * (-halfW), y - sin * halfL + cos * (-halfW));
        item.blRight.position.set(x - cos * halfL - sin * halfW, y - sin * halfL + cos * halfW);
      }

      if (item.flasher && this.textures) {
        item.flasher.position.set(x + cos * (halfL * 0.25), y + sin * (halfL * 0.25));
        item.flasher.texture = flashRed ? this.textures.flashRed : this.textures.flashBlue;
      }

      if (id === this.selectedVehicleId) {
        this.selectionRing.circle(x, y, Math.max(item.data.length, item.data.width) * 0.72).stroke({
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
    if (!this.scene) return;
    const maxPan = (this.scene.radiusMeters || 240) * 0.85;
    this.camX = Math.max(-maxPan, Math.min(maxPan, this.camX));
    this.camY = Math.max(-maxPan, Math.min(maxPan, this.camY));
  }

  private updateCameraTransform(): void {
    const w = this.host.clientWidth || 800;
    const h = this.host.clientHeight || 600;
    this.world.scale.set(this.pxPerMeter);
    this.world.position.set(w / 2 - this.camX * this.pxPerMeter, h / 2 - this.camY * this.pxPerMeter);
  }

  private attachInteractions(canvas: HTMLCanvasElement): void {
    canvas.addEventListener("pointerdown", (e) => {
      this.dragging = true;
      this.dragMoved = false;
      this.lastPointerX = e.clientX;
      this.lastPointerY = e.clientY;
    });

    window.addEventListener("pointermove", (e) => {
      if (!this.dragging) return;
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
    });

    window.addEventListener("pointerup", (e) => {
      if (!this.dragging) return;
      this.dragging = false;
      if (!this.dragMoved) {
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
    });

    canvas.addEventListener(
      "wheel",
      (e) => {
        e.preventDefault();
        this.zoomBy(e.deltaY < 0 ? 1.12 : 0.89);
      },
      { passive: false }
    );
  }
}
