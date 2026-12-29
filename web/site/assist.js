// Changing routines with an assistant such as Gemini or Claude: copies them out, and reads the answer. Nothing is saved here.
import { WebKnown, askAssistant, readAnswer } from "./algorithm/algorithm.mjs";
export const LONGEST = 20001;
export const EXAMPLE = "# Leg day\n1. Barbell Back Squat: 4 x 10, 40 kg\n2. Forward Lunge: 3 x 12";
const known = (id, plan, builtIn) => new WebKnown(id, plan.name, plan.items.map(i => i.options?.[0] ?? i.id), plan.items.map(i => Number(i.sets)), plan.items.map(i => String(i.reps)), builtIn);

export class Assist {
  /** [only] is the id of one routine to copy, or null for all. [weightOf] gives the kilograms for an exercise, or null. */
  constructor(builtIns, rows, exercises, weightOf, only = null) {
    this.known = [...Object.entries(builtIns).map(([id, p]) => known(id, p, true)), ...rows.map(r => known(r.id, r, false))];
    const at = only == null ? -1 : [...Object.keys(builtIns), ...rows.map(r => r.id)].indexOf(only);
    this.asked = at < 0 ? this.known : [this.known[at]]; this.only = at < 0 ? null : (builtIns[only] ?? rows.find(r => r.id === only)).name;
    const all = Object.values(exercises).filter(e => e.id !== "draft");
    this.names = all.map(e => [e.id, e.name]); this.weights = all.filter(e => weightOf(e)).map(e => [e.id, String(weightOf(e))]);
    this.text = ""; this.choices = {}; this.check = null; this.error = ""; this.undo = null;
  }
  question() { return askAssistant(this.asked, this.names, this.weights); }
  look() { this.error = ""; this.check = readAnswer(this.text, this.known, this.names, this.weights, Object.entries(this.choices)); }
  /** True when there is something to show: changes, or lines to put right. */
  read(text) {
    this.text = text.slice(0, LONGEST); this.choices = {}; this.look(); const c = this.check;
    if (c.problems.length || c.changes.length) return true;
    this.check = null; this.error = c.found ? "This is the same as what you have, so there is nothing to change." : `No routine was found in this text. It should look like this:\n\n${EXAMPLE}`;
    return false;
  }
  /** Settles a problem with an exercise id, or leaves the line out with "". */
  settle(key, choice) { this.choices[key] = choice; this.look(); }
  /** The routines and weights as they would be after saving. Routines that the answer doesn't mention stay as they are. */
  result(rows, weights, newId) {
    const keeps = this.check.keeps.map((k, i) => ({ id: k.id || newId(i), name: k.name, items: k.items.map(x => ({ id: x.id, sets: x.sets, reps: x.reps })) }));
    return { rows: [...rows.map(r => keeps.find(k => k.id === r.id) ?? r), ...keeps.filter(k => !rows.some(r => r.id === k.id))], weights: { ...weights, ...Object.fromEntries(this.check.weights.map(w => [w.id, w.kg])) } };
  }
}
