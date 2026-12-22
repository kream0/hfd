#!/usr/bin/env python3
"""The logo: an open book of two glass pages (cobalt, turquoise), lit where they cross, the star above.

Writes the launcher's icon (adaptive: background, foreground, monochrome), the notification's, and
logo.svg (the website's, drawn by tools/site/build.py). The app draws the same mark in
ui/components/Logo.kt. Run it from the repository's root: python3 tools/logo/make.py
"""
import math

# In a box of 72; an adaptive icon is 108 wide, of which the middle 72 show (and the middle 66 always).
LEFT = "M38.5,55C31,49.6 21.5,48.2 12.5,50V26.5C21.5,24.7 31,26.1 38.5,31.5z"
RIGHT = "M33.5,55C41,49.6 50.5,48.2 59.5,50V26.5C50.5,24.7 41,26.1 33.5,31.5z"
# Where the pages cross (the spine), as a path of its own: Android's drawables clip nothing by another.
SPINE = "M33.500,51.95V31.5C35.1,30.35 36.75,30.35 38.5,31.5V51.95C36.8,53.3 35.2,53.3 33.5,51.95z"
# One colour: the pages apart, so that they still read as two.
FLAT = "M34.6,55C28,50 20.5,48.7 13.5,50V28C20.5,26.7 28,28 34.6,33z M37.4,55C44,50 51.5,48.7 58.5,50V28C51.5,26.7 44,28 37.4,33z"


def star(cx, cy, r):
    inner = r * math.cos(math.pi / 4) / math.cos(math.pi / 8)
    pts = [(cx + (r if i % 2 == 0 else inner) * math.cos(i * math.pi / 8), cy + (r if i % 2 == 0 else inner) * math.sin(i * math.pi / 8)) for i in range(16)]
    return "M" + "L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + "z"


def stops(kind, *s):
    return "".join(f'<item android:offset="{o}" android:color="{c}" />' for o, c in s)


HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- {} (tools/logo/make.py) -->\n<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"\n    android:width="{w}dp"\n    android:height="{w}dp"\n    android:viewportWidth="{v}"\n    android:viewportHeight="{v}">\n'


def head(what, w, v):
    return HEAD.replace("{}", what).replace("{w}", str(w)).replace("{v}", str(v))


def linear(x1, y1, x2, y2, *s):
    return f'<aapt:attr name="android:fillColor"><gradient android:type="linear" android:startX="{x1}" android:startY="{y1}" android:endX="{x2}" android:endY="{y2}">{stops("", *s)}</gradient></aapt:attr>'


def radial(x, y, r, *s):
    return f'<aapt:attr name="android:fillColor"><gradient android:type="radial" android:centerX="{x}" android:centerY="{y}" android:gradientRadius="{r}">{stops("", *s)}</gradient></aapt:attr>'


def path(d, fill, extra=""):
    if fill.startswith("#"):
        return f'        <path android:fillColor="{fill}" android:pathData="{d}"{extra} />\n'
    return f'        <path android:pathData="{d}"{extra}>{fill}</path>\n'


def rim(d):
    grad = '<aapt:attr name="android:strokeColor"><gradient android:type="linear" android:startX="12" android:startY="25" android:endX="60" android:endY="55">' + stops("", (0, "#F2FFFFFF"), (0.42, "#1AFFFFFF"), (1, "#66FFFFFF")) + "</gradient></aapt:attr>"
    return f'        <path android:pathData="{d}" android:strokeWidth="0.8" android:strokeLineJoin="round">{grad}</path>\n'


RES = "app/src/main/res/drawable/"
background = head("The icon's ground: a deep blue-green, lighter behind the book.", 108, 108) + path(
    "M0,0h108v108h-108z", radial(54, 48.24, 57.6, (0, "#0E5A78"), (0.55, "#072C40"), (1, "#04141D"))).replace("        <", "    <") + "</vector>\n"
group = '    <group android:translateX="18" android:translateY="18">\n'
foreground = head("The book of two glass pages, the star risen above it.", 108, 108) + group + (
    path("M17,24a19,19 0 1,0 38,0a19,19 0 1,0 -38,0z", radial(36, 24, 19, (0, "#AAFFFFFF"), (0.5, "#44DFFDF8"), (1, "#00A9F3EA")))
    + path(LEFT, linear(12.5, 25, 38.5, 55, (0, "#F0A6C8FF"), (0.42, "#F02F6FE8"), (1, "#F0113D9C")))
    + path(RIGHT, linear(33.5, 25, 59.5, 55, (0, "#E6D9FFFA"), (0.48, "#E64FD3C8"), (1, "#E6138A84")))
    + path(SPINE, "#BFD9FFFA") + rim(LEFT) + rim(RIGHT) + path(star(36, 18.5, 7), "#FFFFFF")) + "    </group>\n</vector>\n"
flat = path(FLAT, "#FFFFFF") + path(star(36, 18.5, 6.2), "#FFFFFF")
mono = head("The book and its star in one colour, for Android's themed icons.", 108, 108) + group + flat + "    </group>\n</vector>\n"
stat = head("The book and its star, for the status bar.", 24, 48) + '    <group android:translateX="-12" android:translateY="-11.500">\n'.replace(".500", ".5") + flat + "    </group>\n</vector>\n"
for name, xml in (("ic_launcher_background", background), ("ic_launcher_foreground", foreground), ("ic_launcher_monochrome", mono), ("ic_stat_waraqa", stat)):
    open(RES + name + ".xml", "w", encoding="utf-8").write(xml)


def svg(size=72, ground=True, radius=16):
    g = lambda i, a, *s: f'<linearGradient id="{i}" {a}>' + "".join(f'<stop offset="{o}" stop-color="{c}" stop-opacity="{q}"/>' for o, c, q in s) + "</linearGradient>"
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 72 72"><defs>'
            '<radialGradient id="bg" cx=".5" cy=".42" r=".8"><stop offset="0" stop-color="#0e5a78"/><stop offset=".55" stop-color="#072c40"/><stop offset="1" stop-color="#04141d"/></radialGradient>'
            + g("e", 'x1="0" y1="0" x2="1" y2="1"', (0, "#a6c8ff", 1), (0.42, "#2f6fe8", 1), (1, "#113d9c", 1)) + g("g", 'x1="0" y1="0" x2="1" y2="1"', (0, "#d9fffa", 1), (0.48, "#4fd3c8", 1), (1, "#138a84", 1))
            + g("r", 'x1="0" y1="0" x2="1" y2="1"', (0, "#fff", .95), (0.42, "#fff", .1), (1, "#fff", .4))
            + '<radialGradient id="h"><stop offset="0" stop-color="#fff" stop-opacity=".95"/><stop offset=".5" stop-color="#dffdf8" stop-opacity=".38"/><stop offset="1" stop-color="#a9f3ea" stop-opacity="0"/></radialGradient></defs>'
            + (f'<rect width="72" height="72" rx="{radius}" fill="url(#bg)"/>' if ground else "")
            + f'<circle cx="36" cy="24" r="19" fill="url(#h)" opacity=".7"/><path d="{LEFT}" fill="url(#e)" fill-opacity=".94"/><path d="{RIGHT}" fill="url(#g)" fill-opacity=".9"/><path d="{SPINE}" fill="#d9fffa" fill-opacity=".75"/>'
            + "".join(f'<path d="{d}" fill="none" stroke="url(#r)" stroke-width=".8" stroke-linejoin="round"/>' for d in (LEFT, RIGHT)) + f'<path d="{star(36, 18.5, 7)}" fill="{"#fff" if ground else "#138a84"}"/></svg>\n')


open("tools/logo/logo.svg", "w", encoding="utf-8").write(svg())
open("tools/logo/mark.svg", "w", encoding="utf-8").write(svg(ground=False))
