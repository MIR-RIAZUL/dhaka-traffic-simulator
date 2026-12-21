// Pure-function tests, run with Node's built-in runner (no extra deps):
//   npm test        (node --test tests/)
// Node >= 22 strips types from the imported .ts module natively.
import { test } from "node:test";
import assert from "node:assert/strict";
import {
  signalPhaseLabel,
  planScenarioToggles,
  isoDatePlusDays,
  lightingModeForHour,
  darknessForHour,
  buildingLevels,
  fnvHash,
} from "../src/lib/simLogic.ts";

test("signal label never invents seconds without remainingSeconds", () => {
  const sig = { intersectionId: "I_FARMGATE", nodeId: "N1", policeOverride: false,
    approachPhases: { R_MAIN_SB: "GREEN", R_CROSS: "RED" } };
  assert.equal(signalPhaseLabel(sig), "MAIN_SB: GREEN");
  assert.ok(!/\d+s/.test(signalPhaseLabel(sig)));
  assert.match(signalPhaseLabel({ ...sig, phase: "GREEN", remainingSeconds: 12.2 }), /13s left/);
  assert.equal(signalPhaseLabel({ ...sig, policeOverride: true, remainingSeconds: 5 }), "POLICE OVERRIDE");
  assert.equal(signalPhaseLabel(null), "No signal data");
});

test("scenario toggle plan only toggles the difference", () => {
  assert.deepEqual(planScenarioToggles(["RAIN"], ["RAIN", "HARTAL"]), ["HARTAL"]);
  assert.deepEqual(planScenarioToggles(["RAIN", "HARTAL"], []), ["RAIN", "HARTAL"]);
  assert.deepEqual(planScenarioToggles([], []), []);
});

test("isoDatePlusDays crosses month boundary in local time", () => {
  assert.equal(isoDatePlusDays(1, new Date(2026, 11, 21)), "2026-12-22");
  assert.equal(isoDatePlusDays(2, new Date(2026, 11, 31)), "2027-01-02");
});

test("lighting modes and darkness ramps", () => {
  assert.equal(lightingModeForHour(9), "day");
  assert.equal(lightingModeForHour(6), "dawn");
  assert.equal(lightingModeForHour(18), "dusk");
  assert.equal(lightingModeForHour(23), "night");
  assert.equal(darknessForHour(12), 0);
  assert.equal(darknessForHour(0), 1);
  assert.ok(darknessForHour(18) > 0 && darknessForHour(18) < 1);
});

test("building levels prefer OSM, else deterministic estimate", () => {
  assert.deepEqual(buildingLevels({ "building:levels": "12" }, 7), { levels: 12, estimated: false });
  const est = buildingLevels({}, 7);
  assert.equal(est.estimated, true);
  assert.ok(est.levels >= 3 && est.levels <= 7);
  assert.deepEqual(buildingLevels({}, 7), est);
});

test("fnvHash is stable and distinguishes inputs", () => {
  assert.equal(fnvHash("farmgate:123"), fnvHash("farmgate:123"));
  assert.notEqual(fnvHash("farmgate:123"), fnvHash("farmgate:124"));
});
