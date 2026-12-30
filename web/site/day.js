// One day of History, in the order it was done. The Android app copies the same text, from History.kt.
import { weightLabel } from "./algorithm/algorithm.mjs";
import { many } from "./html.js";

export const setLine = r => `Set ${r.set}${r.side ? `, ${r.side}` : ""}`;
/** The sets of each exercise, as [name, sets]. */
export const byExercise = rows => [...new Set(rows.map(r => r.exercise))].map(n => [n, rows.filter(r => r.exercise === n)]);
/** A day as plain text, to paste into a chat, notes or an assistant. */
export const dayText = (day, rows) => [`OneMore workout, ${day}`, ...byExercise(rows).map(([n, sets]) =>
  [n, ...sets.map(r => `${setLine(r)}: ${many(r.reps, "rep")}${r.weight ? ` at ${weightLabel(r.weight)}` : ""}, ${r.good} with good form${r.fix ? `. Work on: ${r.fix}` : ""}`)].join("\n"))].join("\n\n");
