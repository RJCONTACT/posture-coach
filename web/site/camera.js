// Reads the front camera and turns each picture into 33 body points, all inside the browser.
// Pictures are never saved or sent. The site's security rules let the page contact only itself and Cloudflare's visit counter.
import { FilesetResolver, PoseLandmarker, GestureRecognizer } from "./vendor/mediapipe-1.5.0/vision_bundle.mjs";
import { WebBody } from "./algorithm/algorithm.mjs";

const FRAME_MS = 95;
let loading = null, hands = 0;
const here = p => new URL(p, import.meta.url).href;

/** Downloads the tracker once. Later visits use the browser's own copy. */
export function load() {
  return loading ||= (async () => {
    const files = await FilesetResolver.forVisionTasks(here("vendor/mediapipe-1.5.0/wasm"));
    const pose = await PoseLandmarker.createFromOptions(files, { baseOptions: { modelAssetPath: here("models/pose_landmarker_lite.task"), delegate: "CPU" }, runningMode: "VIDEO", numPoses: 1 });
    // Posture checks and the buttons still work if hand signs can't load.
    const signs = await GestureRecognizer.createFromOptions(files, { baseOptions: { modelAssetPath: here("models/gesture_recognizer.task"), delegate: "CPU" }, runningMode: "IMAGE", numHands: 1 }).catch(() => null);
    return { pose, signs };
  })().catch(e => { loading = null; throw e; });
}

export class Camera {
  constructor(onBody, onError) { this.onBody = onBody; this.onError = onError; this.crop = document.createElement("canvas"); this.crop.width = this.crop.height = 256; }

  async start(video) {
    const run = this.run = {};
    try {
      if (!navigator.mediaDevices?.getUserMedia) throw Object.assign(new Error(), { name: "NoCamera" });
      const [stream, tools] = await Promise.all([
        navigator.mediaDevices.getUserMedia({ audio: false, video: { facingMode: "user", width: { ideal: 640 }, height: { ideal: 480 }, frameRate: { ideal: 15, max: 30 } } })
          .then(s => { if (run !== this.run) { s.getTracks().forEach(t => t.stop()); return null; } return this.stream = s; }),
        load(),
      ]);
      if (run !== this.run || !stream) return;
      stream.getVideoTracks()[0].addEventListener("ended", () => { if (run === this.run) this.onError("The camera stopped. Go back and start the set again."); });
      video.srcObject = stream; await video.play();
      this.loop(run, video, tools);
    } catch (e) {
      if (run !== this.run) return;
      this.stop();
      this.onError(e.name === "NotAllowedError" ? "Allow the camera for this site, then start the set again."
        : e.name === "NoCamera" || e.name === "NotFoundError" ? "No camera found. Open this page in Safari or Chrome."
        : e.name === "NotReadableError" ? "The camera is busy. Close other camera apps and try again."
        : "The posture tracker couldn't load. Check your connection and try again.");
    }
  }
  stop() { this.run = null; this.stream?.getTracks().forEach(t => t.stop()); this.stream = null; }

  loop(run, video, tools) {
    let last = 0;
    const step = () => {
      if (run !== this.run) return;
      const now = performance.now();
      if (now - last >= FRAME_MS && video.readyState >= 2 && video.videoWidth) {
        last = now;
        try { this.look(video, now, tools); } catch (e) { console.error(e); this.stop(); return this.onError("Posture tracking stopped working. Go back and start the set again."); }
      }
      requestAnimationFrame(step);
    };
    step();
  }
  look(video, now, { pose, signs }) {
    const r = pose.detectForVideo(video, now), flat = r.landmarks[0], world = r.worldLandmarks[0], aspect = video.videoWidth / video.videoHeight;
    const body = flat && world ? new WebBody(flat.flatMap(p => [p.x * aspect, p.y]), world.flatMap(p => [p.x, p.y, p.z]), flat.map(p => p.visibility ?? 0)) : null;
    r.close?.();
    this.onBody(now, body, body && signs ? this.sign(video, body, signs) : null);
  }
  /** Looks at one raised hand per picture, cut out and enlarged. */
  sign(video, body, signs) {
    const areas = body.hands();
    if (!areas.length) return null;
    const [x, y, s] = areas[hands++ % areas.length], W = video.videoWidth, H = video.videoHeight, size = Math.min(s * H, W, H);
    if (size < 24) return null;
    const at = (v, max) => Math.min(Math.max(v * H, 0), max - size);
    this.crop.getContext("2d", { willReadFrequently: true }).drawImage(video, at(x, W), at(y, H), size, size, 0, 0, 256, 256);
    const best = signs.recognize(this.crop).gestures[0]?.[0];
    return !best || best.score < .5 ? null : best.categoryName === "Thumb_Up" ? "THUMB_UP" : best.categoryName === "Open_Palm" ? "OPEN_PALM" : null;
  }
}
