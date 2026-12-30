// Puts the finished website in web/dist. Run the Gradle task first; see web/README.md.
import { cpSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from "node:fs";
import { execFileSync } from "node:child_process";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { guide, robots, sitemap } from "./guide.mjs";
const web = dirname(fileURLToPath(import.meta.url)), root = join(web, ".."), dist = join(web, "dist");
const algorithm = process.env.ALGORITHM_DIR || join(web, "algorithm/build/compileSync/js/main/productionLibrary/kotlin");
const mediapipe = process.env.MEDIAPIPE_DIR || join(web, "node_modules/@mediapipe/tasks-vision");
rmSync(dist, { recursive: true, force: true });
cpSync(join(web, "site"), dist, { recursive: true });
mkdirSync(join(dist, "algorithm"));
for (const f of readdirSync(algorithm)) if (f.endsWith(".mjs")) cpSync(join(algorithm, f), join(dist, "algorithm", f));
const vendor = join(dist, "vendor/mediapipe-1.5.0");
mkdirSync(join(vendor, "wasm"), { recursive: true });
for (const f of ["vision_bundle.mjs", "LICENSE", "wasm/vision_wasm_internal.js", "wasm/vision_wasm_internal.wasm"]) cpSync(join(mediapipe, f), join(vendor, f));
mkdirSync(join(dist, "models"));
for (const f of ["pose_landmarker_lite.task", "gesture_recognizer.task", "hand_signs.tflite"]) cpSync(join(root, "app/src/main/assets", f), join(dist, "models", f));
for (const d of ["exercises", "plans"]) cpSync(join(root, d), join(dist, "data", d), { recursive: true });
// Saved with every set, so it is clear later which version counted it: the date and id of the last change, such as 2026-12-29.7cc1ebe.
const git = (...a) => execFileSync("git", ["-C", root, ...a], { encoding: "utf8" }).trim();
let built = "unknown"; try { built = git("log", "-1", "--format=%cd.%h", "--date=short"); } catch { /* built outside the repository */ }
writeFileSync(join(dist, "version.js"), `export const VERSION = ${JSON.stringify(built)};\n`);
const names = d => readdirSync(join(root, d)).filter(f => f.endsWith(".md")).map(f => f.slice(0, -3));
// The README names the released app, so the website never links to one that is not out yet.
const [, url, version] = readFileSync(join(root, "README.md"), "utf8").match(/\((https:\/\/\S+\/OneMore-([\d.]+)\.apk)\)/);
// The day it came out is in the heading of its release notes, such as "## 0.11, 29 December 2026".
const heading = readFileSync(join(root, "CHANGELOG.md"), "utf8").split("\n").find(l => l.startsWith(`## ${version}, `))?.slice(3), day = heading?.split(", ")[1], date = new Date(`${day} UTC`).toISOString().slice(0, 10);
// Where GitHub shows the notes of that version: its heading in small letters, without dots and commas, and with dashes for spaces.
const notes = `https://github.com/RJCONTACT/posture-coach/blob/main/CHANGELOG.md#${heading.toLowerCase().replace(/[^a-z0-9 -]/g, "").replace(/ /g, "-")}`;
const exercises = Object.fromEntries(names("exercises").map(n => [n, readFileSync(join(root, `exercises/${n}.md`), "utf8")]));
writeFileSync(join(dist, "guide.html"), guide(exercises, { url, version })); writeFileSync(join(dist, "sitemap.xml"), sitemap); writeFileSync(join(dist, "robots.txt"), robots);
writeFileSync(join(dist, "data/index.json"), JSON.stringify({ android: { url, version, date, notes }, exercises, plans: names("plans") }));
console.log("Built web/dist");
