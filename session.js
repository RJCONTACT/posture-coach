// What happens in a workout: which set is next, when counting starts and stops, and what is saved.
// It mirrors CoachModel.kt in the Android app. Counting itself is the shared algorithm in /core.
import { WebCoach, WebHold } from "./algorithm/algorithm.mjs";

export const REST = 75, SWITCH = 20, READY = 3, LIFT_MS = 700;
const day = t => { const d = new Date(t); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`; };
const nobody = { seen: false, missing: null, reps: [], part: null, cue: null, setDone: false };

export class Session {
  /** [store] has load() and save(rows). [say] speaks. [changed] is called after anything on screen may differ. */
  constructor(plan, exercises, { store, say = () => {}, changed = () => {}, now = () => Date.now() }) {
    Object.assign(this, { plan, exercises, store, now, changed, sound: true });
    this.say = s => { if (this.sound) say(s); };
    this.chosen = plan.items.map(i => i.options[0]); this.saved = store.load(); this.results = [];
    this.picked = null;   // one exercise chosen from the library, done on its own
    this.restSeconds = REST;
    this.own = [];   // exercises people taught, each { id, text, item }
    this.screen = "home"; this.index = 0; this.set = 1; this.side = null; this.live = nobody; this.phase = "waiting"; this.error = null; this.restLeft = 0; this.startsIn = 0; this.holding = false;
  }
  /** The planned workout, then people's own exercises, which are done one at a time. */
  get items() { return [...this.plan.items, ...this.own.map(o => o.item), ...(this.picked ? [this.picked] : [])]; }
  get item() { return this.items[this.index]; }
  idAt(i) { return this.chosen[i] ?? this.items[i]?.options[0]; }
  get exercise() { return this.exercises[this.idAt(this.index)]; }
  /** One day is one session. These are the sets from the last earlier day with this exercise. */
  get lastTime() {
    const earlier = this.saved.filter(r => r.exercise === this.exercise.name && day(r.time) < day(this.now())), last = earlier.map(r => day(r.time)).sort().pop();
    return earlier.filter(r => day(r.time) === last);
  }
  get lastReps() { return this.lastTime.filter(r => r.set === this.set && r.side === (this.side || "")).pop()?.reps ?? null; }

  /** Switches to another workout. */
  use(plan) { this.plan = plan; this.chosen = plan.items.map(i => i.options[0]); this.picked = null; this.index = 0; }
  go(screen) { this.screen = screen; this.changed(); }
  swap(i) { const o = this.plan.items[i].options; this.chosen[i] = o[(o.indexOf(this.chosen[i]) + 1) % o.length]; this.changed(); }
  open(i) { clearInterval(this.timer); this.index = i; this.set = 1; this.side = this.exercise.eachSide ? "left" : null; this.error = null; this.go("ready"); }
  pick(id, sets = 3, reps = "10") { this.results = []; this.picked = { options: [id], sets, reps, weight: "" }; this.open(this.items.length - 1); }
  startWorkout() { this.results = []; this.open(0); }
  home() { clearInterval(this.timer); if (this.coach) this.keep(); this.coach = null; this.go("home"); }
  clearHistory() { this.saved = []; this.store.save([]); this.changed(); }

  keep() {
    const reps = this.live.reps;
    if (!reps.length) return null;
    const count = {}; reps.forEach(r => r.cues.forEach(c => { count[c] = (count[c] || 0) + 1; }));
    const fix = Object.keys(count).sort((a, b) => count[b] - count[a])[0] || "", good = reps.filter(r => r.good).length;
    const result = { exercise: this.exercise.name + (this.side ? `, ${this.side}` : ""), reps: reps.length, good, fix };
    this.results.push(result);
    this.saved.push({ time: this.now(), exercise: this.exercise.name, set: this.set, reps: reps.length, good, fix, side: this.side || "" });
    try { this.store.save(this.saved); } catch { this.error = "This set could not be saved. Your browser may be in private mode."; }
    return result;
  }

  startSet() {
    clearInterval(this.timer);
    this.coach = new WebCoach(this.exercise, this.side); this.live = nobody; this.error = null; this.spoken = null; this.spokenAt = 0; this.unseen = 0;
    this.phase = "waiting"; this.thumb = new WebHold("THUMB_UP"); this.palm = new WebHold("OPEN_PALM"); this.holding = false; this.ends = [];
    this.say(`${this.exercise.name}, set ${this.set}${this.side ? `, ${this.side} side` : ""}. Thumbs up to start.`);
    this.go("working");
  }
  /** Starts the short countdown, after a thumbs up or a tap. */
  begin() {
    if (this.screen !== "working" || this.phase !== "waiting") return;
    this.phase = "getready"; this.goAt = -1; this.startsIn = READY; this.holding = false;
    this.say("Get ready. Three, two, one."); this.changed();
  }
  onBody(t, body, sign = null) {
    if (this.screen !== "working") return;
    if (this.phase === "getready") {
      if (this.goAt < 0) this.goAt = t + READY * 1000;
      this.startsIn = Math.max(0, Math.ceil((this.goAt - t) / 1000));
      // Whatever moved before now was not part of the set.
      if (t >= this.goAt) { this.phase = "counting"; this.coach = new WebCoach(this.exercise, this.side); this.say("Go"); }
    }
    const seen = this.coach.frame(t, body);
    this.live = this.phase === "counting" ? seen : { ...nobody, seen: seen.seen, missing: seen.missing };
    if (this.phase === "waiting") { const start = this.thumb.see(t, sign); this.holding = this.thumb.holding; if (start) this.begin(); }
    if (this.phase === "counting") {
      while (this.ends.length < this.live.reps.length) this.ends.push(t);
      const stop = this.palm.see(t, sign); this.holding = this.palm.holding;
      if (stop) {
        // Letting go and lifting the hand can look like one more rep.
        const real = this.ends.filter(e => e <= this.palm.since - LIFT_MS).length;
        this.live = { ...nobody, seen: true, reps: this.live.reps.slice(0, real) };
        return this.finishSet();
      }
    }
    const { cue, missing } = this.live;
    if (!cue || this.holding) this.spoken = null;
    else if (cue !== this.spoken && t - this.spokenAt > 2500) { this.say(cue); this.spoken = cue; this.spokenAt = t; }
    if (this.live.seen) this.unseen = 0;
    else if (!this.unseen) this.unseen = t;
    else if (t - this.unseen > 5000) { this.say(missing ? `I can't see your ${missing}` : "I can't see you"); this.unseen = t + 10000; }
    if (this.live.setDone) this.finishSet(); else this.changed();
  }
  onError(message) { if (this.screen === "working") { this.error = message; this.say(message); this.changed(); } }

  finishSet() {
    const r = this.keep(); this.coach = null; this.holding = false;
    if (!r) { this.say("No reps counted"); return this.go("ready"); }
    this.say(`Set done. ${r.reps} reps, ${r.good} good.${r.fix ? ` Next time: ${r.fix}.` : ""}`);
    if (this.side === "left") { this.side = "right"; this.rest(SWITCH); }
    else if (this.set < this.item.sets) { this.set++; if (this.side) this.side = "left"; this.rest(this.restSeconds); }
    else if (this.index < this.plan.items.length - 1) this.open(this.index + 1);
    else this.go("done");
  }
  rest(seconds) {
    // Measured against the clock, because browsers slow timers down.
    this.restEnd = this.now() + seconds * 1000; let warned = seconds <= 10;
    this.restLeft = this.restTotal = seconds; this.go("rest");
    this.timer = setInterval(() => {
      this.restLeft = Math.max(0, Math.ceil((this.restEnd - this.now()) / 1000));
      if (this.restLeft > 10) warned = false;
      else if (!warned) { warned = true; this.say("Ten seconds"); }
      if (!this.restLeft) this.startSet(); else this.changed();
    }, 250);
  }
  /** Makes this one rest longer or shorter. Taking off more than is left starts the next set. */
  addRest(seconds) {
    if (this.screen !== "rest") return;
    this.restEnd += seconds * 1000; this.restLeft = Math.max(0, Math.ceil((this.restEnd - this.now()) / 1000)); this.restTotal = Math.max(this.restTotal, this.restLeft);
    if (!this.restLeft) this.startSet(); else this.changed();
  }
}
