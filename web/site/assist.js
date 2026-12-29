// Changing routines with an assistant such as Gemini or Claude: copies them out, reads the answer and keeps what the person decides about it. Nothing is saved here.
import { WebKnown, askAgain, askAssistant, readAnswer, routinesAsText } from "./algorithm/algorithm.mjs";
export const LONGEST = 20001, SKIP = "";
/** The assistants that the page can open. */
export const ASSISTANTS = { GEMINI: { label: "Gemini", site: "https://gemini.google.com/app" }, CLAUDE: { label: "Claude", site: "https://claude.ai/new" } };
const known = (id, plan, builtIn) => new WebKnown(id, plan.name, plan.items.map(i => i.options?.[0] ?? i.id), plan.items.map(i => Number(i.sets)), plan.items.map(i => String(i.reps)), builtIn);
const kept = (k, id) => ({ id: k.id || id, name: k.name, items: k.items.map(x => ({ id: x.id, sets: x.sets, reps: x.reps })) });

export class Assist {
  /** [only] is the id of one routine to copy, or null for all. [weightOf] gives the kilograms for an exercise, or null. */
  constructor(builtIns, rows, exercises, weightOf, only = null) {
    const all = [...rows.map(r => [r.id, r, false]), ...Object.entries(builtIns).map(([id, p]) => [id, p, true])], at = only == null ? -1 : all.findIndex(([id]) => id === only);
    this.known = all.map(k => known(...k)); this.asked = at < 0 ? this.known : [this.known[at]]; this.only = at < 0 ? null : all[at][1].name; this.id = at < 0 ? null : only;
    const list = Object.values(exercises).filter(e => e.id !== "draft");
    this.names = list.map(e => [e.id, e.name]); this.lifted = list.filter(e => weightOf(e)).map(e => [e.id, String(weightOf(e))]);
    /** The routines as text, to tell whether the box holds something new. */
    this.given = this.text = routinesAsText(this.asked, this.names, this.lifted);
    this.check = null; this.error = ""; this.clear();
  }
  clear() { this.choices = {}; this.viewing = ""; this.replaced = new Set(); this.several = false; this.amounts = {}; }
  /** True once there is something to look at. */
  get answered() { return !!this.text.trim() && this.text.trim() !== this.given.trim(); }
  /** What to give to the assistant. */
  question() { return askAssistant(this.asked, this.names, this.lifted); }
  /** Asks for the same again, with only exercises that the app has. */
  again(p) { return askAgain(p.rows.filter(r => r.problem).map(r => r.problem.text), this.names); }
  answer(text) { this.text = text.slice(0, LONGEST); this.error = ""; }
  look() {
    this.error = ""; const c = readAnswer(this.text, this.known, this.names, this.lifted, Object.entries(this.choices), this.only ?? ""); this.check = c.previews.length ? c : null; this.found = c.found;
    if (!this.check) this.error = "Everything was left out, so there is nothing to change.";
  }
  /** Reads what is in the box. True when there is something to show: changes, or lines to put right. */
  read() {
    this.clear(); this.look(); this.several = (this.check?.previews.length ?? 0) > 1;
    if (!this.check) this.error = this.found ? "This is the same as what you have, so there is nothing to change."
      : this.text.includes("?") ? "No routine in that text. Answer the question there, then paste the reply that lists the exercises." : "No routine in that text. Paste the reply that lists the exercises.";
    return !!this.check;
  }
  /** The routine whose changes are on screen, or null for the list of all. */
  get preview() { return this.check?.previews.find(p => p.key === this.viewing) ?? (this.several ? null : this.check?.previews[0] ?? null); }
  /** Settles a problem with an exercise id or an amount, or leaves the line out with SKIP. */
  settle(key, choice) { this.choices[key] = choice; this.look(); }
  /** Takes the closest match for every exercise the app doesn't have. */
  useMatches(p) { for (const { problem } of p.rows) if (problem) this.choices[problem.key] = problem.options[0]; this.look(); }
  /** Puts a line back to how it was. */
  putBack(row) { for (const key of row.undo) this.choices[key] = SKIP; this.look(); }
  /** Keeps this routine as it is and carries on with the others. */
  drop(p) { this.choices[`drop ${p.key}`] = SKIP; this.viewing = ""; this.look(); }
  /** Whether a completely different routine takes the place of the old one. If not, it is saved next to it, so nothing is lost by accident. */
  decide(p, replace) { this.replaced[replace ? "add" : "delete"](p.key); this.viewing = ""; }
  /** The routines and weights as they would be after saving [previews], the ids of the routines in it, and what was saved in words. */
  result(previews, rows, weights, newId, replace = null) {
    const ready = previews.filter(p => p.ready), one = ready.length === 1 ? ready[0] : null;
    const keeps = ready.map(p => p.replaces && !(replace ?? this.replaced.has(p.key)) ? p.asNew : p.keep).filter(Boolean).map((k, i) => kept(k, newId(i)));
    return {
      rows: [...rows.map(r => keeps.find(k => k.id === r.id) ?? r), ...keeps.filter(k => !rows.some(r => r.id === k.id))], ids: keeps.map(k => k.id),
      weights: { ...weights, ...Object.fromEntries(ready.flatMap(p => p.weights.map(w => [w.id, w.kg]))) },
      said: !one ? `${ready.length} routines saved` : one.fresh || one.replaces ? `${keeps[0].name} saved` : `${one.changes} change${one.changes === 1 ? "" : "s"} saved`,
    };
  }
}
