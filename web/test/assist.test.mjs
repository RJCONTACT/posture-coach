// Run after web/build.mjs: node --test web/test/assist.test.mjs. The rules themselves are tested in core, in AnswerTest.kt.
import test from "node:test"; import assert from "node:assert/strict"; import { readFileSync } from "node:fs";
import { WebExercise, WebPlan } from "../dist/algorithm/algorithm.mjs"; import { Assist, EXAMPLE } from "../dist/assist.js";
const data = p => readFileSync(new URL(`../dist/data/${p}`, import.meta.url), "utf8"), { exercises: list } = JSON.parse(data("index.json"));
const exercises = Object.fromEntries(Object.entries(list).map(([id, t]) => [id, new WebExercise(id, t)])), builtIns = { "": new WebPlan(data("plans/upper-body-pull.md")) };
const legs = { id: "a", name: "Leg day", items: [{ id: "barbell-back-squat", sets: 3, reps: 10 }, { id: "gone", sets: 3, reps: 10 }] }, core = { id: "b", name: "Core", items: [{ id: "sit-up", sets: 3, reps: 20 }] };
const open = only => new Assist(builtIns, [legs, core], exercises, e => e.id === "barbell-back-squat" ? 40 : null, only);
test("copied text holds all routines, or only the one asked for", () => {
  const all = open().question(); assert.ok(all.includes("# Upper Body Pull\n1. Lat Pulldown: 4 x 10-12\n")); assert.ok(all.includes("# Leg day\n1. Barbell Back Squat: 3 x 10, 40 kg\n\n# Core"));
  const one = open("a"); assert.equal(one.only, "Leg day"); assert.ok(!one.question().includes("# Core")); assert.equal(open("").only, "Upper Body Pull");
  assert.equal(open().read(all), false);
});
test("changes keep the other routines, and nothing given is altered", () => {
  const a = open(); assert.equal(a.read(EXAMPLE.replace("40 kg", "42.5 kg")), true); assert.equal(a.check.ready, true);
  const { rows, weights } = a.result([legs, core], { "sit-up": 5 }, i => `new-${i}`);
  assert.deepEqual(rows, [{ id: "a", name: "Leg day", items: [{ id: "barbell-back-squat", sets: 4, reps: 10 }, { id: "forward-lunge", sets: 3, reps: 12 }] }, core]);
  assert.deepEqual(weights, { "sit-up": 5, "barbell-back-squat": 42.5 }); assert.equal(legs.items[0].sets, 3);
});
test("unknown exercises are chosen or left out, and a new routine gets an id", () => {
  const a = open(); a.read("# Arms\n1. Hammer Curls: 3 x 12\n2. Moon Walk: 3 x 12"); assert.equal(a.check.ready, false); assert.deepEqual(a.check.problems.map(p => p.key), ["exercise moon walk"]);
  a.settle("exercise moon walk", ""); assert.equal(a.check.ready, true); assert.deepEqual(a.result([legs, core], {}, i => `new-${i}`).rows[2], { id: "new-0", name: "Arms", items: [{ id: "hammer-curl", sets: 3, reps: 12 }] });
});
test("text without a routine says what one looks like", () => { const a = open(); assert.equal(a.read("Hello"), false); assert.ok(a.error.includes(EXAMPLE)); assert.equal(a.read(EXAMPLE.replaceAll("x", "of")), true); });
test("exercises people taught can be used too", () => {
  const a = new Assist(builtIns, [], { ...exercises, "own-1": { id: "own-1", name: "Cable <Fly>" }, draft: { id: "draft", name: "Half taught" } }, () => null);
  assert.ok(a.question().includes("Cable <Fly>")); assert.ok(!a.question().includes("Half taught")); a.read("# X\n1. Cable <Fly>: 3 x 12"); assert.equal(a.check.keeps[0].items[0].id, "own-1");
});
