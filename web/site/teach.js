// Teaching the app a new exercise: a thumbs up, a few good reps, an open palm. Learning itself is in /core.
import { WebHold, WebLearner } from "./algorithm/algorithm.mjs";
import { LIFT_MS } from "./session.js";

export const WANTED = 5;
export class Teach {
  /** [plan] is { name, side, sets, reps, id }. */
  constructor(plan, { say, changed, done, ready = 3 }) {
    Object.assign(this, { plan, changed, done, say, ready, phase: "waiting", reps: 0, seen: false, holding: false, startsIn: 0, error: null, checked: 0 });
    this.thumb = new WebHold("THUMB_UP"); this.palm = new WebHold("OPEN_PALM");
    say("Thumbs up when you're in the starting position.");
  }
  begin() { if (this.phase !== "waiting") return; this.phase = "getready"; this.goAt = -1; this.startsIn = this.ready; this.holding = false; this.say("Get into the starting position and stay still."); this.changed(); }
  onBody(t, body, sign = null) {
    this.seen = !!body; this.last = t;
    if (this.phase === "waiting") { const go = this.thumb.see(t, sign); this.holding = this.thumb.holding; if (go) this.begin(); }
    else if (this.phase === "getready") {
      if (this.goAt < 0) this.goAt = t + this.ready * 1000;
      const left = Math.max(0, Math.ceil((this.goAt - t) / 1000));
      if (left !== this.startsIn && left > 0 && left <= 3) this.say(String(left));
      this.startsIn = left;
      if (t >= this.goAt) { this.phase = "learning"; this.learner = new WebLearner(this.plan.side); this.say(`Go. Do ${WANTED} slow, full reps.`); }
    }
    if (this.phase === "learning") {
      this.learner.frame(t, body);
      if (t - this.checked > 500) {
        this.checked = t; const n = this.learner.reps();
        if (n !== this.reps) { this.reps = n; if (n === WANTED) this.say("That's enough. Show your palm to finish."); }
      }
      const stop = this.palm.see(t, sign); this.holding = this.palm.holding;
      if (stop) { this.learner.forgetAfter(this.palm.since - LIFT_MS); return this.finish(); }
    }
    this.changed();
  }
  finish() {
    if (this.phase !== "learning") return;
    this.phase = "over"; this.holding = false;
    const r = this.learner.learn(this.plan.name); this.learner = null;
    this.say(r.problem || `Learnt from ${r.reps} reps.`); this.done(r);
  }
  onError(message) { this.error = message; this.say(message); this.changed(); }
}

/** The checks in an exercise file, so they can be switched off one by one. */
export const checks = text => text.split("\n").filter(l => l.startsWith("- ") && l.includes("|")).map(line => ({ line, cue: line.split("|")[1].trim() }));
export const without = (text, lines) => text.split("\n").filter(l => !lines.includes(l)).join("\n");
export const GROUPS = ["legs", "chest", "back", "shoulders", "arms", "core"];
export const CATEGORIES = ["Legs", "Quads", "Hamstrings", "Glutes", "Calves", "Chest", "Upper chest", "Lower chest", "Back", "Upper back", "Lower back", "Shoulders", "Arms", "Biceps", "Triceps", "Forearms", "Core", "Full body", "Cardio"];
const WORDS = { legs: /leg|quad|hamstring|glute|calf|calves|thigh|hip/, chest: /chest|pec/, back: /back|lat\b|lats/, shoulders: /shoulder|delt/, arms: /arm|bicep|tricep/, core: /core|abs|abdom|oblique/ };
/** Which main body part a category belongs under, so "Upper chest" is found under Chest. Null when it is something else. */
export const bodyPart = c => GROUPS.find(g => WORDS[g].test(c.toLowerCase())) ?? null;
/** Names go into a one-line title, so anything that would break the file is taken out. */
export const cleanName = s => s.replace(/[\r\n|#]/g, " ").replace(/\s+/g, " ").trim().slice(0, 40);
