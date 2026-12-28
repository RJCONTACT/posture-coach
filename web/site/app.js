import { WebExercise, WebMotion, WebPlan } from "./algorithm/algorithm.mjs";
import { Camera, load } from "./camera.js";
import { drawFigure } from "./figure.js";
import { Session } from "./session.js";
import { Teach, WANTED, checks, cleanName, without } from "./teach.js";

const app = document.getElementById("app"), KEY = "posture-coach-history", OWN = "posture-coach-exercises";
const esc = s => String(s).replace(/[&<>"]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
const cap = s => s[0].toUpperCase() + s.slice(1), $ = q => app.querySelector(q);
const store = { load: () => { try { return JSON.parse(localStorage.getItem(KEY)) || []; } catch { return []; } }, save: rows => localStorage.setItem(KEY, JSON.stringify(rows)) };
const say = text => { if (!window.speechSynthesis) return; speechSynthesis.cancel(); const u = new SpeechSynthesisUtterance(text); u.lang = "en-US"; speechSynthesis.speak(u); };
const text = async p => { const r = await fetch(p); if (!r.ok) throw new Error(p); return r.text(); };

const desk = matchMedia("(hover: hover) and (pointer: fine)").matches;   // a computer, not a phone
let teach = null, draft = { name: "", side: true, sets: 3, reps: 10 }, lesson = null, off = new Set(), formError = "";
let s, camera, motions = {}, drawn = "", showCamera = false, loaded = false, lock = null, started = performance.now();
const motion = ex => motions[ex.id] ||= new WebMotion(ex);
const button = (act, label, cls, extra = "") => `<button type="button" class="${cls}" data-act="${act}" ${extra}>${esc(label)}</button>`;
const ring = (part, inner, cls = "") => `<div class="ring ${cls}"><svg viewBox="0 0 100 100" aria-hidden="true"><defs><linearGradient id="blue" x2="1" y2="1"><stop stop-color="#7cc4ff"/><stop offset="1" stop-color="#2f6bff"/></linearGradient></defs><circle cx="50" cy="50" r="44"/><circle class="p" cx="50" cy="50" r="44" pathLength="100" stroke-dasharray="${Math.min(part, 1) * 100} 200" ${part > 0 ? "" : 'visibility="hidden"'}/></svg>${inner}</div>`;
const goal = () => parseInt(s.item.reps, 10) || 0;
const stats = done => `<div class="stats">${done == null ? "" : ring(0, `<b data-k="done">0</b><span>Done</span>`)}<div class="stat"><b>${esc(s.item.reps)}</b><span>Target</span></div><div class="stat"><b>${s.lastReps ?? "–"}</b><span>Last time</span></div></div>`;
const result = r => `<div class="card"><h2>${esc(r.exercise)}: ${r.good} of ${r.reps} good</h2><p class="quiet">${r.fix ? `Work on: ${esc(r.fix)}` : "No problems spotted"}</p></div>`;
const ownItem = o => ({ options: [o.id], sets: o.sets, reps: String(o.reps), weight: "" });
/** Reads people's own exercises. One that can't be read is skipped, not deleted. */
function loadOwn() {
  let rows = []; try { rows = JSON.parse(localStorage.getItem(OWN)) || []; } catch { /* nothing saved */ }
  s.own = []; for (const o of rows) try { s.exercises[o.id] = new WebExercise(o.id, o.text); delete motions[o.id]; s.own.push({ ...o, item: ownItem(o) }); } catch (e) { console.error(e); }
}
const saveOwn = rows => { localStorage.setItem(OWN, JSON.stringify(rows.map(({ id, text, sets, reps }) => ({ id, text, sets, reps })))); loadOwn(); };
const ownAt = i => s.own[i - s.plan.items.length];
const itemRow = (it, i) => { const id = s.idAt(i), ex = s.exercises[id]; return `<div class="item"><button type="button" class="open" data-act="open" data-i="${i}">${figure(ex.id, 'aria-hidden="true"')}<span class="grow"><b>${esc(ex.name)}</b><span class="quiet">${it.sets} sets of ${esc(it.reps)}${id === it.options[0] && it.weight ? ` · ${esc(it.weight)}` : ""}</span></span></button>${it.options.length > 1 ? button("swap", "Swap", "pill", `data-i="${i}" aria-label="Swap ${esc(ex.name)}"`) : ""}</div>`; };
const figure = (id, extra = "") => `<canvas data-ex="${id}" ${extra}></canvas>`;

const screens = {
  home: () => `<header class="row"><b class="grow">Posture Coach</b>${button("history", "History", "pill")}</header>
    <div class="hero row"><div class="grow"><p>Your workout</p><h1>${esc(s.plan.name)}</h1></div>${figure(s.chosen[0], 'data-tint aria-hidden="true"')}</div>
    ${s.plan.items.map(itemRow).join("")}
    <h2 class="day">Your own exercises</h2>${s.own.map((o, i) => itemRow(o.item, i + s.plan.items.length)).join("")}
    ${button("new", "Teach a new exercise", "pill wide")}
    <p class="quiet center">Proof of concept, not medical advice. Your camera picture stays on this device and is never saved.</p>
    <div class="bottom">${button("workout", "Start workout", "big")}</div>`,
  ready: () => { const ex = s.exercise, last = s.lastTime, detail = ex.camera.split(",").slice(1).join(",").trim(), sides = [...new Set(last.map(r => r.side))];
    return `${button("home", "Back to plan", "link")}<h1>${esc(ex.name)}</h1>
    <p class="quiet">Set ${s.set} of ${s.item.sets} · target ${esc(s.item.reps)} reps${s.side ? " each side" : ""}</p>${s.side ? `<p style="color:var(--accent)">${cap(s.side)} side first</p>` : ""}
    <p class="quiet">${last.length ? `Last time: ${sides.map(k => `${k} ${last.filter(r => r.side === k).map(r => r.reps).join(", ")}`.trim()).join("; ")} reps` : "First time doing this one"}</p>
    ${s.error ? `<p class="danger">${esc(s.error)}</p>` : ""}
    <div class="card show" style="margin-top:14px">${figure(ex.id, `data-play role="img" aria-label="Animation of ${esc(ex.name)}"`)}</div>
    <div class="card"><h2>${desk ? "Webcam position" : "Phone position"}</h2><p class="quiet">${desk ? "Step back until your whole body is in view, about 3 metres. Sound on helps, so you can hear the cues." : "Stand it upright 2 to 3 metres away, screen facing you."} ${ex.sideView ? "Turn your side to the camera" : "Face the camera"}${detail ? `, ${esc(detail)}` : ""}.</p></div>
    <div class="card"><h2>Hand signs</h2><p class="quiet">Hold a thumbs up to start counting. Hold up an open palm, fingers pointing up, to finish the set.</p></div>
    <div class="card"><ol class="quiet">${ex.steps.map(x => `<li>${esc(x)}</li>`).join("")}</ol></div>
    ${ownAt(s.index) ? `<div class="pair">${button("reteach", "Teach it again", "pill")}${button("remove", "Delete exercise", "pill danger")}</div>` : ""}
    <div class="bottom">${button("set", "Start set", "big")}</div>`; },
  new: () => `${button("home", "Back to plan", "link")}<h1>Teach a new exercise</h1>
    <p class="quiet" style="margin:6px 0 14px">Show the app ${WANTED} good reps and it learns the movement. It remembers joint angles, not video.</p>
    <form class="card" id="new" novalidate><label class="field">Name<input name="name" maxlength="40" autocomplete="off" value="${esc(draft.name)}" ${draft.id ? "readonly" : ""} placeholder="For example, Goblet Squat"></label>
    <fieldset><legend>Which way will you face?</legend><label><span>Side to the camera<small>Curls, rows, squats, push-ups</small></span><input type="radio" name="side" value="1" ${draft.side ? "checked" : ""}></label><label><span>Facing the camera<small>Lateral raises, overhead press</small></span><input type="radio" name="side" value="" ${draft.side ? "" : "checked"}></label></fieldset>
    <div class="pair"><label class="field">Sets<input name="sets" type="number" inputmode="numeric" min="1" max="20" value="${draft.sets}"></label><label class="field">Target reps<input name="reps" type="number" inputmode="numeric" min="1" max="100" value="${draft.reps}"></label></div>
    <p class="danger" role="alert" id="form-error">${esc(formError)}</p></form>
    <div class="card"><h2>Before you start</h2><p class="quiet">Do only reps you're sure are correct, because the app copies what it sees. Use a light weight. Keep your whole body in view, and if one arm or leg works alone, put it nearest the camera.</p></div>
    <div class="bottom">${button("teach", "Show it the movement", "big")}</div>`,
  teach: () => `<header class="row"><div class="grow"><h1>${esc(draft.name)}</h1></div><span class="watch"></span></header>
    <div class="stage"><video class="solo" playsinline muted autoplay aria-label="You, live"></video></div>
    <p class="cue" aria-live="polite"></p><p class="quiet hint"></p>
    <div class="stats">${ring(0, `<b data-k="done">0</b><span>Reps</span>`)}<div class="stat"><b>${WANTED}</b><span>Good reps to show</span></div></div>
    ${button("begin", "Start now", "big")}<div class="pair">${button("new", "Back", "pill")}${button("taught", "Finish", "pill")}</div>`,
  learnt: () => { const ex = s.exercises.draft; return `${button("new", "Back", "link")}<h1>${esc(ex.name)}</h1><p class="quiet">Learnt from ${lesson.reps} reps. One rep is ${esc(ex.rep)}.</p>
    <div class="card show" style="margin-top:14px">${figure("draft", `data-play role="img" aria-label="The movement it learnt"`)}</div>
    <div class="card"><h2>What it will watch for</h2><p class="quiet">Switch off anything that doesn't matter for this exercise.</p>${checks(lesson.text).map((c, i) => `<label>${esc(c.cue)}<input type="checkbox" data-act="check" data-i="${i}" ${off.has(c.line) ? "" : "checked"}></label>`).join("")}</div>
    <p class="danger" role="alert" id="form-error">${esc(formError)}</p>
    <div class="bottom">${button("keep", "Save exercise", "big")}${button("teach", "Teach it again", "link center")}</div>`; },
  working: () => `<header class="row"><div class="grow"><h1>${esc(s.exercise.name)}</h1>${s.side ? `<span style="color:var(--accent)">${cap(s.side)} side</span>` : ""}</div><span class="watch"></span></header>
    <div class="stage">${figure(s.exercise.id, `data-play data-live role="img" aria-label="Animation of ${esc(s.exercise.name)}"`)}<video playsinline muted autoplay aria-label="You, live"></video></div>
    <p class="cue" aria-live="polite"></p><p class="quiet hint"></p>${stats(0)}
    ${button("begin", "Start now", "big")}
    <details><summary>Set details</summary><div><b data-k="count"></b><p class="quiet">Set ${s.set} of ${s.item.sets}</p><label>Spoken cues<input type="checkbox" data-act="sound" ${s.sound ? "checked" : ""}></label></div></details>
    <div class="pair">${button("camera", "", "pill")}${button("finish", "", "pill")}</div>`,
  rest: () => `<div class="rest"><h1 ${s.side === "right" ? 'style="color:var(--accent)"' : ""}>${s.side === "right" ? "Switch to your right side" : "Rest"}</h1>${ring(1, `<b data-k="left"></b>`, "huge")}
    <p class="quiet">Camera is off. Set ${s.set} of ${s.item.sets}${s.side ? `, ${s.side} side,` : ""} comes next.${s.side && s.exercise.sideView ? ` Turn so your ${s.side} side is nearest the phone.` : ""}</p>${stats(null)}${s.results.length ? result(s.results.at(-1)) : ""}</div>
    ${button("set", "Start next set", "big")}${button("home", "End workout", "link center")}`,
  done: () => `<h1 style="margin:24px 0 16px">Workout done</h1>${s.results.map(result).join("")}<div class="bottom">${button("home", "Back to plan", "big")}</div>`,
  history: () => { const days = {}; s.saved.forEach(r => { const d = new Date(r.time).toLocaleDateString(undefined, { dateStyle: "full" }); (days[d] ||= []).push(r); });
    return `${button("home", "Back to plan", "link")}<h1>History</h1><p class="quiet">Saved only in this browser. ${navigator.standalone || matchMedia("(display-mode: standalone)").matches ? "" : "On iPhone, use Share, then Add to Home Screen, or Safari may clear it after a week away."}</p>
    ${s.saved.length ? "" : `<p style="margin-top:14px">Finish a set and it will show up here.</p>`}
    ${Object.entries(days).reverse().map(([d, rows]) => `<p class="quiet day">${esc(d)}</p>${[...new Set(rows.map(r => r.exercise))].map(n => `<div class="card"><h2>${esc(n)}</h2>${rows.filter(r => r.exercise === n).map(r => `<p>Set ${r.set}${r.side ? `, ${esc(r.side)}` : ""}: ${r.reps} reps, ${r.good} good</p>${r.fix ? `<p class="quiet">Work on: ${esc(r.fix)}</p>` : ""}`).join("")}</div>`).join("")}`).join("")}
    ${s.saved.length ? button("clear", "Delete history", "link danger center") : ""}`; },
};

const set = (el, v) => { if (el && el.textContent !== v) el.textContent = v; };
function update() {
  if (s.screen === "rest") { set($('[data-k="left"]'), String(s.restLeft)); $(".p").setAttribute("stroke-dasharray", `${s.restLeft / s.restTotal * 100} 200`); }
  if (s.screen === "teach") return updateTeach();
  if (s.screen !== "working") return;
  const { live, phase } = s, n = live.reps.length, waiting = phase === "waiting";
  const [cue, tone] = s.error ? [s.error, "bad"] : !loaded ? ["Loading the tracker", "dim"] : s.holding ? ["Keep holding", "good"] : phase === "getready" ? [`Get ready: ${s.startsIn}`, "good"]
    : live.cue ? [live.cue, "bad"] : !live.seen ? [live.missing ? `Can't see your ${live.missing}` : "Step into view", "dim"] : waiting ? ["Thumbs up to start", ""] : n ? ["Looking good", "good"] : ["Go", ""];
  const c = $(".cue"); set(c, cue); c.className = `cue ${tone}`;
  set($(".hint"), s.error ? "" : !loaded ? "About 30 MB, only the first time" : waiting ? "Hold it until the countdown starts" : phase === "getready" ? "Get into position" : "Hold up your open palm to finish");
  const w = $(".watch"); set(w, live.seen ? "Watching" : "Looking for you"); w.classList.toggle("on", live.seen);
  $(".stage").classList.toggle("bad", !!live.part); $("video").classList.toggle("shown", showCamera);
  set($('[data-k="done"]'), String(n)); const p = $(".p"); p.setAttribute("stroke-dasharray", `${goal() ? Math.min(n / goal(), 1) * 100 : 0} 200`); p.setAttribute("visibility", n ? "visible" : "hidden");
  set($('[data-k="count"]'), `${n} reps, ${live.reps.filter(r => r.good).length} good`);
  $('[data-act="begin"]').hidden = !waiting; $("details").hidden = waiting;
  set($('[data-act="camera"]'), showCamera ? "Hide camera" : "Show camera"); set($('[data-act="finish"]'), n ? "Finish set" : "Stop");
}
function updateTeach() {
  const { phase } = teach, n = teach.reps, waiting = phase === "waiting", c = $(".cue"), w = $(".watch"), p = $(".p");
  const [cue, tone] = teach.error ? [teach.error, "bad"] : !loaded ? ["Loading the tracker", "dim"] : teach.holding ? ["Keep holding", "good"] : phase === "getready" ? [`Hold still: ${teach.startsIn}`, "good"]
    : !teach.seen ? ["Step into view", "dim"] : waiting ? ["Thumbs up to start", ""] : n >= WANTED ? ["Show your palm to finish", "good"] : ["Do slow, full reps", ""];
  set(c, cue); c.className = `cue ${tone}`;
  set($(".hint"), teach.error ? "" : !loaded ? "About 30 MB, only the first time" : waiting ? "Get into the starting position first" : phase === "getready" ? "Stay in the starting position" : n < 3 ? "It needs at least 3 matching reps" : "Hold up your open palm to finish");
  set(w, teach.seen ? "Watching" : "Looking for you"); w.classList.toggle("on", teach.seen);
  set($('[data-k="done"]'), String(n)); p.setAttribute("stroke-dasharray", `${Math.min(n / WANTED, 1) * 100} 200`); p.setAttribute("visibility", n ? "visible" : "hidden");
  $('[data-act="begin"]').hidden = !waiting; $('[data-act="taught"]').hidden = phase !== "learning";
}
/** Reads the form. Returns false, with a message on screen, when something is missing. */
function readForm() {
  const form = $("#new"); if (!form) return true;
  const v = new FormData(form), whole = (k, max) => { const n = Number(v.get(k)); return Number.isInteger(n) && n >= 1 && n <= max ? n : null; };
  Object.assign(draft, { name: cleanName(v.get("name")), side: !!v.get("side"), sets: whole("sets", 20) ?? draft.sets, reps: whole("reps", 100) ?? draft.reps });
  const taken = Object.values(s.exercises).some(e => e.id !== "draft" && e.id !== draft.id && e.name.toLowerCase() === draft.name.toLowerCase());
  formError = !draft.name ? "Give the exercise a name." : taken ? "There is already an exercise with that name." : !whole("sets", 20) ? "Sets must be between 1 and 20." : !whole("reps", 100) ? "Target reps must be between 1 and 100." : "";
  set($("#form-error"), formError); return !formError;
}
const speak = text => { if (s.sound) say(text); };
function startTeaching() {
  if (!readForm()) return;
  lesson = null; off = new Set();
  teach = new Teach(draft, { say: speak, changed: () => s.screen === "teach" && render(), done: r => {
    if (r.problem) { formError = r.problem; return s.go("new"); }
    lesson = r; formError = ""; s.exercises.draft = new WebExercise("draft", r.text); delete motions.draft; s.go("learnt");
  } });
  s.go("teach");
}
function keepLesson() {
  const old = s.own.find(o => o.id === draft.id), row = { id: draft.id || `own-${Date.now()}`, text: without(lesson.text, [...off]), sets: draft.sets, reps: draft.reps };
  try { saveOwn(old ? s.own.map(o => o === old ? row : o) : [...s.own, row]); } catch { formError = "This exercise could not be saved. Your browser may be in private mode."; return set($("#form-error"), formError); }
  s.open(s.plan.items.length + s.own.findIndex(o => o.id === row.id));
}
const filming = () => s.screen === "working" || s.screen === "teach";
const stills = () => app.querySelectorAll("canvas[data-ex]:not([data-play])").forEach(c => { const ex = s.exercises[c.dataset.ex]; drawFigure(c, motion(ex), ex.works, { p: .6, tint: "tint" in c.dataset ? [255, 255, 255] : null }); });

function render() {
  // Rebuild the page only when the screen itself changes; otherwise just refresh the numbers.
  const key = [s.screen, s.index, s.set, s.side, s.screen === "home" ? [s.chosen, s.own.length] : "", s.screen === "history" ? s.saved.length : ""].join();
  if (key !== drawn) {
    const moved = drawn.split(",")[0] !== s.screen; drawn = key;
    if (!filming()) camera.stop();
    app.className = filming() ? "work" : ""; app.innerHTML = screens[s.screen]();
    if (moved) scrollTo(0, 0);
    stills();
    if (s.screen === "ready" || s.screen === "new") load().catch(() => {});
    if (filming()) watch();
    awake();
  }
  update();
}
function watch() { loaded = false; load().then(() => { loaded = true; update(); }, () => {}); camera.start($("video")); }
/** Keeps the screen on during a workout. */
async function awake() {
  const want = (filming() || s.screen === "rest") && document.visibilityState === "visible";
  if (want && !lock) { try { lock = await navigator.wakeLock.request("screen"); lock.addEventListener("release", () => { lock = null; }); } catch { lock = null; } }
  else if (!want && lock) { lock.release(); lock = null; }
}

const actions = {
  history: () => s.go("history"), open: b => { s.results = []; s.open(+b.dataset.i); }, swap: b => { const i = b.dataset.i; s.swap(+i); $(`[data-act="swap"][data-i="${i}"]`).focus(); },
  workout: () => s.startWorkout(), home: () => { speechSynthesis?.cancel(); s.home(); }, set: () => { navigator.storage?.persist?.(); s.startSet(); }, begin: () => s.screen === "teach" ? teach.begin() : s.begin(),
  new: () => { if (s.screen === "home") draft = { name: "", side: true, sets: 3, reps: 10 }; formError = ""; s.go("new"); }, teach: startTeaching, taught: () => teach.finish(), keep: keepLesson,
  check: b => { const { line } = checks(lesson.text)[+b.dataset.i]; if (b.checked) off.delete(line); else off.add(line); },
  reteach: () => { const o = ownAt(s.index); draft = { id: o.id, name: s.exercise.name, side: s.exercise.sideView, sets: o.sets, reps: o.reps }; formError = ""; s.go("new"); },
  remove: () => { if (confirm(`Delete ${s.exercise.name}? Its history stays. This can't be undone.`)) { const o = ownAt(s.index); s.index = 0; saveOwn(s.own.filter(x => x !== o)); s.home(); } },
  camera: () => { showCamera = !showCamera; update(); }, finish: () => s.live.reps.length ? s.finishSet() : s.home(), sound: b => { s.sound = b.checked; },
  clear: () => { if (confirm("Delete all history? Every saved set in this browser will be removed. This can't be undone.")) s.clearHistory(); },
};
app.addEventListener("click", e => { const b = e.target.closest("[data-act]"); if (b) actions[b.dataset.act](b); });
// Phones stop the camera when the page is hidden, so start it again on return.
document.addEventListener("visibilitychange", () => { if (!s) return; if (document.visibilityState === "hidden") camera.stop(); else if (filming() && !(s.screen === "teach" ? teach : s).error) camera.start($("video")); awake(); });
addEventListener("resize", () => s && stills());

let lastDraw = 0;
function animate(now) {
  // About 24 pictures a second is smooth enough and easier on the battery.
  if (now - lastDraw > 40) { lastDraw = now; const c = $("canvas[data-play]");
    if (c) { const ex = s.exercises[c.dataset.ex], ms = now - started; drawFigure(c, motion(ex), ex.works, { p: (1 - Math.cos(2 * Math.PI * ms / 3600)) / 2, sway: 8 * Math.sin(2 * Math.PI * ms / 14000), mirrored: s.side === "right", wrong: "live" in c.dataset ? s.live.part : null }); } }
  requestAnimationFrame(animate);
}

try {
  const list = JSON.parse(await text("data/index.json"));
  const exercises = Object.fromEntries(await Promise.all(list.exercises.map(async id => [id, new WebExercise(id, await text(`data/exercises/${id}.md`))])));
  s = new Session(new WebPlan(await text(`data/plans/${list.plan}.md`)), exercises, { store, say, changed: () => render() });
  camera = new Camera((t, body, sign) => (s.screen === "teach" ? teach : s).onBody(t, body, sign), m => (s.screen === "teach" ? teach : s).onError(m));
  loadOwn(); render(); requestAnimationFrame(animate);
  app.addEventListener("submit", e => { e.preventDefault(); startTeaching(); });
} catch (e) { console.error(e); app.textContent = "Posture Coach couldn't load. Check your connection and reload the page."; }
