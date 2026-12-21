import { useEffect, useRef, useState } from "react";
import { api, apiErrorMessage } from "../api/client";
import { useSimStore } from "../store/useSimStore";
import type { DayType } from "../types/sim";
import styles from "../App.module.css";

export function SceneToolbar() {
  const scenes = useSimStore((s) => s.scenes);
  const activeSceneId = useSimStore((s) => s.activeSceneId);
  const setActiveSceneId = useSimStore((s) => s.setActiveSceneId);
  const geoJsonCache = useSimStore((s) => s.geoJsonCache);
  const cacheGeoJson = useSimStore((s) => s.cacheGeoJson);
  const simState = useSimStore((s) => s.simState);
  const setSimState = useSimStore((s) => s.setSimState);

  const showLanes = useSimStore((s) => s.showLanes);
  const showCongestion = useSimStore((s) => s.showCongestion);
  const showTimers = useSimStore((s) => s.showTimers);
  const showFps = useSimStore((s) => s.showFps);
  const showCollisionBoxes = useSimStore((s) => s.showCollisionBoxes);
  const setShowLanes = useSimStore((s) => s.setShowLanes);
  const setShowCongestion = useSimStore((s) => s.setShowCongestion);
  const setShowTimers = useSimStore((s) => s.setShowTimers);
  const setShowFps = useSimStore((s) => s.setShowFps);
  const setShowCollisionBoxes = useSimStore((s) => s.setShowCollisionBoxes);

  const [dayType, setDayType] = useState<DayType>("WEEKDAY");
  const [clockVal, setClockVal] = useState("09:00");
  const [chaos, setChaos] = useState(60);
  const pushToast = useSimStore((s) => s.pushToast);
  const chaosTimerRef = useRef<number | null>(null);
  const chaosPendingRef = useRef(false);

  // Reflect backend chaos level, but never fight the user mid-drag.
  useEffect(() => {
    if (simState?.chaosLevel !== undefined && !chaosPendingRef.current) {
      setChaos(simState.chaosLevel);
    }
  }, [simState?.chaosLevel]);

  useEffect(
    () => () => {
      if (chaosTimerRef.current !== null) window.clearTimeout(chaosTimerRef.current);
    },
    []
  );

  const fail = (what: string) => (err: unknown) =>
    pushToast("error", `${what} failed: ${apiErrorMessage(err)}`);

  const selectScene = (id: string) => {
    setActiveSceneId(id);
    if (!geoJsonCache["corridor"] && !geoJsonCache[id]) {
      api.getSceneGeoJson("corridor").then((gj) => cacheGeoJson("corridor", gj)).catch(fail("Map geometry load"));
    }
  };

  const applyClock = () => {
    const [hStr, mStr] = clockVal.split(":");
    const hour = parseInt(hStr || "9", 10);
    const minute = parseInt(mStr || "0", 10);
    api.setClock(dayType, hour, minute).then(setSimState).catch(fail("Clock change"));
  };

  return (
    <div className={styles.toolbar}>
      <div className={styles.toolbarGroup}>
        <span className={styles.toolbarLabel}>Scenes:</span>
        {scenes.map((sc) => (
          <button
            key={sc.id}
            type="button"
            className={activeSceneId === sc.id ? styles.btnActive : ""}
            onClick={() => selectScene(sc.id)}
            title={sc.reason}
          >
            {sc.name}
          </button>
        ))}
      </div>

      <div className={styles.toolbarGroup}>
        <span className={styles.toolbarLabel}>Clock:</span>
        <select
          aria-label="Day Type"
          value={dayType}
          onChange={(e) => setDayType(e.target.value as DayType)}
        >
          <option value="WEEKDAY">Weekday</option>
          <option value="FRIDAY">Friday</option>
          <option value="WEEKEND">Weekend</option>
        </select>
        <input
          type="time"
          aria-label="Time of Day"
          value={clockVal}
          onChange={(e) => setClockVal(e.target.value)}
        />
        <button type="button" onClick={applyClock}>
          Set
        </button>
        <span className={styles.badgeMuted}>
          {simState?.dayType || "WEEKDAY"} {simState?.simClock || "09:00"}
        </span>

        <span className={styles.toolbarLabel} style={{ marginLeft: 4 }}>
          Chaos:
        </span>
        <input
          type="range"
          min={0}
          max={100}
          value={chaos}
          style={{ width: 68, padding: 0 }}
          onChange={(e) => {
            const val = parseInt(e.target.value, 10);
            setChaos(val); // immediate local feedback
            chaosPendingRef.current = true;
            if (chaosTimerRef.current !== null) window.clearTimeout(chaosTimerRef.current);
            // Debounce: one POST after the slider settles (~250 ms).
            chaosTimerRef.current = window.setTimeout(() => {
              api
                .setChaos(val)
                .then(setSimState)
                .catch((err) => {
                  fail("Chaos level change")(err);
                  const backendLevel = useSimStore.getState().simState?.chaosLevel;
                  if (backendLevel !== undefined) setChaos(backendLevel);
                })
                .finally(() => {
                  chaosPendingRef.current = false;
                });
            }, 250);
          }}
        />
        <span style={{ fontSize: "0.73rem", color: "#fbbf24", width: 22 }}>{chaos}</span>

        <label className={styles.toggleLabel}>
          <input
            type="checkbox"
            checked={showLanes}
            onChange={(e) => setShowLanes(e.target.checked)}
          />
          Lanes
        </label>
        <label className={styles.toggleLabel}>
          <input
            type="checkbox"
            checked={showCongestion}
            onChange={(e) => setShowCongestion(e.target.checked)}
          />
          Show congestion
        </label>
        <label className={styles.toggleLabel}>
          <input
            type="checkbox"
            checked={showTimers}
            onChange={(e) => setShowTimers(e.target.checked)}
          />
          Timers
        </label>
        <label className={styles.toggleLabel}>
          <input
            type="checkbox"
            checked={showFps}
            onChange={(e) => setShowFps(e.target.checked)}
          />
          FPS
        </label>
        <label className={styles.toggleLabel}>
          <input
            type="checkbox"
            checked={showCollisionBoxes}
            onChange={(e) => setShowCollisionBoxes(e.target.checked)}
          />
          Show collision boxes
        </label>
      </div>
    </div>
  );
}
