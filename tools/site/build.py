#!/usr/bin/env python3
"""
Builds the website (docs/index.html, docs/icon.png, docs/og.png) from tools/site/template.html and
site.js, filling them from the repository's own sources, so nothing on the page is typed by hand
that the app already holds:
  - Qur'an text: app/src/main/assets/quran/quran-uthmani.txt (Tanzil, verbatim; a sūra's first
    āya without the basmala, which Tanzil's text file prefixes to it and its XML sets apart);
  - virtues: app/src/main/assets/fadail.json (the verified dataset), with their sources;
  - the reciters' count: core/.../playback/Reciters.kt; the logo: tools/logo (make.py draws it);
  - the screenshots: docs/screenshots (tools/screenshots/normalise.py).
Needs Pillow, segno and resvg-py (the logo as an image). Usage: python3 tools/site/build.py
"""
import html
import io
import json
import math
import os
import re
import sys

from PIL import Image, ImageDraw, ImageFont
import resvg_py
import segno

ROOT = os.path.normpath(os.path.join(os.path.dirname(__file__), "..", ".."))
SITE = os.path.join(ROOT, "tools", "site")
DOCS = os.path.join(ROOT, "docs")
FONTS = os.path.join(ROOT, "app", "src", "main", "res", "font")
APK = "https://github.com/kream0/waraqa/releases/latest/download/waraqa.apk"


def read(*p):
    return open(os.path.join(ROOT, *p), encoding="utf-8").read()


# ------------------------------------------------------------------ Qur'an text (Tanzil, verbatim)
QURAN = {}
for line in read("app", "src", "main", "assets", "quran", "quran-uthmani.txt").splitlines():
    m = re.match(r"^(\d+)\|(\d+)\|(.*)$", line)
    if m:
        QURAN[(int(m[1]), int(m[2]))] = m[3]
BASMALA = QURAN[(1, 1)]


def aya(s, a):
    text = QURAN[(s, a)]
    if a == 1 and s not in (1, 9):
        assert text.startswith(BASMALA + " "), (s, a)
        text = text[len(BASMALA) + 1:]
    return text


def indic(n):
    return "".join("٠١٢٣٤٥٦٧٨٩"[int(d)] for d in str(n))


def words(text):
    # Words with letters (the pause and section signs stand alone between them).
    return [w for w in text.split(" ") if re.search(r"[ء-يٱ-ۓ]", w)]


# ------------------------------------------------------------------ French typography
def fr(text):
    """Non-breaking spaces before : ; ! ? » and after «, as French typesetting wants."""
    t = html.escape(text, quote=False)
    t = re.sub(r" ([:;!?»])", "&nbsp;\\1", t)
    t = re.sub(r"« ", "«&nbsp;", t)
    return t


# ------------------------------------------------------------------ pieces
def star_path(cx, cy, r):
    """The app's eight-pointed star (tools/logo/make.py's)."""
    inner = r * math.cos(math.pi / 4) / math.cos(math.pi / 8)
    pts = [(cx + (inner if i % 2 else r) * math.cos(i * math.pi / 8), cy + (inner if i % 2 else r) * math.sin(i * math.pi / 8)) for i in range(16)]
    return "M" + "L".join(f"{x:.1f},{y:.1f}" for x, y in pts) + "z"


def mark(cls):
    """The logo without its tile, its star in the page's own light."""
    svg = read("tools", "logo", "mark.svg").strip()
    svg = re.sub(r'width="72" height="72" viewBox="0 0 72 72"', f'class="{cls}" viewBox="4 6 64 54" aria-hidden="true"', svg)
    assert svg.count('fill="#138a84"/></svg>') == 1
    return svg.replace('fill="#138a84"/></svg>', 'style="fill:var(--mark-star)"/></svg>')


# The window behind the page: stars whose points touch, in the five glazes, as the app tiles them.
PANES = "1 3 2 4 1 5 3 1 2 1 5 3 1 4 2 3 1 2 1 5".split()


def window():
    c, cols, rows = 96, 5, 4
    stars = "".join(
        f'<path d="{star_path((i % cols + .5) * c, (i // cols + .5) * c, c * .485)}" style="fill:var(--pane-{p})"/>'
        for i, p in enumerate(PANES)
    )
    return (
        f'<svg><defs><pattern id="stars" width="{cols * c}" height="{rows * c}" patternUnits="userSpaceOnUse">{stars}</pattern></defs>'
        f'<rect width="100%" height="100%" fill="url(#stars)"/></svg>'
    )


def qr_rows():
    code = segno.make(APK, error="m", micro=False, boost_error=False)
    return ["".join("1" if v else "0" for v in row) for row in code.matrix]


def reciter_count():
    src = read("core", "src", "main", "kotlin", "app", "waraqa", "core", "playback", "Reciters.kt")
    return len(re.findall(r'^\s+Reciter\("', src, re.M))


# The screens shown, in order: (file, label, caption, alt). Captions say what the feature does.
SHOTS = [
    ("home", "Accueil",
     "Les āyāt à réviser aujourd'hui, la semaine, puis la suite de ce que vous apprenez. La fenêtre s'allume passage après passage.",
     "Accueil de Waraqa : 4 āyāt à réviser avec le bouton Réviser, la semaine en étoiles, Al-Ikhlāṣ et Āyat al-Kursī à continuer, puis les passages à apprendre ensuite ; en bas, la barre d'onglets et le bouton du micro."),
    ("fadail", "Les 40 passages",
     "Ceux de l'app de référence, dans son ordre, chacun avec son étoile qui s'emplit. Un bouton les enchaîne tous.",
     "Onglet Faḍāʾil : 40 passages, d'al-Fātiḥa à la fin d'at-Tawba, chacun avec une étoile et son titre arabe."),
    ("sura-pages", "Pages du muṣḥaf",
     "Les 604 pages du muṣḥaf de Médine, ligne pour ligne. On peut aussi lire verset par verset avec la traduction, ou en texte continu.",
     "Page 42 du muṣḥaf : quinze lignes pleines d'al-Baqara, l'āya 255 mise en avant."),
    ("quran", "Tout le Coran",
     "Les 114 sourates, les juzʾ, les ḥizb et vos favoris. La recherche trouve un verset par sa référence ou par un mot.",
     "Onglet Coran : champ de recherche, choix Sourates, Juzʾ, Ḥizb ou Favoris, puis les sourates d'al-Fātiḥa à at-Tawba avec leur nom arabe."),
    ("tajweed", "Tajwīd",
     "Les lettres prennent la couleur de leur règle, comme dans les muṣḥafs de tajwīd&nbsp;; chaque couleur se choisit.",
     "Légende du tajwīd : un verset d'al-Baqara aux lettres colorées, puis les couleurs des madd de 6, de 4 ou 5, de 2-4-6 et de 2 temps, de la ghunna et de la qalqala, chacune avec son interrupteur."),
    ("learn", "Apprendre",
     "Écouter avec le texte, répéter dans les pauses, le premier mot seul, puis de mémoire.",
     "Apprendre Al-Ikhlāṣ, āya 4 sur 4 : étape Écouter, le texte de 112:4 et sa traduction, boutons Réécouter, Passer et Suivant."),
    ("recite-listening", "Réciter",
     "Touchez le micro et récitez&nbsp;: les mots s'allument un à un. Si vous en sautez un, l'app vous attend là.",
     "Réciter Al-Ikhlāṣ : 8 mots sur 15 allumés, le repère sur « wa-lam », « Reprenez au mot marqué » et le bouton du micro qui réagit à la voix."),
    ("recite-done", "Le bilan",
     "Les mots justes, et ce qui reste à travailler&nbsp;: une lettre mal entendue, un madd trop court (mode Tajwīd).",
     "Bilan d'une récitation d'al-Fātiḥa : 19 mots justes sur 19, avec deux points à travailler, une prononciation et un madd obligatoire tenu trop court."),
    ("review", "Réviser",
     "Ce qui est dû aujourd'hui, derrière un verre dépoli&nbsp;: réciter de mémoire, dévoiler, noter.",
     "Révision : Al-Baqara 255, texte flouté derrière le verre, boutons Indice et Dévoiler."),
    ("stats", "Progrès",
     "La série, vingt semaines de pratique, les āyāt mémorisées et le temps d'écoute.",
     "Progrès : calendrier de vingt semaines en étoiles, āyāt mémorisées, temps d'écoute, récitations de mémoire, puis le progrès par passage."),
]


def shot_html(w, h):
    out = []
    for name, label, caption, alt in SHOTS:
        out.append(
            f'        <figure class="shot">\n'
            f'          <div class="phone"><img src="screenshots/{name}.webp" width="{w}" height="{h}" loading="lazy" alt="{html.escape(alt)}">'
            f'<img class="paper" src="screenshots/{name}-paper.webp" width="{w}" height="{h}" loading="lazy" alt="" aria-hidden="true"></div>\n'
            f'          <figcaption><span class="label">{label}</span><p>{caption}</p></figcaption>\n'
            f'        </figure>'
        )
    return "\n".join(out)


def ikhlas():
    rows, counts = [], []
    for a in range(1, 5):
        text = aya(112, a)
        counts.append(len(words(text)))
        rows.append(
            f'            <li><canvas width="60" height="60" aria-hidden="true"></canvas>'
            f'<span class="ar" lang="ar">{html.escape(text)} ﴿{indic(a)}﴾</span><span class="ref">112:{a}</span></li>'
        )
    return "\n".join(rows), counts


# The virtues shown: (passage id, the start of the virtue's French text).
VIRTUES = [
    ("kursi", "Interrogé sur le plus grand verset"),
    ("baqara-end", "Celui qui récite les deux derniers versets"),
    ("ikhlas", "« Qul huwa Allāhu aḥad » équivaut au tiers"),
]


def virtues():
    data = {f["id"]: f for f in json.loads(read("app", "src", "main", "assets", "fadail.json"))["fadail"]}
    cards = []
    for pid, start in VIRTUES:
        f = data[pid]
        v = next(v for v in f["virtues"] if v["text"]["fr"].startswith(start))
        assert v.get("verified") and v["grading"]["grade"] == "sahih", pid
        ranges = " · ".join(
            f'{r["sura"]}:{r["from"]}' + (f'–{r["to"]}' if r["to"] != r["from"] else "") for r in f["ranges"]
        )
        sources = " · ".join(
            f'<a href="{html.escape(s["url"])}" target="_blank" rel="noopener">{html.escape(s["collection"])} {html.escape(s["number"])}</a>'
            for s in v["sources"]
        )
        cards.append(
            f'        <article class="virtue glass">\n'
            f'          <p class="ar" lang="ar">{html.escape(f["title"]["ar"])}</p>\n'
            f'          <h3>{html.escape(f["title"]["fr"])}<small>{ranges}</small></h3>\n'
            f'          <blockquote>{fr(v["text"]["fr"])}</blockquote>\n'
            f'          <p class="src">{sources}</p>\n'
            f'        </article>'
        )
    return "\n".join(cards)


# ------------------------------------------------------------------ images
def rendered(svg, width):
    """An SVG of ours as an image [width] px wide."""
    return Image.open(io.BytesIO(bytes(resvg_py.svg_to_bytes(svg_string=svg, width=width)))).convert("RGBA")


def icon_png(size=432):
    rendered(read("tools", "logo", "logo.svg"), size).save(os.path.join(DOCS, "icon.png"), optimize=True)


GLAZES = {"1": "#1EA79F", "2": "#3AD3CF", "3": "#3271E6", "4": "#EA6146", "5": "#DFE9EA"}


def og_png():
    W, H, c = 1200, 630, 90
    stars = "".join(
        f'<path d="{star_path((x + .5) * c, (y + .5) * c, c * .485)}" fill="{GLAZES[PANES[(x % 5) + 5 * (y % 4)]]}"/>'
        for y in range(7) for x in range(14)
    )
    ground = rendered(
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}"><defs>'
        '<radialGradient id="l" cx=".8" cy="0" r=".9"><stop offset="0" stop-color="#0E4A64"/><stop offset="1" stop-color="#04151E" stop-opacity="0"/></radialGradient>'
        '<linearGradient id="f" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff"/><stop offset=".85" stop-color="#000"/></linearGradient>'
        f'<mask id="m"><rect width="{W}" height="{H}" fill="url(#f)"/></mask></defs>'
        f'<rect width="{W}" height="{H}" fill="#04151E"/><rect width="{W}" height="{H}" fill="url(#l)"/><g opacity=".26" mask="url(#m)">{stars}</g></svg>', W)
    im = ground.convert("RGB")
    d = ImageDraw.Draw(im)
    serif = ImageFont.truetype(os.path.join(FONTS, "serif_semibold.ttf"), 128)
    text = ImageFont.truetype(os.path.join(FONTS, "serif_regular.ttf"), 40)
    small = ImageFont.truetype(os.path.join(FONTS, "sans_semibold.ttf"), 26)
    logo = rendered(read("tools", "logo", "mark.svg").replace('fill="#138a84"/></svg>', 'fill="#fff"/></svg>'), 190)
    im.paste(logo, (40, 22), logo)
    d.text((62, 176), "Waraqa", font=serif, fill="#F1F6F4")
    d.multiline_text((64, 356), "Le Coran par cœur,\npage après page.", font=text, fill="#F1F6F4", spacing=12)
    d.text((64, 520), "Android 8+, sans compte, hors ligne", font=small, fill="#ADC4CA")
    # two of its screens, one in front of the other
    for name, pw, x0, y0 in (("sura-pages", 270, 610, 96), ("home", 300, 830, 40)):
        shot = Image.open(os.path.join(DOCS, "screenshots", name + ".webp")).convert("RGB")
        ph = round(pw * shot.height / shot.width)
        shot = shot.resize((pw, ph), Image.LANCZOS)
        frame = Image.new("RGBA", (pw + 16, ph + 16), (0, 0, 0, 0))
        ImageDraw.Draw(frame).rounded_rectangle((0, 0, pw + 15, ph + 15), radius=44, fill="#05080A", outline="#363B3F", width=2)
        mask = Image.new("L", (pw, ph), 0)
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, pw - 1, ph - 1), radius=36, fill=255)
        frame.paste(shot, (8, 8), mask)
        im.paste(frame, (x0, y0), frame)
    im.save(os.path.join(DOCS, "og.png"), optimize=True)


def main():
    w, h = Image.open(os.path.join(DOCS, "screenshots", "home.webp")).size
    rows, counts = ikhlas()
    alt = {name: a for name, _, _, a in SHOTS}
    script = open(os.path.join(SITE, "site.js"), encoding="utf-8").read()
    script = script.replace("{{QR_JSON}}", json.dumps(qr_rows())).replace("{{AYAT_JSON}}", json.dumps(counts))
    page = open(os.path.join(SITE, "template.html"), encoding="utf-8").read()
    fills = {
        "MARK": mark("mark"), "MARK_BIG": mark("mark big"), "WINDOW": window(),
        "SHOT_W": str(w), "SHOT_H": str(h),
        "SHOTS": shot_html(w, h),
        "ALT_HOME": html.escape(alt["home"]),
        "ALT_PAGES": html.escape(alt["sura-pages"]),
        "IKHLAS": rows,
        "VIRTUES": virtues(),
        "RECITER_COUNT": str(reciter_count()),
        "SCRIPT": script,
    }
    for k, v in fills.items():
        page = page.replace("{{" + k + "}}", v)
    left = re.findall(r"\{\{[A-Z_]+\}\}", page)
    if left:
        sys.exit(f"unfilled: {left}")
    open(os.path.join(DOCS, "index.html"), "w", encoding="utf-8").write(page)
    icon_png()
    og_png()
    print("docs/index.html", len(page), "bytes;", reciter_count(), "reciters; āyāt words", counts)


if __name__ == "__main__":
    main()
