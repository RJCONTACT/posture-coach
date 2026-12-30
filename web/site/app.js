import { WebExercise, WebMotion, WebPlan, parseWeight, setsInWords, stepWeight, weightBefore, weightLabel, weightNumber } from "./algorithm/algorithm.mjs";
import { Camera, load } from "./camera.js";
import { drawFigure } from "./figure.js";
import { Session } from "./session.js";
import { ASSISTANTS, Assist, SKIP } from "./assist.js";
import { phone, back, bodyMap, button, cap, esc, figure, hero, icon, many, muscles } from "./html.js";
import { byExercise, dayText, setLine } from "./day.js";
import { changes } from "./preview.js";
import { MOST, NAMES, asPlan, move, problem, read } from "./routines.js";
import { CATEGORIES, GROUPS, Teach, WANTED, bodyPart, checks, cleanName, without } from "./teach.js";

const app = document.getElementById("app"), KEY = "posture-coach-history", OWN = "posture-coach-exercises", REST_KEY = "posture-coach-rest", READY_KEY = "posture-coach-ready", ROUTINES_KEY = "posture-coach-routines", WORKOUT_KEY = "posture-coach-workout", WEIGHTS_KEY = "posture-coach-weights", VIEW_KEY = "posture-coach-view", ASSISTANT_KEY = "posture-coach-assistant", LENS_KEY = "posture-coach-camera", APP_KEY = "posture-coach-app-seen", HINT_KEY = "posture-coach-hint-days";
const $ = q => app.querySelector(q);
const store = { loadWeights: () => { try { return JSON.parse(localStorage.getItem(WEIGHTS_KEY)) || {}; } catch { return {}; } }, saveWeights: w => localStorage.setItem(WEIGHTS_KEY, JSON.stringify(w)),
  load: () => { try { return JSON.parse(localStorage.getItem(KEY)) || []; } catch { return []; } }, save: rows => localStorage.setItem(KEY, JSON.stringify(rows)),
  loadWorkout: () => { try { return JSON.parse(localStorage.getItem(WORKOUT_KEY)); } catch { return null; } }, saveWorkout: w => w ? localStorage.setItem(WORKOUT_KEY, JSON.stringify(w)) : localStorage.removeItem(WORKOUT_KEY) };
const say = text => { if (!window.speechSynthesis) return; speechSynthesis.cancel(); const u = new SpeechSynthesisUtterance(text); u.lang = "en-US"; speechSynthesis.speak(u); };
const text = async p => { const r = await fetch(p); if (!r.ok) throw new Error(p); return r.text(); };

const wide = matchMedia("(min-width:900px)");   // room for two columns
const desk = matchMedia("(hover: hover) and (pointer: fine)").matches;   // a computer, not a phone
let teach = null, draft = { name: "", side: true, sets: 3, reps: 10 }, lesson = null, off = new Set(), formError = "";
let find = { q: "", group: "" };
let android = {}, builtIns = {}, routines = { rows: [], active: "" }, routine = null, unedited = "", newFrom = "home";   // routine is the one being edited, unedited is how it was
let assist = null;   // the routines being changed with an assistant
let before = false, picking = "", asked = "";   // on the preview: the side on screen, the problem that the exercise list is open for, and what was said after asking again
let saved = null;   // what the assistant's changes were saved as, with the way back, until the person leaves that page
const setting = (key, value) => { try { if (value === undefined) return localStorage.getItem(key); localStorage.setItem(key, value); } catch { /* it still counts for this visit */ } return value; };
let oneView = setting(VIEW_KEY) === "one", assistant = ASSISTANTS[setting(ASSISTANT_KEY)] ? setting(ASSISTANT_KEY) : "GEMINI";
const LENSES = { user: "Front", environment: "Back" };
let lens = LENSES[setting(LENS_KEY)] ? setting(LENS_KEY) : "", askedFrom = "", afterLens = null;   // the camera the person chose, and while it is being asked, the screen they came from and what to do next
let weighing = "";   // the day and exercise whose weights are being changed in History
let s, camera, motions = {}, drawn = "", showCamera = false, loaded = false, lock = null, started = performance.now();
const motion = ex => motions[ex.id] ||= new WebMotion(ex);
const ring = (part, inner, cls = "") => `<div class="ring ${cls}"><svg viewBox="0 0 100 100" aria-hidden="true"><defs><linearGradient id="blue" x2="1" y2="1"><stop stop-color="#7cc4ff"/><stop offset="1" stop-color="#2f6bff"/></linearGradient></defs><circle cx="50" cy="50" r="44"/><circle class="p" cx="50" cy="50" r="44" pathLength="100" stroke-dasharray="${Math.min(part, 1) * 100} 200" ${part > 0 ? "" : 'visibility="hidden"'}/></svg>${inner}</div>`;
const stats = done => `<div class="stats">${done == null ? "" : ring(0, `<b data-k="done">0</b><span>Reps</span>`)}<div class="stat"><b>${esc(s.item.reps)}</b><span>Target</span></div><div class="stat"><b>${s.lastReps ?? "–"}</b><span>Last time</span></div></div>`;
const result = r => `<div class="card"><h2>${esc(r.exercise)}: ${part(r.reps)}${atWeight(r.weight)}</h2><p class="quiet">${r.fix ? `${r.good} of ${r.reps} with good form. Work on: ${esc(r.fix)}` : "Good form all the way"}</p></div>`;
const atWeight = kg => kg ? ` at ${weightLabel(kg)}` : "";
const weightInput = (kg, name, extra) => `<label class="kg"><input type="text" inputmode="decimal" enterkeyhint="done" maxlength="6" autocomplete="off" placeholder="–" value="${weightNumber(kg ?? null)}" aria-label="${esc(name)} in kilograms" ${extra}>kg</label>`;
/** What the person lifts in the next set. It can be left empty. */
/** What was lifted before, for the set that comes next. Before the first set, the top of the page already gives the weights of last time. */
const lifted = brief => { const line = (look, text) => `<p class="${look}">${esc(text)}</p>`, last = s.lastWeight, before = s.lastTime;
  if (!brief && before.some(r => r.weight)) return "";
  if (last) return line("", weightBefore(last.row.weight, last.row.reps, last.same ? last.row.set : null, last.older ? new Date(last.row.time).toLocaleDateString("en-GB", { day: "numeric", month: "long" }) : ""));
  return !brief && before.length && !s.weight && s.exercise.noWeightYet ? line("quiet", s.exercise.noWeightYet) : ""; };
const weightCard = (title, brief) => { const ex = s.exercise, by = weightNumber(ex.weightStep), planned = s.item.weight && ex.id === s.item.options[0] ? `Planned: ${s.item.weight}` : "";
  return `<div class="card weight"><h2>${title}</h2>${(brief ? [] : [planned, ex.weightHint]).filter(Boolean).map(x => `<p class="quiet">${esc(x)}</p>`).join("")}${lifted(brief)}<div class="row">${button("lighter", "−", "pill", `aria-label="${by} kg less" ${s.weight ? "" : "disabled"}`)}${weightInput(s.weight, title, 'id="weight"')}${button("heavier", "+", "pill", `aria-label="${by} kg more"`)}</div></div>`; };
/** Where to put the phone or webcam, which depends on the camera they chose. */
const position = () => desk ? "Step back until your whole body is in view, about 3 metres. Sound on helps, so you can hear the cues."
  : lens === "environment" ? "Stand it upright 2 to 3 metres away, back facing you. You won't see the screen, so turn the sound up." : "Stand it upright 2 to 3 metres away, screen facing you.";
/** Switches between front and back while the picture is on screen. */
const flipName = () => `Switch to the ${lens === "environment" ? "front" : "back"} camera`;
const flipButton = () => desk ? "" : `<button type="button" class="flip" data-act="flip" aria-label="${flipName()}" title="${flipName()}">${icon("flip", 22)}</button>`;
/** Keeps the button in the corner of the picture itself, which may be narrower or lower than its area. */
function placeFlip() {
  const b = $(".flip"), v = $("video"); if (!b || b.hidden || !v.videoWidth) return;
  const by = Math.min(v.clientWidth / v.videoWidth, v.clientHeight / v.videoHeight), gap = (all, part) => `${Math.round((all - part * by) / 2) + 12}px`;
  b.style.right = gap(v.clientWidth, v.videoWidth); b.style.bottom = gap(v.clientHeight, v.videoHeight);
}
/** Changes the camera, once one was chosen. A computer has no front and back. */
const lensCard = () => desk || !lens ? "" : `<div class="card"><h2 id="lens-name">Camera</h2><p class="quiet">It is only on during a set, and the picture is never saved.</p><div class="sides lens" role="group" aria-labelledby="lens-name">${Object.entries(LENSES).map(([id, word]) => `<button type="button" data-act="lens" data-id="${id}" aria-pressed="${id === lens}">${word}</button>`).join("")}</div></div>`;
const ownItem = o => ({ options: [o.id], sets: o.sets, reps: String(o.reps), weight: "" });
/** Reads people's own exercises: ones they taught, and ones added from the library, which have no text. One that can't be read is skipped, not deleted. */
function loadOwn() {
  let rows = []; try { rows = JSON.parse(localStorage.getItem(OWN)) || []; } catch { /* nothing saved */ }
  s.own = []; for (const o of rows) try { if (o.text) { s.exercises[o.id] = new WebExercise(o.id, o.text); delete motions[o.id]; } else if (!s.exercises[o.id]) continue; s.own.push({ ...o, item: ownItem(o) }); } catch (e) { console.error(e); }
}
const saveOwn = rows => { localStorage.setItem(OWN, JSON.stringify(rows.map(({ id, text, sets, reps, category }) => ({ id, text, sets, reps, category })))); loadOwn(); };
/** The exercise being done, when it is one of people's own. */
const ownNow = () => s.workout.from === "own" ? s.own.find(o => o.id === s.exercise.id) : undefined;
const setsDone = (w, i) => w.spots[i].set - 1, part = n => `${n} rep${n === 1 ? "" : "s"}`;
/** Where the person is in the workout, such as "Exercise 2 of 5 · Set 1 of 3". */
const place = () => `${s.workout.items.length > 1 ? `Exercise ${s.index + 1} of ${s.workout.items.length} · ` : ""}${setLabel()}`;
const setLabel = () => s.set > s.item.sets ? "Extra set" : `Set ${s.set} of ${s.item.sets}`;
/** One exercise in a routine. */
const itemRow = (it, id, i) => { const ex = s.exercises[id], w = s.begun ? s.here : null, done = w ? setsDone(w, i) : 0, all = w && s.finished(i, w), out = w && s.skipped(i, w), now = w && i === w.index && !all && !out && s.screen !== "done";
  const detail = all ? "✓ Done" : out || w && s.screen === "done" ? s.left(i) : done ? `${done} of ${it.sets} sets done` : `${it.sets} sets of ${esc(it.reps)}${planned(it, id)}`;
  return `<button type="button" class="line${now ? " now" : ""}" data-act="open" data-i="${i}"><b class="n">${i + 1}</b>${figure(id, 'aria-hidden="true"')}<span class="grow"><b>${esc(ex.name)}</b><span class="quiet">${now ? "Up next · " : ""}${detail}</span></span></button>`; };
/** Their own weight, or else the planned one. That belongs to the planned exercise, not to a swap. */
const planned = (it, id) => { const kg = s.weightOf(s.exercises[id]); return kg ? ` · ${weightLabel(kg)}` : id === it.options[0] && it.weight ? ` · ${esc(it.weight)}` : ""; };
const ownRow = o => `<button type="button" class="line" data-act="own" data-id="${esc(o.id)}">${figure(o.id, 'aria-hidden="true"')}<span class="grow"><b>${esc(s.exercises[o.id].name)}</b><span class="quiet">${o.sets} sets of ${esc(o.reps)}${planned(o.item, o.id)}</span></span></button>`;
const categoryOf = e => e.group || s.own.find(o => o.id === e.id)?.category || "other", partOf = e => bodyPart(categoryOf(e)) ?? "other";
const library = () => Object.values(s.exercises).filter(e => e.id !== "draft").sort((a, b) => [...GROUPS, "other"].indexOf(partOf(a)) - [...GROUPS, "other"].indexOf(partOf(b)) || a.name.localeCompare(b.name));
const activeRoutine = () => routines.rows.find(r => r.id === routines.active);
const useActive = () => { const r = activeRoutine(); s.use(r ? asPlan(r, s.exercises) : builtIns[routines.active], routines.active); };
/** Saves first, so nothing on screen claims to be kept when it wasn't. */
function saveRoutines(next) { localStorage.setItem(ROUTINES_KEY, JSON.stringify(next)); routines = next; followRoutine(); useActive(); }
/** Keeps the workout in progress in step with its routine, which may have been changed or deleted. */
function followRoutine() {
  const w = s.workout; if (w?.from !== "routine") return;
  const r = routines.rows.find(x => x.id === w.key), plan = builtIns[w.key] ?? (r && asPlan(r, s.exercises));
  if (plan?.items.length) s.replan(plan, w.key); else s.close();
}
const going = id => s.begun && s.workout.from === "routine" && s.workout.key === id;
/** The workout in progress, at the top of the home page. */
const current = () => { const w = s.workout, n = w.items.length; return `<section class="hero going" aria-label="Workout in progress"><p>Workout in progress</p><h1>${esc(w.name)}</h1>
    <p>${n > 1 ? `${s.doneCount} of ${n} exercises done. Next: ${esc(s.exercise.name)}, ${setLabel().toLowerCase()}` : setLabel()}${s.side ? `, ${s.side} side` : ""}${w.part.length ? `, ${part(w.part.length)} so far` : ""}</p>
    <div class="pair">${button("resume", "Continue", "pill light")}${button("end", "End workout", "pill")}</div></section>`; };
/** A routine: a body map of what it trains, never a picture of one exercise. */
const tile = ({ id, plan }) => { const n = plan.items.length, word = going(id) ? "Continue" : "Start"; return `<div class="tile"><button type="button" class="open" data-act="show" data-id="${esc(id)}">${bodyMap(trained(plan), 43)}<b>${esc(plan.name)}</b><span class="quiet">${n ? many(n, "exercise") : "No exercises left"}</span></button>${n ? button("go", word, "pill", `data-id="${esc(id)}" aria-label="${word} ${esc(plan.name)}"`) : ""}</div>`; };
const trained = (plan, ids = plan.items.map(i => i.options[0])) => muscles(plan.items.map((it, i) => ({ id: ids[i], sets: it.sets })), s.exercises);
/** Their own routines come first, then the ones that come with the app. */
const allRoutines = () => [...routines.rows.map(r => ({ id: r.id, plan: asPlan(r, s.exercises) })), ...Object.entries(builtIns).map(([id, plan]) => ({ id, plan }))];
/** The bar that goes between the three pages. Only they have it. */
const TABS = [["home", "Home"], ["history", "History"], ["insights", "Insights"]];
const nav = () => `<header class="bar"><span class="brand"><img class="logo" src="icon.svg" alt=""><b>OneMore</b></span><nav class="nav" aria-label="Main">${TABS.map(([id, name]) => `<button type="button" class="tab" data-act="tab" data-id="${id}" ${id === s.screen ? 'aria-current="page"' : ""}${id === "insights" ? ' aria-label="Insights, coming soon"' : ""}>${icon(id, 24)}<span class="name" data-name="${name}">${name}</span>${id === "insights" ? '<span class="soon">Soon</span>' : ""}</button>`).join("")}<button type="button" class="only" data-act="tab" data-id="home" aria-label="Home">${icon("home", 26)}</button></nav></header>`;
/** Tells people who have been here before that a newer Android app is out, until they open it or close the note. It can't be installed on an iPhone or iPad. */
let appNews = false;
const apple = /iPhone|iPad|iPod/.test(navigator.userAgent) || navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1;
const installed = navigator.standalone || matchMedia("(display-mode: standalone)").matches;   // opened from the home screen
/** On an iPhone or iPad, how to keep the site like an app. The home screen copy has its own storage, so people with a history are told. Browsers inside other apps can't do it. It shows on three days, or until it is closed, and then never again. */
const today = new Date().toDateString(), hintDays = (setting(HINT_KEY) || "").split("|").filter(Boolean);
let hinting = !hintDays.includes("closed") && apple && !installed && /Safari\//.test(navigator.userAgent) && (hintDays.includes(today) || hintDays.length < 3);
if (hinting && !hintDays.includes(today)) setting(HINT_KEY, [...hintDays, today].join("|"));
const homeHint = () => hinting ? `<div class="hint-home"><p class="quiet">To open OneMore like an app, tap Share, then Add to Home Screen.${s.saved.length || routines.rows.length ? " Your history and routines stay in this browser." : ""}</p><button type="button" class="shut" data-act="closehint" aria-label="Close this tip">${icon("close", 12)}</button></div>` : "";
const appSeen = () => { appNews = false; setting(APP_KEY, android.version); };
const newsNote = () => appNews ? `<div class="saved news"><div class="grow"><b>Android app ${esc(android.version)} is out</b><span><a class="link" href="${android.notes}" target="_blank" rel="noopener">View details</a><a class="link" data-act="getapp" href="${android.url}">Download</a></span></div><button type="button" class="shut" data-act="closenews" aria-label="Close this notice">${icon("close", 14)}</button></div>` : "";
/** The Android app's button says when it came out, and that it is new for the first two weeks. */
const appButton = () => { const day = new Date(`${android.date}T00:00`), fresh = Date.now() - day < 14 * 864e5;
  return `<a class="pill app" data-act="getapp" href="${android.url}"><span>Android app ${android.version}</span><span class="when">${fresh ? '<span class="fresh">New</span>' : ""}${day.toLocaleDateString("en-GB", { day: "numeric", month: "short", ...(fresh ? {} : { year: "numeric" }) })}</span></a>`; };
/** Says that an assistant's changes were saved, and takes them back. */
const savedNote = () => saved ? `<div class="saved"><b class="grow" role="status">${esc(saved.said)}</b>${saved.undo ? button("undoanswer", "Undo", "link", 'aria-label="Undo these changes"') : ""}</div>` : "";
const exerciseRow = (e, act, note = "") => `<div class="item" data-find="${esc(`${e.name} ${partOf(e)} ${categoryOf(e)} ${e.equipment}`.toLowerCase())}" data-g="${partOf(e)}"><button type="button" class="open" data-act="${act}" data-id="${e.id}" ${act === "toggle" ? `aria-pressed="${routine.items.some(i => i.id === e.id)}"` : act === "swap" ? `aria-pressed="${e.id === s.chosen[s.swapping]}"` : ""}>${figure(e.id, 'aria-hidden="true"')}<span class="grow"><b>${esc(e.name)}</b><span class="quiet">${esc(cap(categoryOf(e)))} · ${!e.group ? "taught by you" : e.equipment === "none" ? "no equipment" : esc(e.equipment)}</span>${note ? `<span class="quiet" style="display:block;color:var(--accent)">${note}</span>` : ""}</span></button></div>`;
const finder = () => `<label class="field" style="margin:12px 0">Search<input type="search" id="find" autocomplete="off" value="${esc(find.q)}" placeholder="Squat, dumbbell, chest"></label>
    <div class="chips" role="group" aria-label="Body part">${["", ...GROUPS, ...(library().some(e => partOf(e) === "other") ? ["other"] : [])].map(g => `<button type="button" class="chip" data-act="group" data-g="${g}" aria-pressed="${g === find.group}">${g ? cap(g) : "All"}</button>`).join("")}</div>
    <p class="quiet" id="found" role="status" style="margin-bottom:10px"></p>`;
const clock = n => n < 60 ? `${n} seconds` : `${Math.floor(n / 60)}:${String(n % 60).padStart(2, "0")} minutes`;
/** Offers to carry on with the set that just ended, in case it ended by mistake. */
const again = () => { const l = s.last; return l ? (s.ended ? `<p class="quiet">${s.ended}</p>` : "") + button("reopen", `Not finished? Continue ${l.index === s.index ? "that set" : s.exercises[s.workout.ids[l.index]].name}`, "pill wide") : ""; };
/** The way out of a workout screen. The workout stays where it is. */
const outOf = () => back("back", { routine: "Back to routine", library: "Back to exercises", own: "Back to home" }[s.workout.from]);

/** One day of History: every exercise done that day, with a button that copies it all as text. The weights of each exercise can be added or put right. */
const historyDay = ([d, rows]) => `<section class="card day-card"><div class="row"><h2 class="grow">${esc(d)}</h2><button type="button" class="shut" data-act="copyday" data-day="${esc(d)}" aria-label="${esc(`Copy ${d}`)}">${icon("copy", 22)}</button></div><p class="said" role="status" data-said="${esc(d)}"></p>${byExercise(rows).map(([n, sets]) => historyExercise(d, n, sets)).join("")}</section>`;
const historyExercise = (d, n, rows) => { const key = `${d}|${n}`, word = rows.some(r => r.weight) ? "Change weight" : "Add weight";
  if (key === weighing) return `<form class="same" id="weigh" novalidate><h3>${esc(n)}</h3>${rows.map(r => `<div class="row weighed"><p class="grow">${esc(setLine(r))}<span class="quiet">${part(r.reps)}</span></p>${weightInput(r.weight, `${setLine(r)}, weight`, `data-row="${s.saved.indexOf(r)}"`)}</div>`).join("")}
    <p class="danger" role="alert" id="form-error"></p><div class="pair">${button("unweigh", "Cancel", "pill")}${button("keepweights", "Save", "pill")}</div></form>`;
  return `<div class="same"><div class="row"><h3 class="grow">${esc(n)}</h3>${button("weigh", word, "link", `data-key="${esc(key)}" aria-label="${esc(`${word}, ${n}, ${d}`)}"`)}</div>${rows.map(r => `<p>${esc(setLine(r))}: ${part(r.reps)}${atWeight(r.weight)}, ${r.good} good</p>${r.fix ? `<p class="quiet">Work on: ${esc(r.fix)}</p>` : ""}`).join("")}</div>`; };
/** Saved sets by day, newest day first. */
const historyDays = () => { const days = new Map(); s.saved.forEach(r => { const d = new Date(r.time).toLocaleDateString(undefined, { dateStyle: "full" }); days.set(d, [...days.get(d) ?? [], r]); }); return [...days].reverse(); };

/** The form for requests and bugs. It needs no account, and opens outside the app. */
const FORM = "https://docs.google.com/forms/d/e/1FAIpQLSdHOumLr4uN5Cli0IeZSTEUVHODtnft-LpMEBzXtZVBlA22kw/viewform";

const screens = {
  home: () => `${s.begun ? current() : ""}${newsNote()}<div class="title"><h1>Your routines</h1>${button("assist", "Change with AI", "pill ai", "", "spark")}${button("routine", "New routine", "pill labelled", "", "plus")}</div>${savedNote()}
    <div class="tiles">${allRoutines().map(tile).join("")}</div>
    <h2 class="day">My exercises</h2>${s.own.length ? `<div class="card rows">${s.own.map(ownRow).join("")}</div>` : `<p class="quiet lead">Exercises you add or teach will show here.</p>`}
    <div class="pair two">${button("library", `Browse all ${library().length} exercises`, "pill")}${button("new", "Teach a new exercise", "pill")}</div>
    <div class="pair links" style="margin-bottom:10px">${appButton()}<a class="pill" href="https://github.com/RJCONTACT/posture-coach" target="_blank" rel="noopener">GitHub</a></div>
    <a class="pill wide" style="max-width:640px;margin:0 auto 14px" href="${FORM}" target="_blank" rel="noopener">Send a request or report a bug</a>
    <p class="quiet center">This is a trial version, not medical advice. Your camera picture stays on this device and is never saved. <a href="guide">How it works</a></p>${homeHint()}`,
  insights: () => `<div class="title"><h1>Insights</h1><span class="soon">Coming soon</span></div><p class="quiet lead">Your progress will show here, worked out from the sets in your History.</p>
    <div class="examples">${[["This week", "Workouts, sets and reps, next to last week", "bars"], ["One exercise over time", "Your reps, with the good ones marked", "line"], ["Weight lifted", "The heaviest weight in each workout", "weight"], ["Work on this", "The correction that comes up most", "aim"]].map(([title, about, draw]) => `<div class="card row example"><span class="chart">${icon(draw, 48)}</span><div class="grow"><h2>${title}</h2><p class="quiet">${about}</p></div></div>`).join("")}</div>
    ${button("tab", "See your History", "pill", 'data-id="history" style="align-self:flex-start"')}`,
  plan: () => `<div class="top">${back("home", "All routines")}${s.plan.items.length ? button("assist", "Change with AI", "pill ai", "", "spark") : ""}</div>
    ${hero(going(s.key) ? `${s.doneCount} of ${s.workout.items.length} exercises done` : many(s.plan.items.length, "exercise"), s.plan.name, trained(s.plan, s.chosen))}${savedNote()}
    ${s.plan.items.length ? `<div class="card rows">${s.plan.items.map((it, i) => itemRow(it, s.chosen[i], i)).join("")}</div>` : `<p class="quiet day">The exercises in this routine were deleted. Edit it to add others.</p>`}
    ${activeRoutine() ? button("edit", "Edit this routine", "pill wide") : ""}
    ${s.plan.items.length ? `<div class="bottom">${going(s.key) ? button("resume", "Continue workout", "big start") + button("end", "End workout", "link center wide") : button("workout", "Start workout", "big start")}</div>` : ""}`,
  swap: () => { const now = s.exercises[s.chosen[s.swapping]], planned = s.plan.items[s.swapping].options[0], { similar, others } = s.swaps(partOf), body = partOf(s.exercises[planned]);
    const list = (title, rows) => rows.length ? `<h2 class="day">${title}</h2>${rows.map(e => exerciseRow(e, "swap", e === now ? "✓ Chosen now" : e.id === planned ? "In your routine" : "")).join("")}` : "";
    return `${back("back", s.swapFrom === "ready" ? "Back to exercise" : "Back to routine")}<h1>Swap ${esc(now.name)}</h1><p class="quiet" style="margin-top:6px">This changes today's workout. Your routine stays the same.</p>
    ${list("Similar exercises", similar)}${list(body === "other" ? "Other exercises" : `Others for ${body}`, others)}`; },
  routine: () => `${back("back", routine.id ? "Back to routine" : "All routines")}<h1 style="margin-bottom:14px">${routine.id ? "Edit routine" : "New routine"}</h1>
    <form id="routine" novalidate><label class="field">Name<input name="name" list="routine-names" maxlength="30" autocomplete="off" value="${esc(routine.name)}" placeholder="Leg day, Upper body or your own"></label><datalist id="routine-names">${NAMES.map(n => `<option value="${n}">`).join("")}</datalist>
    ${routine.items.map((it, i) => { const name = esc(s.exercises[it.id].name), last = routine.items.length - 1; return `<div class="card"><h2>${i + 1}. ${name}</h2><div class="pair"><label class="field">Sets<input name="sets" type="number" inputmode="numeric" min="1" max="20" value="${esc(it.sets)}"></label><label class="field">Reps<input name="reps" type="number" inputmode="numeric" min="1" max="100" value="${esc(it.reps)}"></label></div>
      <div class="pair" style="margin-top:0">${button("up", "Up", "pill", `data-i="${i}" aria-label="Move ${name} up" ${i ? "" : "disabled"}`)}${button("down", "Down", "pill", `data-i="${i}" aria-label="Move ${name} down" ${i < last ? "" : "disabled"}`)}${button("drop", "Remove", "pill", `data-i="${i}" aria-label="Remove ${name}"`)}</div></div>`; }).join("")}</form>
    ${button("choosing", routine.items.length ? "Add or remove exercises" : "Choose exercises", "pill wide")}
    <p class="danger" role="alert" id="form-error">${esc(formError)}</p>
    ${routine.id ? button("unroutine", "Delete routine", "link danger center") : ""}
    <div class="bottom">${button("keeproutine", "Save routine", "big")}</div>`,
  assist: () => `${back("back", assist.only ? "Back to routine" : "All routines")}<h1>Change with AI</h1><p class="quiet lead" id="answer-help">${assistHelp()}</p>
    <form class="card box" id="answer" novalidate><h2><label for="answer-text">${esc(assist.only ?? "All your routines")}</label></h2>
    <textarea id="answer-text" rows="7" autocomplete="off" autocapitalize="off" spellcheck="false" aria-describedby="answer-help">${esc(assist.text)}</textarea>
    <div id="answer-error" role="alert">${answerError()}</div>
    <div class="pair">${button("copyout", "Copy", "pill", "", "copy")}${button("pastein", "Paste", "pill", "", "paste")}</div>
    <p class="said" id="copied" role="status"></p><p class="danger" id="form-error" role="alert"></p></form>
    ${button("checkanswer", "See changes", "big", assist.answered ? "" : "hidden")}
    <div class="ask"><b>Ask for your change in</b><div class="pair">${Object.entries(ASSISTANTS).map(([id, a]) => `<a class="pill tall" data-act="opened" data-id="${id}" href="${a.site}" target="_blank" rel="noopener">${icon(id)}<span>Open ${a.label}</span></a>`).join("")}</div>
    <p class="quiet">What you paste there goes to that company. Your history is not copied.</p></div>`,
  changes: () => changes(assist, s.exercises, { one: oneView, before, wide: wide.matches, assistant, asked }),
  change: () => screens.changes(),
  picking: () => `${back("back", "Back to changes")}<h1>Choose an exercise</h1>${finder()}
    ${library().map(e => exerciseRow(e, "picked")).join("")}`,
  choosing: () => `${back("back", "Back to routine")}<h1>Choose exercises</h1>${finder()}
    ${library().map(e => exerciseRow(e, "toggle")).join("")}
    <div class="bottom">${button("chosen", "", "big", 'id="chosen"')}</div>`,
  library: () => `${back("home", "Back to home")}<h1>Exercises</h1>
    ${finder()}
    ${library().map(e => exerciseRow(e, "pick")).join("")}
    ${button("new", "Can't find it? Teach a new exercise", "pill wide")}`,
  ready: () => { const ex = s.exercise, last = s.lastTime, detail = ex.camera.split(",").slice(1).join(",").trim();
    const l = s.last, up = l && l.index !== s.index; return `${outOf()}${up ? `<p style="color:var(--accent)">✓ ${esc(s.exercises[s.workout.ids[l.index]].name)}. Next up:</p>` : ""}<h1>${esc(ex.name)}</h1>
    <p class="quiet">${place()} · target ${esc(s.item.reps)} reps${s.side ? " each side" : ""}</p>${s.side ? `<p style="color:var(--accent)">${cap(s.side)} side ${s.side === "left" ? "first" : "next"}</p>` : ""}
    <p class="quiet">${last.length ? `Last time: ${setsInWords(last.map(r => r.reps), last.map(r => r.side || ""), last.map(r => r.weight ?? null))}` : "First time doing this one"}</p>
    ${s.error ? `<p class="danger">${esc(s.error)}</p>` : ""}
    <p class="stand">${ex.sideView ? "Turn your side to the camera" : "Face the camera"}</p>
    ${s.last ? `<div style="margin-top:14px">${again()}</div>` : ""}<div style="margin-top:14px">${weightCard(ex.weightTitle)}</div><div class="card show">${figure(ex.id, `data-play role="img" aria-label="Animation of ${esc(ex.name)}"`)}</div>
    <div class="card"><h2>${desk ? "Webcam position" : "Phone position"}</h2><p class="quiet"><span id="position">${position()}</span> ${ex.sideView ? "Turn your side to the camera" : "Face the camera"}${detail ? `, ${esc(detail)}` : ""}.</p></div>
    ${lensCard()}
    <div class="card"><h2>Hand signs</h2><p class="quiet">Hold a thumbs up to start counting. Hold up an open palm, fingers pointing up, to finish the set.</p></div>
    <div class="card"><ol class="quiet">${ex.steps.map(x => `<li>${esc(x)}</li>`).join("")}</ol></div>
    ${ex.group && !builtIns[""].items.some(i => i.options.includes(ex.id)) ? `<p class="quiet" style="margin:4px 4px 14px">New and not yet tested with real people. If the count looks wrong, trust your own.</p>` : ""}
    <div class="card row"><div class="grow"><h2>Rest between sets</h2><p class="quiet" id="rest-length" role="status">${clock(s.restSeconds)}</p></div>${button("less", "−15", "pill", 'aria-label="15 seconds less rest"')}${button("more", "+15", "pill", 'aria-label="15 seconds more rest"')}</div>
    <div class="card row"><div class="grow"><h2>Time to get ready</h2><p class="quiet" role="status" id="ready-length">${s.readySeconds} seconds to pick up your weight</p></div>${button("sooner", "−1", "pill", 'aria-label="1 second less to get ready"')}${button("later", "+1", "pill", 'aria-label="1 second more to get ready"')}</div>
    ${ownNow() ? `<div class="pair">${ownNow().text ? button("reteach", "Teach it again", "pill") + button("remove", "Delete exercise", "pill danger") : button("remove", "Remove from my exercises", "pill")}</div>` : s.workout.from === "library" && !s.own.some(o => o.id === ex.id) ? button("add", "Add to my exercises", "pill wide") : ""}
    <div class="bottom">${button("set", s.finished(s.index) ? "Do an extra set" : "Start set", "big")}<div class="pair">${s.here && s.canSwap(s.index) ? button("openswap", "Swap exercise", "link center wide", `data-i="${s.index}"`) : ""}${s.canSkip ? button("skip", "Skip exercise", "link center wide") : ""}</div></div>`; },
  lens: () => { const next = "Your browser may ask for permission next.", teaching = askedFrom === "new" || askedFrom === "learnt";
    return `${back("back", "Back")}<h1>${desk ? "Turn on your webcam?" : "Which camera should OneMore use?"}</h1><p class="quiet lead">The camera is off until you choose. After that it is only on while ${teaching ? "you teach a movement or do" : "you do"} a set.</p>
    ${desk ? "" : `<div class="lenses">${[["user", "Front camera", "You see the screen while you train."], ["environment", "Back camera", "You can't see the screen, so follow the voice."]].map(([id, name, about]) => `<button type="button" class="card" data-act="uselens" data-id="${id}">${phone(id === "environment")}<b>${name}</b><span class="quiet">${about}</span></button>`).join("")}</div>`}
    <div class="card"><h2>Your picture is never saved or sent</h2><p class="quiet">${teaching ? "You see yourself on screen while you teach, and nobody else does." : "It stays hidden unless you tap Show camera."} OneMore only follows how your body moves, and that happens on this ${desk ? "computer" : "device"}.</p></div>
    ${desk ? `<p class="quiet">${next}</p><div class="bottom">${button("uselens", "Turn on webcam", "big", 'data-id="user"')}</div>` : `<p class="quiet">${next} You can change the camera later, on the page of any exercise.</p>`}`; },
  new: () => `${back("back", newFrom === "library" ? "Back to exercises" : "Back to home")}<h1>Teach a new exercise</h1>
    <p class="quiet" style="margin:6px 0 14px">Show the app ${WANTED} good reps and it learns the movement. It remembers joint angles, not video.</p>
    <form class="card" id="new" novalidate><label class="field">Name<input name="name" maxlength="40" autocomplete="off" value="${esc(draft.name)}" ${draft.id ? "readonly" : ""} placeholder="For example, Cable Fly"></label>
    <label class="field">Category<input name="category" list="categories" maxlength="30" autocomplete="off" value="${esc(draft.category || "")}" placeholder="Legs, Upper chest or your own"></label><datalist id="categories">${CATEGORIES.map(c => `<option value="${c}">`).join("")}</datalist>
    <fieldset><legend>Which way will you face?</legend><label><span>Side to the camera<small>Curls, rows, squats, push-ups</small></span><input type="radio" name="side" value="1" ${draft.side ? "checked" : ""}></label><label><span>Facing the camera<small>Lateral raises, overhead press</small></span><input type="radio" name="side" value="" ${draft.side ? "" : "checked"}></label></fieldset>
    <div class="pair"><label class="field">Sets<input name="sets" type="number" inputmode="numeric" min="1" max="20" value="${draft.sets}"></label><label class="field">Target reps<input name="reps" type="number" inputmode="numeric" min="1" max="100" value="${draft.reps}"></label></div>
    <div class="warn"><h2>Check the movement first</h2><p>The app copies whatever you show it and can't tell if it's safe. Learn the correct form from a qualified trainer or another source you trust before you add it. You teach and use your own exercises at your own risk, and OneMore isn't responsible if the movement you teach is wrong.</p>
    <label><span>I've checked the correct form and accept this</span><input type="checkbox" name="agree" ${draft.agree ? "checked" : ""}></label></div>
    <p class="danger" role="alert" id="form-error">${esc(formError)}</p></form>
    <div class="card"><h2>For a good result</h2><p class="quiet">Use a light weight. Keep your whole body in view, and if one arm or leg works alone, put it nearest the camera.</p></div>
    ${lensCard()}
    <div class="bottom">${button("teach", "Show it the movement", "big")}</div>`,
  teach: () => `<header class="row"><div class="grow"><h1>${esc(draft.name)}</h1><p class="watch"></p></div></header>
    <div class="stage"><video class="solo" playsinline muted autoplay aria-label="You, live"></video>${flipButton()}</div>
    <p class="cue" aria-live="polite"></p><p class="quiet hint"></p>
    <div class="stats">${ring(0, `<b data-k="done">0</b><span>Reps</span>`)}<div class="stat"><b>${WANTED}</b><span>Good reps to show</span></div></div>
    ${button("begin", "Start countdown", "big")}<div class="pair">${button("back", "Back", "pill")}${button("taught", "Finish", "pill")}</div>`,
  learnt: () => { const ex = s.exercises.draft; return `${back("back", "Back")}<h1>${esc(ex.name)}</h1><p class="quiet">Learnt from ${lesson.reps} reps. One rep is ${esc(ex.rep)}.</p>
    <div class="card show" style="margin-top:14px">${figure("draft", `data-play role="img" aria-label="The movement it learnt"`)}</div>
    <div class="card"><h2>What it will watch for</h2><p class="quiet">Switch off anything that doesn't matter for this exercise.</p>${checks(lesson.text).map((c, i) => `<label>${esc(c.cue)}<input type="checkbox" data-act="check" data-i="${i}" ${off.has(c.line) ? "" : "checked"}></label>`).join("")}</div>
    <p class="danger" role="alert" id="form-error">${esc(formError)}</p>
    <div class="bottom">${button("keep", "Save exercise", "big")}${button("teach", "Teach it again", "link center")}</div>`; },
  working: () => `<header class="row"><div class="grow"><h1>${esc(s.exercise.name)}</h1><p class="watch"></p></div>${button("camera", "", "pill", "", "camera")}</header>
    <div class="stage">${figure(s.exercise.id, `data-play data-live role="img" aria-label="Animation of ${esc(s.exercise.name)}"`)}<video playsinline muted autoplay aria-label="You, live"></video>${flipButton()}</div>
    <p class="cue" aria-live="polite"></p><p class="quiet hint"></p>${stats(0)}
    ${button("begin", "Start countdown", "big")}
    <details><summary>Set details</summary><div><b data-k="count"></b><p class="quiet">${place()}</p><label>Spoken cues<input type="checkbox" data-act="sound" ${s.sound ? "checked" : ""}></label></div></details>
    <div class="pair">${button("pause", "Pause", "pill")}${button("finish", "Finish set", "pill")}</div>`,
  paused: () => { const n = s.workout.part.length; return `${outOf()}<h1>Paused</h1><p class="quiet">${esc(s.exercise.name)} · ${place()}${s.side ? `, ${s.side} side` : ""}</p>
    <div class="card" style="margin-top:14px"><h2>${n ? `${part(n)} so far` : "No reps yet"}</h2><p class="quiet">The camera is off. Your reps and your place are saved, so you can leave this page and continue later.</p></div>
    <div class="card show">${figure(s.exercise.id, 'aria-hidden="true"')}</div>
    <div class="bottom">${button("set", "Continue set", "big")}<div class="pair">${n ? button("finish", "Finish set", "pill") : ""}${s.canSkip ? button("skip", s.finished(s.index) ? "Next exercise" : "Skip exercise", "pill") : ""}</div>${button("end", "End workout", "link center wide")}</div>`; },
  rest: () => `${outOf()}<div class="rest"><h1 ${s.side === "right" ? 'style="color:var(--accent)"' : ""}>${s.side === "right" ? "Switch to your right side" : "Rest"}</h1>${ring(1, `<b data-k="left"></b>`, "huge")}
    <div class="pair" style="margin:0 0 14px">${button("shorter", "−15 s", "pill", 'aria-label="15 seconds less"')}${button("holdrest", "Pause", "pill")}${button("longer", "+15 s", "pill", 'aria-label="15 seconds more"')}</div>
    ${s.error ? `<p class="danger">${esc(s.error)}</p>` : ""}<p class="quiet">Next: ${esc(s.exercise.name)}, ${setLabel().toLowerCase()}${s.side ? `, ${s.side} side` : ""}. The camera is off.${s.side && s.exercise.sideView ? ` Turn so your ${s.side} side is nearest the phone.` : ""}</p><div style="margin-top:14px;align-self:stretch">${again()}${weightCard(s.side === "right" ? s.exercise.weightTitle : `${s.exercise.weightTitle} for the next set`, true)}</div>${stats(null)}${s.results.length ? result(s.results.at(-1)) : ""}</div>
    <div class="bottom">${button("set", "Start next set", "big")}<div class="pair">${s.canSkip ? button("skip", "Skip exercise", "link center wide") : ""}${button("end", "End workout", "link center wide")}</div></div>`,
  done: () => `<h1 style="margin:24px 0 16px">${s.doneCount < s.workout.items.length ? "Workout ended" : "Workout done"}</h1>${s.workout.items.length > 1 ? `<p class="quiet" style="margin-bottom:14px">${s.doneCount} of ${s.workout.items.length} exercises done</p>` : ""}${s.results.map(result).join("")}${again()}${s.workout.items.length > 1 && s.pending.length ? `<h2 class="day">Still to do</h2><div class="card rows">${s.pending.map(i => itemRow(s.workout.items[i], s.workout.ids[i], i)).join("")}</div>` : ""}<div class="bottom">${s.doneCount < s.workout.items.length ? button("resume", "Keep going", "pill wide") : ""}${button("home", "Back to home", "big")}</div>`,
  history: () => `<div class="title"><h1>History</h1></div><details class="note"><summary>About your data and this trial</summary><div><h2>Saved only in this browser</h2><p class="quiet">Your sets, reps and weights are kept on this device, never pictures or video. The site counts visits, without cookies, but never sees your workouts. Clearing this site's data deletes your history. ${installed ? "" : "On iPhone, use Share, then Add to Home Screen, or Safari may clear it after a week away."}</p>
    <h2 style="margin-top:14px">This is a trial version</h2><p class="quiet">Counts can be wrong. Exercises outside Upper Body Pull are new and less tested. More will be added based on your feedback. <a href="${FORM}" target="_blank" rel="noopener">Send a request</a></p></div></details>
    ${s.saved.length ? "" : `<p style="margin-top:14px">Finish a set and it will show up here.</p>`}
    <div class="cards">${historyDays().map(historyDay).join("")}</div>
    ${s.saved.length ? button("clear", "Delete history", "link danger center") : ""}`,
};

const set = (el, v) => { if (el && el.textContent !== v) el.textContent = v; };
function update() {
  if (s.screen === "rest") { set($('[data-k="left"]'), String(s.restLeft)); $(".p").setAttribute("stroke-dasharray", `${s.restLeft / s.restTotal * 100} 200`); set($('[data-act="holdrest"] span'), s.restPaused ? "Continue" : "Pause"); $(".ring").classList.toggle("held", s.restPaused); }
  if (s.screen === "teach") return updateTeach();
  if (s.screen !== "working") return;
  const { live, phase } = s, n = live.reps.length, waiting = phase === "waiting";
  const [cue, tone] = s.error ? [s.error, "bad"] : !loaded ? ["Loading the tracker", "dim"] : s.holding ? [waiting ? "Thumbs up seen" : "Palm seen", "good"] : phase === "getready" ? [`Get ready: ${s.startsIn}`, "good"]
    : live.cue ? [live.cue, "bad"] : !live.seen ? [live.missing ? `Can't see your ${live.missing}` : "Step into view", "dim"] : waiting ? [`Thumbs up to ${n ? "continue" : "start"}`, ""] : n && n === s.goal ? ["Target reached", "good"] : n ? ["Looking good", "good"] : ["Go", ""];
  const c = $(".cue"); set(c, cue); c.className = `cue ${tone}`;
  set($(".hint"), s.error ? "" : !loaded ? "About 30 MB, only the first time" : !live.seen && phase !== "getready" ? (live.missing ? "Move back, or tilt the camera" : "The camera needs to see your whole body") : waiting ? (s.holding || !live.facing ? "Keep your thumb up until the countdown starts" : "Turn your side to the camera first")
    : phase === "getready" ? (live.facing ? "Turn your side to the camera" : "Get into position") : s.holding ? "Keep your palm up to finish the set" : live.facing ? "Reps count. Turn your side to the camera for form checks" : "Hold up your open palm to finish");
  const w = $(".watch"); set(w, [live.seen ? "Watching" : "Looking for you", s.side && `${s.side} side`, weightLabel(s.weight)].filter(Boolean).join(" · ")); w.classList.toggle("on", live.seen);
  $(".stage").classList.toggle("bad", !!live.part); $(".stage").classList.toggle("cam", showCamera);
  set($('[data-k="done"]'), String(n)); const p = $(".p"); p.setAttribute("stroke-dasharray", `${s.goal ? Math.min(n / s.goal, 1) * 100 : 0} 200`); p.setAttribute("visibility", n ? "visible" : "hidden");
  set($('[data-k="count"]'), `${n} reps, ${live.reps.filter(r => r.good).length} with good form`);
  $('[data-act="begin"]').hidden = !waiting; $("details").hidden = waiting;
  set($('[data-act="camera"] span'), showCamera ? "Hide camera" : "Show camera"); if ($(".flip")) $(".flip").hidden = !showCamera; placeFlip(); $('[data-act="finish"]').hidden = !n;
}
function updateTeach() {
  const { phase } = teach, n = teach.reps, waiting = phase === "waiting", c = $(".cue"), w = $(".watch"), p = $(".p");
  const [cue, tone] = teach.error ? [teach.error, "bad"] : !loaded ? ["Loading the tracker", "dim"] : teach.holding ? [waiting ? "Thumbs up seen" : "Palm seen", "good"] : phase === "getready" ? [`Hold still: ${teach.startsIn}`, "good"]
    : !teach.seen ? ["Step into view", "dim"] : waiting ? ["Thumbs up to start", ""] : n >= WANTED ? ["Show your palm to finish", "good"] : ["Do slow, full reps", ""];
  set(c, cue); c.className = `cue ${tone}`;
  set($(".hint"), teach.error ? "" : !loaded ? "About 30 MB, only the first time" : teach.holding ? (waiting ? "Keep your thumb up until the countdown starts" : "Keep your palm up to finish") : waiting ? "Get into the starting position first" : phase === "getready" ? "Stay in the starting position" : n < 3 ? "It needs at least 3 matching reps" : "Hold up your open palm to finish");
  set(w, teach.seen ? "Watching" : "Looking for you"); w.classList.toggle("on", teach.seen);
  placeFlip(); set($('[data-k="done"]'), String(n)); p.setAttribute("stroke-dasharray", `${Math.min(n / WANTED, 1) * 100} 200`); p.setAttribute("visibility", n ? "visible" : "hidden");
  $('[data-act="begin"]').hidden = !waiting; $('[data-act="taught"]').hidden = phase !== "learning";
}
/** Shows only the exercises that match the search and body part. */
function filter() {
  const words = find.q.toLowerCase().replace(/[-\s]+/g, " ").trim().split(" "); let n = 0;
  app.querySelectorAll("[data-find]").forEach(row => { const text = row.dataset.find.replace(/-/g, " "); row.hidden = !((!find.group || row.dataset.g === find.group) && words.every(w => text.includes(w))); if (!row.hidden) n++; });
  app.querySelectorAll(".chip").forEach(c => c.setAttribute("aria-pressed", c.dataset.g === find.group));
  set($("#found"), n ? `${n} exercise${n === 1 ? "" : "s"}` : "Nothing matches. Try another word, or teach it yourself.");
  stills();
}
function setRest(n) { s.restSeconds = Math.min(600, Math.max(15, n)); try { localStorage.setItem(REST_KEY, s.restSeconds); } catch { /* it still counts for this visit */ } set($("#rest-length"), clock(s.restSeconds)); }
function setReady(n) { s.readySeconds = Math.min(20, Math.max(3, n)); try { localStorage.setItem(READY_KEY, s.readySeconds); } catch { /* it still counts for this visit */ } set($("#ready-length"), `${s.readySeconds} seconds to pick up your weight`); }
/** One step lighter or heavier. */
function nudge(way) { s.weight = stepWeight(s.weight, way * s.exercise.weightStep); $("#weight").value = weightNumber(s.weight); lighterOff(); }
const lighterOff = () => { $('[data-act="lighter"]').disabled = !s.weight; };
const badWeight = text => text.trim() && !parseWeight(text) && Number(text.replace(",", ".")) !== 0;
function closeWeigh() { const key = weighing; weighing = ""; render(); [...app.querySelectorAll('[data-act="weigh"]')].find(b => b.dataset.key === key)?.focus(); }
function keepWeights() {
  const inputs = [...app.querySelectorAll("#weigh input")], bad = inputs.find(i => badWeight(i.value));
  if (bad) { set($("#form-error"), "Weights must be numbers up to 500, such as 12.5."); return bad.focus(); }
  try { s.reweigh(new Map(inputs.map(i => [s.saved[+i.dataset.row], parseWeight(i.value) ?? null]))); } catch { return set($("#form-error"), "This could not be saved. Your browser may be in private mode."); }
  closeWeigh();
}
/** Reads the form. Returns false, with a message on screen, when something is missing. */
function readForm() {
  const form = $("#new"); if (!form) return true;
  const v = new FormData(form), whole = (k, max) => { const n = Number(v.get(k)); return Number.isInteger(n) && n >= 1 && n <= max ? n : null; };
  Object.assign(draft, { name: cleanName(v.get("name")), category: cleanName(v.get("category")).slice(0, 30), side: !!v.get("side"), agree: !!v.get("agree"), sets: whole("sets", 20) ?? draft.sets, reps: whole("reps", 100) ?? draft.reps });
  const taken = Object.values(s.exercises).some(e => e.id !== "draft" && e.id !== draft.id && e.name.toLowerCase() === draft.name.toLowerCase());
  formError = !draft.name ? "Give the exercise a name." : !draft.category ? "Choose a category, or type your own." : taken ? "There is already an exercise with that name." : !whole("sets", 20) ? "Sets must be between 1 and 20." : !whole("reps", 100) ? "Target reps must be between 1 and 100." : !draft.agree ? "Read the warning and tick the box to continue." : "";
  set($("#form-error"), formError); if (formError) $("#form-error").scrollIntoView({ block: "center" }); return !formError;
}
/** Asks which camera to use, before it is turned on for the first time, and then goes on with [then]. */
function askLens(then) { askedFrom = s.screen; afterLens = then; s.go("lens"); }
/** Opens the other camera. The phone has to be turned around, so a set or lesson that was running waits for a thumbs up again. Reps already counted are kept. */
function flip() {
  lens = setting(LENS_KEY, lens === "environment" ? "user" : "environment"); camera.stop();
  if (s.screen === "teach") { if (teach.phase === "waiting") teach.error = null; else startTeaching(); }
  else if (s.phase === "waiting") s.error = null; else { s.hold(); s.startSet(); }
  if ((s.screen === "teach" ? teach : s).phase === "waiting") speak(`${LENSES[lens]} camera. Thumbs up when you're ready.`);
  const b = $(".flip"); b.title = flipName(); b.setAttribute("aria-label", flipName()); watch(); update();
}
const speak = text => { if (s.sound) say(text); };
function startTeaching() {
  if (!readForm()) return;
  if (!lens) return askLens(startTeaching);
  lesson = null; off = new Set();
  teach = new Teach(draft, { say: speak, ready: s.readySeconds, changed: () => s.screen === "teach" && render(), done: r => {
    if (r.problem) { formError = r.problem; return s.go("new"); }
    lesson = r; formError = ""; s.exercises.draft = new WebExercise("draft", r.text); delete motions.draft; s.go("learnt");
  } });
  s.go("teach");
}
function keepLesson() {
  const old = s.own.find(o => o.id === draft.id), row = { id: draft.id || `own-${Date.now()}`, text: without(lesson.text, [...off]), sets: draft.sets, reps: draft.reps, category: draft.category };
  try { saveOwn(old ? s.own.map(o => o === old ? row : o) : [...s.own, row]); } catch { formError = "This exercise could not be saved. Your browser may be in private mode."; return set($("#form-error"), formError); }
  if (!s.pick(row.id, row.sets, String(row.reps), "own")) s.home();
}
function choose(id) { if (id === routines.active) return; try { saveRoutines({ ...routines, active: id }); } catch { routines.active = id; useActive(); } }
/** Copies what was typed into the routine being edited. */
function readRoutine() {
  const form = $("#routine"); if (!form) return;
  const v = new FormData(form), sets = v.getAll("sets"), reps = v.getAll("reps");
  routine.name = cleanName(v.get("name")).slice(0, 30); routine.items.forEach((it, i) => { it.sets = sets[i]; it.reps = reps[i]; });
}
function reorder(i, by) { readRoutine(); routine.items = move(routine.items, i, by); s.go("routine"); const at = q => $(`[data-act="${q}"][data-i="${i + by}"]:not([disabled])`); (at(by < 0 ? "up" : "down") || at(by < 0 ? "down" : "up")).focus(); }
const countChosen = () => { const n = routine.items.length; set($("#chosen span"), n >= MOST ? `Done, ${n} is the most` : n ? `Done, ${n} chosen` : "Done"); };
function saveRoutine() {
  readRoutine(); formError = problem(routine, [...(routine.name === activeRoutine()?.name ? [] : Object.values(builtIns).map(p => ({ id: "built-in", name: p.name }))), ...routines.rows]);
  if (!formError) try {
    const row = { id: routine.id || `routine-${Date.now()}`, name: routine.name, items: routine.items.map(i => ({ id: i.id, sets: Number(i.sets), reps: Number(i.reps) })) };
    saveRoutines({ active: row.id, rows: routine.id ? routines.rows.map(r => r.id === row.id ? row : r) : [...routines.rows, row] }); return s.go(routine.id ? "plan" : "home");
  } catch { formError = "This routine could not be saved. Your browser may be in private mode."; }
  set($("#form-error"), formError); $("#form-error").scrollIntoView({ block: "center" });
}
/** Opens the page for changing routines with an assistant, for the routine on screen or for all of them. What was pasted there before is still there. */
function openAssist() { const old = assist; assist = new Assist(builtIns, routines.rows, s.exercises, e => s.weightOf(e), s.screen === "plan" ? routines.active : null); if (old?.answered && old.id === assist.id) assist.answer(old.text); s.go("assist"); }
const assistHelp = () => assist.answered && !assist.error ? "Your answer is in. See what changes before you save." : `Copy your ${assist.only ? "routine" : "routines"}, ask for your change, then paste the answer here.`;
const answerError = () => assist.error ? `<span class="tag problem">Problem</span><p>${esc(assist.error)}</p>` : "";
/** Refreshes the page around the text box, which keeps its place and cursor. */
function showAnswer() { set($("#answer-help"), assistHelp()); $("#answer-error").innerHTML = answerError(); $("#answer").classList.toggle("bad", !!assist.error); $('[data-act="checkanswer"]').hidden = !assist.answered; }
const tell = (said, wrong = "") => { set($("#copied"), said); set($("#form-error"), wrong); };
function answerWith(text) { assist.answer(text); if ($("#answer-text").value !== assist.text) $("#answer-text").value = assist.text; tell(""); showAnswer(); }
/** Copies at once, which also works just before another page opens. */
function copyNow(text) { const box = document.createElement("textarea"); box.value = text; box.readOnly = true; box.style.cssText = "position:fixed;top:0;opacity:0"; document.body.append(box); box.select(); const ok = document.execCommand("copy"); box.remove(); return ok; }
const copyText = async text => { try { await navigator.clipboard.writeText(text); return true; } catch { return copyNow(text); } };
/** Copies one day of History, to paste anywhere. */
async function copyDay(b) {
  const { day } = b.dataset, ok = await copyText(dayText(day, historyDays().find(([d]) => d === day)[1]));
  app.querySelectorAll("[data-said]").forEach(p => set(p, p.dataset.said !== day ? "" : ok ? "Copied. You can paste it anywhere." : "This browser did not allow copying."));
}
async function copyOut() {
  const ok = await copyText(assist.question());
  if (s.screen === "assist") tell(ok ? "Copied. Now paste it into Gemini or Claude and say what to change." : "", ok ? "" : "This browser did not allow copying.");
}
async function pasteIn() {
  let text = null; try { text = await navigator.clipboard.readText(); } catch { /* not allowed, so the person pastes by hand */ }
  if (s.screen !== "assist") return;
  if (text != null && text.replace(/\r/g, "").trim() === assist.question().trim()) return tell("", "This is still what you copied. Paste it into Gemini or Claude first, then copy the answer.");
  if (text?.trim()) return answerWith(text);
  $("#answer-text").focus(); $("#answer-text").select(); tell("", text == null ? "This browser did not allow it. Press and hold in the box, then choose Paste." : "There is no text to paste yet.");
}
function checkAnswer() { asked = ""; before = false; tell(""); if (assist.read()) return s.go("changes"); showAnswer(); $("#answer-error").scrollIntoView({ block: "center" }); }
/** Shows the preview again after a decision, or goes back to the text when nothing is left. */
function decided(screen = s.screen) { asked = ""; s.go(!assist.check ? "assist" : assist.several && !assist.viewing ? "changes" : screen); if (!assist.check) showAnswer(); }
const rowOf = b => assist.preview.rows[+b.dataset.i];
function discard() { const id = assist.id; assist = null; s.go(id == null ? "home" : "plan"); }
function keepAnswer(previews, replace = null) {
  const old = { routines, weights: s.weights }, stamp = Date.now(), next = assist.result(previews, routines.rows, s.weights, i => `routine-${stamp}-${i}`, replace), multi = previews.filter(p => p.ready).length > 1;
  // One routine opens after it is saved. Only its weights may be different, and then it is the one that was there.
  const id = next.ids[0] ?? allRoutines().find(r => r.plan.name === previews.find(p => p.ready).name)?.id;
  try { saveRoutines({ rows: next.rows, active: multi ? routines.active : id ?? routines.active }); } catch { return set($("#form-error"), "This could not be saved. Your browser may be in private mode."); }
  s.putWeights(next.weights); assist = null; saved = { said: next.said, undo: old, fresh: true };
  if (multi) s.home(); else s.go("plan");
}
/** Puts the routines and weights back to how they were before the answer was saved. */
function undoAnswer() {
  const { undo } = saved, here = routines.active, still = here in builtIns || undo.routines.rows.some(r => r.id === here);
  try { saveRoutines({ rows: undo.routines.rows, active: still ? here : "" }); } catch { saved = { said: "This could not be undone. Your browser may be in private mode." }; return render(); }
  s.putWeights(undo.weights); saved = null;
  // A routine that was new is gone again.
  if (s.screen === "plan" && !still) s.home(); else render();
}
const filming = () => s.screen === "working" || s.screen === "teach";
const stills = () => app.querySelectorAll("canvas[data-ex]:not([data-play])").forEach(c => { const ex = s.exercises[c.dataset.ex]; drawFigure(c, motion(ex), ex.works, { p: .6, tint: "tint" in c.dataset ? [255, 255, 255] : null }); });

/** Between Home, History and Insights the logo and the bar stay where they are. The selected tab glides over and the pages fade past each other. */
function changePage(moved) {
  const old = $(".page"), page = Object.assign(document.createElement("div"), { className: "page", innerHTML: screens[s.screen]() });
  if (!moved) return old.replaceWith(page);
  const from = $(".tab[aria-current]"), to = $(`.tab[data-id="${s.screen}"]`), box = old.getBoundingClientRect(), start = from.getBoundingClientRect(), end = to.getBoundingClientRect();
  app.querySelectorAll(".leaving").forEach(e => e.remove());
  from.removeAttribute("aria-current"); to.setAttribute("aria-current", "page"); old.before(page);
  Object.assign(old.style, { top: `${box.top}px`, left: `${box.left}px`, width: `${box.width}px` }); old.classList.add("leaving"); old.inert = true;
  const gone = old.animate({ opacity: [1, 0] }, { duration: 120, easing: "ease-out", fill: "forwards" }); gone.onfinish = gone.oncancel = () => old.remove();
  page.animate({ opacity: [0, 1] }, { duration: 240, delay: 60, easing: "ease-out", fill: "backwards" });
  if (!calm.matches) to.animate({ left: [`${100 * (start.left - end.left) / end.width}%`, "0%"], width: [`${100 * start.width / end.width}%`, "100%"] }, { duration: 320, easing: "cubic-bezier(.3,0,.1,1)", pseudoElement: "::before" });
}
function render() {
  // Rebuild the page only when the screen itself changes; otherwise just refresh the numbers.
  const w = s.workout, key = [s.screen, w && [w.index, w.spots.map(x => x.set + (x.side || "")), s.screen !== "working" && w.part.length, w.from, w.ids],  s.screen === "plan" ? s.chosen : "", s.own.length, routines.active, s.screen === "routine" ? routine.items.map(i => i.id).join("|") : "", s.screen === "history" ? s.saved.length + weighing : "", s.screen === "changes" || s.screen === "change" ? JSON.stringify([assist.choices, assist.viewing, [...assist.replaced], assist.amounts, oneView, before, asked, wide.matches]) : "", saved?.said, activeRoutine()?.items.map(i => [i.id, i.sets, i.reps]), s.screen === "plan" ? JSON.stringify(s.weights) : ""].join();
  if (key !== drawn) {
    const moved = drawn.split(",")[0] !== s.screen; drawn = key;
    if (moved && saved) { if (saved.fresh) saved.fresh = false; else saved = null; }
    if (!filming()) camera.stop();
    const tabbed = TABS.some(([id]) => id === s.screen), stays = tabbed && $(".bar");
    if (stays) changePage(moved);
    else { app.className = filming() ? "work" : tabbed ? "tabbed" : s.screen === "changes" || s.screen === "change" ? "compare" : ""; app.innerHTML = tabbed ? `${nav()}<div class="page">${screens[s.screen]()}</div>` : screens[s.screen](); }
    if (moved) scrollTo(0, 0); lastY = scrollY;
    if (["library", "choosing", "picking"].includes(s.screen)) filter(); else stills();
    if (s.screen === "ready" || s.screen === "new") load().catch(() => {});
    if (filming()) watch();
    awake(); track();
  }
  update();
}
/** How far each screen is from home, so the browser's and the phone's back button move inside the app instead of leaving it. */
const depth = { home: 0, plan: 1, library: 1, history: 1, insights: 1, routine: 1, new: 1, assist: 2, changes: 3, change: 4, picking: 5, choosing: 2, teach: 2, learnt: 2, ready: 2, swap: 3, working: 3, paused: 3, rest: 3, done: 3, lens: 4 };
let at = 0;
function track() {
  const want = depth[s.screen];
  if (want < at) { const by = want - at; at = want; history.go(by); }
  while (at < want) history.pushState({ at: ++at }, "");
}
/** One step back. Nothing in a workout is lost: a set is paused first, and leaving keeps the place. */
function goBack() {
  if (s.screen === "working") return s.pause();
  if (["ready", "paused", "rest"].includes(s.screen)) { const { from, key } = s.workout; if (from === "routine") { choose(key); return s.leave("plan"); } return s.leave(from === "library" ? "library" : "home"); }
  if (s.screen === "swap") return s.go(s.swapFrom);
  if (s.screen === "lens") return s.go(askedFrom);
  if (s.screen === "picking") return decided(assist.several ? "change" : "changes");
  if (s.screen === "change") { assist.viewing = ""; return decided("changes"); }
  if (s.screen === "changes") { assist.check = null; assist.error = ""; return s.go("assist"); }
  if (s.screen === "assist" && assist.only != null) return s.go("plan");
  if (s.screen === "choosing") return s.go("routine");
  if (s.screen === "routine") { readRoutine(); if (JSON.stringify(routine) !== unedited && !confirm("Leave without saving? Your changes to this routine will be lost.")) return; return s.go(routine.id ? "plan" : "home"); }
  if (s.screen === "teach" || s.screen === "learnt") { formError = ""; return s.go("new"); }
  if (s.screen === "new") return s.go(newFrom);
  if (s.screen !== "home") s.home();
}
addEventListener("popstate", e => {
  if (!s) return;
  at = e.state?.at ?? 0; if (at === depth[s.screen]) return;
  // One press is one step. The page's own history is then lined up with the screen again.
  if (at < depth[s.screen]) goBack();
  speechSynthesis?.cancel(); track();
});
function watch() { loaded = false; load().then(() => { loaded = true; update(); }, () => {}); camera.start($("video"), lens); }
/** Keeps the screen on during a workout. Before a set and while one is paused, only for ten minutes after the last touch. */
const BETWEEN = 600000;
let touched = Date.now(), dim;
addEventListener("pointerdown", () => { touched = Date.now(); if (s) awake(); }, { passive: true });
async function awake() {
  const between = ["ready", "paused"].includes(s.screen), left = touched + BETWEEN - Date.now();
  clearTimeout(dim); if (between && left > 0) dim = setTimeout(awake, left + 50);
  const want = (filming() || s.screen === "rest" || (between && left > 0)) && document.visibilityState === "visible";
  if (want && !lock) { try { lock = await navigator.wakeLock.request("screen"); lock.addEventListener("release", () => { lock = null; }); } catch { lock = null; } }
  else if (!want && lock) { lock.release(); lock = null; }
}

/** After a decision the buttons are different, so the keyboard goes on from the next thing to put right, or from Save. */
const onward = () => (s.screen === "assist" ? $("#answer-text") : $('.trouble button, [data-act="putback"], .big:not([disabled])') ?? $(".back"))?.focus({ preventScroll: true });
/** On a phone the bar shrinks to Home when the page scrolls down, and comes back when it scrolls up. */
const calm = matchMedia("(prefers-reduced-motion:reduce)");
let lastY = 0;
addEventListener("scroll", () => { const bar = $(".nav"), y = Math.max(0, Math.min(scrollY, document.documentElement.scrollHeight - innerHeight)); if (bar && Math.abs(y - lastY) > 4) { bar.classList.toggle("small", y > lastY && y > 8); lastY = y; } }, { passive: true });
wide.addEventListener("change", () => s && render());

const openOwn = id => { const o = s.own.find(x => x.id === id); if (o) s.pick(id, o.sets, String(o.reps), "own"); return !!o; };
const actions = {
  show: b => { choose(b.dataset.id); s.go("plan"); }, go: b => { choose(b.dataset.id); s.startWorkout(); }, back: goBack,
  routine: () => { routine = { id: "", name: "", items: [] }; unedited = JSON.stringify(routine); formError = ""; s.go("routine"); },
  edit: () => { const r = activeRoutine(); routine = { ...r, items: r.items.filter(i => s.exercises[i.id]).map(i => ({ ...i, sets: String(i.sets), reps: String(i.reps) })) }; unedited = JSON.stringify(routine); formError = ""; s.go("routine"); },
  up: b => reorder(+b.dataset.i, -1), down: b => reorder(+b.dataset.i, 1),
  drop: b => { readRoutine(); routine.items.splice(+b.dataset.i, 1); s.go("routine"); $('[data-act="choosing"]').focus(); },
  choosing: () => { readRoutine(); formError = ""; find = { q: "", group: "" }; s.go("choosing"); countChosen(); }, chosen: () => s.go("routine"),
  toggle: b => { const id = b.dataset.id, i = routine.items.findIndex(x => x.id === id); if (i >= 0) routine.items.splice(i, 1); else if (routine.items.length < MOST) routine.items.push({ id, sets: 3, reps: 10 }); b.setAttribute("aria-pressed", routine.items.some(x => x.id === id)); countChosen(); },
  keeproutine: saveRoutine,
  assist: openAssist, copyout: copyOut, pastein: pasteIn, checkanswer: checkAnswer, opened: b => { assistant = setting(ASSISTANT_KEY, b.dataset.id); },
  askagain: () => { asked = copyNow(assist.again(assist.preview)) ? `The question is copied. Paste it into ${ASSISTANTS[assistant].label}, then bring the new answer back here.` : "This browser did not allow copying."; set($("#asked"), asked); },
  view: b => { assist.viewing = b.dataset.key; before = false; asked = ""; s.go("change"); }, viewall: () => { assist.viewing = ""; decided("changes"); },
  fixnext: () => { assist.viewing = assist.check.previews.find(p => p.problems).key; before = false; s.go("change"); },
  viewone: b => { oneView = !!b.dataset.one; setting(VIEW_KEY, oneView ? "one" : "together"); render(); $('[data-act="viewone"][aria-pressed="true"]').focus(); },
  side: b => { before = !!b.dataset.before; render(); $('[data-act="side"][aria-pressed="true"]').focus(); },
  settle: b => { assist.settle(rowOf(b).problem.key, b.dataset.id); decided(); onward(); }, putback: b => { assist.putBack(rowOf(b)); decided(); onward(); }, leaveout: b => { assist.settle(rowOf(b).out, SKIP); decided(); onward(); },
  amount: b => { const q = rowOf(b).problem, now = assist.amounts[q.key] ?? { sets: q.sets, reps: q.reps }, { i, what, by } = b.dataset; assist.amounts[q.key] = { ...now, [what]: now[what] + +by }; render(); const same = $(`[data-act="amount"][data-i="${i}"][data-what="${what}"][data-by="${by}"]`); (same.disabled ? $(`[data-act="amount"][data-i="${i}"][data-what="${what}"]:not([disabled])`) : same).focus(); },
  usematches: () => { assist.useMatches(assist.preview); decided(); onward(); }, picking: b => { picking = rowOf(b).problem.key; find = { q: "", group: "" }; s.go("picking"); }, picked: b => { assist.settle(picking, b.dataset.id); decided(assist.several ? "change" : "changes"); },
  keepthis: () => keepAnswer([assist.preview]), keepready: () => keepAnswer(assist.check.previews), undoanswer: undoAnswer, discard,
  keepnew: () => { if (!assist.several) return keepAnswer([assist.preview], false); assist.decide(assist.preview, false); decided("changes"); }, keepold: () => { if (!assist.several) return keepAnswer([assist.preview], true); assist.decide(assist.preview, true); decided("changes"); },
  drop: () => { assist.drop(assist.preview); decided("changes"); },
  unroutine: () => { if (!confirm(`Delete ${routine.name}? Its history stays. This can't be undone.`)) return; try { saveRoutines({ active: "", rows: routines.rows.filter(r => r.id !== routine.id) }); s.home(); } catch { set($("#form-error"), "This could not be deleted. Your browser may be in private mode."); } },
  lighter: () => nudge(-1), heavier: () => nudge(1),
  copyday: copyDay, weigh: b => { weighing = b.dataset.key; render(); $("#weigh input").focus(); }, unweigh: () => closeWeigh(), keepweights: keepWeights,
  tab: b => { const { id } = b.dataset; $(".nav").classList.remove("small"); if (id === s.screen) return scrollTo({ top: 0, behavior: calm.matches ? "auto" : "smooth" }); weighing = ""; if (id === "home") actions.home(); else s.go(id); }, open: b => s.open(+b.dataset.i), own: b => openOwn(b.dataset.id), openswap: b => s.openSwap(+b.dataset.i), swap: b => { s.swap(b.dataset.id); $(`[data-act="openswap"][data-i="${s.swapping}"]`)?.focus(); },
  workout: () => s.startWorkout(), home: () => { speechSynthesis?.cancel(); s.home(); }, set: () => { navigator.storage?.persist?.(); if (lens) s.startSet(); else askLens(() => s.startSet()); }, resume: () => s.resume(), reopen: () => { if (lens) s.reopen(); else askLens(() => s.reopen()); }, skip: () => s.skip(), pause: () => s.pause(), end: () => s.end(), holdrest: () => s.toggleRest(), begin: () => s.screen === "teach" ? teach.begin() : s.begin(),
  library: () => { if (s.screen === "home") find = { q: "", group: "" }; s.go("library"); }, pick: b => { if (!openOwn(b.dataset.id)) s.pick(b.dataset.id); }, group: b => { find.group = b.dataset.g; filter(); },
  add: () => { const id = s.exercise.id, { sets, reps } = s.item; saveOwn([...s.own, { id, sets, reps }]); s.workout.from = "own"; s.persist(); render(); },
  sooner: () => setReady(s.readySeconds - 1), later: () => setReady(s.readySeconds + 1), less: () => setRest(s.restSeconds - 15), more: () => setRest(s.restSeconds + 15), shorter: () => s.addRest(-15), longer: () => s.addRest(15),
  new: () => { if (s.screen === "home" || s.screen === "library") { draft = { name: "", side: true, sets: 3, reps: 10 }; newFrom = s.screen; } formError = ""; s.go("new"); }, teach: startTeaching, taught: () => teach.finish(), keep: keepLesson,
  check: b => { const { line } = checks(lesson.text)[+b.dataset.i]; if (b.checked) off.delete(line); else off.add(line); },
  reteach: () => { const o = ownNow(); newFrom = "home"; draft = { id: o.id, name: s.exercise.name, side: s.exercise.sideView, sets: o.sets, reps: o.reps, category: o.category }; formError = ""; s.go("new"); },
  remove: () => { if (!ownNow().text || confirm(`Delete ${s.exercise.name}? Its history stays. This can't be undone.`)) { const o = ownNow(); s.close(); saveOwn(s.own.filter(x => x !== o)); if (o.text) delete s.exercises[o.id]; followRoutine(); useActive(); s.home(); } },
  closehint: () => { hinting = false; setting(HINT_KEY, "closed"); $(".hint-home").remove(); },
  getapp: () => { appSeen(); $(".news")?.remove(); }, closenews: () => { actions.getapp(); $(".title button").focus({ preventScroll: true }); },
  uselens: b => { lens = setting(LENS_KEY, b.dataset.id); afterLens(); },
  flip,
  lens: b => { lens = setting(LENS_KEY, b.dataset.id); app.querySelectorAll('[data-act="lens"]').forEach(x => x.setAttribute("aria-pressed", x === b)); set($("#position"), position()); },
  camera: () => { showCamera = !showCamera; update(); }, finish: () => s.finishSet(), sound: b => { s.sound = b.checked; },
  clear: () => { if (confirm("Delete all history? Every saved set in this browser will be removed. This can't be undone.")) s.clearHistory(); },
};
app.addEventListener("click", e => { const b = e.target.closest("[data-act]"); if (b) actions[b.dataset.act](b); });
// Phones stop the camera when the page is hidden, so start it again on return.
document.addEventListener("visibilitychange", () => { if (!s) return; if (document.visibilityState === "hidden") { if (s.screen === "working" && s.phase !== "waiting") s.pause(); camera.stop(); } else if (filming() && !(s.screen === "teach" ? teach : s).error) camera.start($("video"), lens); awake(); });
addEventListener("resize", () => s && stills());

let lastDraw = 0;
function animate(now) {
  // About 24 pictures a second is smooth enough and easier on the battery.
  if (now - lastDraw > 40) { lastDraw = now; const c = $("canvas[data-play]");
    if (c) { const ex = s.exercises[c.dataset.ex], ms = now - started; drawFigure(c, motion(ex), ex.works, { p: (1 - Math.cos(2 * Math.PI * ms / 3600)) / 2, sway: 8 * Math.sin(2 * Math.PI * ms / 14000), mirrored: s.workout?.spots[s.workout.index].side === "right", wrong: "live" in c.dataset ? s.live.part : null }); } }
  requestAnimationFrame(animate);
}

try {
  const list = JSON.parse(await text("data/index.json"));
  const exercises = Object.fromEntries(Object.entries(list.exercises).map(([id, t]) => [id, new WebExercise(id, t)]));
  android = list.android; 
  // Upper Body Pull is first, with an empty id, as in workouts saved before there were others.
  const first = "upper-body-pull", plans = [first, ...list.plans.filter(p => p !== first)];
  builtIns = Object.fromEntries(await Promise.all(plans.map(async p => [p === first ? "" : p, new WebPlan(await text(`data/plans/${p}.md`))])));
  s = new Session(builtIns[""], exercises, { store, say, changed: () => render(), replace: name => confirm(`End your ${name} workout and start this one? The sets you did stay in History.`) });
  camera = new Camera((t, body, sign) => (s.screen === "teach" ? teach : s).onBody(t, body, sign), m => (s.screen === "teach" ? teach : s).onError(m));
  s.restSeconds = Math.min(600, Math.max(15, Number(localStorage.getItem(REST_KEY)) || s.restSeconds));
  s.readySeconds = Math.min(20, Math.max(3, Number(localStorage.getItem(READY_KEY)) || s.readySeconds));
  loadOwn(); routines = read(localStorage.getItem(ROUTINES_KEY), Object.keys(builtIns)); s.restore();
  // The first visit only notes the version. Someone with workouts or routines from before has been here already.
  if (setting(APP_KEY) !== android.version) { if (!apple && (setting(APP_KEY) || s.saved.length || routines.rows.length)) appNews = true; else appSeen(); }
  followRoutine(); useActive(); history.replaceState(null, ""); render(); requestAnimationFrame(animate);
  app.addEventListener("input", e => { if (e.target.id === "find") { find.q = e.target.value; filter(); } else if (e.target.id === "weight") { if (!badWeight(e.target.value)) { s.weight = parseWeight(e.target.value) ?? null; lighterOff(); } } else if (e.target.id === "answer-text") answerWith(e.target.value); else if (e.target.closest("#new, #routine, #weigh")) set($("#form-error"), formError = ""); });
  // Something that isn't a weight goes back to the last one that was.
  app.addEventListener("change", e => { if (e.target.id === "weight") e.target.value = weightNumber(s.weight); });
  app.addEventListener("keydown", e => { if (e.target.id === "weight" && e.key === "Enter") e.target.blur(); });
  app.addEventListener("submit", e => { e.preventDefault(); if (e.target.id === "answer") checkAnswer(); else if (e.target.id === "weigh") keepWeights(); else if (e.target.id === "routine") saveRoutine(); else startTeaching(); });
} catch (e) { console.error(e); app.textContent = "OneMore couldn't load. Check your connection and reload the page."; }
// The logo stays just long enough to be seen.
const splash = document.getElementById("splash");
setTimeout(() => { splash.className = "done"; setTimeout(() => splash.remove(), 350); }, Math.max(0, 1200 - performance.now()));
