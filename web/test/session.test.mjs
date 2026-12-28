// Run after web/build.mjs: node --test web/test/session.test.mjs
import test from "node:test"; import assert from "node:assert/strict"; import { readFileSync, readdirSync } from "node:fs";
import { WebBody, WebCoach, WebExercise, WebMotion, WebPlan } from "../dist/algorithm/algorithm.mjs"; import { Session } from "../dist/session.js";
const data = new URL("../dist/data/", import.meta.url), read = p => readFileSync(new URL(p, data), "utf8");
const exercises = Object.fromEntries(readdirSync(new URL("exercises/", data)).map(f => [f.slice(0, -3), new WebExercise(f.slice(0, -3), read(`exercises/${f}`))]));
const plan = new WebPlan(read("plans/upper-body-pull.md")), wave = i => (1 - Math.cos(2 * Math.PI * i / 33)) / 2;
/** The figure's own joints as if a camera had seen them. */
function body(ex, p, lean = 0, flip = false) {
  const q = new WebMotion(ex).pose(p, lean), pts = Array(33).fill(q[0]);
  [[11, 3], [13, 5], [15, 7], [17, 7], [19, 7], [23, 9], [25, 11], [27, 13]].forEach(([to, from]) => { pts[to] = q[from + (flip ? 0 : 1)]; pts[to + 1] = q[from + (flip ? 1 : 0)]; });
  return new WebBody(pts.flatMap(v => [v[2], -v[1]]), pts.flatMap(v => [v[0], -v[1], -v[2]]), Array(33).fill(1));
}
function session() {
  const w = { rows: [], said: [], clock: new Date(2026, 11, 28, 18).getTime(), t: 1000 };
  w.s = new Session(plan, exercises, { store: { load: () => w.rows, save: r => { w.rows = structuredClone(r); } }, say: x => w.said.push(x), now: () => w.clock });
  w.feed = (p, sign = null, lean = 0, flip = false) => { w.s.onBody(w.t, body(w.s.exercise, p, lean, flip), sign); w.t += 90; };
  w.sign = (x, flip) => { for (let i = 0; i < 20 && w.s.screen === "working"; i++) w.feed(0, x, 0, flip); };
  w.start = flip => { w.s.startSet(); w.sign("THUMB_UP", flip); assert.equal(w.s.phase, "getready"); for (let i = 0; i < 36; i++) w.feed(0, null, 0, flip); assert.equal(w.s.phase, "counting"); };
  w.reps = (n, lean = 0, flip) => { for (let r = 0; r < n; r++) for (let i = 0; i <= 33; i++) w.feed(wave(i), null, lean * wave(i), flip); for (let i = 0; i < 12; i++) w.feed(0, null, 0, flip); };
  return w;
}
for (const ex of Object.values(exercises)) test(`${ex.name}: five good reps`, () => {
  const c = new WebCoach(ex, ex.eachSide ? "right" : null); let t = 0, live; const feed = p => { live = c.frame(t, body(ex, p)); t += 90; };
  for (let i = 0; i < 10; i++) feed(0); for (let r = 0; r < 5; r++) for (let i = 0; i <= 33; i++) feed(wave(i)); for (let i = 0; i < 6; i++) feed(0);
  assert.equal(live.reps.length, 5); assert.ok(live.reps.every(r => r.good));
});
test("nothing counts before the thumbs up, and a quick flash is not enough", () => {
  const w = session(); w.s.open(3); w.s.startSet(); w.reps(2); w.feed(0, "THUMB_UP"); w.t += 1000; w.feed(0);
  assert.equal(w.s.phase, "waiting"); assert.equal(w.s.live.reps.length, 0); w.s.home(); assert.equal(w.rows.length, 0);
});
test("a set is counted, judged, saved and followed by a rest", () => {
  const w = session(); w.s.open(3); w.start(); w.reps(1); w.reps(1, -40);
  assert.ok(w.said.includes("Don't swing your body")); w.sign("OPEN_PALM");
  assert.equal(w.s.screen, "rest"); assert.equal(w.s.set, 2);
  assert.deepEqual(w.rows.map(r => [r.exercise, r.set, r.reps, r.good, r.fix, r.side]), [["Dumbbell Bicep Curl", 1, 2, 1, "Don't swing your body", ""]]); w.s.home();
});
test("the hand going up does not add a rep", () => {
  const w = session(); w.s.open(3); w.start(); w.reps(2); for (let i = 0; i <= 11; i++) w.feed((1 - Math.cos(2 * Math.PI * i / 11)) / 2);
  assert.equal(w.s.live.reps.length, 3); w.sign("OPEN_PALM"); assert.equal(w.rows[0].reps, 2); w.s.home();
});
test("a set ends by itself, and leaving early keeps the reps", () => {
  const w = session(); w.s.open(3); w.start(); w.reps(1); for (let i = 0; i < 115; i++) w.feed(0); assert.equal(w.s.screen, "rest");
  w.start(); w.reps(2); w.s.home(); assert.deepEqual(w.rows.map(r => r.reps), [1, 2]);
});
test("one-arm exercises do left, then right", () => {
  const w = session(), i = plan.items.findIndex(x => x.options.includes("one-arm-dumbbell-row")); while (w.s.chosen[i] !== "one-arm-dumbbell-row") w.s.swap(i);
  w.s.open(i); assert.equal(w.s.side, "left"); w.start(true); w.reps(2, 0, true); w.sign("OPEN_PALM", true); assert.equal(w.s.side, "right"); assert.equal(w.s.restTotal, 20);
  w.start(false); w.reps(3, 0, false); w.sign("OPEN_PALM", false); assert.deepEqual([w.s.set, w.s.side], [2, "left"]); assert.deepEqual(w.rows.map(r => [r.side, r.reps]), [["left", 2], ["right", 3]]); w.s.home();
});
test("last time is the last earlier day, not today", () => {
  const w = session(), row = (d, set, reps) => ({ time: w.clock - d * 864e5, exercise: "Dumbbell Bicep Curl", set, reps, good: reps, fix: "", side: "" });
  w.s.saved = [row(14, 1, 7), row(7, 1, 11), row(7, 2, 9), row(0, 1, 5)]; w.s.open(3); assert.equal(w.s.lastReps, 11);
});
test("rest can be made longer, shorter or skipped, and its length can be set", () => {
  const w = session(); w.s.restSeconds = 90; w.s.open(3); w.start(); w.reps(1); w.sign("OPEN_PALM"); assert.equal(w.s.restLeft, 90);
  w.s.addRest(15); assert.deepEqual([w.s.restLeft, w.s.restTotal], [105, 105]); w.s.addRest(-15); w.s.addRest(-15); assert.equal(w.s.restLeft, 75); assert.equal(w.s.screen, "rest");
  w.clock += 65000; w.s.addRest(-15); assert.equal(w.s.screen, "working"); w.s.addRest(15); assert.equal(w.s.screen, "working"); w.s.home();
});
test("an exercise from the library is done on its own", () => {
  const w = session(); w.s.pick("push-up"); assert.equal(w.s.exercise.name, "Push-Up"); assert.equal(w.s.item.sets, 3);
  for (let i = 0; i < 3; i++) { w.start(); w.reps(2); w.sign("OPEN_PALM"); } assert.equal(w.s.screen, "done"); assert.deepEqual(w.rows.map(r => [r.exercise, r.reps, r.good]), Array(3).fill(["Push-Up", 2, 2]));
  w.s.pick("reverse-lunge"); assert.equal(w.s.side, "left"); assert.equal(w.s.items.length, plan.items.length + 1); w.s.home();
});
