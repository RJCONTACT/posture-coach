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
  const w = { rows: [], saved: null, weights: {}, said: [], clock: new Date(2026, 11, 28, 18).getTime(), t: 1000 };
  w.reload = () => { clearInterval(w.s?.timer); w.s = new Session(plan, exercises, { store: { load: () => structuredClone(w.rows), save: r => { w.rows = structuredClone(r); }, loadWorkout: () => structuredClone(w.saved), saveWorkout: x => { w.saved = structuredClone(x); }, loadWeights: () => structuredClone(w.weights), saveWeights: x => { w.weights = structuredClone(x); } }, say: x => w.said.push(x), now: () => w.clock, replace: name => { w.asked = name; return w.answer; } }); w.s.readySeconds = 3; w.s.restore(); };
  w.reload();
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
  const w = session(); w.s.open(3); w.start(); w.reps(1); for (let i = 0; i < 230; i++) w.feed(0); assert.equal(w.s.screen, "rest");
  assert.equal(w.s.ended, "You stopped moving, so the set ended."); assert.ok(w.said.at(-1).startsWith("You stopped moving, so the set ended. one rep."));
  w.start(); w.reps(2); w.s.home(); assert.equal(w.rows.length, 1); w.s.end(); assert.deepEqual(w.rows.map(r => r.reps), [1, 2]); w.s.home();
});
test("one-arm exercises do left, then right", () => {
  const w = session(), i = plan.items.findIndex(x => x.options.includes("one-arm-dumbbell-row")); w.s.openSwap(i); w.s.swap("one-arm-dumbbell-row");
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
test("the last weight is there before each set, also when the last workout had none", () => {
  const w = session(), { name, id } = (w.s.open(0), w.s.exercise), at = (days, set, reps, weight) => ({ time: new Date(w.clock - days * 864e5).toISOString(), exercise: name, set, reps, good: reps, fix: "", side: "", weight });
  const last = () => { const l = w.s.lastWeight; return l && [l.row.weight, l.row.reps, l.same, l.older]; };
  assert.equal(last(), null); w.s.saved = [at(3, 1, 9, null), at(3, 2, 8, null)]; assert.equal(last(), null);
  w.s.saved = [at(10, 1, 10, 10), at(10, 2, 8, 12.5), ...w.s.saved]; assert.deepEqual(last(), [10, 10, true, true]);
  w.s.saved = w.s.saved.slice(0, 2); assert.deepEqual(last(), [10, 10, true, false]);
  w.s.putWeights({ [id]: 12 }); assert.equal(w.s.weight, 12);
  w.start(); w.reps(1); w.sign("OPEN_PALM"); assert.equal(w.s.screen, "rest"); assert.deepEqual(last(), [12.5, 8, true, false]); assert.equal(w.s.weight, 12);
  w.start(); w.reps(1); w.sign("OPEN_PALM"); assert.deepEqual(last(), [12.5, 8, false, false]); w.s.home();
});
test("an exercise from the library is done on its own", () => {
  const w = session(); w.s.pick("push-up"); assert.equal(w.s.exercise.name, "Push-Up"); assert.equal(w.s.item.sets, 3);
  for (let i = 0; i < 3; i++) { w.start(); w.reps(2); w.sign("OPEN_PALM"); } assert.equal(w.s.screen, "done"); assert.deepEqual(w.rows.map(r => [r.exercise, r.reps, r.good]), Array(3).fill(["Push-Up", 2, 2]));
  w.s.home(); w.s.pick("reverse-lunge"); assert.equal(w.s.side, "left"); assert.equal(w.s.workout.items.length, 1); w.s.home();
});
test("a paused set keeps its reps, and goes on after another thumbs up", () => {
  const w = session(); w.s.open(3); w.start(); w.reps(3); w.s.pause(); assert.equal(w.s.screen, "paused"); assert.equal(w.rows.length, 0);
  w.t += 60000; w.reps(2); assert.equal(w.s.workout.part.length, 3);
  w.s.startSet(); assert.ok(w.said.at(-1).endsWith("Thumbs up to continue.")); w.reps(1); assert.equal(w.s.live.reps.length, 3);
  w.start(); assert.equal(w.s.live.reps.length, 3); w.reps(2); assert.equal(w.s.live.reps.length, 5); w.sign("OPEN_PALM");
  assert.deepEqual(w.rows.map(r => [r.set, r.reps]), [[1, 5]]); assert.equal(w.s.screen, "rest"); w.s.home();
});
test("a workout can be left and continued at the same set, even after the page was closed", () => {
  const w = session(); w.s.startWorkout(); w.start(); w.reps(2); w.sign("OPEN_PALM"); assert.equal(w.s.set, 2);
  w.s.home(); assert.equal(w.s.begun, true); w.reload(); assert.equal(w.s.screen, "home"); w.s.startWorkout(); assert.deepEqual([w.s.screen, w.s.index, w.s.set], ["ready", 0, 2]);
  w.start(); w.reps(3); w.reload(); assert.equal(w.s.workout.part.length, 3); w.s.resume(); assert.equal(w.s.screen, "paused"); assert.equal(w.s.set, 2);
  w.s.finishSet(); assert.deepEqual(w.rows.map(r => [r.set, r.reps]), [[1, 2], [2, 3]]); w.s.home();
});
test("moving between exercises keeps the sets done, and one that was skipped stays away", () => {
  const w = session(), n = plan.items.length, one = () => { w.s.startSet(); w.s.live = { ...w.s.live, reps: [{ good: true, cues: [] }] }; w.s.finishSet(); };
  w.s.startWorkout(); one(); w.s.leave("plan"); w.s.open(2); assert.equal(w.s.set, 1); w.s.leave("plan"); w.s.open(0); assert.equal(w.s.set, 2);
  w.s.skip(); assert.equal(w.s.index, 1);
  for (let guard = 0; w.s.screen !== "done" && guard < 99; guard++) one();
  assert.equal(w.s.doneCount, n - 1); assert.deepEqual(w.s.pending, [0]); assert.equal(w.s.left(0), `Skipped · 1 of ${plan.items[0].sets} sets done`);
  // It can still be done from the summary, from the set where it was left.
  w.s.open(0); assert.deepEqual([w.s.screen, w.s.set, w.s.skipped(0)], ["ready", 2, false]);
  for (let guard = 0; w.s.screen !== "done" && guard < 99; guard++) one();
  assert.equal(w.s.doneCount, n); assert.equal(w.rows.filter(r => !r.side || r.side === "left").length, plan.items.reduce((a, i) => a + i.sets, 0)); w.s.home(); assert.equal(w.saved, null);
});
test("skipping the last one shows the summary", () => {
  const w = session(), n = plan.items.length; w.s.open(0); w.start(); w.reps(2); w.sign("OPEN_PALM"); assert.equal(w.s.screen, "rest");
  for (let i = 0; i < n; i++) w.s.skip();
  assert.equal(w.s.screen, "done"); assert.equal(w.s.pending.length, n); assert.equal(w.s.left(1), "Skipped"); w.s.resume(); assert.deepEqual([w.s.screen, w.s.index, w.s.skipped(0)], ["ready", 0, false]);
});
test("another workout does not replace the one in progress without asking", () => {
  const w = session(); w.s.open(3); w.start(); w.reps(2); w.s.home();
  w.answer = false; assert.equal(w.s.pick("push-up"), false); assert.equal(w.asked, plan.name); assert.equal(w.s.workout.part.length, 2);
  w.answer = true; w.s.pick("push-up"); assert.equal(w.s.exercise.name, "Push-Up"); assert.deepEqual(w.rows.map(r => r.reps), [2]); w.s.home();
});
test("opening an exercise and going back leaves no workout behind", () => { const w = session(); w.s.open(1); w.s.leave("plan"); assert.equal(w.s.workout, null); assert.equal(w.saved, null); });
test("an ended workout can be carried on, until it is left", () => {
  const w = session(); w.s.open(3); w.start(); w.reps(2); w.s.end(); assert.equal(w.s.screen, "done"); w.s.resume(); assert.deepEqual([w.s.screen, w.s.set], ["ready", 2]); w.s.end(); w.s.home(); assert.equal(w.s.workout, null);
});
test("a forgotten workout ends after half a day, and its reps go to History", () => {
  const w = session(); w.s.open(3); w.start(); w.reps(2); const then = w.clock; w.clock += 13 * 3600e3; w.reload(); assert.equal(w.s.workout, null); assert.deepEqual(w.rows.map(r => [r.time, r.reps]), [[then, 2]]);
  w.saved = { items: "damaged" }; w.reload(); assert.equal(w.s.workout, null);
});
test("a changed routine keeps the progress of the exercises still in it", () => {
  const w = session(); w.s.open(3); w.start(); w.reps(2); w.sign("OPEN_PALM"); w.s.home();
  const it = i => ({ options: [w.s.workout.ids[i]], sets: 3, reps: "10", weight: "" }), items = [it(3), it(0)]; w.s.replan({ name: "New", items }, "");
  assert.deepEqual([w.s.index, w.s.set, w.s.workout.items.length], [0, 2, 2]); w.s.replan({ name: "New", items: [it(1)] }, ""); assert.deepEqual([w.s.index, w.s.set], [0, 1]);
});
test("a rest can be paused", async () => {
  const w = session(); w.s.open(3); w.start(); w.reps(1); w.sign("OPEN_PALM"); w.s.toggleRest(); w.clock += 600000; await new Promise(r => setTimeout(r, 300)); assert.deepEqual([w.s.screen, w.s.restLeft], ["rest", 75]);
  w.s.addRest(15); assert.equal(w.s.restLeft, 90); w.s.toggleRest(); w.clock += 10000; await new Promise(r => setTimeout(r, 300)); assert.equal(w.s.restLeft, 80); w.s.home();
});
test("a set that ended by mistake can be carried on, and is saved once", () => {
  const w = session(); w.s.startWorkout(); const id = w.s.exercise.name; w.start(); w.reps(2); w.sign("OPEN_PALM"); assert.equal(w.rows.length, 1); w.reload(); w.s.resume();
  assert.equal(w.s.last.part.length, 2); w.s.reopen(); assert.deepEqual([w.s.screen, w.s.set, w.s.live.reps.length, w.rows.length, w.s.results.length], ["working", 1, 2, 0, 0]);
  w.start(); w.reps(1); w.sign("OPEN_PALM"); assert.deepEqual(w.rows.map(r => [r.exercise, r.set, r.reps]), [[id, 1, 3]]); w.s.startSet(); assert.equal(w.s.last, null); w.s.home();
});
test("the last set of an exercise can be carried on from the next exercise", () => {
  const w = session(); w.s.open(3); const sets = w.s.item.sets; for (let i = 0; i < sets; i++) { w.start(); w.reps(1); w.sign("OPEN_PALM"); }
  assert.equal(w.s.index, 4); w.s.reopen(); assert.deepEqual([w.s.index, w.s.set, w.rows.length], [3, sets, sets - 1]); w.s.home();
});
test("the countdown, reps and target are spoken, and corrections are not rushed", () => {
  const w = session(); w.s.open(3); w.s.readySeconds = 8; w.s.startSet(); w.sign("THUMB_UP"); for (let i = 0; i < 60; i++) w.feed(0); assert.equal(w.s.phase, "getready"); for (let i = 0; i < 40; i++) w.feed(0);
  assert.ok(w.said[0].includes("Turn your side to the camera. Thumbs up")); assert.deepEqual(w.said.slice(1), ["Thumbs up seen", "Get ready.", "three", "two", "one", "Go"]);
  w.said.length = 0; w.reps(12); assert.equal(w.s.goal, 12); assert.ok(w.said.includes("five")); assert.ok(w.said.includes("twelve. Target reached."));
  w.sign("OPEN_PALM"); assert.equal(w.said.at(-1), "Set done. twelve reps. Rest for seventy-five seconds."); w.said.length = 0;
  w.s.readySeconds = 3; w.start(); w.reps(4, -40); assert.ok(w.said.filter(x => x === "Don't swing your body").length <= 2); w.s.end(); w.s.home();
});
test("a set with no reps says so", () => { const w = session(); w.s.open(3); w.start(); w.sign("OPEN_PALM"); assert.equal(w.s.screen, "ready"); assert.match(w.s.error, /No reps/); assert.equal(w.rows.length, 0); });
test("weight is saved with each set, and changing it leaves earlier sets alone", () => {
  const w = session(); w.s.open(3); assert.equal(w.s.weight, null); w.start(); w.reps(1); w.sign("OPEN_PALM"); w.s.weight = 10; w.start(); w.reps(1); w.sign("OPEN_PALM"); w.s.weight = 12.5; w.start(); w.reps(1); w.s.finishSet();
  assert.deepEqual(w.rows.map(r => r.weight), [null, 10, 12.5]); assert.deepEqual(w.saved.results.map(r => r.weight), [null, 10, 12.5]); assert.equal(w.s.weight, null, "another exercise has its own"); w.s.home();
  w.reload(); w.s.open(3); assert.equal(w.s.weight, 12.5, "kept for next time"); w.s.home();
});
test("why a set ended and which version counted it are saved", () => {
  const w = session(); w.s.open(3); w.start(); w.reps(1); w.sign("OPEN_PALM"); w.start(); w.reps(1); w.s.finishSet(); w.start(); w.reps(1); for (let i = 0; i < 240 && w.s.screen === "working"; i++) w.feed(0);
  w.s.open(3); w.start(); w.reps(1); w.s.home(); w.s.end(); assert.deepEqual(w.rows.map(r => r.end), ["palm", "button", "idle", "left"]); assert.ok(w.rows.every(r => /^\d{4}-\d\d-\d\d\.\w+$/.test(r.version))); w.s.home();
});
test("a set carried on keeps its own weight", () => {
  const w = session(); w.s.open(3); w.s.weight = 10; w.start(); w.reps(1); w.sign("OPEN_PALM"); w.s.weight = 12; w.s.reopen(); assert.equal(w.s.weight, 10); w.s.finishSet(); assert.deepEqual(w.rows.map(r => r.weight), [10]); w.s.home();
});
test("weights can be added to sets saved before, and next time starts from them", () => {
  const w = session(), old = { time: w.clock - 9e8, exercise: "Dumbbell Bicep Curl", set: 1, reps: 9, good: 9, fix: "", side: "" }; w.rows = [old, { ...old, set: 2 }]; w.reload(); w.s.open(3); assert.equal(w.s.weight, null); assert.equal(w.s.lastTime.length, 2);
  w.s.weight = 8; w.s.reweigh(new Map([[w.s.saved[1], 11]])); assert.deepEqual(w.rows, [old, { ...old, set: 2, weight: 11 }]); assert.equal(w.s.weight, 11);
  w.s.weight = 12; w.s.reweigh(new Map([[w.s.saved[0], 9]])); assert.equal(w.s.weight, 12, "an older set changes nothing for the next one");
  w.s.weight = null; assert.equal(w.s.weight, null, "taking it off is remembered"); w.s.clearHistory(); assert.deepEqual(w.s.weights, {}); w.s.home();
});
test("swapping offers similar exercises first, and none that the routine already has", () => {
  const w = session(), part = e => e.group, ids = rows => rows.map(e => e.id); w.s.openSwap(0); assert.equal(w.s.screen, "swap");
  const { similar, others } = w.s.swaps(part), all = [...ids(similar), ...ids(others)];
  assert.deepEqual(ids(similar).slice(0, 3), ["lat-pulldown", "pull-up", "straight-arm-pulldown"]); assert.ok(ids(similar).includes("chin-up")); assert.ok(ids(others).includes("bent-over-row"));
  assert.ok(!all.includes("seated-cable-row")); assert.equal(new Set(all).size, all.length); assert.ok([...similar, ...others].every(e => e.group === "back"));
  for (const id of Object.keys(exercises)) { w.s.plan = { items: [{ options: [id] }] }; w.s.chosen = [id]; w.s.swapping = 0; const r = w.s.swaps(part); assert.equal(r.similar[0].id, id === ids(r.similar)[0] ? id : ""); assert.ok(r.similar.length > 1, id); }
});
test("a swap lasts for the workout, and through a restart and a changed routine", () => {
  const w = session(); w.s.openSwap(1); w.s.go(w.s.swapFrom); assert.equal(w.s.chosen[1], "seated-cable-row"); w.s.startWorkout(); w.s.openSwap(0); assert.equal(w.s.swapFrom, "ready"); w.s.swap("chin-up");
  assert.deepEqual([w.s.screen, w.s.exercise.id], ["ready", "chin-up"]); w.start(); assert.equal(w.s.canSwap(0), true); w.s.workout.part = [{ good: true, cues: [] }]; w.s.live = { ...w.s.live, reps: w.s.workout.part }; w.s.pause(); assert.equal(w.s.canSwap(0), false); w.s.finishSet(); assert.equal(w.s.canSwap(0), false);
  w.reload(); assert.equal(w.s.workout.ids[0], "chin-up"); w.s.replan(plan, ""); assert.deepEqual([w.s.workout.ids[0], w.s.set], ["chin-up", 2]);
  const it = id => ({ options: [id], sets: 3, reps: "10", weight: "" }); w.s.replan({ name: "New", items: [it("lat-pulldown"), it("chin-up")] }, ""); assert.deepEqual([w.s.workout.ids, w.s.index, w.s.set], [["lat-pulldown", "chin-up"], 1, 2]); w.s.home();
});
test("swapping the next exercise keeps the offer to carry on with the last set", () => {
  const w = session(); w.s.open(3); const sets = w.s.item.sets; for (let i = 0; i < sets; i++) { w.start(); w.reps(1); w.sign("OPEN_PALM"); }
  w.s.openSwap(w.s.index); w.s.swap("cable-curl"); assert.equal(w.s.last.index, 3); w.s.home();
});
