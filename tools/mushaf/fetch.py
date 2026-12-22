#!/usr/bin/env python3
"""Fetches the Madani muṣḥaf's 15-line layout from quran.com's API, word by word, into <dir>/<page>.json.

Only the line each word is on is used (by lines.py); the text shown stays Tanzil's.
Usage: fetch.py <dir> [mushaf]   (pages already fetched are kept; mushaf: quran.com's id of the
edition, 2 = the King Fahd Complex's first Madani muṣḥaf (QCF V1, 1405 AH), whose pages Tanzil
gives; without it, a word's page and line can come from another edition)
"""
import json, os, sys, time, urllib.request
from concurrent.futures import ThreadPoolExecutor

API = "https://api.quran.com/api/v4/verses/by_page/{page}?mushaf={mushaf}&words=true&per_page=50&page={n}" \
      "&word_fields=line_number,page_number,position,char_type_name{text}&fields=verse_key"


def get(url):
    for attempt in range(5):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "waraqa-data"}), timeout=60) as r:
                return json.load(r)
        except Exception as e:  # noqa: BLE001
            print(f"retry {attempt + 1}: {e}", file=sys.stderr)
            time.sleep(2 + 3 * attempt)
    raise SystemExit(f"failed: {url}")


def main():
    out = sys.argv[1]
    mushaf = int(sys.argv[2]) if len(sys.argv) > 2 else 2
    os.makedirs(out, exist_ok=True)

    def verses(page, text):
        out, n = [], 1
        while True:
            d = get(API.format(page=page, mushaf=mushaf, n=n, text=",text_uthmani" if text else ""))
            out += d["verses"]
            if not d["pagination"].get("next_page"):
                return out
            n = d["pagination"]["next_page"]

    def fetch(page):
        path = os.path.join(out, f"{page}.json")
        if os.path.exists(path):
            return
        # Asked with the words' text, the API gives some words the page of another edition (87:11–15
        # on 592): the layout is asked without it, the text apart.
        layout = verses(page, False)
        text = {(v["verse_key"], w["position"]): w["text_uthmani"] for v in verses(page, True) for w in v["words"]}
        slim = [{"key": v["verse_key"], "words": [[w["position"], w["char_type_name"], w["line_number"], w["page_number"], text[(v["verse_key"], w["position"])]] for w in v["words"]]} for v in layout]
        with open(path + ".tmp", "w") as f:
            json.dump(slim, f, ensure_ascii=False)
        os.replace(path + ".tmp", path)

    with ThreadPoolExecutor(4) as pool:
        list(pool.map(fetch, range(1, 605)))
    print("pages", len([f for f in os.listdir(out) if f.endswith(".json")]))

main()
