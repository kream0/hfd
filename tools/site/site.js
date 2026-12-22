(() => {
  // The APK link's QR code, and al-Ikhlāṣ's āyāt (words per āya), filled in by tools/site/build.py.
  const QR = {{QR_JSON}};
  const AYAT = {{AYAT_JSON}};
  const reduce = matchMedia("(prefers-reduced-motion: reduce)").matches;
  const root = document.documentElement;
  const css = name => getComputedStyle(root).getPropertyValue(name).trim();
  let T = {};
  const readTheme = () => {
    T = {
      bg: css("--bg"), surface: css("--surface"), fg: css("--fg"), dim: css("--dim"), faint: css("--faint"),
      off: css("--track"), accent: css("--accent"), star: css("--star"), starOff: css("--star-off"), lamp: css("--lamp-flat"),
      qrFg: css("--qr-fg"), qrBg: css("--qr-bg"),
    };
  };
  readTheme();

  // ---------------------------------------------------------------- the app's star: it fills with light from its foot
  const starPath = (ctx, c, r) => {
    const inner = r * Math.cos(Math.PI / 4) / Math.cos(Math.PI / 8);
    ctx.beginPath();
    for (let i = 0; i < 16; i++) {
      const a = i * Math.PI / 8, k = i % 2 ? inner : r;
      ctx.lineTo(c + k * Math.cos(a), c + k * Math.sin(a));
    }
    ctx.closePath();
  };
  const drawStar = (canvas, p) => {
    const ctx = canvas.getContext("2d"), W = canvas.width, r = W * 0.475;
    ctx.clearRect(0, 0, W, W);
    starPath(ctx, W / 2, r);
    ctx.fillStyle = T.starOff; ctx.fill();
    if (p <= 0) return;
    if (p < 1) {
      const level = W * 0.03 + W * 0.94 * (1 - p), soft = W * 0.09, g = ctx.createLinearGradient(0, level - soft, 0, level + soft);
      g.addColorStop(0, T.star + "00"); g.addColorStop(1, T.star);
      ctx.fillStyle = g;
    } else ctx.fillStyle = T.star;
    ctx.fill();
  };

  // ---------------------------------------------------------------- the plan: each āya ×3, a pause after each
  // As the player builds it: āya, pause as long as the āya (to say it again), ×3, next āya. Each
  // āya's strength star fills a step more every time its three repetitions are done.
  const memo = (() => {
    const bar = document.getElementById("plan"), chip = document.getElementById("plan-chip");
    const rows = [...document.querySelectorAll("#ayat li")];
    const stars = rows.map(li => li.querySelector("canvas"));
    const REPS = 3, CYCLE = 15000;
    const segs = [];
    AYAT.forEach((words, a) => {
      const len = 0.8 + 0.35 * words;
      for (let r = 1; r <= REPS; r++) { segs.push({ a, r, rec: true, len }); segs.push({ a, r, rec: false, len }); }
    });
    const total = segs.reduce((s, x) => s + x.len, 0);
    let acc = 0;
    segs.forEach(s => { s.from = acc / total; acc += s.len; s.to = acc / total; });
    const at = f => segs.find(s => f < s.to) || segs[segs.length - 1];
    const START = [0.5, 0.25, 0, 0];
    let strength = START.slice(), pass = -1, lastSeg = null, start = null;

    const drawBar = f => {
      // A stroke per step: thick for a recitation, thin for the pause after it; the head lit.
      const ctx = bar.getContext("2d"), W = bar.width, H = bar.height, pad = H * 0.3, span = W - 2 * pad, gap = 7;
      const pill = (x, w, h) => { ctx.beginPath(); ctx.roundRect ? ctx.roundRect(x, (H - h) / 2, w, h, h / 2) : ctx.rect(x, (H - h) / 2, w, h); ctx.fill(); };
      ctx.clearRect(0, 0, W, H);
      segs.forEach(s => {
        const x = pad + s.from * span, w = (s.to - s.from) * span - gap, h = s.rec ? H * 0.26 : H * 0.1;
        ctx.fillStyle = T.off; pill(x, w, h);
        const done = Math.min(1, Math.max(0, (f - s.from) / (s.to - s.from)));
        if (done > 0) { ctx.fillStyle = s.rec ? T.fg : T.faint; pill(x, Math.max(h, w * done), h); }
      });
      ctx.fillStyle = T.accent;
      ctx.beginPath(); ctx.arc(pad + f * span, H / 2, H * 0.24, 0, 7); ctx.fill();
    };

    const renderAt = f => {
      const s = at(f);
      // An āya's repetitions all heard: a step stronger.
      if (lastSeg && lastSeg !== s && lastSeg.r === REPS && !lastSeg.rec && s.a !== lastSeg.a) {
        strength[lastSeg.a] = Math.min(1, strength[lastSeg.a] + 0.25);
      }
      lastSeg = s;
      drawBar(f);
      rows.forEach((li, i) => li.classList.toggle("on", i === s.a));
      stars.forEach((c, i) => drawStar(c, strength[i]));
      const label = s.rec ? `Écoute ${s.r}/${REPS}` : `À vous ${s.r}/${REPS}`;
      if (chip.textContent !== label) chip.textContent = label;
      chip.style.color = s.rec ? T.fg : T.accent;
    };

    const render = now => {
      if (start === null) start = now - 0.07 * CYCLE;
      const k = Math.floor((now - start) / CYCLE);
      if (k !== pass) {
        // Each pass round the plan; once every star is full, the next pass starts over.
        if (pass >= 0 && strength[strength.length - 1] >= 1 && strength.every(v => v >= 1)) strength = START.slice();
        if (pass >= 0 && lastSeg) strength[lastSeg.a] = Math.min(1, strength[lastSeg.a] + 0.25);
        pass = k; lastSeg = null;
      }
      renderAt(((now - start) % CYCLE) / CYCLE);
    };
    const still = () => { strength = [1, 0.75, 0.5, 0]; lastSeg = null; renderAt(0.62); };
    return { render, still, el: bar };
  })();

  // ---------------------------------------------------------------- QR code (drawn in dots)
  const drawQR = () => {
    const canvas = document.getElementById("qr"), ctx = canvas.getContext("2d"), n = QR.length, q = 2, W = canvas.width, cell = W / (n + 2 * q);
    ctx.fillStyle = T.qrBg; ctx.fillRect(0, 0, W, W);
    ctx.fillStyle = T.qrFg;
    const finder = (r, c) => (r < 7 && c < 7) || (r < 7 && c >= n - 7) || (r >= n - 7 && c < 7);
    const rr = (x, y, w, h, rad) => { ctx.beginPath(); ctx.roundRect ? ctx.roundRect(x, y, w, h, rad) : ctx.rect(x, y, w, h); };
    for (const [r0, c0] of [[0, 0], [0, n - 7], [n - 7, 0]]) {
      const X = (c0 + q) * cell, Y = (r0 + q) * cell;
      // Rounded, not so much that scanners miss them (1.8 / 1.2 / 0.9 cells didn't decode).
      ctx.fillStyle = T.qrFg; rr(X, Y, 7 * cell, 7 * cell, cell * 1.2); ctx.fill();
      ctx.fillStyle = T.qrBg; rr(X + cell, Y + cell, 5 * cell, 5 * cell, cell * .8); ctx.fill();
      ctx.fillStyle = T.qrFg; rr(X + 2 * cell, Y + 2 * cell, 3 * cell, 3 * cell, cell * .6); ctx.fill();
    }
    for (let r = 0; r < n; r++) for (let c = 0; c < n; c++) {
      if (QR[r][c] !== "1" || finder(r, c)) continue;
      ctx.beginPath(); ctx.arc((c + q + .5) * cell, (r + q + .5) * cell, cell * .46, 0, 7); ctx.fill();
    }
  };

  // ---------------------------------------------------------------- paint + loop
  const paintStatic = () => {
    drawQR();
    document.querySelectorAll(".scale canvas").forEach(c => drawStar(c, +c.dataset.p));
  };
  paintStatic();
  memo.still();

  const onTheme = () => { readTheme(); paintStatic(); if (reduce) memo.still(); };
  matchMedia("(prefers-color-scheme: dark)").addEventListener("change", onTheme);
  new MutationObserver(onTheme).observe(root, { attributes: true, attributeFilter: ["data-theme"] });

  if (!reduce) {
    const seen = new Map();
    const io = new IntersectionObserver(es => es.forEach(e => seen.set(e.target, e.isIntersecting)), { rootMargin: "80px" });
    [memo.el].forEach(el => { seen.set(el, true); io.observe(el); });
    const loop = now => {
      if (seen.get(memo.el)) memo.render(now);
      requestAnimationFrame(loop);
    };
    requestAnimationFrame(loop);
  }

  // ---------------------------------------------------------------- theme switch (remembered on this device)
  const dark = matchMedia("(prefers-color-scheme: dark)");
  const modeButtons = document.querySelectorAll(".mode button");
  const showMode = () => {
    const current = root.dataset.theme || (dark.matches ? "dark" : "light");
    modeButtons.forEach(b => b.setAttribute("aria-pressed", String(b.dataset.mode === current)));
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.content = current === "dark" ? "#04151E" : "#EBF2F4";
  };
  try { const saved = localStorage.getItem("waraqa-theme"); if (saved === "dark" || saved === "light") root.dataset.theme = saved; } catch (e) {}
  modeButtons.forEach(b => b.addEventListener("click", () => {
    root.dataset.theme = b.dataset.mode;
    try { localStorage.setItem("waraqa-theme", b.dataset.mode); } catch (e) {}
    showMode();
  }));
  dark.addEventListener("change", showMode);
  new MutationObserver(showMode).observe(root, { attributes: true, attributeFilter: ["data-theme"] });
  showMode();

  // ---------------------------------------------------------------- copy link
  const copy = document.getElementById("copy");
  copy.addEventListener("click", () => {
    const url = document.getElementById("apk-url").textContent;
    const done = ok => { copy.textContent = ok ? "Copié" : "Sélectionné"; setTimeout(() => (copy.textContent = "Copier"), 1800); };
    const select = () => { const s = getSelection(), r = document.createRange(); r.selectNodeContents(document.getElementById("apk-url")); s.removeAllRanges(); s.addRange(r); done(false); };
    try { navigator.clipboard.writeText(url).then(() => done(true), select); } catch (e) { select(); }
  });
})();
