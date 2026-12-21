import { useEffect, useMemo, useState } from "react";
import {
  BarElement,
  CategoryScale,
  Chart as ChartJS,
  Filler,
  Legend,
  LinearScale,
  LineElement,
  PointElement,
  Tooltip,
  type ChartOptions,
} from "chart.js";
import { Bar, Line } from "react-chartjs-2";
import { api, apiErrorMessage } from "../api/client";
import { signalPhaseLabel } from "../lib/simLogic";
import { PredictionPanel } from "./PredictionPanel";
import { useSimStore } from "../store/useSimStore";
import type { ComparisonResult, DayType, ScenarioType, TrafficProfile } from "../types/sim";
import styles from "../App.module.css";

ChartJS.register(
  CategoryScale,
  LinearScale,
  PointElement,
  LineElement,
  BarElement,
  Filler,
  Tooltip,
  Legend
);

const SCENARIO_BUTTONS: Array<{ type: ScenarioType; label: string }> = [
  { type: "NORMAL", label: "Normal" },
  { type: "RUSH_HOUR", label: "Rush Hour" },
  { type: "RAIN", label: "Rain" },
  { type: "HARTAL", label: "Hartal" },
  { type: "VIP_CLOSURE", label: "VIP Closure" },
  { type: "BROKEN_DOWN_BUS", label: "Broken Bus" },
  { type: "WATERLOGGING", label: "Waterlogging" },
  { type: "BUS_STOPS", label: "Bus Stops" },
  { type: "ENCROACHMENT", label: "Encroachment" },
];

function getPublishedBand(dayType: DayType): Array<[number, number]> {
  if (dayType === "FRIDAY") {
    return Array.from({ length: 24 }, (_, h) => {
      if (h >= 12 && h <= 14) return [10, 18];
      if (h >= 17 && h <= 20) return [14, 24];
      return [18, 35];
    });
  }
  if (dayType === "WEEKEND") {
    return Array.from({ length: 24 }, (_, h) => {
      if (h >= 10 && h <= 20) return [12, 24];
      return [18, 35];
    });
  }
  return Array.from({ length: 24 }, (_, h) => {
    if ((h >= 8 && h <= 10) || (h >= 17 && h <= 20)) return [7, 10];
    if (h === 7 || h === 21) return [12, 22];
    if (h === 11 || h === 16) return [10, 18];
    if (h >= 12 && h <= 15) return [14, 24];
    return [20, 35];
  });
}

const baseOptions: ChartOptions<"line"> = {
  responsive: true,
  maintainAspectRatio: false,
  animation: false,
  plugins: {
    legend: { labels: { color: "#d1d5db", boxWidth: 10, font: { size: 9 } } },
  },
  scales: {
    x: {
      ticks: { color: "#9ca3af", maxTicksLimit: 6, font: { size: 9 } },
      grid: { color: "rgba(55,65,81,0.4)" },
    },
    y: {
      ticks: { color: "#9ca3af", font: { size: 9 } },
      grid: { color: "rgba(55,65,81,0.4)" },
      beginAtZero: true,
    },
  },
};

const barOptions: ChartOptions<"bar"> = {
  responsive: true,
  maintainAspectRatio: false,
  animation: false,
  plugins: {
    legend: { labels: { color: "#d1d5db", boxWidth: 10, font: { size: 9 } } },
  },
  scales: {
    x: { ticks: { color: "#9ca3af", font: { size: 9 } }, grid: { color: "rgba(55,65,81,0.4)" } },
    y: { ticks: { color: "#9ca3af", font: { size: 9 } }, grid: { color: "rgba(55,65,81,0.4)" }, beginAtZero: true },
  },
};

export function DashboardPanel() {
  const simState = useSimStore((s) => s.simState);
  const activeSceneId = useSimStore((s) => s.activeSceneId);
  const setSimState = useSimStore((s) => s.setSimState);
  const chartHistory = useSimStore((s) => s.chartHistory);
  const sweep24h = useSimStore((s) => s.sweep24h);
  const setSweep24h = useSimStore((s) => s.setSweep24h);
  const references = useSimStore((s) => s.references);
  const setReferences = useSimStore((s) => s.setReferences);
  const configs = useSimStore((s) => s.configs);
  const setConfigs = useSimStore((s) => s.setConfigs);
  const scenes = useSimStore((s) => s.scenes);
  const network = useSimStore((s) => s.network);
  const pushToast = useSimStore((s) => s.pushToast);
  const fail = (what: string) => (err: unknown) =>
    pushToast("error", `${what} failed: ${apiErrorMessage(err)}`);

  const [sweepBusy, setSweepBusy] = useState(false);
  const [refDayType, setRefDayType] = useState<DayType>("WEEKDAY");
  const [refHour, setRefHour] = useState(9);
  const [refSpeed, setRefSpeed] = useState("9.0");
  const [refNote, setRefNote] = useState("");
  const [refSource, setRefSource] = useState("");
  const [autoMatchMsg, setAutoMatchMsg] = useState("Idle");
  const [autoMatchOk, setAutoMatchOk] = useState<boolean | null>(null);

  const [configName, setConfigName] = useState("");
  const [compareRes, setCompareRes] = useState<ComparisonResult | null>(null);
  const [compareBusy, setCompareBusy] = useState(false);
  const [autoMatchBusy, setAutoMatchBusy] = useState(false);
  const [refBusy, setRefBusy] = useState(false);
  const [saveBusy, setSaveBusy] = useState(false);

  const refreshRefs = () => api.listReferences().then(setReferences).catch(fail("Loading real-world references"));
  const refreshConfigs = () => api.listConfigs().then(setConfigs).catch(fail("Loading saved setups"));

  const runSweep = (dayType: DayType = simState?.dayType || "WEEKDAY", strategy: string = simState?.strategyName || "FIXED") => {
    if (sweepBusy) return;
    setSweepBusy(true);
    api
      .run24h(dayType, strategy, 42)
      .then(setSweep24h)
      .catch(fail("24-hour sweep"))
      .finally(() => setSweepBusy(false));
  };

  // Cheap list loads only. The 24h sweep is LAZY: it runs when its section is
  // first opened or its button is clicked, never on dashboard mount.
  useEffect(() => {
    refreshRefs();
    refreshConfigs();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const m = simState?.metrics;
  const profile = simState?.trafficProfile || "RUSH_HOUR";
  const isRush = profile === "RUSH_HOUR";
  const isOffPeak = profile === "OFF_PEAK";
  const minTarget = isRush ? 7 : isOffPeak ? 20 : 5;
  const maxTarget = isRush ? 15 : 35;
  const curSpeed = m?.avgSpeedKmh ?? 0;
  const calInRange = curSpeed >= minTarget && curSpeed <= maxTarget;

  const bandDay = sweep24h?.dayType || simState?.dayType || "WEEKDAY";
  const band = useMemo(() => getPublishedBand(bandDay), [bandDay]);

  const inRangeCount = useMemo(() => {
    if (!sweep24h) return null;
    return sweep24h.hours.filter((h, i) => h.avgSpeedKmh >= band[i][0] && h.avgSpeedKmh <= band[i][1]).length;
  }, [sweep24h, band]);

  const sweepLabels = useMemo(
    () =>
      sweep24h
        ? sweep24h.hours.map((h) => h.clock)
        : Array.from({ length: 24 }, (_, h) => `${String(h).padStart(2, "0")}:00`),
    [sweep24h]
  );

  const realDots = useMemo(() => {
    const arr: Array<number | null> = Array(24).fill(null);
    references
      .filter((r) => r.dayType === bandDay)
      .forEach((r) => {
        if (r.hourOfDay >= 0 && r.hourOfDay < 24) {
          arr[r.hourOfDay] = r.observedSpeedKmh;
        }
      });
    return arr;
  }, [references, bandDay]);

  const bandChartData = useMemo(
    () => ({
      labels: sweepLabels,
      datasets: [
        {
          label: "_PublishedMax",
          data: band.map((b) => b[1]),
          borderColor: "rgba(16, 185, 129, 0.35)",
          borderWidth: 1,
          borderDash: [3, 3],
          backgroundColor: "rgba(16, 185, 129, 0.18)",
          fill: "+1",
          tension: 0.2,
          pointRadius: 0,
        },
        {
          label: "Published range (IST/SCIRP/BUET)",
          data: band.map((b) => b[0]),
          borderColor: "rgba(16, 185, 129, 0.45)",
          borderWidth: 1,
          borderDash: [3, 3],
          fill: false,
          tension: 0.2,
          pointRadius: 0,
        },
        {
          label: "Simulated (km/h)",
          data: sweep24h ? sweep24h.hours.map((h) => h.avgSpeedKmh) : Array(24).fill(null),
          borderColor: "#38bdf8",
          borderWidth: 2,
          tension: 0.25,
          pointRadius: 2,
        },
        {
          label: "Real points (km/h)",
          data: realDots,
          borderColor: "#ffffff",
          backgroundColor: "#f59e0b",
          showLine: false,
          pointRadius: 4,
        },
      ],
    }),
    [band, realDots, sweep24h, sweepLabels]
  );

  const bandChartOptions: ChartOptions<"line"> = useMemo(
    () => ({
      ...baseOptions,
      plugins: {
        legend: {
          labels: {
            color: "#d1d5db",
            boxWidth: 10,
            font: { size: 9 },
            filter: (item) => !item.text.startsWith("_"),
          },
        },
      },
    }),
    []
  );

  const qByInt = m?.queueLengthByIntersection || {};
  const queueValues = [
    qByInt["Farmgate"] || 0,
    qByInt["Karwan Bazar (SAARC Fountain)"] ?? qByInt["Karwan Bazar"] ?? 0,
    qByInt["Bangla Motor"] || 0,
    qByInt["Shahbag"] || 0,
  ];

  const activeScenarios = new Set(simState?.activeScenarios || []);

  const activeScene = scenes.find((sc) => sc.id === activeSceneId) || null;
  const junctionName = (id: string) =>
    network?.intersections.find((i) => i.id === id)?.name ||
    id.replace(/^I_/, "").replace(/_/g, " ");
  // Junction/stretch scenes map to their own junctionId; the corridor scene
  // shows all four junctions compactly instead of one misleading card.
  const signalCards =
    activeSceneId === "corridor" && simState?.signals?.length
      ? simState.signals.map((sig) => ({
          id: sig.intersectionId,
          title: junctionName(sig.intersectionId),
          label: signalPhaseLabel(sig),
        }))
      : [
          {
            id: activeScene?.junctionId || "",
            title: activeScene
              ? `${junctionName(activeScene.junctionId)} signal${activeScene.type === "stretch" ? " (scene junction)" : ""}`
              : "Scene signal",
            label:
              activeSceneId === "corridor"
                ? "No signal data"
                : signalPhaseLabel(
                    activeScene
                      ? simState?.signals?.find((sig) => sig.intersectionId === activeScene.junctionId)
                      : null
                  ),
          },
        ];

  return (
    <aside className={styles.dashboard}>
      <div>
        <div className={styles.sectionTitle}>Live Corridor Metrics</div>
        <div className={activeSceneId === "corridor" ? styles.signalGrid : undefined}>
          {signalCards.map((card) => (
            <div key={card.id || card.title} className={styles.card} style={{ marginBottom: 6 }}>
              <div className={styles.cardLabel}>{card.title}</div>
              <div className={styles.cardValue} style={{ fontSize: "0.78rem" }}>
                {card.label}
              </div>
            </div>
          ))}
        </div>
        <div className={styles.cards}>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Avg Speed</div>
            <div className={styles.cardValue}>{(m?.avgSpeedKmh ?? 0).toFixed(1)} km/h</div>
          </div>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Vehicles</div>
            <div className={styles.cardValue}>
              {m?.vehiclesInSystem ?? 0}
              {m?.activePedestrians ? <span style={{ fontSize: "0.68rem", color: "#94a3b8", fontWeight: 400 }}> +{m.activePedestrians} ped</span> : null}
            </div>
          </div>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Jam Level</div>
            <div className={styles.cardValue}>{m?.jamLevel ?? 0} / 100</div>
          </div>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Avg Wait</div>
            <div className={styles.cardValue}>{(m?.avgWaitSeconds ?? 0).toFixed(1)} s</div>
          </div>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Completed</div>
            <div className={styles.cardValue}>{m?.vehiclesCompleted ?? 0}</div>
          </div>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Ambulance</div>
            <div className={styles.cardValue}>
              {m && m.ambulanceTravelSeconds > 0 ? `${m.ambulanceTravelSeconds.toFixed(1)} s` : "--"}
            </div>
          </div>
        </div>
        <div className={styles.sectionTitle} style={{ marginTop: 8 }}>Chaos Conflict Events</div>
        <div className={styles.cards}>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Near Miss (TTC&lt;1.5s)</div>
            <div className={styles.cardValue}>{m?.nearMissCount ?? 0}</div>
          </div>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Hard Braking</div>
            <div className={styles.cardValue}>{m?.hardBrakingCount ?? 0}</div>
          </div>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Lateral Squeezes</div>
            <div className={styles.cardValue}>{m?.lateralSqueezeCount ?? 0}</div>
          </div>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Red-Light Runs</div>
            <div className={styles.cardValue}>{m?.redLightViolationCount ?? 0}</div>
          </div>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Blocked Junction</div>
            <div className={styles.cardValue}>{m?.blockedJunctionCount ?? 0}</div>
          </div>
          <div className={styles.card}>
            <div className={styles.cardLabel}>Delay Variance</div>
            <div className={styles.cardValue}>{(m?.delayVarianceSec2 ?? 0).toFixed(0)} s²</div>
          </div>
        </div>
      </div>

      <div className={styles.chartBox}>
        <Line
          options={baseOptions}
          data={{
            labels: chartHistory.map((p) => p.label),
            datasets: [
              {
                label: "Avg Speed (km/h)",
                data: chartHistory.map((p) => p.avgSpeed),
                borderColor: "#38bdf8",
                tension: 0.25,
                pointRadius: 0,
              },
            ],
          }}
        />
      </div>

      <div className={styles.chartBox}>
        <Line
          options={{
            ...baseOptions,
            scales: { ...baseOptions.scales, y: { ...baseOptions.scales?.y, max: 100 } },
          }}
          data={{
            labels: chartHistory.map((p) => p.label),
            datasets: [
              {
                label: "Jam Level (0-100)",
                data: chartHistory.map((p) => p.jamLevel),
                borderColor: "#f59e0b",
                tension: 0.25,
                pointRadius: 0,
              },
            ],
          }}
        />
      </div>

      <div className={styles.chartBox}>
        <Bar
          options={barOptions}
          data={{
            labels: ["Farmgate", "Karwan Bazar", "Bangla Motor", "Shahbag"],
            datasets: [{ label: "Waiting Queue", data: queueValues, backgroundColor: "#ef4444" }],
          }}
        />
      </div>

      <PredictionPanel />

      <details className={styles.details}>
        <summary>Calibration (vs Dhaka Research)</summary>
        <div className={styles.row} style={{ justifyContent: "space-between", marginBottom: 6 }}>
          <select
            aria-label="Traffic Profile"
            value={profile}
            onChange={(e) => api.setProfile(e.target.value as TrafficProfile).then(setSimState).catch(fail("Profile change"))}
          >
            <option value="RUSH_HOUR">Profile: Rush Hour</option>
            <option value="OFF_PEAK">Profile: Off-Peak</option>
            <option value="TIME_OF_DAY">Profile: Time-of-Day</option>
            <option value="REAL_MATCHED">Profile: Real Matched</option>
          </select>
          <span className={calInRange ? styles.badgeOk : styles.badgeWarn}>
            {calInRange ? "IN RANGE" : "OUT OF RANGE"}
          </span>
        </div>
        <div style={{ fontSize: "0.71rem", color: "#cbd5e1", lineHeight: 1.4 }}>
          <div>
            Simulated: <strong>{curSpeed.toFixed(1)} km/h</strong> | Target:{" "}
            <strong>
              {isRush ? "7–15 km/h" : isOffPeak ? "20–35 km/h" : profile === "REAL_MATCHED" ? "Real Matched" : "Time-of-Day"}
            </strong>
          </div>
          <div style={{ color: "#94a3b8", marginTop: 2 }}>
            Sources: IST / SCIRP (peak 7–10 km/h), BUET (off-peak 20–35 km/h)
          </div>
        </div>
      </details>

      <details
        className={styles.details}
        onToggle={(e) => {
          if ((e.target as HTMLDetailsElement).open && !sweep24h && !sweepBusy) runSweep();
        }}
      >
        <summary>24-Hour Run (Headless)</summary>
        <div
          style={{
            background: "rgba(15, 23, 42, 0.85)",
            border: "1px solid #334155",
            borderRadius: 6,
            padding: "6px 8px",
            marginBottom: 6,
            fontSize: "0.72rem",
          }}
        >
          <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
            <strong style={{ color: "#e2e8f0" }}>Calibration status</strong>
            <span
              className={
                inRangeCount === null
                  ? styles.badgeMuted
                  : inRangeCount >= 18
                    ? styles.badgeOk
                    : inRangeCount >= 12
                      ? styles.badgeMid
                      : styles.badgeWarn
              }
            >
              {inRangeCount === null ? "-- of 24 in range" : `${inRangeCount} of 24 in range`}
            </span>
          </div>
          <div style={{ color: "#94a3b8", fontSize: "0.66rem", marginTop: 2 }}>
            Note: signal timings and vehicle mix remain assumptions.
          </div>
        </div>

        <div className={styles.row} style={{ justifyContent: "space-between", marginBottom: 5 }}>
          <button type="button" disabled={sweepBusy} onClick={() => runSweep()}>
            {sweepBusy ? "Running..." : "Run 24-Hour Sweep"}
          </button>
          <span style={{ fontSize: "0.7rem", color: "#94a3b8" }}>
            {sweep24h ? `${sweep24h.dayType} 24h avg: ${sweep24h.overallAvgSpeedKmh.toFixed(1)} km/h` : "Runs when opened; simulates 00:00–23:00"}
          </span>
        </div>
        <div className={styles.chartBox} style={{ height: 128 }}>
          <Line options={bandChartOptions} data={bandChartData} />
        </div>
      </details>

      <details className={styles.details}>
        <summary>Real-World Check (H2 Reference)</summary>
        <div style={{ fontSize: "0.67rem", color: "#94a3b8", marginBottom: 5, lineHeight: 1.35 }}>
          Enter average corridor speed for an hour, for example from Google Maps typical traffic: speed = 2.35 km divided by travel time in hours.
        </div>
        <div className={styles.refGrid}>
          <select value={refDayType} onChange={(e) => setRefDayType(e.target.value as DayType)} aria-label="Reference Day Type">
            <option value="WEEKDAY">Weekday</option>
            <option value="FRIDAY">Friday</option>
            <option value="WEEKEND">Weekend</option>
          </select>
          <select value={refHour} onChange={(e) => setRefHour(parseInt(e.target.value, 10))} aria-label="Reference Hour">
            {Array.from({ length: 24 }, (_, h) => (
              <option key={h} value={h}>
                {String(h).padStart(2, "0")}:00
              </option>
            ))}
          </select>
          <input
            type="number"
            step={0.5}
            min={1}
            max={100}
            value={refSpeed}
            onChange={(e) => setRefSpeed(e.target.value)}
            placeholder="km/h"
          />
        </div>
        <div className={styles.row} style={{ marginBottom: 5 }}>
          <input
            type="text"
            placeholder="Note (optional)"
            value={refNote}
            onChange={(e) => setRefNote(e.target.value)}
            style={{ flex: 1 }}
          />
          <input
            type="text"
            placeholder="Source (e.g. Google Maps)"
            value={refSource}
            onChange={(e) => setRefSource(e.target.value)}
            style={{ flex: 1 }}
          />
          <button
            type="button"
            disabled={refBusy}
            onClick={() => {
              const spd = parseFloat(refSpeed || "9");
              if (!Number.isFinite(spd) || spd <= 0) return;
              setRefBusy(true);
              api
                .addReference({ dayType: refDayType, hourOfDay: refHour, observedSpeedKmh: spd, note: refNote, source: refSource })
                .then(() => {
                  setRefNote("");
                  refreshRefs();
                })
                .catch(fail("Adding reference"))
                .finally(() => setRefBusy(false));
            }}
          >
            Add
          </button>
        </div>

        <div className={styles.listScroll}>
          {references.map((r) => (
            <div key={r.id} className={styles.listItem}>
              <span style={{ flex: 1, overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }} title={`${r.source || ""} ${r.note || ""}`}>
                <strong>
                  {r.dayType.slice(0, 3)} {r.clock}
                </strong>{" "}
                Real {r.observedSpeedKmh} / Sim {r.simulatedSpeedKmh} km/h
              </span>
              <span className={r.indicator === "GREEN" ? styles.badgeOk : r.indicator === "YELLOW" ? styles.badgeMid : styles.badgeWarn}>
                {r.diffPct >= 0 ? "+" : ""}
                {r.diffPct.toFixed(0)}%
              </span>
              <button
                type="button"
                style={{ padding: "1px 5px" }}
                onClick={() => api.deleteReference(r.id).then(refreshRefs).catch(fail("Deleting reference"))}
              >
                x
              </button>
            </div>
          ))}
        </div>

        <div className={styles.chartBox} style={{ marginTop: 6, height: 120 }}>
          <Line options={bandChartOptions} data={bandChartData} />
        </div>

        <div className={styles.row} style={{ marginTop: 6, justifyContent: "space-between" }}>
          <button
            type="button"
            disabled={autoMatchBusy}
            onClick={() => {
              setAutoMatchBusy(true);
              setAutoMatchMsg("Running headless auto-match...");
              setAutoMatchOk(null);
              api
                .autoMatch()
                .then((res) => {
                  setAutoMatchOk(res.success);
                  setAutoMatchMsg(
                    res.success
                      ? `${res.matchedSimSpeedKmh} vs ${res.targetAvgSpeedKmh} km/h (${res.errorPct}% diff)`
                      : res.message
                  );
                })
                .catch((err) => {
                  setAutoMatchOk(false);
                  setAutoMatchMsg(`Auto-match failed: ${apiErrorMessage(err)}`);
                })
                .finally(() => setAutoMatchBusy(false));
            }}
          >
            Auto-match
          </button>
          <span
            style={{
              fontSize: "0.69rem",
              color: autoMatchOk === true ? "#6ee7b7" : autoMatchOk === false ? "#fca5a5" : "#94a3b8",
              flex: 1,
              textAlign: "right",
            }}
          >
            {autoMatchMsg}
          </span>
        </div>
      </details>

      <details className={styles.details} open>
        <summary>Scenarios &amp; Event Log</summary>
        <div className={styles.scenarioGrid}>
          {SCENARIO_BUTTONS.map((sc) => (
            <button
              key={sc.type}
              type="button"
              className={activeScenarios.has(sc.type) ? styles.scenarioActive : ""}
              onClick={() => api.toggleScenario(sc.type).then(setSimState).catch(fail(`Scenario ${sc.label}`))}
            >
              {sc.label}
            </button>
          ))}
        </div>
        <div className={styles.eventLog}>
          {simState?.eventLog?.length
            ? simState.eventLog.slice(0, 12).map((line, i) => <div key={i}>{line}</div>)
            : "Waiting for events..."}
        </div>
      </details>

      <details className={styles.details}>
        <summary>Save &amp; Load Setup (H2)</summary>
        <div className={styles.row}>
          <input
            type="text"
            placeholder="Setup name (e.g. Rain + Adaptive)"
            value={configName}
            onChange={(e) => setConfigName(e.target.value)}
            style={{ flex: 1 }}
          />
          <button
            type="button"
            disabled={saveBusy || !configName.trim()}
            onClick={() => {
              setSaveBusy(true);
              api
                .saveConfig(configName.trim())
                .then(() => {
                  setConfigName("");
                  refreshConfigs();
                  pushToast("success", "Setup saved.");
                })
                .catch(fail("Saving setup"))
                .finally(() => setSaveBusy(false));
            }}
          >
            {saveBusy ? "Saving…" : "Save"}
          </button>
        </div>
        <div className={styles.listScroll}>
          {configs.map((cfg) => (
            <div key={cfg.id} className={styles.listItem}>
              <span>
                {cfg.name} ({cfg.signalStrategy})
              </span>
              <div style={{ display: "flex", gap: 4 }}>
                <button type="button" onClick={() => api.loadConfig(cfg.id).then(setSimState).catch(fail("Loading setup"))}>
                  Load
                </button>
                <button type="button" onClick={() => api.deleteConfig(cfg.id).then(refreshConfigs).catch(fail("Deleting setup"))}>
                  Del
                </button>
              </div>
            </div>
          ))}
        </div>
      </details>

      <details className={styles.details}>
        <summary>What-If Comparison (120s Headless)</summary>
        <div className={styles.row} style={{ justifyContent: "space-between", marginBottom: 6 }}>
          <button
            type="button"
            disabled={compareBusy}
            onClick={() => {
              setCompareBusy(true);
              api
                .compare("FIXED", "ADAPTIVE", 120, 42)
                .then(setCompareRes)
                .catch(fail("What-if comparison"))
                .finally(() => setCompareBusy(false));
            }}
          >
            {compareBusy ? "Running..." : "Compare Fixed vs Adaptive"}
          </button>
          <span style={{ fontSize: "0.7rem", color: "#94a3b8" }}>
            {compareBusy ? "Running headless comparison..." : compareRes ? "Done (120s sim)" : "Same seed (42)"}
          </span>
        </div>
        {/* Small multiples: one unit per chart, never mixed axes. */}
        <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 6 }}>
          {(
            [
              { label: "Avg speed (km/h)", a: compareRes?.metricsA.avgSpeedKmh, b: compareRes?.metricsB.avgSpeedKmh },
              { label: "Avg wait (s)", a: compareRes?.metricsA.avgWaitSeconds, b: compareRes?.metricsB.avgWaitSeconds },
              { label: "Jam level (0–100)", a: compareRes?.metricsA.jamLevel, b: compareRes?.metricsB.jamLevel },
              { label: "Vehicles completed", a: compareRes?.metricsA.vehiclesCompleted, b: compareRes?.metricsB.vehiclesCompleted },
            ] as const
          ).map((row) => (
            <div key={row.label} className={styles.chartBox} style={{ height: 96 }}>
              <Bar
                options={barOptions}
                data={{
                  labels: [compareRes?.labelA || "Fixed", compareRes?.labelB || "Adaptive"],
                  datasets: [
                    {
                      label: row.label,
                      data: [row.a != null ? Number(row.a.toFixed(1)) : 0, row.b != null ? Number(row.b.toFixed(1)) : 0],
                      backgroundColor: ["#60a5fa", "#34d399"],
                    },
                  ],
                }}
              />
            </div>
          ))}
        </div>
        {compareRes && (
          <div
            style={{
              fontSize: "0.71rem",
              color: "#6ee7b7",
              background: "#1e293b",
              border: "1px solid #334155",
              borderRadius: 4,
              padding: "5px 7px",
              marginTop: 6,
            }}
          >
            {compareRes.summary}
          </div>
        )}
      </details>
    </aside>
  );
}
