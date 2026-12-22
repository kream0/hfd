#!/usr/bin/env python3
"""The release APK on a real Android (smoke.yml's emulator): tour.py <apk> <out dir> <label> [starts]

Installs the APK, times cold starts ("am start -W" and the app's own "fully drawn", once its text
is loaded) as installed and again once ART has compiled it with its baseline profile, then walks
the main screens through the accessibility tree (French labels), scrolls a long sūra for the frame
times, and takes a screenshot of each screen. Fails on a crash, on a screen that doesn't come, or
on a class / method / serializer the build lost (what R8 could break). With "starts", only the
compiled starts are timed again (two builds compared on one emulator, one after the other);
with "update", an old build must be offered the latest release by its updater; with "frames", only
the frame times of what scrolls are taken (glass.yml: two builds compared on one emulator); with
"names", only the muṣḥaf's pages with a sūra's name are turned; with "upgrade <apk>",
that APK is installed over this one (the published release) and must find what it had kept; with
"recite", only Āyat al-Kursī is recited, and the phone's own trace printed if the app ends.
"""
import json, os, re, statistics, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "app.hfd"
ACTIVITY = PKG + "/.MainActivity"
apk, out = sys.argv[1], sys.argv[2]
label = sys.argv[3] if len(sys.argv) > 3 else "apk"
starts_only = len(sys.argv) > 4 and sys.argv[4] == "starts"
os.makedirs(out, exist_ok=True)
failures, report = [], {"label": label, "apk_bytes": os.path.getsize(apk)}


def adb(*args, timeout=180, binary=False):
    r = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    return r.stdout if binary else (r.stdout.decode("utf-8", "replace") + r.stderr.decode("utf-8", "replace"))


def sh(cmd, **kw):
    return adb("shell", cmd, **kw)


def nodes():
    """The screen's nodes: (text, description, (left, top, right, bottom))."""
    for _ in range(4):
        sh("uiautomator dump /sdcard/ui.xml")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml", binary=True)
        try:
            root = ET.fromstring(xml)
        except ET.ParseError:
            time.sleep(1.0)
            continue
        found = []
        for n in root.iter("node"):
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
            if m and n.get("package") == PKG:
                found.append((n.get("text", ""), n.get("content-desc", ""), tuple(map(int, m.groups()))))
        if found:
            return found
        time.sleep(1.0)
    return []


def find(want, seen=None):
    seen = nodes() if seen is None else seen
    for text, desc, box in seen:
        if want(text) or want(desc):
            return box
    return None


def wait(want, seconds=25):
    end = time.time() + seconds
    while time.time() < end:
        box = find(want)
        if box:
            return box
        time.sleep(0.7)
    return None


def tap(box):
    sh(f"input tap {(box[0] + box[2]) // 2} {(box[1] + box[3]) // 2}")
    time.sleep(1.2)


def shot(name):
    png = adb("exec-out", "screencap", "-p", binary=True)
    with open(os.path.join(out, f"{label}-{name}.png"), "wb") as f:
        f.write(png)


def frozen():
    """Android's "isn't responding", if it is up: why, and what the app's threads were doing. True then."""
    if "isn't responding" not in sh("uiautomator dump /sdcard/anr.xml; cat /sdcard/anr.xml").replace("&apos;", "'"):
        return False
    print("SMOKE the app isn't responding:", flush=True)
    trace = sh("dumpsys dropbox --print data_app_anr", timeout=120)
    with open(f"{out}/{label}-anr.txt", "w") as f:
        f.write(trace)
    # (The newest entry is the last; the app's threads come first in it, other processes' after.)
    entry = trace[max(trace.rfind("\nSubject:"), 0):]
    lines = entry.splitlines()
    print("\n".join("   " + l[:220] for l in lines[:3] + [l for l in lines if re.match(r"\s*(Load:|CPU usage|\d.*% \d+/|\d.*% TOTAL)", l)][:14]), flush=True)
    app = entry[max(entry.find("Cmd line: " + PKG), 0):]
    for thread, n in (('"main" prio=', 45), ('"RenderThread"', 14)):
        at = app.find(thread)
        if at >= 0:
            print("\n".join("   " + l[:200] for l in app[at:].splitlines()[:n]), flush=True)
    return True


def asked(seconds=20):
    """Since 3.0.3 the first start asks whether diagnostics may be sent: no, from an emulator. True if it asked."""
    no = wait(is_("Non, ne rien envoyer"), seconds)
    if no:
        time.sleep(1)  # (risen)
        shot("question")
        tap(find(is_("Non, ne rien envoyer")) or no)
        if find(is_("Non, ne rien envoyer")):
            failures.append("question: answered, it is still there")
    return bool(no)


def step(name, want, then=None, seconds=25):
    """Taps the node [want] finds, waits for [then], takes the screen's picture."""
    later = find(is_("Plus tard"))  # the update sheet, should a newer release be out
    if later:
        tap(later)
    box = wait(want, seconds)
    if not box:
        failures.append(f"{name}: nothing to tap")
        shot(name + "-missing")
        frozen()
        return False
    tap(box)
    if then and not wait(then, seconds):
        failures.append(f"{name}: the screen didn't come")
        shot(name + "-missing")
        frozen()
        return False
    shot(name)
    print(f"SMOKE screen {name}: ok", flush=True)
    return True


def is_(s):
    return lambda t: t == s


def find_text(s):
    """The node whose text (not its description) is [s]: an item of a menu, beside a button described the same."""
    for text, _, box in nodes():
        if text == s:
            return box
    return None


# The bar's one button, by what it does now (its description).
BUTTON = ("Réciter", "Écouter", "Pause")


def hold_button():
    """Holds the bar's button down: its choice (listen, recite from memory, recite reading) opens above it."""
    box = find(lambda t: t in BUTTON)
    if not box:
        return False
    x, y = (box[0] + box[2]) // 2, (box[1] + box[3]) // 2
    sh(f"input swipe {x} {y} {x} {y} 900")
    time.sleep(1.2)
    return find_text("Réciter de mémoire") is not None and find_text("Réciter en lisant") is not None and find_text("Écouter") is not None


def choose(what):
    """Holds the bar's button and takes [what] in its choice."""
    if not hold_button():
        failures.append(f"menu: the button's choice didn't open (for {what})")
        shot("menu-missing")
        return False
    tap(find_text(what))
    return True


def starts(s):
    return lambda t: t.startswith(s)


GO = "Chercher, aller ailleurs dans le Coran"  # the pill over a sūra's text (its description)
TEXT_EYE = ("Masquer le texte", "Afficher le texte")  # only on Recite's screen


def aya(number):
    """An āya's text on the reader, by its end mark: "…﴿٢٥٥﴾"."""
    mark = "﴿" + "".join("٠١٢٣٤٥٦٧٨٩"[int(d)] for d in str(number)) + "﴾"
    return lambda t: mark in t and len(t) > len(mark) + 8


def sheet_back(name, want):
    """Closes a sheet (Back), and waits for [want] on the screen under it."""
    sh("input keyevent 4")
    time.sleep(1.0)
    if not wait(want, 15):
        failures.append(f"{name}: the screen under the sheet didn't come back")
        shot(name + "-missing")
        return False
    shot(name)
    return True


def ms(text):
    """ActivityTaskManager's "+1s234ms"."""
    m = re.match(r"\+(?:(\d+)s)?(\d+)ms", text)
    return int(m.group(1) or 0) * 1000 + int(m.group(2)) if m else None


def cold_start():
    sh(f"am force-stop {PKG}")
    time.sleep(1.0)
    sh("logcat -c")
    started = sh(f"am start -W -n {ACTIVITY}")
    total = re.search(r"TotalTime: (\d+)", started)
    drawn = None
    end = time.time() + 30
    while time.time() < end and drawn is None:
        m = re.search(r"Fully drawn " + re.escape(PKG) + r"\S*: (\+\S+)", sh("logcat -d -s ActivityTaskManager:I"))
        if m:
            drawn = ms(m.group(1))
        else:
            time.sleep(0.5)
    return (int(total.group(1)) if total else None), drawn


def starts_report(name, n=7):
    runs = [cold_start() for _ in range(n)]
    first = [r[0] for r in runs if r[0] is not None]
    drawn = [r[1] for r in runs if r[1] is not None]
    report[name] = {"first_frame_ms": first, "fully_drawn_ms": drawn}
    if not first:
        failures.append(f"{name}: the app didn't start")
        return
    med = lambda v: int(statistics.median(v)) if v else None
    print(f"SMOKE start {name}: first frame median {med(first)} ms {first}; fully drawn median {med(drawn)} ms {drawn}", flush=True)


def frames(name):
    info = sh(f"dumpsys gfxinfo {PKG}")
    get = lambda pattern: (re.search(pattern, info) or [None, None])[1]
    stats = {
        "frames": get(r"Total frames rendered: (\d+)"), "janky": get(r"Janky frames: (\d+ \([\d.]+%\))"),
        "p50": get(r"50th percentile: (\d+)ms"), "p90": get(r"90th percentile: (\d+)ms"),
        "p95": get(r"95th percentile: (\d+)ms"), "p99": get(r"99th percentile: (\d+)ms"),
    }
    report[name] = stats
    print(f"SMOKE frames {name}: {stats}", flush=True)


def recite(name="reciting"):
    """The speech model: downloaded, loaded (ONNX Runtime or the JNI), listening (to the emulator's silence).
    Opened by the microphone, Recite listens by itself once the model is on the phone."""
    sh("logcat -c")
    download = find(starts("Télécharger"))
    if download:
        tap(download)
        # The card goes once the model is on the phone (the microphone is there before, switched off).
        end = time.time() + 600
        while time.time() < end and find(starts("Télécharg")):
            time.sleep(2)
        if find(starts("Télécharg")):
            failures.append(f"{name}: the model didn't download")
            shot(name + "-missing")
            return
    mic = find(is_("Commencer à réciter"))
    if mic:
        tap(mic)
    elif not wait(is_("Arrêter"), 60):
        failures.append(f"{name}: it neither listens nor offers to")
        return
    heard = wait(lambda t: t.startswith("À l") or t.startswith("La reconnaissance vocale n"), 240)
    time.sleep(3)
    shot(name)
    listening = bool(heard) and find(starts("À l")) is not None
    report[name] = "listening" if listening else "not listening"
    print(f"SMOKE {name}: {report[name]}", flush=True)
    for line in sh("logcat -d -s Diag:D").splitlines():
        if re.search(r"(whisper|ctc)\.(library|load|cpu|selftest|text)|model\.|npu\.(init|skipped)|recite\.(start|noModel)|tilawa\.", line):
            print("   " + line[-260:], flush=True)
    if not listening:
        failures.append(f"{name}: the model didn't load")
    stop = find(is_("Arrêter"))
    if stop:
        tap(stop)


def ended():
    """The app is gone: what Android wrote of its end."""
    if sh(f"pidof {PKG}").strip():
        return
    failures.append("the app ended by itself")
    lines = sh("logcat -d -b main,system,crash", timeout=120).splitlines()
    with open(os.path.join(out, f"{label}-ended.txt"), "w") as f:
        f.write("\n".join(lines))
    said = [l for l in lines if re.search(r" (F|E) (DEBUG|libc|AndroidRuntime|tombstoned)|F/|lowmemorykiller|lmkd|Fatal signal|am_kill|Process " + re.escape(PKG) + r"|has died|Killing", l)]
    print("\n".join("   " + l[-230:] for l in said[-70:]), flush=True)
    print("   Diag: " + "\n   ".join(l[-230:] for l in lines if " Diag " in l)[-3500:], flush=True)
    print(sh("cat /proc/meminfo | head -3"), flush=True)


def compile_with_profile():
    # What Android does on its own some hours after an install (a sideloaded app's profile is
    # written by ProfileInstaller on its first run, then compiled while the phone charges).
    sent = sh(f"am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE {PKG}/androidx.profileinstaller.ProfileInstallReceiver")
    # 1: installed, 2: already there; 3: this Android's profile format is unknown to the library.
    result = re.search(r"result=(\d+)", sent)
    report["profile installer"] = int(result.group(1)) if result else None
    print(f"SMOKE profile installer: result={report['profile installer']}", flush=True)
    if report["profile installer"] not in (1, 2):
        failures.append("the baseline profile wasn't installed")
    print(sh(f"cmd package compile -f -m speed-profile {PKG}", timeout=600).strip()[-200:], flush=True)
    status = re.search(r"\[status=([^\]]+)\]", sh(f"dumpsys package dexopt | grep -A3 '\\[{PKG}\\]'"))
    report["compiled"] = status.group(1) if status else None
    print(f"SMOKE compiled: {report['compiled']}", flush=True)


# ------------------------------------------------------------------ install
adb("uninstall", PKG)
print(adb("install", "-r", apk, timeout=600).strip(), flush=True)
if PKG not in sh(f"pm list packages {PKG}"):
    print("SMOKE FAILED: the APK didn't install (see above)")
    sys.exit(1)
abis = sh("getprop ro.product.cpu.abilist").strip()
bits64 = "arm64-v8a" in abis
print(f"SMOKE phone: Android {sh('getprop ro.build.version.release').strip()}, {abis}", flush=True)
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
sh(f"pm grant {PKG} android.permission.RECORD_AUDIO")
sh("settings put global window_animation_scale 1; settings put global transition_animation_scale 1; settings put global animator_duration_scale 1")

if len(sys.argv) > 4 and sys.argv[4] == "update":
    # A build older than the latest release: the updater finds it, downloads it and checks it
    # (version.json read, the APK's checksum), then offers it. Not installed here.
    cold_start()
    asked(40)  # (before anything else is offered)
    offered = wait(starts("Mise à jour prête"), 240)
    shot("update")
    print(f"SMOKE update offered: {bool(offered)}", flush=True)
    for line in sh("logcat -d -s Diag:D").splitlines():
        if re.search(r"update\.", line):
            print("   " + line[-220:], flush=True)
    sys.exit(0 if offered else 1)

if len(sys.argv) > 5 and sys.argv[4] == "upgrade":
    # The published release, an āya kept in it, then the new build over it: same icon, same data.
    def launcher():
        return sh(f"cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}").split()[-1:]

    def kept(name):
        """2:255 is among the favourites."""
        if step(name + "-quran", is_("Coran"), is_("Favoris")) and step(name, is_("Favoris"), is_("Al-Baqara 255")):
            return
        failures.append(f"{name}: the āya kept isn't there")

    # A first start while the emulator still settles (the published app hung there once: first.yml
    # looks at that); then the one that counts.
    cold_start()
    time.sleep(20)
    frozen()
    cold_start()
    before, told_before = launcher(), asked(15)
    if step("before-quran", is_("Coran"), starts("Sourate, 2:255")):
        tap(find(starts("Sourate, 2:255")))
        sh("input text 2:255")
        if step("before-aya", is_("Al-Baqara 255"), aya(255)):
            time.sleep(1.5)
            tap(find(aya(255)))
            step("before-kept", is_("Ajouter aux favoris"), is_("Retirer des favoris"))
    time.sleep(3)
    sh("input keyevent 3")  # left in the background, as on a phone that updates it
    time.sleep(2)
    print(adb("install", "-r", sys.argv[5], timeout=600).strip(), flush=True)
    version = re.search(r"versionName=(\S+)", sh(f"dumpsys package {PKG}"))
    sh("logcat -c")
    if launcher() != before:
        failures.append(f"upgrade: the launcher's entry changed: {before} then {launcher()}")
    # Started as the home screen's icon does: by the name it kept.
    cold_start()
    if asked(40) == told_before:
        failures.append("after: asked twice about diagnostics" if told_before else "after: not asked about diagnostics")
    if not wait(is_("Al-Baqara 255"), 40):
        failures.append("after: it didn't reopen at the āya it was left at")
    shot("after")
    # Back to the tabs, no further: one more would leave the app.
    if not find(is_("Coran")):
        sh("input keyevent 4")
        wait(is_("Coran"), 20)
    clear = find(is_("Effacer la recherche"))
    if clear:
        tap(clear)
    kept("after-kept")
    crash = sh("logcat -d -b crash")
    if PKG in crash:
        failures.append("the app crashed after the update")
        print(crash[-6000:])
    lost = [l for l in sh("logcat -d", timeout=120).splitlines() if re.search(r"ClassNotFoundException|BadParcelableException|Could not instantiate", l)]
    if lost:
        failures.append(f"{len(lost)} log lines about lost names")
        print("\n".join(lost[:20]))
    print(f"SMOKE upgrade to {version.group(1) if version else '?'}, icon {before}: " + ("FAILED: " + "; ".join(failures) if failures else "OK"), flush=True)
    sys.exit(1 if failures else 0)

if starts_only:
    cold_start()
    asked(8)
    time.sleep(8)  # ProfileInstaller writes the profile a few seconds into the first run
    compile_with_profile()
    starts_report("compiled with its profile, again", n=9)
    sys.exit(1 if failures else 0)

if len(sys.argv) > 4 and sys.argv[4] == "recite":
    cold_start()
    asked(10)
    if step("passages", is_("Faḍāʾil"), is_("Āyat al-Kursī")) and step("passage", is_("Āyat al-Kursī"), is_("Réciter")):
        if step("recite", is_("Réciter"), lambda t: t.startswith("Télécharger") or t.startswith("Commencer") or t == "Arrêter"):
            recite()
    ended()
    print("SMOKE " + ("FAILED: " + "; ".join(failures) if failures else "OK"), flush=True)
    sys.exit(1 if failures else 0)


def laid_out(name, what):
    """Another way to lay the text out, chosen in its sheet (which stays open on a choice since 3.0.0)."""
    if not step(name + "-sheet", starts("Affichage : "), is_(what)):
        return False
    tap(find(is_(what)))
    if find(is_("Texte continu")) and find(is_("Verset par verset")):
        sh("input keyevent 4")
    if not wait(starts("Affichage : " + what[:5])):
        failures.append(f"{name}: the text isn't laid out so")
        shot(name + "-missing")
        return False
    return True


if len(sys.argv) > 4 and sys.argv[4] == "first":
    # The very first start, on an emulator that has just booted: does Android find that it hangs?
    print("SMOKE load before:", sh("cat /proc/loadavg").strip(), flush=True)
    times = cold_start()
    print(f"SMOKE first start: first frame {times[0]} ms, fully drawn {times[1]} ms", flush=True)
    bad = False
    for i in range(6):
        time.sleep(5)
        if frozen():
            bad = True
            break
    shot("first")
    if not bad:
        times = cold_start()
        print(f"SMOKE second start: first frame {times[0]} ms, fully drawn {times[1]} ms", flush=True)
    print("SMOKE load after:", sh("cat /proc/loadavg").strip(), flush=True)
    print("SMOKE first: " + ("HUNG" if bad else "OK"), flush=True)
    sys.exit(0)

if len(sys.argv) > 4 and sys.argv[4] == "names":
    # Only the muṣḥaf's pages where a sūra's name stands: Āl ʿImrān's (50), and the pages around it.
    cold_start()
    asked(10)
    time.sleep(5)
    size = re.search(r"(\d+)x(\d+)", sh("wm size"))
    W, H = (int(size.group(1)), int(size.group(2))) if size else (1080, 2400)
    if step("quran", is_("Coran"), starts("Al-Baqara")) and step("sura", starts("Āl ʿImrān"), is_(GO), seconds=40) and laid_out("pages", "Pages du muṣḥaf"):
        shot("name")
        for turn in range(12):
            x = (0.85, 0.15) if turn % 4 < 2 else (0.15, 0.85)
            sh(f"input swipe {int(W * x[0])} {H // 2} {int(W * x[1])} {H // 2} 180")
            time.sleep(0.9)
        if not wait(starts("Affichage : Pages"), 15):
            failures.append("names: the pages are gone")
    print("SMOKE names: " + ("FAILED: " + "; ".join(failures) if failures else "OK"), flush=True)
    sys.exit(1 if failures else 0)

if len(sys.argv) > 4 and sys.argv[4] == "frames":
    def scrolled(name, times, x0, y0, x1, y1, ms=220, rest=0.5):
        sh(f"dumpsys gfxinfo {PKG} reset")
        for _ in range(times):
            sh(f"input swipe {x0} {y0} {x1} {y1} {ms}")
            time.sleep(rest)
        frames(name)

    def longest(name, n=3):
        """The start's longest frames: when each step of theirs began, in ms from when they were due."""
        rows, head = [], None
        for line in sh(f"dumpsys gfxinfo {PKG} framestats").splitlines():
            cells = line.strip().rstrip(",").split(",")
            if cells[0] == "Flags":
                head = cells
            elif head and len(cells) == len(head) and cells[0].isdigit():
                rows.append({k: int(v) for k, v in zip(head, cells)})
        steps = ("AnimationStart", "PerformTraversalsStart", "DrawStart", "SyncStart", "IssueDrawCommandsStart", "SwapBuffers", "FrameCompleted", "GpuCompleted")
        zero = rows[0]["IntendedVsync"] if rows else 0
        for f in sorted(rows, key=lambda f: f["IntendedVsync"] - f["FrameCompleted"])[:n]:
            at = {k: (f[k] - f["IntendedVsync"]) // 1_000_000 for k in steps if 0 < f.get(k, 0) < 1 << 62}
            print(f"SMOKE frame {name}: due at {(f['IntendedVsync'] - zero) // 1_000_000} {at}", flush=True)

    cold_start()
    asked(8)
    time.sleep(8)
    compile_with_profile()
    starts_report("compiled", n=7)
    time.sleep(3)
    longest("of the start")
    size = re.search(r"(\d+)x(\d+)", sh("wm size"))
    W, H = (int(size.group(1)), int(size.group(2))) if size else (1080, 2400)
    up = (W // 2, int(H * 0.72), W // 2, int(H * 0.28))
    if step("passages", is_("Faḍāʾil"), is_("Āyat al-Kursī")):
        scrolled("passages scrolled", 8, *up)
    if step("quran", is_("Coran"), starts("Al-Baqara")) and step("sura", starts("Al-Baqara"), is_(GO), seconds=40):
        scrolled("sura scrolled", 12, *up)
        if laid_out("pages", "Pages du muṣḥaf"):
            scrolled("pages turned", 12, int(W * 0.15), H // 2, int(W * 0.85), H // 2, 180, 0.9)
            shot("pages-turned")
        if laid_out("flow", "Texte continu"):
            scrolled("running text scrolled", 10, *up)
            shot("flow-scrolled")
    if failures:
        print("SMOKE FAILED: " + "; ".join(failures), flush=True)
    sys.exit(1 if failures else 0)

# ------------------------------------------------------------------ starts
first = cold_start()
report["first_start"] = {"first_frame_ms": first[0], "fully_drawn_ms": first[1]}
print(f"SMOKE start after install: first frame {first[0]} ms, fully drawn {first[1]} ms", flush=True)
# (The question about diagnostics may already be up, over the tabs.)
if not wait(lambda t: t in ("Accueil", "Non, ne rien envoyer"), 40):
    failures.append("home: the app's first screen didn't come")
    frozen()
if not asked(40):
    failures.append("question: the first start doesn't ask about diagnostics")
elif not wait(is_("Accueil"), 20):
    failures.append("home: the tabs aren't there once the question is answered")
elif cold_start() and asked(6):
    failures.append("question: asked again at the next start")
shot("home")
# The emulator is in English, the app in French: its dates too.
if not find(lambda t: re.match(r"(lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche) \d", t)):
    failures.append("home: the date isn't in French")
print(f"SMOKE asked about diagnostics once: {not any(f.startswith('question') for f in failures)}", flush=True)
starts_report("as installed")

# ------------------------------------------------------------------ the screens
size = re.search(r"(\d+)x(\d+)", sh("wm size"))
W, H = (int(size.group(1)), int(size.group(2))) if size else (1080, 2400)
if step("passages", is_("Faḍāʾil"), is_("Āyat al-Kursī")):
    if step("passage", is_("Āyat al-Kursī"), is_("Réciter")):
        if step("recite", is_("Réciter"), lambda t: t.startswith("Télécharger") or t.startswith("Commencer") or t == "Arrêter"):
            recite()
        ended()
        sh("input keyevent 4")
        time.sleep(1.0)
    sh("input keyevent 4")
    time.sleep(1.0)
def keyboard_shown():
    shown = re.search(r"mInputShown=(\w+)", sh("dumpsys input_method"))
    return shown.group(1) == "true" if shown else None


def recite_anywhere(name, start, shows=is_("Récitez n'importe quel passage")):
    """Reciting anywhere, begun by [start] (the bar's button, or its choice): the screen that listens
    for any passage opens ([shows]: what it says to do, or the page that was open) and listens (the
    emulator's microphone is silent: nothing is found); Back closes it."""
    sh("logcat -c")
    if not start():
        failures.append(f"{name}: nothing to begin it with")
        return
    opened = wait(shows, 30)
    listening = opened and wait(starts("À l"), 240)
    shot(name)
    for line in sh("logcat -d -s Diag:D").splitlines():
        if re.search(r"(ctc|whisper)\.(load|selftest)|recite\.(start|locate|placed)|mic\.(open|device)", line):
            print("   " + line[-220:], flush=True)
    report[name] = "listening" if listening else "opened" if opened else "missing"
    print(f"SMOKE {name}: {report[name]}", flush=True)
    if not listening:
        failures.append(f"{name}: reciting anywhere didn't listen")
    # What a mistake does (free unless chosen otherwise: the recitation waits), from the screen's own button.
    level = find(is_("Libre"))
    if not level:
        failures.append(f"{name}: no level button (Libre)")
    else:
        tap(level)
        if not (wait(is_("Strict"), 10) and find(is_("Tajwīd")) and find(starts("Rien n'est marqué"))):
            failures.append(f"{name}: the levels' sheet didn't open")
        shot(name + "-level")
        sh("input keyevent 4")
        time.sleep(1.5)
    sh("input keyevent 4")
    time.sleep(1.5)
    if find(shows):
        failures.append(f"{name}: it didn't close")


def search_and_favourite():
    """A reference typed in the search opens its āya and the keyboard goes; the āya is kept as a favourite."""
    field = find(starts("Sourate, 2:255"))
    if not field:
        failures.append("search: no search field")
        return
    tap(field)
    sh("input text 2:255")
    if not wait(is_("Al-Baqara 255"), 20):
        failures.append("search: 2:255 found nothing")
        shot("search-missing")
        return
    before = keyboard_shown()
    shot("search")
    tap(find(is_("Al-Baqara 255")))
    if not (wait(is_(GO), 30) and wait(aya(255), 15) and find(is_("Al-Baqara 255"))):
        failures.append("search: the result didn't open at its āya")
        shot("search-open-missing")
        return
    time.sleep(1.5)
    after = keyboard_shown()
    report["keyboard"] = {"while typing": before, "after choosing": after}
    print(f"SMOKE search: opened at 2:255; keyboard shown while typing {before}, after choosing {after}", flush=True)
    shot("search-open")
    if after:
        failures.append("search: the keyboard stayed open over the sūra")
    # Reading mode: a tap on an āya plays nothing, it offers to keep it (the sheet stays, its star lit).
    tap(find(aya(255)))
    if step("favourite", is_("Ajouter aux favoris"), is_("Retirer des favoris")):
        time.sleep(1.0)
        playing = re.search(r"package=" + re.escape(PKG) + r".*?state=PlaybackState \{state=(\w+)", sh("dumpsys media_session"), re.S)
        if playing and playing.group(1) == "PLAYING":
            failures.append("reading: a tap on an āya played it")
    # Back to the tab, and the search emptied.
    if find(is_("Ajouter aux favoris")) or find(is_("Retirer des favoris")):
        sh("input keyevent 4")
        time.sleep(1.0)
    sh("input keyevent 4")
    time.sleep(1.0)
    clear = find(is_("Effacer la recherche"))
    if clear:
        tap(clear)
    if keyboard_shown():  # the field took the focus again
        sh("input keyevent 4")
        time.sleep(0.8)
    shot("after-search")
    # The bar's button on a tab (alone there, over the screen's corner): reciting anywhere.
    if find(is_("Réciter pour retrouver un passage")):
        failures.append("search: a second microphone is back in the field")

    def from_tab():
        mic = find(is_("Réciter"))
        if mic:
            tap(mic)
        return mic is not None
    recite_anywhere("recite from a tab", from_tab)
    step("favourites", is_("Favoris"), is_("Al-Baqara 255"))
    step("juz", is_("Juzʾ"), is_("Juzʾ 2"))
    step("hizb", is_("Ḥizb"), is_("Ḥizb 3"))
    step("suras", is_("Sourates"), starts("Al-Baqara"))


def go_while_listening():
    """While an āya is recited, the bar over the text goes to another: the text stays there (it used to
    jump back to the āya recited), a chip offers the way back, and takes it."""
    bar = find(is_(GO))
    if not bar:
        failures.append("go: no bar over the text")
        return
    tap(bar)
    if not wait(is_("Aller à…"), 15):
        failures.append("go: the search didn't open over the text")
        shot("go-missing")
        return
    time.sleep(1.0)
    sh("input text 2:150")
    if not wait(is_("Al-Baqara 150"), 20):
        failures.append("go: 2:150 found nothing")
        shot("go-missing")
        sh("input keyevent 4")
        return
    tap(find(is_("Al-Baqara 150")))
    arrived = wait(aya(150), 20)
    time.sleep(9)
    stayed = find(aya(150)) is not None and find(is_("Al-Baqara 150")) is not None
    chip = find(starts("Revenir à l"))
    report["go while listening"] = {"arrived": bool(arrived), "stayed": stayed, "chip": bool(chip)}
    print(f"SMOKE going to 2:150 while 2:255 is recited: arrived {bool(arrived)}, still there after 9 s {stayed}, way back offered {bool(chip)}", flush=True)
    shot("go-while-listening")
    if not arrived or not stayed:
        failures.append("go: the text went back to the āya recited")
    if not chip:
        failures.append("go: no way back to the āya recited")
        return
    tap(chip)
    # (The recitation went on meanwhile: the āya recited is 255 or one after it.)
    def recited(t):
        m = re.fullmatch(r"Al-Baqara (\d+)", t)
        return m is not None and int(m.group(1)) >= 255
    back = wait(recited, 15)
    time.sleep(2.0)
    still = find(starts("Revenir à l"))
    print(f"SMOKE the way back: at the āya recited {bool(back)}, the chip gone {still is None}", flush=True)
    shot("go-back")
    if not back or still:
        failures.append("go: the way back didn't bring the āya recited")


def one_player(when):
    """A text's screen has one place to listen from: the bar (no panel, no second player under it)."""
    seen = nodes()
    n = sum(1 for text, desc, _ in seen if desc in BUTTON)
    report.setdefault("players", {})[when] = n
    print(f"SMOKE players on the sūra's screen {when}: {n}", flush=True)
    if n != 1:
        failures.append(f"player: {n} buttons in the bar on the sūra's screen {when} (one does everything)")
    if any(text in ("Lecture", "Récitation") for text, _, _ in seen):
        failures.append("player: the switch at the top is back")


sh("settings put secure show_ime_with_hard_keyboard 1")
def page_shown():
    """The page the bar over the text names ("Juzʾ 1 · Ḥizb 1 · page 3")."""
    for text, _, _ in nodes():
        m = re.search(r"· page (\d+)$", text)
        if m:
            return int(m.group(1))
    return None


def reading_layouts():
    """How a sūra is laid out (2.13.0): the muṣḥaf's pages, turned to the left; the text running on; back to an āya at a time."""
    if not (step("layout", starts("Affichage : "), is_("Pages du muṣḥaf")) and step("layout-pages", is_("Pages du muṣḥaf")) and sheet_back("pages", starts("Affichage : Pages"))):
        return
    before = page_shown()
    sh(f"dumpsys gfxinfo {PKG} reset")
    for _ in range(6):
        # (The next page is to the left, as in a muṣḥaf: the finger goes right.)
        sh(f"input swipe {int(W * 0.15)} {H // 2} {int(W * 0.85)} {H // 2} 180")
        time.sleep(0.9)
    frames("pages turned")
    after = page_shown()
    report["pages turned"] = [before, after]
    print(f"SMOKE pages: from page {before} to {after} after six turns", flush=True)
    if not before or not after or after <= before:
        failures.append(f"pages: turning to the left went from page {before} to {after}")
    shot("pages-turned")
    if step("layout-2", starts("Affichage : "), is_("Texte continu")) and step("layout-flow", is_("Texte continu")) and sheet_back("flow", starts("Affichage : Texte")):
        sh(f"dumpsys gfxinfo {PKG} reset")
        for _ in range(8):
            sh(f"input swipe {W // 2} {int(H * 0.72)} {W // 2} {int(H * 0.28)} 220")
            time.sleep(0.5)
        frames("running text scrolled")
        shot("flow-scrolled")
        # A page of running text is about two screens long: its line passes by while scrolling on.
        line = None
        for _ in range(8):
            line = find(lambda t: re.fullmatch(r"page \d+", t) is not None)
            if line:
                break
            sh(f"input swipe {W // 2} {int(H * 0.72)} {W // 2} {int(H * 0.38)} 220")
            time.sleep(0.6)
        if line:
            shot("flow-page-line")
        else:
            failures.append("running text: no page's line in view in 16 swipes")
    if not (step("layout-3", starts("Affichage : "), is_("Verset par verset")) and step("layout-ayat", is_("Verset par verset")) and sheet_back("ayat", starts("Affichage : Verset"))):
        failures.append("layout: couldn't come back to an āya at a time")


if step("quran", is_("Coran"), starts("Al-Baqara")):
    search_and_favourite()
    if step("sura", starts("Al-Baqara"), is_(GO), seconds=40):
        # The sūra comes back as it was left: at the āya the search opened it at.
        back_there = wait(is_("Al-Baqara 255"), 15)
        report["reopened at"] = bool(back_there)
        print(f"SMOKE sūra reopened where it was left (2:255): {bool(back_there)}", flush=True)
        if not back_there:
            failures.append("reader: the sūra didn't reopen where it was left")
            shot("reopen-missing")
        # Playing: the media service, its session, the stream.
        one_player("before listening")
        # The colours of tajwīd: an āya's rules (its sheet), and from there the legend with its switches.
        if find(is_("Couleurs du tajwīd")):
            failures.append("tajweed: a palette button is back at the top of the text")
        text = wait(aya(255), 15)
        if text:
            tap(text)
        if step("tajweed-aya", is_("Tajwīd de ce verset"), is_("Couleurs du tajwīd")) and step("tajweed", is_("Couleurs du tajwīd"), is_("Lettres en couleurs")):
            if not find(starts("Madd de 6")):
                failures.append("tajweed: the legend has no colours")
        for _ in range(3):
            if not find(is_("Ouvrir le lecteur")):  # a sheet is still up
                sh("input keyevent 4")
                time.sleep(1.0)
        # The one button, held: "Écouter" listens, and the button then pauses.
        if choose("Écouter") and wait(is_("Pause"), 30):
            time.sleep(6)
            session = sh("dumpsys media_session")
            state = re.search(r"package=" + re.escape(PKG) + r".*?state=PlaybackState \{state=(\w+)", session, re.S)
            report["playback"] = state.group(1) if state else None
            print(f"SMOKE playback state: {report['playback']}", flush=True)
            one_player("while listening")
            go_while_listening()
            pause = find(is_("Pause"))
            if pause:
                tap(pause)
                # Paused, the app still listens: the button is Play, not the microphone (2.10.2 gave
                # it back, the owner, 30 Nov).
                if not wait(is_("Écouter"), 10):
                    failures.append("paused: the bar's button is not Play")
        # The full player behind the bar: the transport and the settings; Back closes it.
        if step("player", is_("Ouvrir le lecteur"), is_("Vitesse")):
            if not (find(is_("Récitateur")) and find(is_("Minuterie")) and find(is_("Āya précédente"))):
                failures.append("player: its settings or its transport are missing")
            sh("input keyevent 4")
            time.sleep(1.0)
        # The button's choice again: reciting, from this sūra's page (which stays shown while the
        # place is looked for), and back to the text.
        recite_anywhere("recite from the bar", lambda: choose("Réciter en lisant"), shows=lambda t: t in TEXT_EYE)
        if not wait(lambda t: re.fullmatch(r"Al-Baqara \d+", t) is not None, 20):
            failures.append("recite from the bar: the sūra didn't come back")
        sh(f"dumpsys gfxinfo {PKG} reset")
        for _ in range(12):
            sh(f"input swipe {W // 2} {int(H * 0.72)} {W // 2} {int(H * 0.28)} 220")
            time.sleep(0.5)
        frames("sura scrolled")
        shot("sura-scrolled")
        reading_layouts()
    sh("input keyevent 4")
    time.sleep(1.0)
    sh(f"dumpsys gfxinfo {PKG} reset")
    for _ in range(8):
        sh(f"input swipe {W // 2} {int(H * 0.72)} {W // 2} {int(H * 0.28)} 220")
        time.sleep(0.5)
    frames("sura list scrolled")
step("stats", is_("Progrès"))


def model(name, title):
    """Settings → Reciting aloud: the recogniser [title] chosen, then back to the tabs."""
    if not (step("settings-" + name, is_("Réglages"), is_("Récitation à voix haute"))
            and step("settings-recite-" + name, is_("Récitation à voix haute"), is_(title))
            and step("settings-chosen-" + name, is_(title))):
        return False
    for _ in range(2):
        sh("input keyevent 4")
        time.sleep(1.0)
    if not find(is_("Accueil")):
        failures.append(f"settings-{name}: Back didn't leave the settings")
        return False
    return True


def recite_with(name, title, opened):
    """Āyat al-Kursī recited with the recogniser [title] (settings), from its page."""
    if not model(name, title):
        return
    if step("passages-" + name, is_("Faḍāʾil"), is_("Āyat al-Kursī")) and step("passage-" + name, is_("Āyat al-Kursī"), is_("Apprendre")):
        if step("recite-" + name, is_("Réciter"), opened):
            recite("reciting-" + name)
        sh("input keyevent 4")
        time.sleep(1.0)
        sh("input keyevent 4")
        time.sleep(1.0)


# The settings' pages, and a reciter heard from their list.
if step("settings", is_("Réglages"), is_("Récitateurs et audio")):
    if step("settings-audio", is_("Récitateurs et audio"), starts("Écouter un extrait")):
        if step("settings-sample", starts("Écouter un extrait"), is_("Arrêter l'extrait")):
            time.sleep(4)
            if not find(is_("Arrêter l'extrait")):  # (four āyāt last some fifteen seconds; an error stops it)
                failures.append("settings: a reciter's sample didn't play")
        sh("input keyevent 4")
        time.sleep(1.0)
    if step("settings-app", is_("Thème et langue"), starts("Waraqa ")):
        sh("input keyevent 4")
        time.sleep(1.0)
    if step("settings-passages", is_("Passages affichés"), is_("Al-Fātiḥa")):
        sh("input keyevent 4")
        time.sleep(1.0)
    sh("input keyevent 4")
    time.sleep(1.0)
# Learning an āya: the steps' screen (it listens first), and out.
if step("passages-learn", is_("Faḍāʾil"), is_("Āyat al-Kursī")) and step("passage-learn", is_("Āyat al-Kursī"), is_("Apprendre")):
    if step("learn", is_("Apprendre"), is_("Suivant")):
        step("learn-next", is_("Suivant"), is_("Suivant"))
        sh("input keyevent 4")
        time.sleep(1.0)
    sh("input keyevent 4")
    time.sleep(1.0)
ready = lambda t: t.startswith("Télécharger") or t.startswith("Commencer") or t == "Arrêter"
# Tarteel's Whisper kept as the recogniser: Recite reads with it too. (Not on a 32-bit Android,
# where it isn't offered: Whisper.runs.)
if bits64:
    recite_with("whisper", "Tarteel", ready)
elif step("settings-32", is_("Réglages"), is_("Récitation à voix haute")) and step("settings-recite-32", is_("Récitation à voix haute"), is_("Tilawa")):
    if find(is_("Tarteel")):
        failures.append("settings: Whisper is offered on a 32-bit phone")
    for _ in range(2):
        sh("input keyevent 4")
        time.sleep(1.0)
# Tilawa (2.12.0), the reciter's other choice: its model and the Qur'an reference come from
# tilawa.dev the first time it listens, then its engine (QuickJS, our ONNX Runtime) loads.
recite_with("tilawa", "Tilawa", lambda t: t.startswith("Commencer") or t == "Arrêter")
step("home-again", is_("Accueil"))

# ------------------------------------------------------------------ compiled with its baseline profile
compile_with_profile()
starts_report("compiled with its profile")

# ------------------------------------------------------------------ verdict
log = sh("logcat -d", timeout=120)
crash = sh("logcat -d -b crash")
lost = [l for l in log.splitlines() if re.search(
    r"UnsatisfiedLinkError|No implementation found|ClassNotFoundException|NoSuchMethodError|NoSuchFieldError|NoClassDefFoundError|SerializationException|MissingFieldException", l)]
if PKG in crash:
    failures.append("the app crashed")
    print(crash[-6000:])
if lost:
    failures.append(f"{len(lost)} log lines about lost classes / methods")
    print("\n".join(lost[:40]))
if PKG not in sh(f"pidof {PKG} && echo {PKG}"):
    failures.append("the app is no longer running")


def told():
    """A run that dies in native code, or stops at an exception: the next one says so (LastRun)."""
    adb("root")
    adb("wait-for-device")
    time.sleep(3)
    for name, kill, want in (
        ("native crash", f"kill -11 $(pidof {PKG})", r"run\.ended reason=native crash .*SIGSEGV"),
        ("crash", f"am crash {PKG}", r"run\.ended reason=crash "),
    ):
        cold_start()
        time.sleep(4)
        sh("logcat -c")
        sh(kill)
        time.sleep(6)
        cold_start()
        line, end = None, time.time() + 25
        while line is None and time.time() < end:
            time.sleep(2)
            line = next((l for l in sh("logcat -d -s Diag:D").splitlines() if re.search(want, l)), None)
        print(f"SMOKE {name} told: {bool(line)}\n   {(line or '')[-420:]}", flush=True)
        if not line:
            failures.append(f"a {name} isn't told by the next run")


if int(sh("getprop ro.build.version.sdk").strip() or 0) >= 31:  # (the trace of a native crash: Android 12 on)
    told()
report["failures"] = failures
with open(os.path.join(out, f"{label}.json"), "w") as f:
    json.dump(report, f, indent=1)
with open(os.path.join(out, f"{label}-logcat.txt"), "w") as f:
    f.write(log)
print("SMOKE " + ("FAILED: " + "; ".join(failures) if failures else "OK"), flush=True)
sys.exit(1 if failures else 0)
