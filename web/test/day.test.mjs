import test from "node:test";
import assert from "node:assert/strict";
import { dayText } from "../dist/day.js";

test("a day copies as text, the same as in the Android app", () => {
  const row = (set, weight) => ({ exercise: "Hammer Curl", set, reps: 10, good: 9, fix: "Slow down", side: "", weight });
  assert.equal(dayText("Monday", [row(1, 10), { exercise: "Split Squat", set: 1, reps: 1, good: 1, fix: "", side: "left", weight: 12.5 }, row(2, null)]),
    "OneMore workout, Monday\n\nHammer Curl\nSet 1: 10 reps at 10 kg, 9 with good form. Work on: Slow down\nSet 2: 10 reps, 9 with good form. Work on: Slow down\n\nSplit Squat\nSet 1, left: 1 rep at 12.5 kg, 1 with good form");
});
