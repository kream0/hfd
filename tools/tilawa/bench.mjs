// Tilawa (github.com/yazinsai/tilawa, @tilawa/core) on the Recite bench's recordings: the same
// cases as ReciteBench (tools/recite/prepare.py, and the owner's kept sessions from
// tools/recite/owner.py), streamed as the app would, and scored as the bench scores ours.
// Usage: node bench.mjs <bench dir> [full|lite] [only-regex] [free]
//   memorization sessions for the passage (as the faḍāʾil), or free recitation ("free": the
//   Qur'an section, found by what is said).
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
const out = [];
const total = { said: 0, reached: 0, lags: [], falseWarn: 0, cleanCases: 0, warnings: 0, swaps: 0, caught: 0, skips: 0, skipFlagged: 0, procMs: 0, audioS: 0, jumps: 0 };

for (const c of cases) {
  const refs = [];
  for (let a = c.from; a <= c.to; a++) refs.push(`${c.surah}:${a}`);
  const offset = new Map();
  let n = 0;
  for (const r of refs) { offset.set(r, n); n += words.get(r); }
  const flat = (w) => (offset.has(`${w.surah}:${w.ayah}`) ? offset.get(`${w.surah}:${w.ayah}`) + w.word - 1 : null);
  const session = mode === "free" ? tilawa.startFreeRecitation() : tilawa.startMemorization({ surah: c.surah, fromAyah: c.from, toAyah: c.to });
  const reached = new Array(n).fill(NaN);
  const events = [];
  let best = -1, jumps = 0, outside = 0;
  // (The owner's sessions: where it went, āya by āya, and how sure it was: their words aren't timed.)
  const trail = [];
  let lastAya = "", lastState = "";
  session.subscribe((e) => {
    events.push(e);
    if (e.type === "position" && (c.owner || mode === "free")) {
      const w = e.observed?.[0]?.word;
      const aya = w ? `${w.surah}:${w.ayah}` : "-";
      if (aya !== lastAya || e.state !== lastState) trail.push(`${aya}${e.state === "locked" ? "" : "(" + e.state + ")"}@${(e.timeMs / 1000).toFixed(0)}`);
      lastAya = aya; lastState = e.state;
    }
    if (e.type !== "position" || !e.observed?.length) return;
    const f = flat(e.observed[0].word);
    if (f == null) { outside++; return; }
    if (best >= 0 && f < best - 3) jumps++;
    best = f;
    for (let w = 0; w <= f; w++) if (Number.isNaN(reached[w])) reached[w] = e.timeMs / 1000;
  });
  const { samples, sampleRate } = await readWav(path.join(dir, c.wav));
  const step = Math.round(sampleRate * 0.32);
  const t0 = performance.now();
  for (let i = 0; i < samples.length; i += step) await session.pushAudio(samples.subarray(i, i + step), sampleRate);
  await session.end();
  const ms = performance.now() - t0;
  const seconds = samples.length / sampleRate;
  total.procMs += ms; total.audioS += seconds;
  const confirmed = events.filter((e) => e.type === "checker" && e.state === "confirmed");
  // Scored as the bench: the āyāt recited (spans), each word's lag from its end (the next word's start).
  let said = 0, got = 0;
  const lags = [];
  const clean = !c.owner && !c.mistakes && !/-(skip|again)/.test(c.id);
  for (const r of refs) {
    const sp = c.spans.get(r);
    if (!sp && !c.owner) continue;
    const k = words.get(r), o = offset.get(r);
    for (let w = 0; w < k; w++) {
      said++;
      if (!Number.isNaN(reached[o + w])) got++;
      if (sp && clean) {
        const end = sp.starts && sp.starts.length === k ? (w + 1 < k ? sp.starts[w + 1] : sp.t1) : sp.t0 + ((sp.t1 - sp.t0) * (w + 1)) / k;
        if (!Number.isNaN(reached[o + w])) lags.push(reached[o + w] - end);
      }
    }
  }
  // Mistakes said on purpose (prepare.py, 7th column: "S:A#w,…" 1-based); skipped āyāt: in the passage, not in the spans, before the last recited.
  const swaps = c.mistakes ? c.mistakes.split(",").filter(Boolean).map((m) => { const [ra, w] = m.split("#"); return { ref: ra, w: +w }; }) : [];
  const caught = swaps.filter((m) => confirmed.some((e) => `${e.location.surah}:${e.location.ayah}` === m.ref && Math.abs(e.location.word - m.w) <= 1 && e.errorClass !== "skipped_passage")).length;
  const lastRecited = refs.reduce((x, r, i) => (c.spans.has(r) ? i : x), -1);
  const skipped = c.owner ? [] : refs.filter((r, i) => i < lastRecited && !c.spans.has(r));
  const skipFlagged = skipped.length && confirmed.some((e) => (e.errorClass === "skipped_passage" || e.errorClass === "omitted_word") && skipped.includes(`${e.location.surah}:${e.location.ayah}`)) ? 1 : 0;
  total.said += said; total.reached += got; total.lags.push(...lags);
  total.warnings += confirmed.length;
  if (clean) { total.cleanCases++; total.falseWarn += confirmed.length; }
  total.swaps += swaps.length; total.caught += caught;
  if (skipped.length) { total.skips++; total.skipFlagged += skipFlagged; }
  total.jumps += jumps;
  const q = (a, p) => (a.length ? a.slice().sort((x, y) => x - y)[Math.floor((a.length - 1) * p)] : NaN);
  const warn = confirmed.map((e) => `${e.errorClass}@${e.location.surah}:${e.location.ayah}#${e.location.word}`).join(" ");
  const line = `${c.id.padEnd(40)} followed ${String(got).padStart(3)}/${String(said).padEnd(3)}` +
    (lags.length ? `  lag p50 ${q(lags, 0.5).toFixed(1)} p90 ${q(lags, 0.9).toFixed(1)} s` : "") +
    `  ${(ms / seconds).toFixed(0)} ms/s` + (jumps ? `  BACK JUMPS ${jumps}` : "") + (outside ? `  outside ${outside}` : "") +
    (swaps.length ? `  SWAPS CAUGHT ${caught}/${swaps.length}` : "") + (skipped.length ? `  SKIP ${skipFlagged ? "flagged" : "NOT flagged"}` : "") +
    (confirmed.length ? `  ${clean ? "FALSE " : ""}WARNINGS ${confirmed.length}: ${warn}` : "");
  console.log(line);
  out.push(line);
  if (trail.length) { const t = "    path: " + trail.join(" "); console.log(t); out.push(t); }
  session.dispose();
}
const q = (a, p) => (a.length ? a.slice().sort((x, y) => x - y)[Math.floor((a.length - 1) * p)] : NaN);
const sum = `ALL ${cases.length} cases (tilawa ${tier}, ${mode}): followed ${total.reached}/${total.said} (${((100 * total.reached) / Math.max(1, total.said)).toFixed(1)} %); ` +
  `lag p50 ${q(total.lags, 0.5).toFixed(2)} p90 ${q(total.lags, 0.9).toFixed(2)} s; warnings ${total.warnings}, on the ${total.cleanCases} said as written ${total.falseWarn}; ` +
  `swaps caught ${total.caught}/${total.swaps}; skipped āya flagged ${total.skipFlagged}/${total.skips}; back jumps ${total.jumps}; ` +
  `${(total.procMs / total.audioS).toFixed(0)} ms per second of audio (this machine)`;
console.log(sum);
fs.writeFileSync(path.join(dir, `tilawa-${tier}-${mode}.txt`), out.join("\n") + "\n" + sum + "\n");
await tilawa.dispose();
