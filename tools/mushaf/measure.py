#!/usr/bin/env python3
"""How long the muṣḥaf's lines are in the app's Qur'an font (`Mushaf.kt`'s LINE_EM and its bounds).

Shapes each line of lines.json (Tanzil's words, each āya's end mark as the app writes it) with
HarfBuzz and the app's font, and prints the natural widths' quantiles in ems, then how the lines
fill a column at LINE_EM (the letters' scale, the spaces against a space, the lines centred).
Usage: pip install uharfbuzz; measure.py
"""
import json, os, statistics, sys
import uharfbuzz as hb

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
DIGITS = "٠١٢٣٤٥٦٧٨٩"
LINE_EM, STRETCH_GAPS, SHRINK_GAPS, MAX_STRETCH, MAX_GAP, MIN_GAP = 18.15, 4, 2, 1.2, 2.5, 0.5


def letter(c):
    return "ء" <= c <= "ي" or "ٱ" <= c <= "ۓ"


def units(text):
    out, lead = [], None
    for t in text.split(" "):
        if any(letter(c) for c in t):
            out.append((lead + " " if lead else "") + t)
            lead = None
        elif not out:
            lead = t if lead is None else lead + " " + t
        else:
            out[-1] += " " + t
    return out


def mark(a):
    return "\u00A0\uFD3F" + "".join(DIGITS[int(c)] for c in str(a)) + "\uFD3E"


def main():
    from lines import tanzil  # noqa: E402 (Tanzil's text without the basmalas, as the app has it)
    ayat = tanzil()
    order = sorted(ayat)
    nxt = {k: order[i + 1] for i, k in enumerate(order[:-1])}
    face = hb.Face(hb.Blob.from_file_path(os.path.join(ROOT, "app", "src", "main", "res", "font", "amiri_quran.ttf")))
    font = hb.Font(face)
    cache = {}

    def width(t):
        if t not in cache:
            buf = hb.Buffer()
            buf.add_str(t)
            buf.guess_segment_properties()
            hb.shape(font, buf)
            cache[t] = sum(p.x_advance for p in buf.glyph_positions) / face.upem
        return cache[t]

    pages = json.load(open(os.path.join(ROOT, "app", "src", "main", "assets", "quran", "lines.json")))["pages"]
    starts = [(p, tuple(int(x) for x in l.split(":"))) for p, ls in enumerate(pages, 1) for l in ls if ":" in l]
    space = width(" ")
    lines = []
    for j, (p, (s, a, w)) in enumerate(starts):
        end = starts[j + 1][1] if j + 1 < len(starts) else None
        words, cur = [], (s, a)
        while True:
            u = units(ayat[cur])
            stop = end[2] - 1 if end and end[:2] == cur else len(u) + 1
            for k in range(w, min(stop, len(u)) + 1):
                words.append(u[k - 1] + (mark(cur[1]) if k == len(u) and stop > len(u) else ""))
            if w == len(u) + 1:
                words.append(mark(cur[1]).strip("\u00A0"))
            if (end and end[:2] == cur) or cur not in nxt:
                break
            cur, w = nxt[cur], 1
            if end and end[:2] == cur and end[2] == 1:
                break
        if p > 2:
            lines.append([width(x) for x in words])
    nat = [sum(ws) + space * (len(ws) - 1) for ws in lines]
    q = statistics.quantiles(nat, n=100)
    print(f"{len(nat)} lines; a space {space:.3f} em")
    print("natural width (em): " + ", ".join(f"P{k} {q[k - 1]:.2f}" for k in (1, 5, 10, 25, 50, 55, 75, 90, 95, 99)))
    scales, gaps, centred = [], [], 0
    for ws in lines:
        n, words = len(ws), sum(ws)
        if n < 2:
            continue
        g0 = (n - 1) * space
        d = LINE_EM - (words + g0)
        if d >= 0:
            k = min(1 + d / (words + STRETCH_GAPS * g0), MAX_STRETCH)
            f = (LINE_EM - words * k) / g0
            if f > MAX_GAP:
                f, centred = MAX_GAP, centred + 1
        else:
            k = 1 + d / (words + SHRINK_GAPS * g0)
            f = 1 + SHRINK_GAPS * (k - 1)
            if f < MIN_GAP:
                f = MIN_GAP
                k = (LINE_EM - g0 * f) / words
        scales.append(k)
        gaps.append(f)
    ks, fs = statistics.quantiles(scales, n=100), statistics.quantiles(gaps, n=100)
    print(f"at {LINE_EM} em: letters scaled " + ", ".join(f"P{k} {ks[k - 1]:.2f}" for k in (5, 25, 75, 95)))
    print("spaces (a space = 1): " + ", ".join(f"P{k} {fs[k - 1]:.2f}" for k in (5, 25, 50, 75, 95)) + f"; centred {centred}")


main()
