// Pages for people arriving from a search: what OneMore is, how it works and every exercise. Built from /exercises, so it never goes out of date.
export const SITE = "https://onemore-workout.pages.dev";
const esc = s => s.replace(/[&<>"]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
const GROUPS = ["legs", "chest", "back", "shoulders", "arms", "core"], cap = s => s[0].toUpperCase() + s.slice(1);
const read = text => { const field = k => text.match(new RegExp(`^${k}: *(.+)$`, "m"))?.[1].trim() ?? ""; return { name: text.match(/^# (.+)$/m)[1].trim(), group: field("Group"), equipment: field("Equipment"), side: /^side/i.test(field("Camera")), steps: [...text.matchAll(/^\d+\. (.+)$/gm)].map(m => m[1].trim()) }; };

const questions = [
  ["Does it record me?", "No. The camera picture is read on your own device, a moment at a time, and is never saved or sent anywhere."],
  ["Which camera does it use?", "The one you choose. On a phone it asks for the front or back camera before it turns anything on, and you can change it on the page of any exercise. With the back camera you can't see the screen, so you follow the voice."],
  ["Does the website collect anything?", "It counts visits with Cloudflare Web Analytics, without cookies. That covers the page, country, browser, device type and the site you came from. It never includes your camera, exercises or history. The Android app has no internet access and counts nothing."],
  ["What does it cost?", "Nothing. It is free, open source and needs no account."],
  ["Does it work on iPhone?", "It is made to run in the browser, so there is nothing to install. Open it in Safari on iPhone, or in Chrome on Android or a computer with a webcam. On Android there is also an app."],
  ["How accurate is it?", "It is a trial version. It can miscount reps or miss a mistake, and many exercises are new and not yet tested with real people. Use it as a guide, not as medical or injury advice."],
  ["Can I add my own exercise?", "Yes. In the browser version you can show it a few good reps and it learns the movement. Check the correct form with a source you trust first."],
];
export function guide(files, android) {
  const all = Object.values(files).map(read).sort((a, b) => a.name.localeCompare(b.name));
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>How OneMore counts reps and checks form: ${all.length} exercises</title>
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<meta name="description" content="How the free OneMore rep counter works with your phone camera or webcam, what stays private, and how to do ${all.length} exercises from squats to pull-ups.">
<meta name="theme-color" content="#000000">
<link rel="canonical" href="${SITE}/guide">
<meta property="og:type" content="article"><meta property="og:site_name" content="OneMore"><meta property="og:url" content="${SITE}/guide">
<meta property="og:title" content="How OneMore counts reps and checks form"><meta property="og:description" content="A free rep counter that uses your camera, without recording.">
<meta property="og:image" content="${SITE}/share.png"><meta name="twitter:card" content="summary_large_image">
<link rel="icon" href="icon.svg" type="image/svg+xml"><link rel="apple-touch-icon" href="icon-180.png">
<link rel="preload" href="figtree.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="style.css">
</head>
<body>
<main class="guide">
<header class="row" style="gap:10px"><img class="logo" src="icon.svg" alt="" width="34" height="34"><b class="grow">OneMore</b><a class="pill" href="./">Open the app</a></header>
<h1>A rep counter that watches your form</h1>
<p>OneMore uses your phone camera or webcam to count your reps and tell you which body part to correct. It is free, runs in your browser and never records you.</p>
<h2>How it works</h2>
<ol><li>Pick an exercise, or make a routine such as Leg day.</li><li>Stand your phone upright 2 to 3 metres away so it sees your whole body.</li><li>Hold a thumbs up to start. It counts each rep and says what to fix, such as "Keep your chest up".</li><li>Hold up an open palm to finish the set. It then times your rest.</li></ol>
<h2>Questions</h2>
${questions.map(([q, a]) => `<h3>${esc(q)}</h3><p>${esc(a)}</p>`).join("\n")}
<h2>All ${all.length} exercises</h2>
${GROUPS.map(g => `<h3 id="${g}">${cap(g)}</h3>\n${all.filter(e => e.group === g).map(e => `<details><summary>${esc(e.name)}</summary><div><p>${e.equipment === "none" ? "No equipment" : cap(esc(e.equipment))}. ${e.side ? "Turn your side to the camera" : "Face the camera"}.</p><ol>${e.steps.map(s => `<li>${esc(s)}</li>`).join("")}</ol></div></details>`).join("\n")}`).join("\n")}
<p><a class="big" href="./">Start a workout</a></p>
<div class="pair links"><a class="pill" href="${android.url}">Android app ${android.version}</a><a class="pill" href="https://github.com/RJCONTACT/posture-coach">GitHub</a></div>
<p>Something wrong or missing? <a href="https://docs.google.com/forms/d/e/1FAIpQLSdHOumLr4uN5Cli0IeZSTEUVHODtnft-LpMEBzXtZVBlA22kw/viewform">Send a request or report a bug</a>. It needs no account.</p>
</main>
</body>
</html>
`;
}
export const sitemap = `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9"><url><loc>${SITE}/</loc></url><url><loc>${SITE}/guide</loc></url></urlset>
`;
export const robots = `User-agent: *\nAllow: /\nSitemap: ${SITE}/sitemap.xml\n`;
