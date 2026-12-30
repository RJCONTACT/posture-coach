// Small pieces of page that several screens share.
import { WebBodyMap, webMuscles } from "./algorithm/algorithm.mjs";
export const esc = s => String(s).replace(/[&<>"]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
export const cap = s => s[0].toUpperCase() + s.slice(1);
export const many = (n, what) => `${n} ${what}${n === 1 ? "" : "s"}`;

// Each is the box to draw in, the thickness of the lines and the lines. The same drawings are in the Android app, in Look.kt.
const lines = {
  home: ["0 0 24 24", 2, "M4 11.3c0-.95.43-1.84 1.17-2.43l4.9-3.93a3.1 3.1 0 0 1 3.86 0l4.9 3.93A3.1 3.1 0 0 1 20 11.3v5.2a4.2 4.2 0 0 1-4.2 4.2H8.2A4.2 4.2 0 0 1 4 16.5ZM9.2 15.7c1.7 1.3 3.9 1.3 5.6 0"],
  history: ["0 0 24 24", 2, "M4.3 9.3a8.3 8.3 0 1 1-.55 3.3M3.9 4.9v2.9c0 .9.7 1.6 1.6 1.6h2.9M12 8v3.3c0 .5.24.97.64 1.27l2 1.5"],
  insights: ["0 0 24 24", 3.2, "M5.2 18.8v-3.6M12 18.8v-8.3M18.8 18.8V5.2"],
  spark: ["1 .85 17.2 15", 1.8, "M8 2.5 9.6 7 14 8.6 9.6 10.2 8 14.7 6.4 10.2 2 8.6 6.4 7zM14.5 1.8v3.6M12.7 3.6h3.6"],
  plus: ["0 0 15 15", 2.2, "M7.5 1.1v12.8M1.1 7.5h12.8"],
  back: ["0 0 10 16", 2.4, "M8 2 2 8l6 6"], next: ["0 0 10 16", 2.4, "M2 2l6 6-6 6"],
  close: ["0 0 14 14", 2.4, "M2 2l10 10M12 2 2 12"],
  camera: ["0 0 24 24", 2, "M5.5 6h7a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3h-7a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3ZM15.5 10.8 21.5 7.5v9l-6-3.3"],
  flip: ["0 0 24 24", 2, "M4 10a8.3 8.3 0 0 1 14.8-3M20 14a8.3 8.3 0 0 1-14.8 3M19 3v4h-4M5 21v-4h4"],
  copy: ["0 0 24 24", 2, "M12 9h6a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3h-6a3 3 0 0 1-3-3v-6a3 3 0 0 1 3-3ZM5 15H4a1 1 0 0 1-1-1V5a2 2 0 0 1 2-2h9a1 1 0 0 1 1 1v1"],
  paste: ["0 0 24 24", 2, "M16 4h1a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h1M9.5 2h5A1.5 1.5 0 0 1 16 3.5v1A1.5 1.5 0 0 1 14.5 6h-5A1.5 1.5 0 0 1 8 4.5v-1A1.5 1.5 0 0 1 9.5 2ZM12 10v7M9 14l3 3 3-3"],
  feedback: ["0 0 24 24", 2, "M7 4h10a4 4 0 0 1 4 4v5a4 4 0 0 1-4 4h-4.5L8 20.5V17H7a4 4 0 0 1-4-4V8a4 4 0 0 1 4-4ZM8 9h8M8 12.5h5"],
  android: ["0 0 24 24", 2, "M3.5 18a8.5 8.5 0 0 1 17 0ZM7.3 10.6 5.6 7.6M16.7 10.6l1.7-3M8.8 14.4v.01M15.2 14.4v.01"],
  help: ["0 0 24 24", 2, "M20.5 12a8.5 8.5 0 1 1-17 0a8.5 8.5 0 1 1 17 0ZM9.6 9.8a2.4 2.4 0 1 1 3.6 2.1c-.8.45-1.2.9-1.2 1.7M12 16.4v.01"],
  together: ["0 0 24 24", 2, "M8 3h8a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4ZM4 12h16M8 7.5h8M8 16.5h8"],
  one: ["0 0 24 24", 2, "M4 8h15M15 4l4 4-4 4M20 16H5M9 12l-4 4 4 4"],
  bars: ["0 0 72 48", 4, "M8 42V28M22 42V16M36 42V32M50 42V10M64 42V22"], line: ["0 0 72 48", 4, "M6 38 22 26 38 30 66 8"],
  weight: ["0 0 72 48", 4, "M12 24h48M18 12v24M54 12v24M10 18v12M62 18v12"], aim: ["0 0 72 48", 4, "M54 24a18 18 0 1 1-36 0a18 18 0 1 1 36 0ZM42 24a6 6 0 1 1-12 0a6 6 0 1 1 12 0Z"],
};
const marks = {
  GITHUB: ["", "currentColor", "M12 .297c-6.63 0-12 5.373-12 12 0 5.303 3.438 9.8 8.205 11.385.6.113.82-.258.82-.577 0-.285-.01-1.04-.015-2.04-3.338.724-4.042-1.61-4.042-1.61C4.422 18.07 3.633 17.7 3.633 17.7c-1.087-.744.084-.729.084-.729 1.205.084 1.838 1.236 1.838 1.236 1.07 1.835 2.809 1.305 3.495.998.108-.776.417-1.305.76-1.605-2.665-.3-5.466-1.332-5.466-5.93 0-1.31.465-2.38 1.235-3.22-.135-.303-.54-1.523.105-3.176 0 0 1.005-.322 3.3 1.23.96-.267 1.98-.399 3-.405 1.02.006 2.04.138 3 .405 2.28-1.552 3.285-1.23 3.285-1.23.645 1.653.24 2.873.12 3.176.765.84 1.23 1.91 1.23 3.22 0 4.61-2.805 5.625-5.475 5.92.42.36.81 1.096.81 2.22 0 1.606-.015 2.896-.015 3.286 0 .315.21.69.825.57C20.565 22.092 24 17.592 24 12.297c0-6.627-5.373-12-12-12"],
  GEMINI: ['<defs><linearGradient id="gem" x1="0" y1="1" x2="1" y2="0"><stop stop-color="#4893fc"/><stop offset="1" stop-color="#bd99fe"/></linearGradient></defs>', "url(#gem)", "M11.04 19.32Q12 21.51 12 24q0-2.49.93-4.68.96-2.19 2.58-3.81t3.81-2.55Q21.51 12 24 12q-2.49 0-4.68-.93a12.3 12.3 0 0 1-3.81-2.58 12.3 12.3 0 0 1-2.58-3.81Q12 2.49 12 0q0 2.49-.96 4.68-.93 2.19-2.55 3.81a12.3 12.3 0 0 1-3.81 2.58Q2.49 12 0 12q2.49 0 4.68.96 2.19.93 3.81 2.55t2.55 3.81"],
  CLAUDE: ["", "#d97757", "m4.7144 15.9555 4.7174-2.6471.079-.2307-.079-.1275h-.2307l-.7893-.0486-2.6956-.0729-2.3375-.0971-2.2646-.1214-.5707-.1215-.5343-.7042.0546-.3522.4797-.3218.686.0608 1.5179.1032 2.2767.1578 1.6514.0972 2.4468.255h.3886l.0546-.1579-.1336-.0971-.1032-.0972L6.973 9.8356l-2.55-1.6879-1.3356-.9714-.7225-.4918-.3643-.4614-.1578-1.0078.6557-.7225.8803.0607.2246.0607.8925.686 1.9064 1.4754 2.4893 1.8336.3643.3035.1457-.1032.0182-.0728-.164-.2733-1.3539-2.4467-1.445-2.4893-.6435-1.032-.17-.6194c-.0607-.255-.1032-.4674-.1032-.7285L6.287.1335 6.6997 0l.9957.1336.419.3642.6192 1.4147 1.0018 2.2282 1.5543 3.0296.4553.8985.2429.8318.091.255h.1579v-.1457l.1275-1.706.2368-2.0947.2307-2.6957.0789-.7589.3764-.9107.7468-.4918.5828.2793.4797.686-.0668.4433-.2853 1.8517-.5586 2.9021-.3643 1.9429h.2125l.2429-.2429.9835-1.3053 1.6514-2.0643.7286-.8196.85-.9046.5464-.4311h1.0321l.759 1.1293-.34 1.1657-1.0625 1.3478-.8804 1.1414-1.2628 1.7-.7893 1.36.0729.1093.1882-.0183 2.8535-.607 1.5421-.2794 1.8396-.3157.8318.3886.091.3946-.3278.8075-1.967.4857-2.3072.4614-3.4364.8136-.0425.0304.0486.0607 1.5482.1457.6618.0364h1.621l3.0175.2247.7892.522.4736.6376-.079.4857-1.2142.6193-1.6393-.3886-3.825-.9107-1.3113-.3279h-.1822v.1093l1.0929 1.0686 2.0035 1.8092 2.5075 2.3314.1275.5768-.3218.4554-.34-.0486-2.2039-1.6575-.85-.7468-1.9246-1.621h-.1275v.17l.4432.6496 2.3436 3.5214.1214 1.0807-.17.3521-.6071.2125-.6679-.1214-1.3721-1.9246L14.38 17.959l-1.1414-1.9428-.1397.079-.674 7.2552-.3156.3703-.7286.2793-.6071-.4614-.3218-.7468.3218-1.4753.3886-1.9246.3157-1.53.2853-1.9004.17-.6314-.0121-.0425-.1397.0182-1.4328 1.9672-2.1796 2.9446-1.7243 1.8456-.4128.164-.7164-.3704.0667-.6618.4008-.5889 2.386-3.0357 1.4389-1.882.929-1.0868-.0062-.1579h-.0546l-6.3385 4.1164-1.1293.1457-.4857-.4554.0608-.7467.2307-.2429 1.9064-1.3114Z"],
};
/** Icons only repeat what the words beside them say, so screen readers skip them. [size] is the height. */
export function icon(name, size = 20) {
  const mark = marks[name]; if (mark) return `<svg class="icon" width="${size}" height="${size}" viewBox="0 0 24 24" aria-hidden="true">${mark[0]}<path fill="${mark[1]}" d="${mark[2]}"/></svg>`;
  const [box, width, path] = lines[name], [, , w, h] = box.split(" ").map(Number);
  return `<svg class="icon line" width="${size * w / h}" height="${size}" viewBox="${box}" stroke-width="${width}" aria-hidden="true"><path d="${path}"/></svg>`;
}
export const button = (act, label, cls, extra = "", draw = "") => `<button type="button" class="${cls}" data-act="${act}" ${extra}>${draw && icon(draw, draw === "spark" || draw === "plus" ? 15 : 20)}<span>${esc(label)}</span></button>`;
export const back = (act, label) => `<button type="button" class="back" data-act="${act}">${icon("back", 16)}<span>${esc(label)}</span></button>`;
/** A phone as you see it from where you train: its screen, with you on it, for the front camera, or its back. The camera in use is lit. */
export const phone = rear => `<svg class="phone" width="84" height="140" viewBox="0 0 84 140" aria-hidden="true"><rect class="body" x="3" y="3" width="78" height="134" rx="18"/>${rear
  ? '<rect class="bump" x="12" y="12" width="36" height="44" rx="12"/><circle class="halo" cx="30" cy="27" r="13"/><circle class="lit-lens" cx="30" cy="27" r="7"/><circle class="off" cx="30" cy="46" r="4"/>'
  : '<rect class="glass" x="9" y="9" width="66" height="122" rx="12"/><circle class="halo" cx="42" cy="21" r="9"/><circle class="lit-lens" cx="42" cy="21" r="4.5"/><circle class="you" cx="42" cy="54" r="7"/><path class="limbs" d="M42 66v24M27 58l15 10 15-10M42 90l-9 24M42 90l9 24"/>'}</svg>`;
export const figure = (id, extra = "") => `<canvas data-ex="${esc(id)}" ${extra}></canvas>`;
export const inWords = (sets, reps) => `${sets === 1 ? "1 set" : `${sets} sets`} of ${reps}`;

const shape = new WebBodyMap();
/** The muscles that a list of { id, sets } trains. */
export const muscles = (items, exercises) => webMuscles(items.map(i => exercises[i.id]), items.map(i => Number(i.sets)));
/** The front and back of the body, coloured by how much each muscle is trained. Each side is drawn as one half and its reflection. */
export function bodyMap(m, width) {
  const side = (paths, levels) => { const half = paths.map((d, i) => `<path class="m${levels[i]}" d="${d}"/>`).join("");
    return `<svg width="${width}" height="${width * shape.height / shape.width}" viewBox="0 0 ${shape.width} ${shape.height}" aria-hidden="true"><path class="m0" d="${shape.head}"/>${half}<g transform="matrix(-1 0 0 1 ${shape.width} 0)">${half}</g></svg>`; };
  return `<span class="map" role="img" aria-label="Muscles trained: ${esc(m.label ? m.label[0].toLowerCase() + m.label.slice(1) : "not known")}">${side(shape.front, m.front)}${side(shape.back, m.back)}</span>`;
}
/** The blue card at the top of a routine, and of a preview of one. */
export const hero = (over, name, m) => `<div class="hero"><div class="grow"><p>${esc(over)}</p><h1>${esc(name)}</h1>${m.label ? `<p>${esc(m.label)}</p>` : ""}</div>${bodyMap(m, 54)}</div>`;
