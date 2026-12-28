// Run after web/build.mjs: node --test web/test/search.test.mjs
import test from "node:test"; import assert from "node:assert/strict"; import { existsSync, readFileSync } from "node:fs";
const read = f => readFileSync(new URL("../dist/" + f, import.meta.url), "utf8"), home = read("index.html"), guide = read("guide.html");
const meta = (h, n) => h.match(new RegExp(`<meta (?:name|property)="${n}" content="([^"]*)"`))?.[1];
test("search and sharing text fits and points to this site", () => { for (const h of [home, guide]) {
  assert.ok(h.match(/<title>(.*)<\/title>/)[1].length <= 60); assert.ok(meta(h, "description").length <= 160); assert.match(h, /rel="canonical" href="https:\/\/onemore-workout\.pages\.dev\//); assert.ok(existsSync(new URL("../dist/" + meta(h, "og:image").split("/").pop(), import.meta.url)));
  assert.equal((h.match(/<h1/g) || []).length, 1); } });
test("the facts for search engines are readable", () => { const g = JSON.parse(home.match(/ld\+json">(.*)<\/script>/)[1])["@graph"]; assert.deepEqual(g.map(x => x["@type"]), ["WebSite", "WebApplication"]); });
test("the guide lists every exercise with its steps", () => { const all = Object.keys(JSON.parse(read("data/index.json")).exercises); assert.equal((guide.match(/<details>/g) || []).length, all.length); assert.ok(home.includes(`${all.length} exercises`)); assert.ok(!guide.includes("undefined") && !guide.includes("<ol></ol>")); });
test("robots and sitemap", () => { assert.match(read("robots.txt"), /Sitemap: https/); for (const p of ["/", "/guide"]) assert.ok(read("sitemap.xml").includes(`pages.dev${p}</loc>`)); assert.match(read("404.html"), /noindex/); });
test("the Android link names the released version", () => { const { url, version } = JSON.parse(read("data/index.json")).android; assert.ok(url.endsWith(`/OneMore-${version}.apk`)); assert.ok(guide.includes(`href="${url}"`)); });
test("the page may contact only itself and the visit counter", () => { const rule = read("_headers").match(/connect-src ([^;]*)/)[1]; assert.equal(rule, "'self' https://cloudflareinsights.com/cdn-cgi/rum"); });
