import type { ScenarioType, SignalSnapshot } from "../types/sim";

/** Human label for a signal. Seconds are shown ONLY when the backend sent
 *  remainingSeconds — never estimated from an assumed cycle length. */
export function signalPhaseLabel(sig: SignalSnapshot | null | undefined): string {
  if (!sig) return "No signal data";
  if (sig.policeOverride) return "POLICE OVERRIDE";
  const green = Object.entries(sig.approachPhases || {})
    .filter(([, ph]) => ph === "GREEN" || ph === "YELLOW")
    .map(([road, ph]) => `${road.replace(/^R_/, "")}: ${ph}`);
  const base = sig.phase
    ? `Main ${sig.phase}${green.length ? ` (${green.join(", ")})` : ""}`
    : green.length
      ? green.join(", ")
      : "ALL RED";
  return typeof sig.remainingSeconds === "number" && Number.isFinite(sig.remainingSeconds)
    ? `${base} · ${Math.max(0, Math.ceil(sig.remainingSeconds))}s left`
    : base;
}

/** Which scenario toggles are needed to reach `target` from `current`.
 *  Backend only exposes a toggle endpoint, so toggle only the difference. */
export function planScenarioToggles(
  current: Iterable<ScenarioType>,
  target: Iterable<ScenarioType>
): ScenarioType[] {
  const cur = new Set(current);
  const tgt = new Set(target);
  const out: ScenarioType[] = [];
  for (const s of tgt) if (!cur.has(s)) out.push(s);
  for (const s of cur) if (!tgt.has(s)) out.push(s);
  return out;
}

/** Local (Asia/Dhaka browser-local) ISO date `daysAhead` from `from`. */
export function isoDatePlusDays(daysAhead: number, from: Date = new Date()): string {
  const d = new Date(from.getFullYear(), from.getMonth(), from.getDate() + daysAhead);
  const mm = String(d.getMonth() + 1).padStart(2, "0");
  const dd = String(d.getDate()).padStart(2, "0");
  return `${d.getFullYear()}-${mm}-${dd}`;
}

export type LightingMode = "night" | "dawn" | "day" | "dusk";

export function lightingModeForHour(simHour: number): LightingMode {
  const h = ((simHour % 24) + 24) % 24;
  if (h < 5.5 || h >= 18.75) return "night";
  if (h < 7.5) return "dawn";
  if (h < 17.25) return "day";
  return "dusk";
}

/** 0 = full daylight, 1 = full night. Smooth ramps at dawn/dusk. */
export function darknessForHour(simHour: number): number {
  const h = ((simHour % 24) + 24) % 24;
  if (h >= 7.5 && h < 17.25) return 0;
  if (h >= 18.75 || h < 5.5) return 1;
  if (h < 7.5) return 1 - (h - 5.5) / 2; // dawn 05:30-07:30
  return (h - 17.25) / 1.5; // dusk 17:15-18:45
}

/** Building levels: OSM building:levels/levels when present, otherwise a
 *  deterministic ESTIMATE (3-7) — callers must label estimates as estimated. */
export function buildingLevels(
  props: { "building:levels"?: string; levels?: string; osmId?: number },
  fallbackSeed: number
): { levels: number; estimated: boolean } {
  const parsed = parseInt(props["building:levels"] || props.levels || "", 10);
  if (Number.isFinite(parsed) && parsed >= 1) {
    return { levels: Math.min(24, parsed), estimated: false };
  }
  const h = Math.abs(fallbackSeed | 0);
  return { levels: 3 + (h % 5), estimated: true };
}

/** Cheap stable hash of a string (FNV-1a), hex. Used for static-map cache keys. */
export function fnvHash(input: string): string {
  let h = 0x811c9dc5;
  for (let i = 0; i < input.length; i++) {
    h ^= input.charCodeAt(i);
    h = Math.imul(h, 0x01000193);
  }
  return (h >>> 0).toString(16);
}

export function congestionColor(level: string): string {
  const l = level.toUpperCase();
  if (l.includes("SEVERE") || l.includes("GRIDLOCK") || l.includes("EXTREME")) return "#ef4444";
  if (l.includes("HEAVY") || l.includes("HIGH")) return "#f97316";
  if (l.includes("MODERATE") || l.includes("MEDIUM")) return "#f59e0b";
  if (l.includes("LIGHT") || l.includes("LOW") || l.includes("FREE")) return "#22c55e";
  return "#38bdf8";
}

export function fmtNum(v: number | null | undefined, digits = 1): string {
  return typeof v === "number" && Number.isFinite(v) ? v.toFixed(digits) : "—";
}
