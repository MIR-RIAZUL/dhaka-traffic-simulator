import { useState } from "react";
import { api, apiErrorMessage } from "../api/client";
import { congestionColor, fmtNum, isoDatePlusDays } from "../lib/simLogic";
import { useSimStore } from "../store/useSimStore";
import type {
  PredictionException,
  PredictionResult,
  RecommendationResult,
} from "../types/sim";
import styles from "../App.module.css";

const EXCEPTIONS: Array<{ type: PredictionException; label: string }> = [
  { type: "RAIN", label: "Rain" },
  { type: "WATERLOGGING", label: "Waterlogging" },
  { type: "HARTAL", label: "Hartal" },
  { type: "VIP_CLOSURE", label: "VIP closure" },
  { type: "ACCIDENT", label: "Accident" },
  { type: "ROADWORK", label: "Roadwork" },
];

export function PredictionPanel() {
  const pushToast = useSimStore((s) => s.pushToast);
  const setSimState = useSimStore((s) => s.setSimState);
  const strategyName = useSimStore((s) => s.simState?.strategyName);

  const [date, setDate] = useState(() => isoDatePlusDays(1));
  const [time, setTime] = useState("09:00");
  const [exceptions, setExceptions] = useState<PredictionException[]>([]);
  const [prediction, setPrediction] = useState<PredictionResult | null>(null);
  const [recommendation, setRecommendation] = useState<RecommendationResult | null>(null);
  const [predBusy, setPredBusy] = useState(false);
  const [recBusy, setRecBusy] = useState(false);
  const [applyBusy, setApplyBusy] = useState(false);
  const [predError, setPredError] = useState<string | null>(null);
  const [recError, setRecError] = useState<string | null>(null);

  const toggleException = (t: PredictionException) =>
    setExceptions((cur) => (cur.includes(t) ? cur.filter((x) => x !== t) : [...cur, t]));

  const runPrediction = async () => {
    setPredBusy(true);
    setPredError(null);
    try {
      setPrediction(await api.getPrediction(date, time, exceptions));
    } catch (err) {
      setPrediction(null);
      setPredError(apiErrorMessage(err));
    } finally {
      setPredBusy(false);
    }
  };

  const runRecommendation = async () => {
    setRecBusy(true);
    setRecError(null);
    try {
      setRecommendation(await api.getRecommendation(date, time, exceptions));
    } catch (err) {
      setRecommendation(null);
      setRecError(apiErrorMessage(err));
    } finally {
      setRecBusy(false);
    }
  };

  const applyRecommendation = async () => {
    if (!recommendation) return;
    setApplyBusy(true);
    try {
      const snap = await api.applyRecommendation({
        intersections: recommendation.intersections.map((i) => ({
          intersectionId: i.intersectionId,
          mainGreenSeconds: i.recommendedMainGreenSeconds,
          crossGreenSeconds: i.recommendedCrossGreenSeconds,
          offsetSeconds: i.offsetSeconds,
        })),
      });
      if (snap && typeof snap === "object" && "vehicles" in snap) setSimState(snap);
      else setSimState(await api.getSimState());
      pushToast("success", "Recommended signal timings applied (RECOMMENDED strategy).");
    } catch (err) {
      pushToast("error", `Apply failed: ${apiErrorMessage(err)}`);
    } finally {
      setApplyBusy(false);
    }
  };

  const w = prediction?.weather;

  return (
    <>
      <details className={styles.details} open>
        <summary>Prediction — Tomorrow / Day After</summary>
        <div className={styles.row} style={{ flexWrap: "wrap", marginBottom: 5 }}>
          <button type="button" onClick={() => setDate(isoDatePlusDays(1))}>
            Tomorrow
          </button>
          <button type="button" onClick={() => setDate(isoDatePlusDays(2))}>
            Day after
          </button>
          <input type="date" aria-label="Prediction date" value={date} onChange={(e) => setDate(e.target.value)} />
          <input type="time" aria-label="Prediction time" value={time} onChange={(e) => setTime(e.target.value)} />
        </div>
        <div className={styles.scenarioGrid} style={{ marginBottom: 6 }}>
          {EXCEPTIONS.map((ex) => (
            <label key={ex.type} className={styles.toggleLabel}>
              <input
                type="checkbox"
                checked={exceptions.includes(ex.type)}
                onChange={() => toggleException(ex.type)}
              />
              {ex.label}
            </label>
          ))}
        </div>
        <button type="button" disabled={predBusy || !date || !time} onClick={() => void runPrediction()}>
          {predBusy ? "Predicting…" : "Predict"}
        </button>

        {predError && <div className={styles.errorBox}>Prediction unavailable: {predError}</div>}

        {prediction && (
          <div style={{ marginTop: 7, fontSize: "0.72rem", lineHeight: 1.45 }}>
            <div className={styles.row} style={{ justifyContent: "space-between" }}>
              <strong style={{ color: congestionColor(prediction.congestionLevel), fontSize: "0.85rem" }}>
                {prediction.congestionLevel}
              </strong>
              <span style={{ color: "#94a3b8" }}>
                {prediction.date} {prediction.time}
                {prediction.dayType ? ` · ${prediction.dayType}` : ""}
                {prediction.holidayName ? ` · ${prediction.holidayName}` : ""}
              </span>
            </div>
            {prediction.insufficientData && (
              <div className={styles.warnBox}>
                Insufficient historical data for this slot — treat this estimate with caution.
              </div>
            )}
            <div className={styles.cards} style={{ marginTop: 5 }}>
              <div className={styles.card}>
                <div className={styles.cardLabel}>Avg speed</div>
                <div className={styles.cardValue}>{fmtNum(prediction.predictedAvgSpeedKmh)} km/h</div>
              </div>
              <div className={styles.card}>
                <div className={styles.cardLabel}>Farmgate→Shahbag</div>
                <div className={styles.cardValue}>{fmtNum(prediction.predictedTravelTimeMinutes)} min</div>
              </div>
              <div className={styles.card}>
                <div className={styles.cardLabel}>Queue estimate</div>
                <div className={styles.cardValue}>{fmtNum(prediction.predictedQueueVehicles, 0)} veh</div>
              </div>
            </div>
            <div style={{ marginTop: 6 }}>
              Confidence: <strong>{fmtNum(prediction.confidencePercent, 0)}%</strong>
              {prediction.confidenceLabel ? ` (${prediction.confidenceLabel})` : ""}
              <div className={styles.confBar}>
                <div
                  style={{
                    width: `${Math.max(0, Math.min(100, prediction.confidencePercent))}%`,
                    background: congestionColor(prediction.congestionLevel),
                  }}
                />
              </div>
            </div>
            {w && (
              <div style={{ color: "#cbd5e1", marginTop: 5 }}>
                Weather:{" "}
                {w.available
                  ? [
                      w.description,
                      w.temperatureC != null ? `${fmtNum(w.temperatureC)}°C` : null,
                      w.precipitationMm != null ? `${fmtNum(w.precipitationMm)} mm rain` : null,
                      w.precipitationProbabilityPercent != null
                        ? `${fmtNum(w.precipitationProbabilityPercent, 0)}% rain chance`
                        : null,
                    ]
                      .filter(Boolean)
                      .join(" · ") || "available (no detail)"
                  : "not available for this date"}
                {w.source ? <span style={{ color: "#94a3b8" }}> ({w.source})</span> : null}
              </div>
            )}
            {prediction.baseline && (
              <div style={{ color: "#94a3b8" }}>
                Baseline: {prediction.baseline.source || "—"}
                {prediction.baseline.sampleCount != null ? `, ${prediction.baseline.sampleCount} samples` : ""}
                {prediction.baseline.avgSpeedKmh != null
                  ? `, ${fmtNum(prediction.baseline.avgSpeedKmh)} km/h`
                  : ""}
              </div>
            )}
            {!!prediction.reasons?.length && (
              <ul className={styles.plainList}>
                {prediction.reasons.map((r, i) => (
                  <li key={i}>{r}</li>
                ))}
              </ul>
            )}
            {!!prediction.dataSources?.length && (
              <div style={{ color: "#94a3b8", marginTop: 4 }}>
                Sources: {prediction.dataSources.join("; ")}
              </div>
            )}
          </div>
        )}
      </details>

      <details className={styles.details} open>
        <summary>Green Light Recommendation</summary>
        <div style={{ fontSize: "0.7rem", color: "#94a3b8", marginBottom: 5 }}>
          Uses the date, time and exceptions above. Current strategy:{" "}
          <strong style={{ color: "#e2e8f0" }}>{strategyName || "—"}</strong>
        </div>
        <button type="button" disabled={recBusy || !date || !time} onClick={() => void runRecommendation()}>
          {recBusy ? "Searching signal plans…" : "Get recommendation"}
        </button>

        {recError && <div className={styles.errorBox}>Recommendation unavailable: {recError}</div>}

        {recommendation && (
          <div style={{ marginTop: 7, fontSize: "0.72rem", lineHeight: 1.45 }}>
            <div style={{ color: "#94a3b8" }}>
              {recommendation.method || "Optimisation"}
              {recommendation.candidatesTested != null
                ? ` · ${recommendation.candidatesTested} candidate plans tested`
                : ""}
              {recommendation.confidencePercent != null
                ? ` · confidence ${fmtNum(recommendation.confidencePercent, 0)}%`
                : ""}
            </div>
            {recommendation.explanation && <p style={{ marginTop: 4 }}>{recommendation.explanation}</p>}

            <table className={styles.recTable}>
              <thead>
                <tr>
                  <th>Junction</th>
                  <th>Main green</th>
                  <th>Cross green</th>
                  <th>Offset</th>
                </tr>
              </thead>
              <tbody>
                {recommendation.intersections.map((i) => (
                  <tr key={i.intersectionId}>
                    <td>
                      {i.name || i.intersectionId}
                      {i.reason ? <div style={{ color: "#94a3b8", fontSize: "0.66rem" }}>{i.reason}</div> : null}
                    </td>
                    <td>
                      {fmtNum(i.currentMainGreenSeconds, 0)}s →{" "}
                      <strong>{fmtNum(i.recommendedMainGreenSeconds, 0)}s</strong>
                    </td>
                    <td>
                      {fmtNum(i.currentCrossGreenSeconds, 0)}s →{" "}
                      <strong>{fmtNum(i.recommendedCrossGreenSeconds, 0)}s</strong>
                    </td>
                    <td>{fmtNum(i.offsetSeconds, 0)}s</td>
                  </tr>
                ))}
              </tbody>
            </table>

            {recommendation.predictedImpact && (
              <div style={{ marginTop: 6 }}>
                <strong>Predicted impact:</strong> travel time{" "}
                {fmtNum(recommendation.predictedImpact.travelTimeMinutesBefore)} →{" "}
                {fmtNum(recommendation.predictedImpact.travelTimeMinutesAfter)} min · delay{" "}
                {fmtNum(recommendation.predictedImpact.delayReductionPercent, 0)}% less · stops{" "}
                {fmtNum(recommendation.predictedImpact.stopsReductionPercent, 0)}% fewer · emissions{" "}
                {fmtNum(recommendation.predictedImpact.emissionsReductionPercent, 0)}% less
                {recommendation.predictedImpact.basis ? (
                  <div style={{ color: "#94a3b8" }}>Basis: {recommendation.predictedImpact.basis}</div>
                ) : null}
              </div>
            )}

            {!!recommendation.comparison?.length && (
              <table className={styles.recTable}>
                <thead>
                  <tr>
                    <th>Strategy</th>
                    <th>Avg speed</th>
                    <th>Avg wait</th>
                    <th>Completed</th>
                    <th>Jam</th>
                  </tr>
                </thead>
                <tbody>
                  {recommendation.comparison.map((c) => (
                    <tr key={c.strategy}>
                      <td>{c.strategy}</td>
                      <td>{fmtNum(c.avgSpeedKmh)} km/h</td>
                      <td>{fmtNum(c.avgWaitSeconds)} s</td>
                      <td>{fmtNum(c.vehiclesCompleted, 0)}</td>
                      <td>{fmtNum(c.jamLevel, 0)}/100</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}

            <button
              type="button"
              disabled={applyBusy}
              onClick={() => void applyRecommendation()}
              style={{ marginTop: 7, background: "#065f46", borderColor: "#10b981", color: "#ecfdf5" }}
            >
              {applyBusy ? "Applying…" : "Apply recommendation"}
            </button>
          </div>
        )}
      </details>
    </>
  );
}
