// Puts the finished website in web/dist. Run the Gradle task first; see web/README.md.
import { cpSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from "node:fs";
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
const names = d => readdirSync(join(root, d)).filter(f => f.endsWith(".md")).map(f => f.slice(0, -3));
// The README names the released app, so the website never links to one that is not out yet.
const [, url, version] = readFileSync(join(root, "README.md"), "utf8").match(/\((https:\/\/\S+\/OneMore-([\d.]+)\.apk)\)/);
const exercises = Object.fromEntries(names("exercises").map(n => [n, readFileSync(join(root, `exercises/${n}.md`), "utf8")]));
writeFileSync(join(dist, "guide.html"), guide(exercises, { url, version })); writeFileSync(join(dist, "sitemap.xml"), sitemap); writeFileSync(join(dist, "robots.txt"), robots);
writeFileSync(join(dist, "data/index.json"), JSON.stringify({ android: { url, version }, exercises, plan: names("plans")[0] }));
console.log("Built web/dist");
