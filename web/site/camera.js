// Reads the front or back camera and turns each picture into 33 body points, all inside the browser.
// Pictures are never saved or sent. The site's security rules let the page contact only itself and Cloudflare's visit counter.
import { FilesetResolver, PoseLandmarker, GestureRecognizer, ImageClassifier } from "./vendor/mediapipe-1.5.0/vision_bundle.mjs";
import { WebBody, WebSignReader } from "./algorithm/algorithm.mjs";

const FRAME_MS = 95;
let loading = null, turn = 0;
const here = p => new URL(p, import.meta.url).href;

/** Downloads the tracker once. Later visits use the browser's own copy. */
export function load() {
  return loading ||= (async () => {
    const files = await FilesetResolver.forVisionTasks(here("vendor/mediapipe-1.5.0/wasm"));
    const pose = await PoseLandmarker.createFromOptions(files, { baseOptions: { modelAssetPath: here("models/pose_landmarker_lite.task"), delegate: "CPU" }, runningMode: "VIDEO", numPoses: 1 });
    // Posture checks and the buttons still work if hand signs can't load.
    const fingers = await GestureRecognizer.createFromOptions(files, { baseOptions: { modelAssetPath: here("models/gesture_recognizer.task"), delegate: "CPU" }, runningMode: "IMAGE", numHands: 1 }).catch(() => null);
    const gloves = await ImageClassifier.createFromOptions(files, { baseOptions: { modelAssetPath: here("models/hand_signs.tflite"), delegate: "CPU" }, runningMode: "IMAGE" }).catch(() => null);
    return { pose, fingers, gloves };
  })().catch(e => { loading = null; throw e; });
}

export class Camera {
  constructor(onBody, onError) { this.onBody = onBody; this.onError = onError; this.crop = document.createElement("canvas"); this.crop.width = this.crop.height = 256; }

  /** [lens] is "user" for the front camera or "environment" for the back one. A device with only one camera uses that. */
  async start(video, lens) {
    const run = this.run = {}; this.reader = new WebSignReader();
    try {
      if (!navigator.mediaDevices?.getUserMedia) throw Object.assign(new Error(), { name: "NoCamera" });
      const [stream, tools] = await Promise.all([
        navigator.mediaDevices.getUserMedia({ audio: false, video: { facingMode: lens, width: { ideal: 640 }, height: { ideal: 480 }, frameRate: { ideal: 15, max: 30 } } })
          .then(s => { if (run !== this.run) { s.getTracks().forEach(t => t.stop()); return null; } return this.stream = s; }),
        load(),
      ]);
      if (run !== this.run || !stream) return;
      stream.getVideoTracks()[0].addEventListener("ended", () => { if (run === this.run) this.onError("The camera stopped. Go back and start the set again."); });
      // Only the picture on screen is mirrored, never what the tracker reads, so left and right are the same with both cameras. Browsers don't always say which one they opened.
      video.classList.toggle("rear", (stream.getVideoTracks()[0].getSettings().facingMode || lens) === "environment");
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
  look(video, now, { pose, fingers, gloves }) {
    const r = pose.detectForVideo(video, now), flat = r.landmarks[0], world = r.worldLandmarks[0], aspect = video.videoWidth / video.videoHeight;
    const body = flat && world ? new WebBody(flat.flatMap(p => [p.x * aspect, p.y]), world.flatMap(p => [p.x, p.y, p.z]), flat.map(p => p.visibility ?? 0)) : null;
    r.close?.();
    this.onBody(now, body, body ? this.sign(video, now, body, fingers, gloves) : null);
  }
  /** Looks at the raised hands, cut out of the picture. The finger model is slow, so it takes the hands in turn. */
  sign(video, now, body, fingers, gloves) {
    const areas = body.hands(), W = video.videoWidth, H = video.videoHeight, mine = turn++ % (areas.length || 1), shapes = []; let joints = null;
    areas.forEach(([x, y, s, hand], i) => {
      const size = Math.min(s * H, W, H), at = (v, max) => Math.min(Math.max(v * H, 0), max - size);
      if (size < 24) return;
      this.crop.getContext("2d", { willReadFrequently: true }).drawImage(video, at(x, W), at(y, H), size, size, 0, 0, 256, 256);
      if (gloves) { const c = gloves.classify(this.crop).classifications[0].categories, sure = n => c.find(q => q.categoryName === n)?.score ?? 0; shapes.push([hand, sure("Thumb_Up"), sure("Open_Palm")]); }
      if (fingers && i === mine) { const best = fingers.recognize(this.crop).gestures[0]?.[0], sure = n => best?.categoryName === n ? best.score : 0; joints = [hand, sure("Thumb_Up"), sure("Open_Palm")]; }
    });
    return this.reader.read(now, body, shapes, joints);
  }
}
