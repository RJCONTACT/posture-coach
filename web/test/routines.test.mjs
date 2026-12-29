// Run after web/build.mjs: node --test web/test/routines.test.mjs
import test from "node:test"; import assert from "node:assert/strict"; import { readFileSync } from "node:fs";
import { WebExercise, WebPlan } from "../dist/algorithm/algorithm.mjs"; import { Session } from "../dist/session.js"; import { asPlan, move, problem, read } from "../dist/routines.js";
const data = p => readFileSync(new URL(`../dist/data/${p}`, import.meta.url), "utf8"), { exercises: list, plans } = JSON.parse(data("index.json"));
const exercises = Object.fromEntries(Object.entries(list).map(([id, t]) => [id, new WebExercise(id, t)]));
const legs = { id: "a", name: "Leg day", items: [{ id: "bodyweight-squat", sets: 1, reps: 10 }, { id: "forward-lunge", sets: 1, reps: 8 }] };
test("a routine is done in order, then the workout ends", () => {
  const s = new Session({ name: "Other", items: [] }, exercises, { store: { load: () => [], save: () => {} } });
  s.use(asPlan(legs, exercises)); assert.equal(s.plan.name, "Leg day"); s.startWorkout(); assert.equal(s.exercise.id, "bodyweight-squat"); assert.equal(s.item.reps, "10");
  const finish = () => { s.startSet(); s.live = { ...s.live, reps: [{ good: true, cues: [] }] }; s.finishSet(); clearInterval(s.timer); };
  finish(); assert.equal(s.exercise.id, "forward-lunge"); while (s.screen !== "done") finish(); assert.ok(s.results.length >= 2);
});
test("a deleted exercise is left out", () => assert.deepEqual(asPlan({ ...legs, items: [...legs.items, { id: "own-1", sets: 3, reps: 5 }] }, exercises).items.map(i => i.options[0]), ["bodyweight-squat", "forward-lunge"]));
test("a routine needs a new name, an exercise and sensible numbers", () => {
  assert.equal(problem(legs, [legs]), ""); assert.match(problem({ ...legs, name: "" }, []), /name/); assert.match(problem({ ...legs, id: "b", name: "leg DAY" }, [legs]), /already/);
  assert.match(problem({ ...legs, items: [] }, []), /exercise/); assert.match(problem({ ...legs, items: [{ id: "x", sets: "0", reps: 5 }] }, []), /Sets/); assert.match(problem({ ...legs, items: [{ id: "x", sets: 3, reps: "" }] }, []), /Reps/);
});
test("damaged saves are skipped and order can change", () => {
  assert.deepEqual(read("oops"), { rows: [], active: "" }); assert.deepEqual(read(null), { rows: [], active: "" });
  assert.deepEqual(read(JSON.stringify({ rows: [legs, null, { id: 1 }], active: "gone" })), { rows: [legs], active: "" });
  assert.deepEqual(move([1, 2, 3], 2, -1), [1, 3, 2]); assert.deepEqual(move([1, 2], 0, -1), [1, 2]);
});
test("five routines come with the app, and every exercise in them is in the library", () => {
  const all = plans.map(p => new WebPlan(data(`plans/${p}.md`))); assert.ok(plans.includes("upper-body-pull")); assert.equal(new Set(all.map(p => p.name)).size, 5);
  for (const p of all) { assert.ok(p.items.length >= 4, p.name); assert.ok(p.items.every(i => i.options.every(o => exercises[o])), p.name); }
});
test("the routine that was open is remembered, a built-in one too", () => {
  assert.equal(read(JSON.stringify({ rows: [legs], active: "lower-body-and-abs" }), plans).active, "lower-body-and-abs"); assert.equal(read(JSON.stringify({ rows: [legs], active: "a" }), plans).active, "a");
});
