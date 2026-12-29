// Run after web/build.mjs: node --test web/test/assist.test.mjs. The rules themselves are tested in core, in AnswerTest.kt.
import test from "node:test"; import assert from "node:assert/strict"; import { readFileSync } from "node:fs";
import { WebExercise, WebPlan } from "../dist/algorithm/algorithm.mjs"; import { Assist } from "../dist/assist.js"; import { changes } from "../dist/preview.js"; import { muscles } from "../dist/html.js";
const data = p => readFileSync(new URL(`../dist/data/${p}`, import.meta.url), "utf8"), { exercises: list } = JSON.parse(data("index.json"));
const exercises = Object.fromEntries(Object.entries(list).map(([id, t]) => [id, new WebExercise(id, t)])), builtIns = { "": new WebPlan(data("plans/upper-body-pull.md")) };
const legs = { id: "a", name: "Leg day", items: [{ id: "barbell-back-squat", sets: 3, reps: 10 }, { id: "gone", sets: 3, reps: 10 }] }, core = { id: "b", name: "Core", items: [{ id: "sit-up", sets: 3, reps: 20 }] };
const open = only => new Assist(builtIns, [legs, core], exercises, e => e.id === "barbell-back-squat" ? 40 : null, only);
const ANSWER = "Here you go!\n\n# Leg day\n1. Barbell Back Squat: 4 x 10, 42.5 kg\n2. Forward Lunge: 3 x 12", rows = [legs, core], id = i => `new-${i}`;
const read = (text, only) => { const a = open(only); a.answer(text); return [a, a.read()]; }, page = (a, more = {}) => changes(a, exercises, { one: false, before: false, wide: false, assistant: "GEMINI", asked: "", ...more });
test("copied text holds all routines, or only the one asked for", () => {
  const all = open().question(); assert.ok(all.includes("# Upper Body Pull\n1. Lat Pulldown: 4 x 10-12\n")); assert.ok(all.includes("# Leg day\n1. Barbell Back Squat: 3 x 10, 40 kg\n\n# Core"));
  const one = open("a"); assert.equal(one.only, "Leg day"); assert.equal(one.text, "# Leg day\n1. Barbell Back Squat: 3 x 10, 40 kg"); assert.ok(!one.question().includes("# Core")); assert.equal(open("").only, "Upper Body Pull");
  assert.equal(one.answered, false); one.answer("x"); assert.equal(one.answered, true);
});
test("changes keep the other routines, and nothing given is altered", () => {
  const [a, ok] = read(ANSWER); assert.equal(ok, true); const p = a.preview; assert.equal(p.ready, true);
  const next = a.result([p], rows, { "sit-up": 5 }, id);
  assert.deepEqual(next.rows, [{ id: "a", name: "Leg day", items: [{ id: "barbell-back-squat", sets: 4, reps: 10 }, { id: "forward-lunge", sets: 3, reps: 12 }] }, core]);
  assert.deepEqual(next.weights, { "sit-up": 5, "barbell-back-squat": 42.5 }); assert.equal(legs.items[0].sets, 3); assert.deepEqual(next.ids, ["a"]); assert.equal(next.said, "2 changes saved");
});
test("one line can be put back", () => {
  const [a] = read(ANSWER); a.putBack(a.preview.rows.find(r => r.kind === "NEW")); assert.deepEqual(a.preview.rows.map(r => r.kind), ["CHANGED"]); assert.equal(a.preview.changes, 1);
  a.putBack(a.preview.rows[0]); assert.equal(a.preview.ready, false); assert.match(page(a), /disabled>Nothing to save/);
});
test("unknown exercises are chosen or left out, and a new routine gets an id", () => {
  const [a] = read("# Arms\n1. Hammer Curls: 3 x 12\n2. Moon Walk: 3 x 12"), bad = a.preview.rows.find(r => r.problem); assert.equal(a.preview.ready, false); assert.equal(bad.problem.text, "Moon Walk");
  assert.match(page(a), /Fix 1 problem to save/); a.settle(bad.problem.key, ""); assert.equal(a.preview.ready, true);
  const next = a.result([a.preview], rows, {}, id); assert.deepEqual(next.rows[2], { id: "new-0", name: "Arms", items: [{ id: "hammer-curl", sets: 3, reps: 12 }] }); assert.equal(next.said, "Arms saved");
});
test("the app's own routine is copied, never changed", () => {
  const [a] = read("# Upper Body Pull\n1. Lat Pulldown: 5 x 12\n2. Seated Cable Row: 4 x 12\n3. Face Pull: 3 x 15\n4. Dumbbell Bicep Curl: 3 x 12\n5. Hammer Curl: 3 x 12", ""), next = a.result([a.preview], rows, {}, id);
  assert.equal(next.rows.length, 3); assert.equal(next.rows[2].id, "new-0"); assert.notEqual(next.rows[2].name, "Upper Body Pull");
});
test("a completely different routine is saved next to the old one, or in its place", () => {
  const push = { id: "p", name: "Push day", items: [{ id: "push-up", sets: 3, reps: 10 }, { id: "dip", sets: 3, reps: 10 }] }, a = new Assist(builtIns, [push, core], exercises, () => null);
  a.answer("# Push day\n1. Hammer Curl: 3 x 12\n2. Face Pull: 3 x 15"); a.read(); const p = a.preview; assert.equal(p.replaces, true); assert.match(page(a), /Save as a new routine/);
  const both = a.result([p], [push, core], {}, id, false), one = a.result([p], [push, core], {}, id, true);
  assert.equal(both.rows.length, 3); assert.deepEqual(both.rows[0], push); assert.equal(one.rows.length, 2); assert.equal(one.rows[0].items[0].id, "hammer-curl");
});
test("several routines are listed, and each can be left out", () => {
  const [a] = read(`${ANSWER}\n\n# Core\n1. Sit-up: 4 x 20`); assert.equal(a.several, true); assert.equal(a.preview, null); assert.match(page(a), /Save all 2 routines/);
  a.viewing = a.check.previews[1].key; assert.equal(a.preview.name, "Core"); assert.match(page(a), /Leave this routine out/); a.drop(a.preview); assert.equal(a.check.previews.length, 1); assert.match(page(a), /Save Leg day/);
});
test("text without a routine and an answer with nothing new say so", () => {
  assert.match(read("Hello")[0].error, /^No routine in that text\. Paste/); assert.match(read("How many days?")[0].error, /Answer the question/); assert.match(read(open("a").text + "\n")[0].error, /same as what you have/);
});
test("every way to see a preview can be drawn", () => {
  const [a] = read("# Leg day\n1. Barbell Back Squat: 3 x 0\n2. Moon Walk: 3 x 12\n3. Forward Lunge: 3 x 12", "a");
  for (const view of [{}, { one: true }, { one: true, before: true }, { wide: true }]) { const html = page(a, view); assert.ok(html.includes("Leg day")); assert.ok(!/undefined|NaN|\[object/.test(html), html.match(/.{40}(undefined|NaN|\[object)/)?.[0]); }
});
test("side by side, both columns count from one", () => {
  const [a] = read(ANSWER, "a"), html = page(a, { wide: true }), right = html.split('<h2>After</h2>')[1]; assert.deepEqual([...right.matchAll(/class="n">(\d*)</g)].map(m => m[1]), ["1", "1", "2"]); assert.match(right, /Not in the routine/);
});
test("exercises people taught can be used too, and names are never read as code", () => {
  const text = readFileSync(new URL("../dist/data/exercises/hammer-curl.md", import.meta.url), "utf8").replace(/^# .+/, "# Cable <Fly>");
  const all = { ...exercises, "own-1": new WebExercise("own-1", text), draft: new WebExercise("draft", text.replace("Cable <Fly>", "Half taught")) }, a = new Assist(builtIns, [], all, () => null);
  assert.ok(a.question().includes("Cable <Fly>")); assert.ok(!a.question().includes("Half taught")); a.answer("# <b>X\n1. Cable <Fly>: 3 x 12"); a.read(); assert.equal(a.preview.keep.items[0].id, "own-1");
  const html = changes(a, all, { assistant: "GEMINI", asked: "" }); assert.ok(!html.includes("<Fly>")); assert.ok(!html.includes("<b>X"));
});
test("a routine's muscles are named and drawn", () => { const m = muscles([{ id: "barbell-back-squat", sets: 3 }], exercises); assert.match(m.label, /legs/i); assert.ok(m.front.includes(2)); });
