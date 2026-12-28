// The 3D exercise figure, the same one the Android app draws. Working muscles are blue; the part to fix turns red.
const ACCENT = [91, 157, 255], WRONG = [255, 90, 79], BODY = [140, 151, 164], GEAR = [89, 99, 110], CABLE = [107, 117, 128];
const add = (a, b) => [a[0] + b[0], a[1] + b[1], a[2] + b[2]], sub = (a, b) => add(a, mul(b, -1)), mul = (a, k) => [a[0] * k, a[1] * k, a[2] * k];
const unit = a => { const l = Math.hypot(...a); return l < 1e-9 ? [0, 0, 0] : mul(a, 1 / l); };
const css = c => `rgb(${c.map(Math.round)})`, mix = (a, b, k) => a.map((v, i) => v + (b[i] - v) * k);

export function drawFigure(canvas, motion, works, { p, sway = 0, wrong = null, mirrored = false, tint = null }) {
  const dpr = Math.min(devicePixelRatio || 1, 2), W = canvas.clientWidth, H = canvas.clientHeight;
  if (!W || !H) return;
  if (canvas.width !== Math.round(W * dpr) || canvas.height !== Math.round(H * dpr)) { canvas.width = Math.round(W * dpr); canvas.height = Math.round(H * dpr); }
  const style = getComputedStyle(canvas), pad = parseFloat(style.paddingLeft) || 0;
  const ctx = canvas.getContext("2d");
  // Padding makes the drawing area smaller than the box, so work in the drawing's own size.
  const w = W - 2 * pad, h = H - 2 * pad;
  ctx.setTransform(canvas.width / w, 0, 0, canvas.height / h, 0, 0); ctx.clearRect(0, 0, w, h);
  if (mirrored) { ctx.translate(w, 0); ctx.scale(-1, 1); }
  const yaw = (motion.yaw + sway) * Math.PI / 180, tilt = 7 * Math.PI / 180;
  const turn = v => { const x = v[0] * Math.cos(yaw) + v[2] * Math.sin(yaw), z = -v[0] * Math.sin(yaw) + v[2] * Math.cos(yaw);
    return [x, v[1] * Math.cos(tilt) - z * Math.sin(tilt), z * Math.cos(tilt) + v[1] * Math.sin(tilt)]; };
  const seen = [0, .5, 1].flatMap(k => { const q = motion.pose(k, 0); return [add(q[0], [0, .13, 0]), add(q[0], [0, 0, .12]), add(q[0], [0, 0, -.12]), q[2], ...[7, 8, 13, 14, 11, 12, 5, 6].map(i => q[i])]; }).map(turn);
  const xs = seen.map(v => v[0]), ys = seen.map(v => v[1]);
  const l = Math.min(...xs) - .16, r = Math.max(...xs) + .16, b = Math.min(...ys) - .12, t = Math.max(...ys) + .06;
  const k = Math.min(w / (r - l), h / (t - b));
  const dot = v => { const q = turn(v), near = 1 + q[2] * .12; return { x: w / 2 + (q[0] - (l + r) / 2) * k * near, y: h / 2 - (q[1] - (b + t) / 2) * k * near, z: q[2], s: k * near }; };
  const colour = part => part === wrong ? WRONG : works.includes(part) ? (tint || ACCENT) : tint ? mix(tint, [43, 91, 224], .45) : BODY;
  const limbs = [], limb = (a, c, ra, rb, col) => { const A = dot(a), B = dot(c); limbs.push({ A, B, ra: ra * A.s, rb: rb * B.s, col, z: (A.z + B.z) / 2 }); };
  const q = motion.pose(p, 0), [head, chest, pelvis] = q, shoulder = [q[3], q[4]], elbow = [q[5], q[6]], hand = [q[7], q[8]], hip = [q[9], q[10]], knee = [q[11], q[12]], foot = [q[13], q[14]];
  const back = colour("BACK"), arm = colour("ARMS"), leg = colour("LEGS"), hd = colour("HEAD"), sh = works.includes("SHOULDERS") || wrong === "SHOULDERS" ? colour("SHOULDERS") : arm;
  if (motion.seat != null) limb([-.16, motion.seat - .05, -.04], [.16, motion.seat - .05, -.04], .05, .05, GEAR);
  if (motion.bench) { const [y, z0, z1] = motion.bench; for (const x of [-.1, 0, .1]) limb([x, y - .05, z0], [x, y - .05, z1], .045, .045, GEAR); }
  if (motion.support) { const [x, y, z] = motion.support; limb([x, y - .07, z - .45], [x, y - .07, z + .1], .05, .05, GEAR); }
  const waist = add(pelvis, mul(sub(chest, pelvis), .35)), rib = add(chest, mul(sub(pelvis, chest), .22));
  limb(add(mul(shoulder[0], .72), mul(chest, .28)), add(mul(shoulder[1], .72), mul(chest, .28)), .085, .085, back);
  limb(add(rib, [.06, 0, 0]), add(waist, [.03, 0, 0]), .115, .095, back); limb(add(rib, [-.06, 0, 0]), add(waist, [-.03, 0, 0]), .115, .095, back);
  limb(hip[0], hip[1], .1, .1, leg); limb(waist, pelvis, .1, .105, back);
  limb(chest, head, .05, .05, hd); limb(head, add(head, mul(unit(sub(head, chest)), .05)), .095, .1, hd);
  for (const i of [0, 1]) {
    limb(hip[i], knee[i], .088, .06, leg); limb(knee[i], foot[i], .058, .038, leg); limb(foot[i], add(foot[i], [.02 * (1 - 2 * i), -.025, .15]), .04, .032, leg);
    const ua = sub(elbow[i], shoulder[i]);
    limb(shoulder[i], add(shoulder[i], mul(ua, .35)), .068, .056, sh); limb(add(shoulder[i], mul(ua, .3)), elbow[i], .055, .044, arm);
    limb(elbow[i], hand[i], .045, .032, arm); limb(hand[i], add(hand[i], mul(unit(sub(hand[i], elbow[i])), .05)), .038, .036, arm);
  }
  const fore = i => unit(sub(hand[i], elbow[i])), grip = [0, 1].map(i => add(hand[i], mul(fore(i), .05)));
  if (motion.cable) limb(motion.cable, mul(add(...grip), .5), .007, .007, CABLE);
  if (motion.prop === "DUMBBELL" || motion.prop === "HAMMER") grip.forEach((g, i) => {
    if (i === 1 && motion.support) return;
    const f = fore(i), a = motion.prop === "DUMBBELL" ? [1, 0, 0] : unit([0, f[2], -f[1]]), at = d => add(g, mul(a, d));
    limb(at(-.07), at(.07), .016, .016, GEAR); limb(at(-.1), at(-.07), .052, .052, GEAR); limb(at(.07), at(.1), .052, .052, GEAR);
  });
  else if (motion.prop === "BAR") limb(add(grip[0], [.18, 0, 0]), add(grip[1], [-.18, 0, 0]), .017, .017, GEAR);
  else if (motion.prop !== "NONE") limb(grip[0], grip[1], .015, .015, GEAR);
  limbs.sort((a, c) => a.z - c.z).forEach(o => paint(ctx, o));
}

/** A rounded, tapered tube, lighter on its upper-left side so it looks solid. */
function paint(ctx, { A, B, ra, rb, col }) {
  const dx = B.x - A.x, dy = B.y - A.y, len = Math.max(Math.hypot(dx, dy), .01), n = [-dy / len, dx / len], r = Math.max(ra, rb);
  let lx = n[0] * r, ly = n[1] * r;
  if (lx + ly > 0) { lx = -lx; ly = -ly; }
  if (len < r) lx = ly = -r * .7;
  const g = ctx.createLinearGradient(A.x + lx, A.y + ly, A.x - lx, A.y - ly);
  g.addColorStop(0, css(mix(col, [255, 255, 255], .28))); g.addColorStop(.5, css(col)); g.addColorStop(1, css(mix(col, [0, 0, 0], .5)));
  ctx.fillStyle = g;
  if (len > .5) { ctx.beginPath(); ctx.moveTo(A.x + n[0] * ra, A.y + n[1] * ra); ctx.lineTo(B.x + n[0] * rb, B.y + n[1] * rb); ctx.lineTo(B.x - n[0] * rb, B.y - n[1] * rb); ctx.lineTo(A.x - n[0] * ra, A.y - n[1] * ra); ctx.fill(); }
  for (const [P, R] of [[A, ra], [B, rb]]) { ctx.beginPath(); ctx.arc(P.x, P.y, R, 0, 7); ctx.fill(); }
}
