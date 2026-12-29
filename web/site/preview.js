// What an assistant's answer would change, in the same layout as the routine itself. Android has the same pages in AssistScreen.kt.
import { amount, weightLabel } from "./algorithm/algorithm.mjs";
import { ASSISTANTS } from "./assist.js";
import { MOST } from "./routines.js";
import { back, bodyMap, button, esc, figure, hero, icon, inWords, many, muscles } from "./html.js";

const about = x => inWords(x.sets, x.reps) + (x.kg ? ` · ${weightLabel(x.kg)}` : "");
/** Every change has a word as well as a colour. */
const tag = (look, word = look[0].toUpperCase() + look.slice(1)) => `<span class="tag ${look}">${esc(word)}</span>`;
const lookOf = p => p.problems ? "problem" : p.fresh ? "new" : "changed";
const main = (act, label, extra = "") => button(act, label, "big", extra), missing = label => `<button type="button" class="big" disabled>${esc(label)}</button>`;

/** The page for the check in [a]. [one] shows before and after one at a time, [before] is the side that is showing then, [wide] puts them side by side. */
export function changes(a, exercises, { one, before, wide, assistant, asked }) {
  const p = a.preview; return p ? routine(p) : list();

  function summary(p) {
    const copy = p.copyOf ? ". Saved as your own copy, the original stays." : "";
    if (p.problems) return `${many(p.problems, "problem")} to fix${copy}`;
    if (p.fresh) return many(p.after.length, "exercise");
    if (p.replaces) return `Every exercise is new. ${a.replaced.has(p.key) ? `It replaces your ${many(p.before.length, "exercise")}.` : `Saved as ${p.free}, yours stays.`}`;
    const kinds = { CHANGED: "changed", SWAPPED: "swapped", NEW: "new", REMOVED: "removed" };
    return [...Object.entries(kinds).map(([k, word]) => [p.rows.filter(r => r.kind === k).length, word]).filter(([n]) => n).map(([n, word]) => `${n} ${word}`), ...(p.reordered ? ["new order"] : [])].join(", ") + copy;
  }
  function list() {
    const c = a.check, ready = c.previews.filter(p => p.ready), wrong = c.previews.reduce((n, p) => n + p.problems, 0);
    return `${back("back", "Back to the answer")}<h1>Check your routines</h1><p class="quiet lead">Nothing is saved yet. Choose a routine to see its changes.</p>
      ${c.previews.map(p => `<button type="button" class="lit ${lookOf(p)} pick" data-act="view" data-key="${esc(p.key)}">${bodyMap(muscles(p.after, exercises), 25)}<span class="grow">${tag(lookOf(p))}<b>${esc(p.name)}</b><span class="quiet">${esc(summary(p))}</span></span>${icon("next", 16)}</button>`).join("")}
      ${c.same.length ? `<h2 class="day">Staying the same</h2><div class="card">${c.same.map(n => `<p class="quiet">${esc(n)}</p>`).join("")}</div>` : ""}
      ${c.notes.map(n => `<p class="quiet note-line">${esc(n)}</p>`).join("")}<p class="danger" role="alert" id="form-error">${esc(a.error)}</p>
      <div class="bottom">${wrong ? main("fixnext", `Fix ${many(wrong, "problem")}`) : ready.length ? main("keepready", ready.length === 1 ? `Save ${ready[0].name}` : `Save all ${ready.length} routines`) : missing("Nothing to save")}
      ${wrong && ready.length ? button("keepready", `Save only the ${ready.length === 1 ? "one that is" : `${ready.length} that are`} ready`, "pill wide tall") : ""}${button("discard", "Discard changes", "link center wide")}</div>`;
  }

  function routine(p) {
    const special = p.matches || p.over > 0, two = !p.fresh && !special, split = wide && two && !p.replaces, single = two && !split && one;
    const kept = p.rows.filter(r => r.kind !== "REMOVED"), unknown = p.rows.filter(r => r.problem).length;
    const views = two && !split ? `<div class="views" role="group" aria-label="View">${[[false, "together", "Before and after together"], [true, "one", "Before and after one at a time"]].map(([on, draw, says]) => `<button type="button" data-act="viewone" data-one="${on ? 1 : ""}" aria-pressed="${one === on}" aria-label="${says}" title="${says}">${icon(draw, 24)}</button>`).join("")}</div>` : "";
    const notice = p.over ? box("problem", "Problem", `${MOST + p.over} exercises is too many`, `A routine can have up to ${MOST}. Leave out ${p.over} to save.`)
      : p.matches ? box("problem", many(unknown, "problem"), `OneMore doesn't have ${unknown} of these ${kept.length} exercises`, "Here is the closest match for each. Check them, then use them all at once.")
      : p.replaces && !single ? `<div class="lit changed notice"><b>Every exercise here is new</b><p>This would replace your ${many(p.before.length, "exercise")} with ${p.after.length === 1 ? "1 other" : `${p.after.length} others`}.</p></div><h2 class="day">After: ${many(p.after.length, "exercise")}</h2>` : "";
    const sides = single ? `<div class="sides" role="group" aria-label="Side">${[[true, "Before"], [false, "After"]].map(([b, word]) => `<button type="button" data-act="side" data-before="${b ? 1 : ""}" aria-pressed="${before === b}">${word}</button>`).join("")}</div>` : "";
    let n = 0;
    const rows = special ? kept.map((r, i) => spare(r, i + 1, p.over > 0))
      : p.fresh || p.replaces && !single ? kept.map((r, i) => r.problem ? trouble(r, i + 1) : plain(r.now, i + 1))
      : single && before ? p.before.map((x, i) => { const k = p.rows.find(r => r.was?.id === x.id)?.kind; return side(x, i + 1, k === "CHANGED" ? "changed" : k === "REMOVED" || k === "SWAPPED" ? "removed" : ""); })
      : single ? kept.map((r, i) => r.problem ? trouble(r, i + 1) : side(r.now, i + 1, r.kind === "CHANGED" ? "changed" : r.kind === "SAME" ? "" : "new"))
      : p.rows.map(r => together(r, r.kind === "REMOVED" ? n : ++n));
    const [go, extra] = actions(p, unknown), leave = a.several ? ["drop", "Leave this routine out"] : ["discard", "Discard changes"];
    const notes = `${p.reordered ? `<p class="quiet note-line">The order of the exercises is different.</p>` : ""}${[...p.notes, ...(a.several ? [] : a.check.notes)].map(t => `<p class="quiet note-line">${esc(t)}</p>`).join("")}
      <p class="danger" role="alert" id="form-error">${esc(a.error)}</p><p class="said" role="status" id="asked">${esc(asked)}</p>`;
    const over = p.fresh ? "New routine, not saved yet" : "Preview, not saved yet", top = `<div class="top">${back("back", a.several ? "All changes" : "Back to the answer")}${views}</div>`;
    if (split) return `${top}<header class="compare-head"><div class="grow"><h1>${esc(p.name)}</h1><p class="quiet">${over}</p></div>${button(leave[0], leave[1], "pill")}${go}</header>
      <div class="split"><h2 class="quiet">Before</h2><h2>After</h2>${p.rows.map(r => halves(p, r, r.kind === "REMOVED" ? 0 : kept.indexOf(r) + 1)).join("")}</div>${notes}`;
    return `${top}${hero(over, p.name, muscles(single && before ? p.before : p.after, exercises))}${notice}${sides}<div class="card rows">${rows.join("")}</div>${notes}
      <div class="bottom">${go}${extra}${button(leave[0], leave[1], "link center wide")}</div>`;
  }
  /** The main button, which says what is missing when it can't be pressed, and sometimes a second one. */
  function actions(p, unknown) {
    if (p.over) return [missing(`Leave out ${p.over} to save`), ""];
    if (p.matches) return [main("usematches", unknown === 1 ? "Use this match" : `Use these ${unknown} matches`), `<a class="pill wide tall" data-act="askagain" href="${ASSISTANTS[assistant].site}" target="_blank" rel="noopener">Ask ${ASSISTANTS[assistant].label} to try again</a>`];
    if (unknown) return [missing(`Fix ${many(unknown, "problem")} to save`), ""];
    if (!p.changes) return [missing("Nothing to save"), ""];
    if (p.replaces) return [main("keepnew", "Save as a new routine"), button("keepold", `Replace ${p.name}`, "pill wide tall")];
    return [a.several ? main("viewall", "Done") : main("keepthis", p.fresh ? "Save new routine" : `Save ${many(p.changes, "change")}`), ""];
  }
  function box(look, word, title, text) { return `<div class="lit ${look} notice">${tag(look, word)}<h2>${esc(title)}</h2><p>${esc(text)}</p></div>`; }

  function name(x) { return exercises[x.id].name; }
  function line(x, n, { look = "", word, detail = esc(about(x)), gone = false, end = "" } = {}) {
    return `<div class="line${gone ? " gone" : ""}"><b class="n">${n || ""}</b>${figure(x.id, 'aria-hidden="true"')}<span class="grow">${look ? tag(look, word) : ""}${gone ? `<s>${esc(name(x))}</s>` : `<b>${esc(name(x))}</b>`}${detail ? `<span class="quiet">${detail}</span>` : ""}</span>${end}</div>`;
  }
  function plain(x, n) { return `<div class="same">${line(x, n)}</div>`; }
  function side(x, n, look) { return look ? `<div class="lit ${look}">${line(x, n, { look, gone: look === "removed" })}</div>` : plain(x, n); }
  function undo(r) { return `<button type="button" class="undo" data-act="putback" data-i="${p.rows.indexOf(r)}" aria-label="Undo the change to ${esc(name(r.now ?? r.was))}">Undo</button>`; }
  /** The weight is only named when it is different, or it would look like a change. */
  function said(x, r) { return inWords(x.sets, x.reps) + (r.was.kg === r.now.kg ? "" : `, ${x.kg ? weightLabel(x.kg) : "no weight"}`); }
  /** One line with before and after together. */
  function together(r, n) {
    if (r.kind === "SAME") return plain(r.now, n);
    if (r.problem) return trouble(r, n);
    if (r.kind === "NEW") return `<div class="lit new">${line(r.now, n, { look: "new", end: undo(r) })}</div>`;
    if (r.kind === "REMOVED") return `<div class="lit removed">${line(r.was, 0, { look: "removed", gone: true, end: undo(r) })}</div>`;
    if (r.kind === "CHANGED") return `<div class="lit changed">${line(r.now, n, { look: "changed", detail: "", end: undo(r) })}<dl class="well"><dt>Before</dt><dd><s>${esc(said(r.was, r))}</s></dd><dt>After</dt><dd>${esc(said(r.now, r))}</dd></dl></div>`;
    const half = (word, x, gone) => `<div class="line${gone ? " gone" : ""}"><b class="n"></b>${figure(x.id, 'aria-hidden="true"')}<span class="grow"><span class="word">${word}</span>${gone ? `<s>${esc(name(x))}</s>` : `<b>${esc(name(x))}</b>`}<span class="quiet">${esc(about(x))}</span></span></div>`;
    return `<div class="lit changed swapped"><div class="line"><b class="n">${n}</b><span class="grow">${tag("changed", "Swapped")}</span>${undo(r)}</div>${half("Before", r.was, true)}${half("After", r.now, false)}</div>`;
  }
  /** Before on the left and after on the right, for a wide screen. */
  function halves(p, r, n) {
    const left = r.was ? `<div class="flat">${line(r.was, p.before.findIndex(x => x.id === r.was.id) + 1)}</div>` : `<div class="flat none">Not in the routine</div>`;
    if (r.kind === "SAME") return `${left}<div class="flat">${line(r.now, n)}</div>`;
    if (r.problem) return left + trouble(r, n);
    if (r.kind === "REMOVED") return `${left}<div class="lit removed">${line(r.was, 0, { look: "removed", gone: true, end: undo(r) })}</div>`;
    // What is different stands out in the second line.
    const x = r.now, mark = (t, on) => on ? `<b>${esc(t)}</b>` : esc(t), changed = r.kind === "CHANGED", sets = x.sets === 1 ? "1 set" : `${x.sets} sets`, w = r.was;
    const detail = changed ? `${mark(sets, w.sets !== x.sets)} of ${mark(x.reps, w.reps !== x.reps)}${x.kg || w.kg !== x.kg ? ` · ${mark(x.kg ? weightLabel(x.kg) : "no weight", w.kg !== x.kg)}` : ""}` : esc(about(x));
    return `${left}<div class="lit ${r.kind === "NEW" ? "new" : "changed"}">${line(x, n, { look: r.kind === "NEW" ? "new" : "changed", word: r.kind === "SWAPPED" ? "Swapped" : undefined, detail, end: undo(r) })}</div>`;
  }
  /** A line in a list where many need the same answer: one press each, not a card each. */
  function spare(r, n, tooMany) {
    const x = r.now, q = r.problem, i = p.rows.indexOf(r); if (tooMany && q) return trouble(r, n);
    const ex = exercises[x?.id ?? q.options[0]], asked = q?.text ?? r.written;
    return `<div class="same"><div class="line"><b class="n">${n}</b>${figure(ex.id, 'aria-hidden="true"')}<span class="grow">${asked ? `<s class="quiet">${esc(asked)}</s>` : ""}<b>${esc(ex.name)}</b>${asked ? "" : `<span class="quiet">${esc(about(x))}</span>`}</span>${tooMany ? `<button type="button" class="undo" data-act="leaveout" data-i="${i}" aria-label="Leave out ${esc(ex.name)}">Leave out</button>`
      : q ? `<button type="button" class="link" data-act="picking" data-i="${i}" aria-label="Change the match for ${esc(q.text)}">Change</button>` : ""}</div></div>`;
  }
  /** A line that can't be used as it is, with the ways to put it right below it. */
  function trouble(r, n) {
    const q = r.problem, i = p.rows.indexOf(r), text = esc(q.text), { sets, reps } = a.amounts[q.key] ?? q;
    const step = (what, value, max) => `<div class="row step"><span class="grow">${what === "sets" ? "Sets" : "Reps"}</span>${button("amount", "−", "pill", `data-i="${i}" data-what="${what}" data-by="-1" aria-label="Fewer ${what} of ${text}" ${value > 1 ? "" : "disabled"}`)}<b role="status">${value}</b>${button("amount", "+", "pill", `data-i="${i}" data-what="${what}" data-by="1" aria-label="More ${what} of ${text}" ${value < max ? "" : "disabled"}`)}</div>`;
    return `<div class="lit problem trouble"><div class="row"><b class="n">${n}</b>${tag("problem")}</div><b>${text}</b><p>${esc(q.why)}${q.options.length ? q.options.length === 1 ? " Use this one?" : " Use one of these?" : ""}</p>
      ${q.trouble === "AMOUNT" ? step("sets", sets, 20) + step("reps", reps, 100) : ""}<div class="answers">${q.trouble === "AMOUNT" ? button("settle", `Use ${inWords(sets, reps)}`, "pill", `data-i="${i}" data-id="${amount(sets, reps)}"`)
      : q.options.map(id => button("settle", exercises[id].name, "pill", `data-i="${i}" data-id="${esc(id)}" aria-label="Use ${esc(exercises[id].name)} for ${text}"`)).join("") + button("picking", "Choose another", "pill", `data-i="${i}" aria-label="Choose another exercise for ${text}"`)}
      ${button("settle", "Leave it out", "pill outline", `data-i="${i}" data-id="" aria-label="Leave out ${text}"`)}</div></div>`;
  }
}
