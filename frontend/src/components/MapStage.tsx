import { useEffect, useRef, useState } from "react";
import { SceneRenderer } from "../pixi/SceneRenderer";
import { useSimStore } from "../store/useSimStore";
import styles from "../App.module.css";

export function MapStage() {
  const hostRef = useRef<HTMLDivElement | null>(null);
  const rendererRef = useRef<SceneRenderer | null>(null);

  const network = useSimStore((s) => s.network);
  const scenes = useSimStore((s) => s.scenes);
  const activeSceneId = useSimStore((s) => s.activeSceneId);
  const geoJsonCache = useSimStore((s) => s.geoJsonCache);
  const simState = useSimStore((s) => s.simState);

  const showLanes = useSimStore((s) => s.showLanes);
  const showCongestion = useSimStore((s) => s.showCongestion);
  const showTimers = useSimStore((s) => s.showTimers);
  const showFps = useSimStore((s) => s.showFps);
  const showCollisionBoxes = useSimStore((s) => s.showCollisionBoxes);
  const fps = useSimStore((s) => s.fps);
  const sceneMetrics = useSimStore((s) => s.sceneMetrics);

  const selectedVehicleId = useSimStore((s) => s.selectedVehicleId);
  const followingVehicleId = useSimStore((s) => s.followingVehicleId);
  const demoCaption = useSimStore((s) => s.demoCaption);

  const setSelectedVehicleId = useSimStore((s) => s.setSelectedVehicleId);
  const setFollowingVehicleId = useSimStore((s) => s.setFollowingVehicleId);
  const setSceneMetrics = useSimStore((s) => s.setSceneMetrics);
  const setFps = useSimStore((s) => s.setFps);

  const [pxPerMeter, setPxPerMeter] = useState(4.5);
  const [webglError, setWebglError] = useState<string | null>(null);

  useEffect(() => {
    const el = hostRef.current;
    if (!el) return;
    const renderer = new SceneRenderer(el, {
      onSelectVehicle: setSelectedVehicleId,
      onStopFollow: () => setFollowingVehicleId(null),
      onSceneMetrics: setSceneMetrics,
      onFps: setFps,
      onCameraZoomChange: setPxPerMeter,
      onWebGLError: setWebglError,
    });
    rendererRef.current = renderer;
    void renderer.init();

    return () => {
      renderer.destroy();
      rendererRef.current = null;
    };
  }, [setFps, setFollowingVehicleId, setSceneMetrics, setSelectedVehicleId]);

  const activeScene = scenes.find((s) => s.id === activeSceneId) || scenes[0] || null;
  const activeGeoJson = geoJsonCache["corridor"] || (activeScene ? geoJsonCache[activeScene.id] || null : null);

  useEffect(() => {
    if (activeScene && rendererRef.current) {
      rendererRef.current.setSceneData(activeScene, activeGeoJson, network);
    }
  }, [activeScene, activeGeoJson, network]);

  useEffect(() => {
    rendererRef.current?.setToggles({ showLanes, showCongestion, showTimers, showCollisionBoxes });
  }, [showLanes, showCongestion, showTimers, showCollisionBoxes]);

  useEffect(() => {
    rendererRef.current?.setSelection(selectedVehicleId, followingVehicleId);
  }, [selectedVehicleId, followingVehicleId]);

  useEffect(() => {
    if (simState) {
      rendererRef.current?.updateSimState(simState);
    }
  }, [simState]);

  const selectedVehicle = selectedVehicleId
    ? simState?.vehicles.find((v) => v.id === selectedVehicleId) || null
    : null;

  const scaleMeters = [10, 25, 50, 100].find((m) => m * pxPerMeter >= 45 && m * pxPerMeter <= 110) || 25;
  const scalePx = Math.round(scaleMeters * pxPerMeter);

  return (
    <div className={styles.mapContainer}>
      <div ref={hostRef} className={styles.pixiHost} />

      {webglError && (
        <div className={styles.webglError}>
          <div>
            <strong>WebGL Renderer Unavailable</strong>
            <p style={{ marginTop: 6, fontSize: "0.78rem", color: "#cbd5e1" }}>{webglError}</p>
          </div>
        </div>
      )}

      <div className={styles.zoomControls}>
        <button type="button" className={styles.zoomBtn} onClick={() => rendererRef.current?.zoomBy(1.2)}>
          +
        </button>
        <button type="button" className={styles.zoomBtn} onClick={() => rendererRef.current?.zoomBy(0.83)}>
          −
        </button>
        <button
          type="button"
          className={styles.zoomBtn}
          style={{ fontSize: "0.65rem" }}
          onClick={() => rendererRef.current?.resetCamera()}
          title="Reset camera"
        >
          1:1
        </button>
      </div>

      <div className={styles.overviewStrip}>
        <svg width="176" height="24" viewBox="0 0 186 26" aria-label="Corridor schematic">
          <line x1="14" y1="15" x2="172" y2="15" stroke="#475569" strokeWidth="2.5" />
          <line x1="68" y1="15" x2="68" y2="5" stroke="#475569" strokeWidth="2" />
          {[
            { id: "farmgate-karwan", x: 18, w: 46 },
            { id: "karwan-bangla", x: 72, w: 42 },
            { id: "bangla-shahbag", x: 122, w: 46 },
          ].map((seg) => (
            <rect
              key={seg.id}
              x={seg.x}
              y={12.5}
              width={seg.w}
              height={5}
              rx={2}
              fill={activeSceneId === seg.id ? "#38bdf8" : "transparent"}
            />
          ))}
          {[
            { id: "panthapath-approach", cx: 68, cy: 5, r: 3 },
            { id: "farmgate", cx: 14, cy: 15, r: 4 },
            { id: "karwan-bazar", cx: 68, cy: 15, r: 4.5 },
            { id: "bangla-motor", cx: 118, cy: 15, r: 4 },
            { id: "shahbag", cx: 172, cy: 15, r: 4 },
          ].map((nd) => {
            const active = activeSceneId === nd.id;
            return (
              <circle
                key={nd.id}
                cx={nd.cx}
                cy={nd.cy}
                r={nd.r}
                fill={active ? "#38bdf8" : "#64748b"}
                stroke={active ? "#f8fafc" : "none"}
                strokeWidth={1.5}
              />
            );
          })}
        </svg>
        <span style={{ fontWeight: 700, color: "#38bdf8" }}>{activeScene?.name || "Farmgate"}</span>
        <div className={styles.miniMetrics}>
          <span>
            In scene: <strong>{sceneMetrics.vehiclesInScene}</strong>
          </span>
          <span>
            Avg: <strong>{sceneMetrics.avgSpeedKmh.toFixed(1)} km/h</strong>
          </span>
          <span>
            Queue: <strong>{sceneMetrics.junctionQueue}</strong>
          </span>
        </div>
      </div>

      {showFps && <div className={styles.fpsBadge}>{fps} FPS</div>}

      {selectedVehicle && (
        <div className={styles.vehicleCard}>
          <h3>
            <span>{selectedVehicle.id}</span>
            <button
              type="button"
              style={{ padding: "1px 5px" }}
              onClick={() => setSelectedVehicleId(null)}
            >
              x
            </button>
          </h3>
          <div className={styles.kv}>
            <span>Type</span>
            <strong>{selectedVehicle.type}</strong>
          </div>
          <div className={styles.kv}>
            <span>Speed</span>
            <strong>{selectedVehicle.speedKmh.toFixed(1)} km/h</strong>
          </div>
          <div className={styles.kv}>
            <span>Driver</span>
            <strong>{selectedVehicle.driverStyle}</strong>
          </div>
          <div className={styles.kv}>
            <span>State</span>
            <strong
              style={
                selectedVehicle.state === "BROKEN_DOWN"
                  ? { color: "#fbbf24" }
                  : selectedVehicle.state === "PARKED"
                    ? { color: "#94a3b8" }
                    : undefined
              }
            >
              {selectedVehicle.state === "BROKEN_DOWN"
                ? "⚠ BROKEN DOWN (hazards on)"
                : selectedVehicle.state === "PARKED"
                  ? "PARKED"
                  : selectedVehicle.state}
            </strong>
          </div>
          {selectedVehicle.indicator && selectedVehicle.indicator !== "NONE" && (
            <div className={styles.kv}>
              <span>Indicator</span>
              <strong>{selectedVehicle.indicator}</strong>
            </div>
          )}
          <div className={styles.kv}>
            <span>Road</span>
            <strong>{selectedVehicle.roadId}</strong>
          </div>
          <div className={styles.kv}>
            <span>Wait</span>
            <strong>{selectedVehicle.waitSeconds.toFixed(1)} s</strong>
          </div>
          <button
            type="button"
            style={{ width: "100%", marginTop: 6 }}
            onClick={() =>
              setFollowingVehicleId(
                followingVehicleId === selectedVehicle.id ? null : selectedVehicle.id
              )
            }
          >
            {followingVehicleId === selectedVehicle.id ? "Unfollow" : "Follow"}
          </button>
        </div>
      )}

      <div className={styles.legendBox}>
        <div className={styles.legendGrid}>
          <div className={styles.legendItem}>
            <span style={{ width: 13, height: 6, background: "#991b1b", display: "inline-block" }} />
            Bus
          </div>
          <div className={styles.legendItem}>
            <span style={{ width: 10, height: 5, background: "#4b5563", display: "inline-block" }} />
            Car
          </div>
          <div className={styles.legendItem}>
            <span style={{ width: 8, height: 5, background: "#2f6f4e", display: "inline-block" }} />
            CNG
          </div>
          <div className={styles.legendItem}>
            <span style={{ width: 7, height: 5, background: "#b45309", display: "inline-block" }} />
            Rickshaw
          </div>
          <div className={styles.legendItem}>
            <span style={{ width: 6, height: 3, background: "#334155", display: "inline-block" }} />
            Moto
          </div>
          <div className={styles.legendItem}>
            <span style={{ width: 11, height: 5, background: "#f8fafc", border: "1px solid #dc2626", display: "inline-block" }} />
            Ambulance
          </div>
        </div>
        <div style={{ display: "flex", alignItems: "center", gap: 6, marginBottom: 4, color: "#cbd5e1" }}>
          <span style={{ width: 7, height: 7, borderRadius: "50%", background: "#22c55e", display: "inline-block" }} />
          Signal heads face their approach; timers show real backend seconds when available
        </div>
        <div style={{ marginBottom: 7, color: "#94a3b8", lineHeight: 1.4 }}>
          Buildings are pseudo-3D extrusions: heights from OSM building:levels where tagged,
          otherwise an estimated 3–7 levels (visual only). Scenario overlays (rain, flooding,
          barriers, stalls, bus stops) are schematic markers for the active scenario, not
          surveyed locations. Pedestrian figures are indicative.
          {simState?.activeScenarios?.length
            ? ` Active: ${simState.activeScenarios.join(", ")}.`
            : ""}
        </div>
        <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between" }}>
          <div style={{ display: "flex", alignItems: "center", gap: 6 }}>
            <div style={{ width: scalePx, height: 2, background: "#f8fafc", borderLeft: "2px solid #f8fafc", borderRight: "2px solid #f8fafc" }} />
            <span>{scaleMeters} m</span>
          </div>
          <span style={{ fontWeight: 700 }}>N ↑</span>
        </div>
      </div>

      {demoCaption && <div className={styles.demoBanner}>{demoCaption}</div>}

      <div className={styles.attribution}>&copy; OpenStreetMap contributors (ODbL)</div>
    </div>
  );
}
