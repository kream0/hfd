// How the app shows Tilawa's positions (ReciteSession.onTilawa), on the Recite bench's recordings:
// "through": the word Tilawa hears lit at once (as its demo does); "before": the words before it
// lit, the word itself once the next is heard (the app; it also lights it at a pause, not modelled
// here). Per case: words lit, lit over 0.3 s before the word began ("early"), lit though not said
// (a skipped āya); in the totals each word's lag from its end (the recordings said as written).
// Usage: node display.mjs <bench dir> [full|lite] [only-regex]   (memorization sessions)
import fs from "node:fs";
import path from "node:path";
import { createTilawa, readWav } from "@tilawa/core/node";

const [dir, tier = "full", only = "", mode = "passage"] = process.argv.slice(2);
const root = process.env.WARAQA_ROOT || path.resolve(path.dirname(new URL(import.meta.url).pathname), "..", "..");

// The text's words per āya as the app counts them (Arabic.words: tokens with a letter).
const LETTER = /[\u0621-\u063A\u0641-\u064A\u0671-\u06D3]/;
const words = new Map();
for (const line of fs.readFileSync(path.join(root, "app/src/main/assets/quran/quran-uthmani.txt"), "utf8").split("\n")) {
  const [s, a, t] = line.split("|");
  if (!t) continue;
  let w = t.split(" ").filter((x) => LETTER.test(x));
  if (+a === 1 && +s !== 1 && +s !== 9 && w.length > 4 && w[0].startsWith("بِسْمِ")) w = w.slice(4);
  words.set(`${s}:${a}`, w.length);
}

const cases = fs.readFileSync(path.join(dir, "cases.tsv"), "utf8").trim().split("\n").map((l) => {
  const f = l.split("\t");
  const [s, ra] = f[1].split(":");
  const [a1, a2] = ra.split("-").map(Number);
  const spans = new Map();
  const order = [];
  for (const seg of (f[3] || "").split(",").filter(Boolean)) {
    const [ref, rest] = seg.split("@");
    const [span, ws] = rest.split("~");
    const [t0, t1] = span.split("-").map(Number);
    order.push(ref);
    if (!spans.has(ref)) spans.set(ref, { t0, t1, starts: ws ? ws.split(";").map(Number) : null });
  }
  return { id: f[0], surah: +s, from: a1, to: a2 || a1, wav: f[2], spans, order, mistakes: f[6] || "", owner: f[0].startsWith("owner-") };
}).filter((c) => !only || new RegExp(only).test(c.id));


const tilawa = await createTilawa({ tier, telemetry: false, cacheDir: path.join(dir, ".tilawa") });
const states = {}; const LAGS = {};
const tot = { through: { lit: 0, early: 0, skipLit: 0 }, before: { lit: 0, early: 0, skipLit: 0 }, said: 0 };
for (const c of cases) {
  if (c.owner) continue;
  const refs = [];
  for (let a = c.from; a <= c.to; a++) refs.push(`${c.surah}:${a}`);
  const offset = new Map(); let n = 0;
  for (const r of refs) { offset.set(r, n); n += words.get(r); }
  const flat = (w) => (offset.has(`${w.surah}:${w.ayah}`) ? offset.get(`${w.surah}:${w.ayah}`) + Math.min(w.word, words.get(`${w.surah}:${w.ayah}`)) - 1 : null);
  // word start times (flat), NaN when not said
  const start = new Array(n).fill(NaN);
  for (const r of refs) { const sp = c.spans.get(r); if (!sp) continue; const k = words.get(r), o = offset.get(r);
    for (let w = 0; w < k; w++) start[o + w] = sp.starts && sp.starts.length === k ? sp.starts[w] : sp.t0 + (sp.t1 - sp.t0) * w / k; }
  const sim = { through: { pos: 0, lit: new Array(n).fill(NaN) }, before: { pos: 0, lit: new Array(n).fill(NaN) } }; const end = new Array(n).fill(NaN);
  for (const r of refs) { const sp = c.spans.get(r); if (!sp) continue; const k = words.get(r), o = offset.get(r); for (let w = 0; w < k; w++) end[o + w] = sp.starts && sp.starts.length === k ? (w + 1 < k ? sp.starts[w + 1] : sp.t1) : sp.t0 + (sp.t1 - sp.t0) * (w + 1) / k; }
  const session = tilawa.startMemorization({ surah: c.surah, fromAyah: c.from, toAyah: c.to });
  session.subscribe((e) => {
    if (e.type !== "position") return;
    const ob = e.observed?.[0]?.word;
    states[e.state + (ob ? "+obs" : "")] = (states[e.state + (ob ? "+obs" : "")] || 0) + 1;
    if (!ob) return;
    const at = flat(ob); if (at == null) return;
    for (const k of ["through", "before"]) {
      const s = sim[k];
      const upto = k === "before" ? (at === n - 1 ? at : at - 1) : at;
      if (e.relocated || at - s.pos > 3) s.pos = at;
      for (let w = s.pos; w <= upto; w++) if (Number.isNaN(s.lit[w])) s.lit[w] = e.timeMs / 1000;
      s.pos = upto + 1;
    }
  });
  const { samples, sampleRate } = await readWav(path.join(dir, c.wav));
  const step = Math.round(sampleRate * 0.1);
  for (let i = 0; i < samples.length; i += step) await session.pushAudio(samples.subarray(i, i + step), sampleRate);
  await session.end();
  const line = [c.id];
  for (const k of ["through", "before"]) {
    let lit = 0, early = 0, skipLit = 0;
    for (let w = 0; w < n; w++) { const t = sim[k].lit[w]; if (Number.isNaN(t)) continue; lit++;
      if (Number.isNaN(start[w])) skipLit++; else { if (t < start[w] - 0.3) early++; if (!c.id.match(/skip|again|swap/)) (LAGS[k] ||= []).push(t - end[w]); } }
    tot[k].lit += lit; tot[k].early += early; tot[k].skipLit += skipLit;
    line.push(`${k}: lit ${lit}/${n} early ${early} unsaidLit ${skipLit}`);
  }
  tot.said += start.filter((x) => !Number.isNaN(x)).length;
  console.log(line.join("  "));
}
console.log("TOTAL said", tot.said, JSON.stringify(tot));
console.log("STATES", JSON.stringify(states));
for (const k of ["through", "before"]) { const a = LAGS[k].sort((x, y) => x - y); const q = (p) => a[Math.floor(p * (a.length - 1))].toFixed(2); console.log(k === "through" ? "THROUGH-OBSERVED" : "BEFORE-OBSERVED", "lag from word end p10", q(0.1), "p50", q(0.5), "p90", q(0.9), "n", a.length, "over 1s", a.filter((x) => x > 1).length, "over 2s", a.filter((x) => x > 2).length); }
