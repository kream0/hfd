#!/usr/bin/env python3
"""Builds app/src/main/assets/quran/lines.json: the Madani muṣḥaf's lines, page by page.

The layout (which line each word is on) is quran.com's (api.quran.com v4, `line_number`, the
604-page Madani muṣḥaf), fetched by fetch.py; the words are Tanzil's, as the app shows them.
Each page is a list of lines:
  "n<s>"        the name of sūra s
  "b<s>"        its basmala
  "<s>:<a>:<w>" text from word w (1-based) of āya s:a, up to where the next text line begins; w is
                one past the āya's words when the line begins with its end mark, as the muṣḥaf
                sometimes has it
A word is a space-separated token of Tanzil's text holding a letter; the signs standing alone
(pause marks, ۞) go with the word before them. Where quran.com writes two of Tanzil's words as
one (بَعْدَ مَا, as the muṣḥaf does), both are on its line. Usage: lines.py <raw dir> [out]
"""
import json, os, sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "quran")


def letter(c):
    return "ء" <= c <= "ي" or "ٱ" <= c <= "ۓ"


def words(text):
    return [t for t in text.split(" ") if any(letter(c) for c in t)]


def tanzil():
    ayat = {}
    for line in open(os.path.join(ASSETS, "quran-uthmani.txt"), encoding="utf-8"):
        p = line.rstrip("\n").split("|")
        if len(p) == 3 and p[0].isdigit():
            ayat[(int(p[0]), int(p[1]))] = p[2]
    basmala = ayat[(1, 1)].split(" ")
    for (s, a), t in list(ayat.items()):
        if a == 1 and s not in (1, 9):
            w = t.split(" ")
            head = w[:len(basmala)]
            if head[1:] == basmala[1:] and head[0].replace("\u0651", "") == basmala[0].replace("\u0651", ""):
                ayat[(s, a)] = " ".join(w[len(basmala):])
    return ayat


def main():
    raw = sys.argv[1]
    out = sys.argv[2] if len(sys.argv) > 2 else os.path.join(ASSETS, "lines.json")
    ayat = tanzil()
    parts = json.load(open(os.path.join(ASSETS, "parts.json")))
    starts = [tuple(x) for x in parts["pages"]]
    pages, problems, seen = [], [], []
    for p in range(1, 605):
        verses = json.load(open(os.path.join(raw, f"{p}.json")))
        first = tuple(int(x) for x in verses[0]["key"].split(":"))
        if first != starts[p - 1]:
            problems.append(f"page {p}: begins at {first}, Tanzil's {starts[p - 1]}")
        text_lines = {}  # line -> first (s, a, w)
        for v in verses:
            s, a = (int(x) for x in v["key"].split(":"))
            ws = [w for w in v["words"] if w[1] == "word"]
            if any(w[3] != p for w in v["words"]):
                problems.append(f"page {p}: {s}:{a} has words on another page")
            mine = words(ayat[(s, a)])
            # quran.com writes a few pairs as one word, as the muṣḥaf does (بَعْدَ مَا): Tanzil has two.
            sizes = [max(1, len(words(w[4]))) for w in ws]
            if sum(sizes) != len(mine) and len(ws) == len(mine):
                sizes = [1] * len(ws)  # (5:52: quran.com writes دَآئِرَ ةٌۭ with a space)
            if sum(sizes) != len(mine):
                problems.append(f"{s}:{a}: quran.com {sum(sizes)} words, Tanzil {len(mine)}")
                continue
            i = 0
            for w, k in zip(ws, sizes):
                text_lines.setdefault(w[2], (s, a, i + 1))
                for j in range(k):
                    seen.append((s, a, i + j + 1))
                i += k
            end = [w for w in v["words"] if w[1] == "end"]
            if len(end) != 1 or end[0][2] < ws[-1][2]:
                problems.append(f"{s}:{a}: no end mark after its words")
                continue
            # The muṣḥaf sometimes begins a line with the end mark of the āya before.
            text_lines.setdefault(end[0][2], (s, a, len(mine) + 1))
        used = sorted(text_lines)
        last = 8 if p <= 2 else 15
        lines = []
        for n in range(1, last + 1):
            if n in text_lines:
                s, a, w = text_lines[n]
                lines.append(f"{s}:{a}:{w}")
            else:
                lines.append(None)
        # Lines without words: the headers of the sūras beginning on the page, just before them.
        # A sūra beginning at the top of a page can have its name on the last line of the page before.
        for i, l in enumerate(list(lines)):
            if l is None:
                continue
            s, a, w = (int(x) for x in l.split(":"))
            if a == 1 and w == 1:
                gap = 0
                while i - gap - 1 >= 0 and lines[i - gap - 1] is None:
                    gap += 1
                want = [f"n{s}", f"b{s}"] if s not in (1, 9) else [f"n{s}"]
                here = want[len(want) - min(gap, len(want)):]
                for k, h in enumerate(here):
                    lines[i - len(here) + k] = h
                before = want[:len(want) - len(here)]
                if before:
                    prev = pages[-1] if pages and i - gap == 0 else None
                    if prev is None or prev[-len(before):] != [None] * len(before):
                        problems.append(f"page {p}: sūra {s} has {gap} header lines")
                    else:
                        prev[-len(before):] = before
        if p <= 2:
            # The two first pages are set apart, their few lines in the middle; their empty lines aren't kept.
            while lines and lines[-1] is None:
                lines.pop()
        pages.append(lines)
    for p, lines in enumerate(pages, 1):
        if None in lines:
            problems.append(f"page {p}: empty lines {[i + 1 for i, l in enumerate(lines) if l is None]}")
    allw = [(s, a, i + 1) for (s, a), t in sorted(ayat.items()) for i in range(len(words(t)))]
    if seen != allw:
        problems.append(f"words: {len(seen)} placed, {len(allw)} in the text")
    for x in problems[:60]:
        print(x)
    if problems:
        raise SystemExit(f"{len(problems)} problems")
    with open(out, "w", encoding="utf-8") as f:
        f.write('{"source":"quran.com API v4, verses by page, words\' line_number (the Madani muṣḥaf, 604 pages of 15 lines)",\n"pages":[\n')
        f.write(",\n".join(json.dumps(l, separators=(",", ":")) for l in pages))
        f.write("\n]}\n")
    print("pages", len(pages), "lines", sum(len(l) for l in pages), "bytes", os.path.getsize(out))


if __name__ == "__main__":
    main()
