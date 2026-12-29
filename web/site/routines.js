// People's own exercise days, such as "Leg day". Each is { id, name, items: [{ id, sets, reps }] }.
export const NAMES = ["Upper body", "Lower body", "Leg day", "Push day", "Pull day", "Full body", "Core"];
export const MOST = 20;
const whole = (v, max) => Number.isInteger(Number(v)) && Number(v) >= 1 && Number(v) <= max;

/** What stops this routine from being saved, or "" when nothing does. */
export function problem(routine, others) {
  if (!routine.name) return "Give the routine a name.";
  if (others.some(r => r.id !== routine.id && r.name.toLowerCase() === routine.name.toLowerCase())) return "There is already a routine with that name.";
  if (!routine.items.length) return "Add at least one exercise.";
  if (!routine.items.every(i => whole(i.sets, 20))) return "Sets must be between 1 and 20.";
  if (!routine.items.every(i => whole(i.reps, 100))) return "Reps must be between 1 and 100.";
  return "";
}
/** The routine as a plan the workout can follow. An exercise that was deleted is left out. */
export const asPlan = (routine, exercises) => ({ name: routine.name, items: routine.items.filter(i => exercises[i.id]).map(i => ({ options: [i.id], sets: Number(i.sets), reps: String(i.reps), weight: "" })) });
/** Reads what was saved. Anything damaged is skipped. builtIns are the ids of the routines that come with the app. */
export function read(text, builtIns = []) {
  let saved = null; try { saved = JSON.parse(text); } catch { /* nothing usable */ }
  const rows = (Array.isArray(saved?.rows) ? saved.rows : []).filter(r => r && typeof r.id === "string" && typeof r.name === "string" && Array.isArray(r.items));
  return { rows, active: builtIns.includes(saved?.active) || rows.some(r => r.id === saved.active) ? saved.active : "" };
}
export const move = (items, i, by) => { const to = i + by; if (to < 0 || to >= items.length) return items; const next = [...items]; [next[i], next[to]] = [next[to], next[i]]; return next; };

/**
 * What an exercise can be swapped for. First the similar ones: those the plan names, then those marked as similar, with the planned one on top.
 * Then the others for the same body part, as told by [part]. Exercises that are [taken] by the rest of the routine are left out.
 */
export function swaps(options, exercises, taken, part) {
  const planned = exercises[options[0]], free = Object.values(exercises).filter(e => e.id !== "draft" && (!taken.includes(e.id) || e === planned)).sort((a, b) => a.name.localeCompare(b.name));
  const similar = [...options.map(id => free.find(e => e.id === id)).filter(Boolean), ...free.filter(e => !options.includes(e.id) && e.similar && e.similar === planned.similar)];
  return { similar, others: free.filter(e => part(e) === part(planned) && !similar.includes(e)) };
}
