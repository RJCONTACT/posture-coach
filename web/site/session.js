// What happens in a workout: which set is next, when counting starts and stops, and what is saved.
// It mirrors CoachModel.kt in the Android app. Counting itself is the shared algorithm in /core.
import { swaps } from "./routines.js";
import { WebCoach, WebHold, spoken } from "./algorithm/algorithm.mjs";
import { VERSION } from "./version.js";

export const REST = 75, SWITCH = 20, READY = 8, CUE_GAP = 8000, NOTICE_GAP = 5000, LIFT_MS = 700, KEEP_MS = 12 * 3600 * 1000;
const day = t => { const d = new Date(t); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`; };
/** What to say when a set ended by itself. */
const ENDED = { idle: "You stopped moving, so the set ended.", away: "You were out of view, so the set ended." };
const nobody = { seen: false, missing: null, reps: [], part: null, cue: null, setDone: false, facing: false };

/** Reads a workout that was left unfinished. Returns null if it is damaged or uses an exercise that is gone. */
export function readWorkout(w, exercises) {
  try {
    const ok = w.items.length && w.ids.length === w.items.length && w.spots.length === w.items.length && w.ids.every(id => exercises[id]) && w.items[w.index]
      && w.items.every(i => i.sets > 0 && Array.isArray(i.options)) && w.spots.every(p => p.set > 0) && [...w.part, ...(w.last?.part ?? [])].every(r => Array.isArray(r.cues)) && (!w.last || w.items[w.last.index] && w.last.spot.set > 0) && Array.isArray(w.results) && w.at > 0;
    return ok ? w : null;
  } catch { return null; }
}

/**
 * [workout] is the one workout in progress, or null. It is saved after every rep, so closing the page loses nothing:
 * { from, key, name, items, ids, spots, index, part, last, results, at }
 * from is "routine", "library" or "own"; key is the routine's id; ids are the exercises chosen; spots says which set and side
 * comes next in each exercise; last is the set just finished, until another one starts; part holds the reps of a set that was started but not finished; at is when it last changed.
 */
export class Session {
  /** [store] has load(), save(rows), loadWorkout() and saveWorkout(workout). [say] speaks. [changed] is called after anything on screen may differ. [replace] asks whether to end the named workout and start another. */
  constructor(plan, exercises, { store, say = () => {}, changed = () => {}, now = () => Date.now(), replace = () => true }) {
    Object.assign(this, { plan, exercises, store, now, changed, replace, sound: true, key: "", workout: null });
    this.say = s => { if (this.sound) say(spoken(s)); };
    this.chosen = plan.items.map(i => i.options[0]); this.saved = store.load();
    this.weights = store.loadWeights?.() ?? {};   // kilograms by exercise id, used again next time; 0 means the person took it off
    this.restSeconds = REST; this.readySeconds = READY;
    this.own = [];   // exercises people taught, each { id, text, item }
    this.screen = "home"; this.live = nobody; this.phase = "waiting"; this.error = null; this.restLeft = 0; this.restPaused = false; this.startsIn = 0; this.holding = false;
  }
  get index() { return this.workout.index; }
  get spot() { return this.workout.spots[this.index]; }
  get set() { return this.spot.set; }
  get side() { return this.spot.side; }
  get item() { return this.workout.items[this.index]; }
  get exercise() { return this.exercises[this.workout.ids[this.index]]; }
  get results() { return this.workout?.results ?? []; }
  /** The workout in progress, if it belongs to the routine being shown. */
  get here() { const w = this.workout; return w?.from === "routine" && w.key === this.key ? w : null; }
  /** True once there is something to come back to. */
  get begun() { const w = this.workout; return !!w && (w.results.length > 0 || w.part.length > 0); }
  finished(i, w = this.workout) { return w.spots[i].set > w.items[i].sets; }
  get doneCount() { return this.workout.items.filter((_, i) => this.finished(i)).length; }
  /** The next exercise with sets left, looking past the end to ones that were jumped over. Not the skipped ones. Null when there is none. */
  get nextIndex() { const n = this.workout.items.length; for (let k = 1; k < n; k++) { const i = (this.index + k) % n; if (!this.finished(i) && !this.workout.spots[i].skipped) return i; } return null; }
  /** An exercise that was skipped is left out of this workout. It never comes back by itself, only when the person picks it. */
  skipped(i, w = this.workout) { return !!w.spots[i].skipped && !this.finished(i, w); }
  /** Skipped or not finished, in the order of the routine. */
  get pending() { return this.workout.items.map((_, i) => i).filter(i => !this.finished(i)); }
  get canSkip() { return this.workout.items.length > 1 && (this.nextIndex != null || !this.finished(this.index)); }
  /** Such as "Skipped · 1 of 3 sets done". */
  left(i) { const done = this.workout.spots[i].set - 1, sets = `${done} of ${this.workout.items[i].sets} sets done`; return this.skipped(i) ? (done ? `Skipped · ${sets}` : "Skipped") : done ? sets : "Not started"; }
  /** Goes to an exercise, also to one that was skipped. */
  goTo(i) { this.workout.index = i; delete this.workout.spots[i].skipped; this.persist(); }
  /** One day is one session. These are the sets from the last earlier day with this exercise. */
  get lastTime() {
    const earlier = this.saved.filter(r => r.exercise === this.exercise.name && day(r.time) < day(this.now())), last = earlier.map(r => day(r.time)).sort().pop();
    return earlier.filter(r => day(r.time) === last);
  }
  /** The lower end of the target, so 10 of "10-12". 0 when there is none. */
  get goal() { return parseInt(this.item.reps, 10) || 0; }
  get lastReps() { return this.lastTime.filter(r => r.set === this.set && r.side === (this.side || "")).pop()?.reps ?? null; }

  /**
   * The set to lift by: this same one if it had a weight, or else the last one that day that did. A day without weights doesn't hide an older one.
   * [same] is false when it was another set, [older] is true when it is from before the last time. Null when no weight was ever saved.
   */
  get lastWeight() {
    const lifted = this.saved.filter(r => r.exercise === this.exercise.name && r.side === (this.side || "") && r.weight > 0 && day(r.time) < day(this.now())), last = lifted.map(r => day(r.time)).sort().pop();
    if (!last) return null;
    const sets = lifted.filter(r => day(r.time) === last), same = sets.findLast(r => r.set === this.set);
    return { row: same ?? sets.at(-1), same: !!same, older: last !== day(this.lastTime[0].time) };
  }

  /** The weight for the next set of an exercise: what was entered, or else the weight of its newest set. Null when there is none. */
  weightOf(ex) { return (this.weights[ex.id] ?? this.saved.findLast(r => r.exercise === ex.name)?.weight) || null; }
  get weight() { return this.weightOf(this.exercise); }
  /** Sets already saved keep theirs. */
  set weight(kg) { this.putWeights({ ...this.weights, [this.exercise.id]: kg ?? 0 }); }
  putWeights(all) { this.weights = all; try { this.store.saveWeights?.(all); } catch { /* it still counts for this visit */ } }
  /** Puts right, or adds, the weight of sets in History. [changes] is a Map from a saved set to its weight. Throws when it can't be saved. */
  reweigh(changes) {
    const next = this.saved.map(r => changes.has(r) ? { ...r, weight: changes.get(r) } : r), old = this.saved; this.store.save(next); this.saved = next;
    // When the newest set of an exercise was put right, the next one starts from that.
    const stale = id => { const i = old.findLastIndex(r => r.exercise === this.exercises[id]?.name); return i >= 0 && (old[i].weight ?? null) !== (next[i].weight ?? null); };
    this.putWeights(Object.fromEntries(Object.entries(this.weights).filter(([id]) => !stale(id))));
  }

  /** Shows another routine. A workout in progress is not touched. */
  use(plan, key = "") { this.plan = plan; this.key = key; this.chosen = this.here ? [...this.here.ids] : plan.items.map(i => i.options[0]); }
  go(screen) { this.screen = screen; this.changed(); }
  /** An exercise can be swapped until its first set is started. */
  canSwap(i) { const w = this.here; return w ? w.spots[i].set === 1 && w.spots[i].side !== "right" && !(i === w.index && w.part.length) : !!this.plan.items[i]; }
  /** Opens the menu of exercises to put in this place of the routine. */
  openSwap(i) { if (!this.canSwap(i)) return; if (this.here) this.chosen = [...this.here.ids]; this.swapping = i; this.swapFrom = this.screen; this.error = null; this.go("swap"); }
  /** The similar exercises and the others for the same body part. */
  swaps(part) { return swaps(this.plan.items[this.swapping].options, this.exercises, this.chosen.filter((_, i) => i !== this.swapping), part); }
  /** Puts another exercise in this place, for this workout only. */
  swap(id) {
    const i = this.swapping, w = this.here;
    if (id !== this.chosen[i]) { this.chosen[i] = id; if (w) { w.ids[i] = id; w.spots[i] = this.first(id); if (w.last?.index === i) w.last = null; this.persist(); } }
    this.go(this.swapFrom);
  }
  first(id) { return { set: 1, side: this.exercises[id].eachSide ? "left" : null }; }

  persist() { const w = this.workout; if (w) w.at = this.now(); try { this.store.saveWorkout?.(this.begun ? w : null); } catch { /* it still counts for this visit */ } }
  /** Brings back a workout that was left unfinished. After half a day it is over, and its reps go to History. */
  restore() {
    const w = this.workout = readWorkout(this.store.loadWorkout?.(), this.exercises); if (!w) return;
    if (this.now() - w.at > KEEP_MS || w.items.every((_, i) => this.finished(i)) && !w.part.length) this.close(w.at);
  }
  /** Starts a new workout, unless another one is in progress and the person wants to keep it. */
  startNew(w, i) {
    if (this.begun && !this.replace(this.workout.name)) return false;
    this.close(); this.workout = { ...w, spots: w.ids.map(id => this.first(id)), index: i, part: [], last: null, results: [], at: this.now() }; this.show(); return true;
  }
  /** Opens one exercise of the routine being shown, in the workout in progress if there is one. */
  open(i) {
    if (!this.here) return this.startNew({ from: "routine", key: this.key, name: this.plan.name, items: this.plan.items.map(x => ({ options: x.options, sets: x.sets, reps: x.reps, weight: x.weight })), ids: [...this.chosen] }, i);
    if (i !== this.index) this.keepPart();
    this.goTo(i);
    this.show(); return true;
  }
  /** One exercise on its own. */
  pick(id, sets = 3, reps = "10", from = "library") {
    const w = this.workout; if (this.begun && w.from === from && w.ids[0] === id) { this.show(); return true; }
    return this.startNew({ from, key: "", name: this.exercises[id].name, items: [{ options: [id], sets, reps, weight: "" }], ids: [id] }, 0);
  }
  startWorkout() { return this.here && this.begun ? this.resume() : this.open(0); }
  /** Back into the workout, at the same set. */
  resume() { const to = this.nextIndex ?? this.pending[0]; if ((this.finished(this.index) || this.skipped(this.index)) && !this.workout.part.length && to != null) this.goTo(to); this.show(); return true; }
  /** The screen to be on before a set: Paused if it has reps already. */
  show() { clearInterval(this.timer); this.error = null; this.go(this.workout.part.length ? "paused" : "ready"); }
  /** Leaves this exercise out of today's workout. After the last one, the summary shows what was skipped. */
  skip() {
    if (!this.canSkip) return;
    clearInterval(this.timer); this.keepPart(); if (!this.finished(this.index)) this.spot.skipped = true;
    const next = this.nextIndex; if (next == null) { this.persist(); return this.end(); }
    this.workout.index = next; this.persist(); this.show();
  }

  /** Stops the set for now. Its reps are kept, and the camera goes off. */
  pause() {
    if (this.screen !== "working") return;
    this.hold(); this.say("Paused"); this.go("paused");
  }
  hold() { clearInterval(this.timer); if (this.coach) { this.workout.part = this.live.reps; this.persist(); } this.coach = null; this.holding = false; }
  /** Leaves the workout for another screen, to come back to later. */
  leave(screen) { this.hold(); if (!this.begun) this.workout = null; if (this.workout?.from === "routine" && screen === "plan") this.chosen = [...this.workout.ids]; this.go(screen); }
  home() { if (this.screen === "done") this.close(); this.leave("home"); }
  /** Shows what was done. The workout can still be continued from there if exercises are left. */
  end() { this.hold(); this.keepPart(); if (this.results.length) this.go("done"); else { this.close(); this.go("home"); } }
  /** Forgets the workout. Reps not saved yet go to History first. */
  close(time) { if (this.workout) this.keepPart(time); this.workout = null; this.persist(); }
  /** After a routine was changed: the same exercises keep their progress. */
  replan(plan, key) {
    const w = this.workout; if (w?.from !== "routine" || w.key !== key) return;
    const now = w.ids[w.index], planned = plan.items.map(i => i.options[0]);
    // A swap stays, unless the new routine has that exercise in a place of its own.
    const ids = plan.items.map(({ options: o }) => [w.ids[w.items.findIndex(x => x.options[0] === o[0])], ...o.filter(id => w.ids.includes(id))].find(id => id && (id === o[0] || !planned.includes(id))) ?? o[0]); if (!ids.includes(now)) this.keepPart();
    const spots = ids.map(id => w.spots[w.ids.indexOf(id)] ?? this.first(id));
    Object.assign(w, { name: plan.name, items: plan.items, ids, spots, index: Math.max(0, ids.indexOf(now)), last: null }); this.persist();
  }
  clearHistory() { this.saved = []; this.store.save([]); this.putWeights({}); this.changed(); }

  /** Saves the reps of the current set, if there are any, and moves this exercise on to its next side or set. */
  keepPart(time = this.now(), why = "left") {
    const reps = this.workout.part, { spot } = this;
    if (!reps.length) return null;
    this.error = null;
    const count = {}; reps.forEach(r => r.cues.forEach(c => { count[c] = (count[c] || 0) + 1; }));
    const fix = Object.keys(count).sort((a, b) => count[b] - count[a])[0] || "", good = reps.filter(r => r.good).length;
    const result = { exercise: this.exercise.name + (this.side ? `, ${this.side}` : ""), reps: reps.length, good, fix, weight: this.weight };
    this.workout.results.push(result);
    this.saved.push({ time, exercise: this.exercise.name, set: this.set, reps: reps.length, good, fix, side: this.side || "", weight: result.weight, end: why, version: VERSION });
    try { this.store.save(this.saved); } catch { this.error = "This set could not be saved. Your browser may be in private mode."; }
    this.workout.last = { index: this.index, spot: { ...spot }, part: reps };
    if (spot.side === "left") spot.side = "right"; else { spot.set++; if (spot.side) spot.side = "left"; }
    this.workout.part = []; this.persist();
    return result;
  }

  /** The set just finished, while it can still be carried on. */
  get last() { const w = this.workout; return w?.last && !w.part.length ? w.last : null; }
  /** Undoes the end of the last set, for when it ended by mistake. Its reps go on from where they were. */
  reopen() {
    const { last, workout: w } = this; if (!last) return;
    const row = this.saved.at(-1), { name } = this.exercises[w.ids[last.index]];
    if (row?.exercise === name && row.set === last.spot.set && row.side === (last.spot.side || "")) { this.saved.pop(); try { this.store.save(this.saved); } catch { /* it is still right on this page */ } }
    const { weight } = w.results.pop(); w.index = last.index; w.spots[w.index] = last.spot; w.part = last.part; w.last = null; this.persist();
    // The weight for the next set may have been changed since. This set goes on with its own.
    if (weight) this.weight = weight;
    this.startSet();
  }

  /** Starts a set, or carries on with a paused one. */
  startSet() {
    clearInterval(this.timer);
    this.base = this.workout.part; this.workout.last = null;
    this.coach = new WebCoach(this.exercise, this.side); this.live = { ...nobody, reps: this.base }; this.error = null; this.ended = null; this.spoken = null; this.spokenAt = -CUE_GAP; this.noticedAt = -NOTICE_GAP; this.unseen = 0;
    this.phase = "waiting"; this.thumb = new WebHold("THUMB_UP"); this.palm = new WebHold("OPEN_PALM"); this.holding = false; this.ends = this.base.map(() => -Infinity);
    this.say(`${this.exercise.name}, ${this.setName.toLowerCase()}${this.side ? `, ${this.side} side` : ""}. ${this.set === 1 && !this.base.length ? `${this.exercise.sideView ? "Turn your side to the camera" : "Face the camera"}. ` : ""}Thumbs up to ${this.base.length ? "continue" : "start"}.`);
    this.go("working");
  }
  get setName() { return this.set > this.item.sets ? "Extra set" : `Set ${this.set}`; }
  /** Starts the short countdown, after a thumbs up or a tap. */
  begin() {
    if (this.screen !== "working" || this.phase !== "waiting") return;
    this.phase = "getready"; this.goAt = -1; this.startsIn = this.readySeconds; this.holding = false;
    this.say(`Get ready.${this.live.facing ? " Turn your side to the camera." : ""}`); this.changed();
  }
  onBody(t, body, sign = null) {
    if (this.screen !== "working") return;
    if (this.phase === "getready") {
      if (this.goAt < 0) this.goAt = t + this.readySeconds * 1000;
      const left = Math.max(0, Math.ceil((this.goAt - t) / 1000));
      if (left !== this.startsIn && left > 0 && left <= 3) this.say(String(left));
      this.startsIn = left;
      // Whatever moved before now was not part of the set.
      if (t >= this.goAt) { this.phase = "counting"; this.coach = new WebCoach(this.exercise, this.side); this.say("Go"); }
    }
    const seen = this.coach.frame(t, body);
    const before = this.live.reps.length, reps = this.phase === "counting" ? [...this.base, ...seen.reps] : this.base;
    this.live = this.phase === "counting" ? { ...seen, reps } : { ...nobody, seen: seen.seen, missing: seen.missing, facing: seen.facing, reps };
    if (reps.length !== this.workout.part.length) { this.workout.part = reps; this.persist(); }
    if (this.phase === "waiting") { const start = this.thumb.see(t, sign); this.notice(t, this.thumb.holding, "Thumbs up seen"); if (start) this.begin(); }
    if (this.phase === "counting") {
      while (this.ends.length < this.live.reps.length) this.ends.push(t);
      const stop = this.palm.see(t, sign); this.notice(t, this.palm.holding, "Palm seen");
      if (stop) {
        // Letting go and lifting the hand can look like one more rep, when the arms are what counts.
        const real = !this.exercise.byArms ? this.ends.length : this.ends.filter(e => e <= this.palm.since - LIFT_MS).length;
        this.live = { ...nobody, seen: true, reps: this.live.reps.slice(0, real) };
        return this.finishSet("palm");
      }
    }
    const { cue, missing } = this.live, n = this.live.reps.length;
    // Counting aloud shows from a distance that reps are being seen. A correction is not talked over.
    if (n > before && n === this.goal) this.say(`${n}. Target reached.`);
    else if (n > before && t - this.spokenAt > 2000) this.say(String(n));
    if (!cue || this.holding) this.spoken = null;
    else if (cue !== this.spoken && t - this.spokenAt > CUE_GAP) { this.say(cue); this.spoken = cue; this.spokenAt = t; }
    if (this.live.seen) this.unseen = 0;
    else if (!this.unseen) this.unseen = t;
    else if (t - this.unseen > 5000) { this.say(missing ? `I can't see your ${missing}. Move back or tilt the camera.` : "I can't see you"); this.unseen = t + 10000; }
    if (this.live.setDone) this.finishSet(this.live.seen ? "idle" : "away"); else this.changed();
  }
  /** Says that a sign was seen, so nobody has to walk up to the screen to check. */
  notice(t, seen, words) {
    if (seen && !this.holding && t - this.noticedAt > NOTICE_GAP) { this.say(words); this.noticedAt = t; }
    this.holding = seen;
  }
  onError(message) { if (this.screen === "working") { this.error = message; this.say(message); this.changed(); } }

  /**
   * [why] is saved with the set, in the same words as the Android app: "palm" for the hand sign, "idle" when no more reps came,
   * "away" when they were out of view, "button" for Finish set, and "left" when they went on to something else or never came back.
   */
  finishSet(why = "button") {
    this.hold(); this.ended = ENDED[why] || null;
    const { side } = this, r = this.keepPart(this.now(), why);
    if (!r) { this.error = "No reps were counted. Check where the camera is, then try again."; this.say("I didn't count any reps."); return this.go("ready"); }
    const next = this.nextIndex, more = !this.finished(this.index), { error } = this;
    this.say(`${this.ended || "Set done."} ${r.reps} rep${r.reps === 1 ? "" : "s"}.${r.fix ? ` Next time: ${r.fix}.` : ""} ${side === "left" ? "Now your right side." : more ? `Rest for ${this.restSeconds} seconds.` : next != null ? `Next exercise: ${this.exercises[this.workout.ids[next]].name}.` : "Workout done."}`);
    if (side === "left") this.rest(SWITCH);
    else if (more) this.rest(this.restSeconds);
    else if (next != null) { this.workout.index = next; this.persist(); this.show(); if (error) { this.error = error; this.changed(); } }
    else this.go("done");
  }
  rest(seconds) {
    // Measured against the clock, because browsers slow timers down.
    this.restEnd = this.now() + seconds * 1000; let warned = seconds <= 10;
    this.restLeft = this.restTotal = seconds; this.restPaused = false; this.go("rest");
    this.timer = setInterval(() => {
      if (this.restPaused) return;
      this.restLeft = Math.max(0, Math.ceil((this.restEnd - this.now()) / 1000));
      if (this.restLeft > 10) warned = false;
      else if (!warned) { warned = true; this.say("Rest ends in ten seconds"); }
      if (!this.restLeft) this.startSet(); else this.changed();
    }, 250);
  }
  /** Makes this one rest longer or shorter. Taking off more than is left starts the next set. */
  addRest(seconds) {
    if (this.screen !== "rest") return;
    if (this.restPaused) this.restEnd = this.now() + this.restLeft * 1000;
    this.restEnd += seconds * 1000; this.restLeft = Math.max(0, Math.ceil((this.restEnd - this.now()) / 1000)); this.restTotal = Math.max(this.restTotal, this.restLeft);
    if (!this.restLeft) this.startSet(); else this.changed();
  }
  /** Holds the countdown where it is, or lets it run on. */
  toggleRest() {
    if (this.screen !== "rest") return;
    if (this.restPaused) this.restEnd = this.now() + this.restLeft * 1000;
    this.restPaused = !this.restPaused; this.changed();
  }
}
