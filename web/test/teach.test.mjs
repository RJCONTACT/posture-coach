// Run after web/build.mjs: node --test web/test/teach.test.mjs
import test from "node:test"; import assert from "node:assert/strict"; import { readFileSync } from "node:fs";
import { WebBody, WebCoach, WebExercise, WebMotion } from "../dist/algorithm/algorithm.mjs"; import { CATEGORIES, Teach, bodyPart, checks, cleanName, without } from "../dist/teach.js";
const load = id => new WebExercise(id, readFileSync(new URL(`../dist/data/exercises/${id}.md`, import.meta.url), "utf8"));
const curl = load("dumbbell-bicep-curl"), wave = i => (1 - Math.cos(2 * Math.PI * i / 33)) / 2;
function body(ex, p, lean = 0) {
  const q = new WebMotion(ex).pose(p, lean), pts = Array(33).fill(q[0]);
  [[11, 3], [13, 5], [15, 7], [17, 7], [19, 7], [23, 9], [25, 11], [27, 13]].forEach(([to, from]) => { pts[to] = q[from + 1]; pts[to + 1] = q[from]; });
  return new WebBody(pts.flatMap(v => [v[2], -v[1]]), pts.flatMap(v => [v[0], -v[1], -v[2]]), Array(33).fill(1));
}
function lesson() {
  const w = { said: [], t: 1000, result: null };
  w.teach = new Teach({ name: "Mine", side: true }, { say: x => w.said.push(x), changed() {}, done: r => { w.result = r; } });
  w.feed = (p, sign = null) => { if (w.teach.phase !== "over") w.teach.onBody(w.t, body(curl, p), sign); w.t += 90; };
  w.start = () => { for (let i = 0; i < 20; i++) w.feed(0, "THUMB_UP"); for (let i = 0; i < 36; i++) w.feed(0); };
  w.reps = n => { for (let r = 0; r < n; r++) for (let i = 0; i <= 33; i++) w.feed(wave(i)); for (let i = 0; i < 8; i++) w.feed(0); };
  w.palm = () => { for (let i = 0; i < 20; i++) w.feed(0, "OPEN_PALM"); };
  return w;
}
const count = (ex, n, lean = 0) => { const c = new WebCoach(ex, null); let t = 0, live; const f = (p, l) => { live = c.frame(t, body(curl, p, l)); t += 90; }; for (let i = 0; i < 10; i++) f(0, 0); for (let r = 0; r < n; r++) for (let i = 0; i <= 33; i++) f(wave(i), lean * wave(i)); for (let i = 0; i < 6; i++) f(0, 0); return live.reps; };
test("thumbs up, five reps and a palm make a working exercise", () => {
  const w = lesson(); w.start(); assert.equal(w.teach.phase, "learning"); w.reps(5); assert.equal(w.teach.reps, 5); w.palm();
  assert.equal(w.result.problem ?? null, null); assert.equal(w.result.reps, 5);
  const ex = new WebExercise("own-1", w.result.text); assert.equal(ex.name, "Mine");
  assert.deepEqual([count(ex, 6).length, count(ex, 6).filter(r => r.good).length], [6, 6]); assert.ok(count(ex, 3, -40).every(r => !r.good));
});
test("a check that was switched off no longer complains", () => {
  const w = lesson(); w.start(); w.reps(5); w.palm(); const all = checks(w.result.text); assert.ok(all.length >= 3);
  const ex = new WebExercise("own-1", without(w.result.text, all.map(c => c.line))); assert.equal(checks(without(w.result.text, all.map(c => c.line))).length, 0);
  const reps = count(ex, 3, -40); assert.equal(reps.length, 3); assert.ok(reps.every(r => r.good));
});
test("too few reps gives advice, not an exercise", () => { const w = lesson(); w.start(); w.reps(2); w.palm(); assert.ok(w.result.problem); assert.equal(w.result.text ?? null, null); });
test("names cannot break the exercise file", () => { assert.equal(cleanName("  # My | squat\n## Rep  "), "My squat Rep"); assert.equal(cleanName("x".repeat(99)).length, 40); assert.equal(cleanName("|#"), ""); });
test("categories are found under the right body part", () => {
  for (const [c, part] of [["Upper chest", "chest"], ["lower CHEST", "chest"], ["Legs", "legs"], ["Glutes", "legs"], ["Triceps", "arms"], ["Forearms", "arms"], ["Lower back", "back"], ["Rear delts", "shoulders"], ["Abs", "core"], ["Full body", null], ["Cardio", null], ["Yoga", null]]) assert.equal(bodyPart(c), part, c);
  assert.equal(new Set(CATEGORIES).size, CATEGORIES.length);
});
