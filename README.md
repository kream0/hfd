<p align="center"><img src="docs/icon.png" width="96" alt=""></p>
<h1 align="center">Waraqa</h1>
<p align="center">Learn by heart, by ear and āya by āya, the Qur'an passages with established virtues (faḍāʾil).</p>
<p align="center"><a href="https://github.com/kream0/waraqa/releases/latest/download/waraqa.apk"><b>Download the latest APK</b></a> · Android 8.0+ · <a href="https://kream0.github.io/waraqa/">Website</a></p>

A personal, sideloaded Android app: listen, repeat, test yourself and track progress per āya.
Offline-first, no accounts, no ads. English and French UI. Diagnostics for the developer (see
below) are only sent by those who agree at the first start (*Settings → Reciting aloud* to change it). *Waraqa* is a leaf, a page (it was
called HFD until 3.0.0; its application id, `app.hfd`, keeps that name, or phones would take it for another app). The look is a
lamp behind glass (24:35) in the colours of Iznik's tiles: a window of forty eight-pointed stars,
one per passage, lit as they are learnt; bars, cards and menus of frosted glass over it; the
Qur'an text always on a plain ground. A Qur'an section plays the whole Qur'an, sūra after sūra.

<table>
<tr>
<td><picture><source media="(prefers-color-scheme: light)" srcset="docs/screenshots/home-paper.webp"><img src="docs/screenshots/home.webp" width="200" alt="Home: reviews due, the week, passages to continue"></picture></td>
<td><picture><source media="(prefers-color-scheme: light)" srcset="docs/screenshots/fadail-paper.webp"><img src="docs/screenshots/fadail.webp" width="200" alt="Faḍāʾil: the 40 passages"></picture></td>
<td><picture><source media="(prefers-color-scheme: light)" srcset="docs/screenshots/sura-pages-paper.webp"><img src="docs/screenshots/sura-pages.webp" width="200" alt="A page of the muṣḥaf, line by line"></picture></td>
<td><picture><source media="(prefers-color-scheme: light)" srcset="docs/screenshots/learn-paper.webp"><img src="docs/screenshots/learn.webp" width="200" alt="Learn: listen with the text"></picture></td>
</tr>
<tr>
<td><picture><source media="(prefers-color-scheme: light)" srcset="docs/screenshots/recite-listening-paper.webp"><img src="docs/screenshots/recite-listening.webp" width="200" alt="Recite: words light up as they are said"></picture></td>
<td><picture><source media="(prefers-color-scheme: light)" srcset="docs/screenshots/review-paper.webp"><img src="docs/screenshots/review.webp" width="200" alt="Review: the text behind frosted glass"></picture></td>
<td><picture><source media="(prefers-color-scheme: light)" srcset="docs/screenshots/stats-paper.webp"><img src="docs/screenshots/stats.webp" width="200" alt="Progress"></picture></td>
<td><picture><source media="(prefers-color-scheme: light)" srcset="docs/screenshots/settings-paper.webp"><img src="docs/screenshots/settings.webp" width="200" alt="Settings"></picture></td>
</tr>
</table>

(Each screen by night and by day, in [docs/screenshots](docs/screenshots): rendered by CI with
Robolectric, in French; GitHub shows the day ones in its light mode.)

## Install

**https://github.com/kream0/waraqa/releases/latest/download/waraqa.apk**

Open that link on the phone, allow "install unknown apps" for the browser, then install. After
that the app updates itself from new releases. Android 8.0 or newer.

## Features

- **What to learn: the passages of the reference app** *سور وآيات فاضلة* (as listed with the
  app's own recitation and by its publisher on aljamaa.net), in its order: al-Fātiḥa; al-Baqara
  1–5, Āyat al-Kursī to "khālidūn" (255–257), 285–286; Āl ʿImrān 1–9, 18–19, 26–27, 190–200; the end of at-Tawba ×7;
  the end of al-Kahf, and al-Kahf in full (Friday); as-Sajda, Yā-Sīn, Ghāfir 1–3, ad-Dukhān,
  the end of al-Fatḥ, al-Wāqiʿa, the musabbiḥāt (al-Ḥadīd, al-Ḥashr, aṣ-Ṣaff, al-Jumuʿa,
  at-Taghābun), al-Mulk, al-Aʿlā, aḍ-Ḍuḥā, ash-Sharḥ, al-ʿAlaq, al-Qadr, az-Zalzala ×4,
  at-Takāthur, al-ʿAṣr ×2, Quraysh, al-Māʿūn, al-Kawthar ×3, al-Kāfirūn ×4, an-Naṣr ×4,
  al-Ikhlāṣ ×3, al-Falaq, an-Nās, and the closing (al-Fātiḥa and al-Baqara 1–5). A `:core`
  test pins this list. The reference's recitation counts (×7…) are kept in the data only: the
  app is for learning the passages, not for reciting the daily wird. Any passage can be left
  out of your own list (*Settings → Passages shown*): it is then neither
  listed, offered to learn, reviewed nor played with the others, and what was learnt of it is
  kept for when it comes back.
- **Narrations:** `fadail.json` still holds, per passage, the ḥadīth about it with verified
  sources and gradings, but since 1.6.0 the app doesn't show them: it is for memorising, and a
  passage shows its text and translation only.
- **Learning path:** Home puts learning first: today's goal and the reviews due, then
  *Continue learning* (the passages begun, straight into Learn at the next new āya) and *Next
  to learn* (the passages not begun). Their order is a setting (tap the section's title, or
  *Settings → Goal and steps*): shortest first (al-Kawthar, al-ʿAṣr, al-Ikhlāṣ…), from the beginning
  (al-Fātiḥa, al-Baqara 1–5, Āyat al-Kursī…) or from the end (an-Nās, al-Falaq, al-Ikhlāṣ…). A
  passage made only of shorter ones (the closing) is learnt through them.
- **Reading view:** Tanzil's Uthmani text, verbatim, in Amiri Quran, right-to-left, large, with
  ḥarakāt, waqf marks and āya numbers in Arabic-Indic digits between ornate brackets ﴿٤﴾. Each sūra's basmala
  is shown above its first āya. Optional translation of meanings under each āya (Hamidullah in
  French, Saheeh International in English; *Auto* follows the app language). Text size S–XL.
- **Tajwīd:** the letters in the colours of their rules, as in the muṣḥafs of tajwīd (the long
  vowels by length, ghunna, qalqala, what is not pronounced, the heavy rāʾ), each colour switchable;
  an āya's rules listed with their words. The rules are read from the Uthmani text for the reading
  of Ḥafṣ (`core` `tajweed/`), checked on the whole Qur'an. Recite's Tajwīd level times the long
  vowels against the reciter's own natural madd and underlines one not held (`TajweedCheck`;
  measured on four masters: no false alarm in 213), and underlines a word one of whose letters
  or short vowels the sound doesn't bear out.
- **One bar at the foot of the screen** (`Dock.kt`): on the tabs, a capsule of glass with the four of
  them (Home, Faḍāʾil, Qur'an, Progress) and the lamp beside it, the round button that recites or
  listens; what is being listened to shows just above. Over an open text the capsule is that
  text's own bar. Behind it the full player (the place in the āya, previous / next, saving
  offline, reciter, speed, repeats, timer). A text's screen has no other player.
- **Per-āya player:** playback is built as an explicit plan, a flat list of items such as
  basmala, āya (repetition 1), gap, āya (repetition 2), gap, …, next āya. Settings: repeat each
  āya ×1/3/5/7/10/∞ (×1 by default: the passage plays through), repeat the range ×1/2/3/5/10/∞, a pause after each recitation of ½×, 1× or
  1½× the āya's length (to repeat it aloud), speed 0.75–1.25×, reciter, basmala before a sūra,
  and a sub-range of the faḍīla (the full player's range, or long-press an āya). Changing a setting rebuilds
  the plan from the current āya. Gaps are `waraqa://silence/<ms>` items (a WAV of silence made on
  the fly) sized from the āya's measured length.
- **Reciters** (everyayah.com, one MP3 per āya): Māhir al-Muʿayqilī (default,
  `MaherAlMuaiqly128kbps`), Mishary Alafasy (`Alafasy_128kbps`), al-Ḥuṣarī (`Husary_128kbps`),
  al-Ḥuṣarī Muʿallim (`Husary_Muallim_128kbps`), al-Minshāwī murattal
  (`Minshawy_Murattal_128kbps`), ʿAbd al-Bāsiṭ murattal (`Abdul_Basit_Murattal_192kbps`), Yāsir
  ad-Dawsarī, ʿAbd ar-Raḥmān as-Sudays, Saʿūd ash-Shuraym, Nāṣir al-Qaṭāmī, Abū Bakr
  ash-Shāṭirī, Aḥmad al-ʿAjamī, ʿAlī al-Ḥudhayfī, Ṣalāḥ al-Budayr, Muḥammad Ayyūb and Hānī
  ar-Rifāʿī. Folder names were checked on the server by CI (`tools/reference/reciters.py`).
  **Badr at-Turkī** is only published as whole-sūra files (mp3quran.net): `tools/audio/align.py`
  (run by `.github/workflows/audio.yml`) finds each āya of the passages in them with Tarteel's
  model (DTW word times, the quietest point between two āyāt, a repair pass where a cut doesn't
  open and close on the āya's own words, then every cut transcribed and checked) and stores its
  byte range in `assets/audio/badr-alturki.json`; the app fetches just those bytes (HTTP Range)
  and plays and saves them like an everyayah file.
- **Play all** (Faḍāʾil tab): every passage one after the other, without stopping, as one
  playlist; the notification, the player bar and the passage screen follow the one playing.
- **Media session:** notification, lock screen and Bluetooth earbuds. Next / previous jump to the
  next / previous āya (a `ForwardingPlayer`), not the next repetition; the title reads like
  "Āyat al-Kursī · 2:255 · 3/5". Play on the earbuds with the app closed resumes exactly where
  you left off.
- **Reading along:** the playing āya is highlighted and scrolled into view (unless you just
  scrolled yourself); tap an āya to play from it; long-press to repeat it or start / end the
  range there. Sleep timer: end of this faḍīla, or 15 / 30 / 60 minutes.
- **Offline:** opening a faḍīla downloads all its āya files (resumable, retried when the network
  returns); local files always play first and streamed ones are cached (256 MB). *Settings →
  Reciters and audio* shows and clears them, and plays a few āyāt of each reciter before one is
  chosen.
- **Progress per āya:** every āya is a card keyed `sūra:āya` holding listening stats
  (recitations heard to ≥ 90 %, listening time, last heard) and its memorisation state under
  **FSRS-6** (state, due, stability, difficulty, reps, lapses, last rating), ported to pure
  Kotlin and checked against the reference py-fsrs 6.3.2. Its strength (current
  retrievability) shows as a star that fills with light.
- **Learn:** per āya, listen ×N with the text, repeat aloud in the pauses, first word only,
  recite from memory, reveal and rate Again / Hard / Good / Easy (each button shows the next
  interval); after each new āya, recite from the start of the range (sabaq / sabqī).
  Long-press an āya to learn from there, test it, or mark it as known.
- **Review:** everything due today across all faḍāʾil, in muṣḥaf order: the text behind frosted glass, recite,
  reveal (the āya plays), rate. A full test of a faḍīla is suggested once all its āyāt are
  memorised, then every 30 days.
- **Recite** (Tarteel-style, on every passage, and on any sūra from the Qur'an section, from its
  start or from the āya on screen; a sūra's recitation isn't part of the learning log): recite
  from memory into the microphone and the
  app follows along live, lighting up each word once said (the text shows dim by default; the
  eye button hides it), with *Hint* for the next word (counted as a mistake). What a mistake
  does is the reciter's choice (the pill at the top of the screen, or Settings): **Free** (the
  default) marks nothing and waits at the word not said until it is said; **Strict** waits the
  same and turns the word stumbled on red, where it stays once said right; **Tajwīd** is Strict
  plus two checks on what was read right: the long vowels' timing, and each word held to the
  sound letter by letter (a letter or a short vowel not heard as written is underlined;
  `CtcRecognizer.SOUNDS`).
  At every level the recitation stays with the reciter and never goes past a word that was not
  said: a word counts once every letter of it is heard (one that only resembles it, or that the
  recogniser did not write, is listened to again held to the text, `Follower.Check`), words that
  are also the text's a few āyāt later move nothing, and another place of the Qur'an the reciter
  is clearly saying is offered, not gone to. A word a pause cut in two is heard whole: what an
  utterance ends on goes before the next one's sound (`Carry`). A reciter who goes back (an
  āya's start, an āya already recited) can take it up again where they had got to, or anywhere
  among the words already recited, without saying what lies between again (`Tracker.frontier`). The word being said stays
  in view down a long āya, an āya's end lights once recited whole (red with a mistake), a
  bar counts the words and the mistakes so far, and the screen says to take it up again at the
  marked word when the recitation waits. The microphone is cut into utterances at short pauses
  (`:core` `Segmenter`); while one goes on, what was said so far is recognised again every
  second, each reading replacing the last (`Follower`), so the text keeps up without waiting
  for a pause. Speech is recognised **on the phone**. Since 2.2.0 by a CTC model,
  [`quran-fastconformer-ctc-ar`](https://huggingface.co/mrmuminov/quran-fastconformer-ctc-ar)
  (mrmuminov, CC BY 4.0, fine-tuned from NVIDIA's Arabic FastConformer; 174 MB), run by ONNX
  Runtime: one pass per reading, no decoder, about 30 ms per second of audio on an ARM core, and
  on the test bench 98 % of words right against 94.5 % (most of the gain on a muffled or noisy
  voice). Before it is downloaded, or if Settings keeps to it, by
  [whisper.cpp](https://github.com/ggml-org/whisper.cpp) with Tarteel's
  [`whisper-tiny-ar-quran`](https://huggingface.co/tarteel-ai/whisper-tiny-ar-quran) (Apache-2.0;
  43 MB). Both are downloaded once from this repo's `speech-model` release and checked by
  SHA-256. Neither judges pronunciation or tajwīd: they recognise words. What was heard is aligned letter by letter with the text (`:core` `Tracker`,
  without ḥarakāt or alif forms, so spelling variants of the Uthmani script don't count as
  mistakes). Each finished āya is a review in the log with its mistakes (none → Good, a few →
  Hard, more → Again), so it drives FSRS; Progress shows recitations and accuracy, and the
  progress keeps each āya's weak words. No audio is stored or sent. (On a phone with a 32-bit Android, without the Whisper model.)
  The reciter may go back (start an āya over, say a phrase again): the text goes back there with
  no mistake, and the results are written to the log at the end, as they stand. Before
  recognition the rumble below 120 Hz is filtered out; connected earbuds' microphone is used
  (`HeadsetMic`), and a muffled voice the recogniser can't make out is pointed out (hardly anything above 1 kHz, `Clarity`, and read unsurely, `MuffledWarning`: not the room's noise during a pause, nor a voice it reads). The microphone's button moves with the voice; what the app has to say shows in one line between the text and the button. `.github/workflows/recite.yml`
  benches the whole pipeline on EveryAyah recitations brought down to the owner's phone
  microphone level — noise, a muffled microphone, rumble, restarts, repetitions — and on the
  owner's own sessions when they send them (`tools/recite/`): words right and how soon they show.
- **Night or day** (*Settings → Theme and language*): turquoise on a deep blue, or cobalt on white
  glaze; *System* follows the phone's dark mode. The glass blurs what is behind it on Android 12
  and later, and is tinted before that. Names and titles are set in Source Serif 4, which writes
  the transliteration's letters well (Faḍāʾil, Āl ʿImrān).
- **How the text is shown** (one sheet, the button beside the bar over a text): āya by āya with the
  translation, the muṣḥaf's 604 pages line for line, or running text; the size, the translation,
  the colours of tajwīd.
- **The whole Qur'an** (*Coran* tab): the 114 sūras with their text, listed by sūra, by juzʾ (30)
  or by ḥizb (60), from Tanzil's metadata (`parts.json`); a sūra plays through and the next
  follows, to the end, screen off included. A reciter of its own; a sūra can be saved offline. It
  stays out of the learning statistics.
  - **Where one is, and anywhere else from there.** Over a sūra's text a bar stays in place: the
    sūra and the āya at the top of the screen, its juzʾ and ḥizb. A tap opens the search and the
    lists over the text, without leaving it. The sūra reopens where it was left (the app as a
    whole does: tab, text, place, what the player holds), and listening starts from there. The
    text follows the recitation while the āya recited is on screen; taken elsewhere it stays
    there, and a chip leads back to the āya recited.
  - **Search** (`:core` `QuranSearch`): a reference (`2:255`, `baqara 255`), a sūra's name or
    number, `juz 5` / `hizb 12`, words of the text typed in Arabic however spelt (compared
    without vowel signs or alif forms; the words found are lit in the results), or words of the
    translation.
  - **One button, recite anywhere.** The bar has one round button: it does what was done last
    (recite, or listen) and pauses what plays; held, it opens the choice above it (recite from
    memory, recite reading, listen). Reciting listens at once: recite any passage, from a sūra's beginning or the middle of a verse, and the app
    finds where it is in the whole Qur'an (`:core` `Locator`: each reading of what is being said
    is looked for until one place stands out; the isti'ādha, the basmala and a sūra's opening
    letters are known for what they are), shows that sūra's page and follows the recitation
    from the word it was found at. Go elsewhere and it finds you again; a sūra finished goes on
    into the next; closing it leaves the page open where you were. So finding a passage and
    reciting it are one thing: from memory (the text hidden, each word showing as it is said)
    or reading (the text shown, the marker following the voice).
  - **Reading** a sūra: the text, the juzʾ and ḥizb that begin in it marked; a tap on an āya
    plays nothing and offers to keep it as a **favourite** (listed in the tab, saved in
    backups), to listen or to recite from there.
- **Home and Progress:** today's goal (minutes of practice), streak, due reviews, continue where
  you left off, per-faḍīla progress (memorised / total, next review), a calendar of practice,
  total āyāt memorised and listening time.
- **Never lose progress:** every event (listen, rating, recitation from the start, test) is
  appended to `progress/events.jsonl`, from which all state and stats are rebuilt (a snapshot
  only speeds up startup). `progress/` and the settings are in Android Auto Backup; *Settings →
  Backup* exports / imports a JSON file (imports merge, nothing is overwritten).
  The app reopens exactly where you left it: tab, faḍīla, Learn step or test position, and the
  player's āya, repetition and position.
- **Review reminder** (optional, *Settings → Reminders*): a notification at the time you choose
  when āyāt are due, opening the review. Scheduled with WorkManager, so it can arrive a few
  minutes late while the phone sleeps. (The reminders to recite a passage at its time, after
  prayer, before sleep or on Friday, and the location they needed, were removed in 1.6.0.)
- **Updates:** on every start the app checks the repo's latest published release. A newer APK
  is downloaded in the background, its SHA-256 checked against the release's `version.json`,
  then the app offers *Install* (Android shows its own confirmation; the first time it asks to
  allow Waraqa to install apps). *Settings → Updates* has the version, *Check* and an
  auto-download switch. Pre-releases and test builds are never offered.
- **Never lose progress:** settings and progress are included in Android's Auto Backup.
- **Diagnostics** (*Settings → Reciting aloud → Send diagnostics*, off unless one says yes to the question
  asked at the first start; nothing leaves the phone before the answer): what the Recite mode hears and does (microphone levels, recognised text, the
  model and native library), playback and download errors and crashes, as JSON lines posted
  every ten seconds to a ntfy.sh topic (`diag/Diag.kt`); `.github/workflows/diag.yml` prints them.
  Both are public: anyone who looks for them can read these lines. Never audio (but for those who
  also switch *Send recordings* on), location or progress.

Later: word-by-word highlighting while listening (Quran.com / QUL timings).

## Website

| | |
|---|---|
| **Website** | `docs/`, published by the *Site* workflow (`.github/workflows/pages.yml`) to <https://kream0.github.io/waraqa/>. `tools/site/build.py` writes it (`index.html`, `icon.png`, `og.png`) from `tools/site/`, the app's own Tanzil text, verified virtues and screenshots. |

## Releasing

Each of these builds the APK and attaches `waraqa.apk` + `version.json` to the release:

- **Bump `VERSION`** (e.g. `0.2.0`), add a `## 0.2.0` section to `CHANGELOG.md` (used as the
  release notes) and push. If `v0.2.0` isn't released yet, CI tags that commit and publishes it.
- **Tag:** `git tag v0.2.0 && git push origin v0.2.0`.
- **Actions tab:** run *Build APK* by hand with a version.

Tags must look like `vMAJOR.MINOR.PATCH`; versionCode = major·1,000,000 + minor·1,000 + patch
(`v1.2.3` → `1002003`). Branch pushes run the unit tests and build a test APK (`0.dev.<run>`,
downloadable from the run's artifacts); any release updates it.

## Signing

Without configuration, CI signs with the **public dev key** in `keystore/waraqa-dev.jks` (so
updates install over each other, but anyone could sign with it). To use a private key, add
these repository secrets:

```
keytool -genkeypair -keystore waraqa.jks -alias waraqa -keyalg RSA -keysize 2048 -validity 36500
base64 -w0 waraqa.jks   # → KEYSTORE_BASE64
```

`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Android refuses updates
across signing keys, so uninstall the dev-key build once when switching.

## Build locally

JDK 17 and the Android SDK (compileSdk 36):

```
./gradlew :core:test :app:assembleRelease   # → app/build/outputs/apk/release/app-release.apk
```

`:core` is plain Kotlin (Qur'an data, faḍāʾil dataset, playback plan, FSRS, progress, recitation
tracking) and its tests run on any JVM. The app builds whisper.cpp with the NDK (CMake 3.22.1).

## Data sources and licences

- **Qur'an text:** [Tanzil Project](https://tanzil.net), Uthmani text v1.1 (with pause marks,
  sajda and rub-el-ḥizb signs), CC BY 3.0, bundled verbatim with its copyright block
  (`app/src/main/assets/quran/quran-uthmani.txt`). The app parses it once into a compact JSON
  cache that carries the same notice. Changing the text is not allowed and the app never does:
  the only processing is setting each sūra's basmala apart from āya 1, the way Tanzil's own XML
  stores it (a unit test rebuilds every original line from the parsed text).
- **Sūra metadata:** Tanzil's `quran-data.xml` → `quran/suras.json`.
- **Translations of meanings:** Muhammad Hamidullah (French) and Saheeh International
  (English), from tanzil.net, bundled as published there.
- **Faḍāʾil dataset:** `app/src/main/assets/fadail.json` (schema 2: the passages, each with its
  narrations). Every reference was checked against the source text: the sunnah.com pages (fetched by the *Data* workflow's `verify` job,
  which prints each cited page), the hadith collections of
  [fawazahmed0/hadith-api](https://github.com/fawazahmed0/hadith-api), and al-Albānī's gradings
  on dorar.net. Nothing is cited that couldn't be checked; e.g. the Āyat al-Kursī-after-prayer
  entry names an-Nasāʾī's *as-Sunan al-Kubrā* without a number for that reason. `:core` tests
  validate every range against the sūra āya counts and require a source per entry; unverified
  entries (`verified: false`) are never shown.
- **Data refresh:** `tools/fetch-data.sh`, run by `.github/workflows/data.yml`, downloads the
  Tanzil files (checksums in `tools/data.lock`).
- **Fonts:** Amiri Quran, Source Serif 4, Source Sans 3 — SIL Open Font License (`licenses/`); the
  two Source families as static subsets renamed inside (`tools/fonts/make.py`).
- **Playback:** AndroidX Media3 (Apache 2.0).
- **Speech recognition:** "Quranic character-level CTC (FastConformer)" by mrmuminov
  (CC BY 4.0), fine-tuned from NVIDIA's `stt_ar_fastconformer_hybrid_large_pcd_v1.0` (CC BY 4.0):
  its int8 ONNX file, unchanged (`.github/workflows/ctcmodel.yml` copies it), run by ONNX Runtime
  1.28.0 (MIT; the last Android build without telemetry: the builds check). whisper.cpp v1.7.6
  (MIT), built from source by CMake; Tarteel AI's `whisper-tiny-ar-quran` (Apache-2.0), converted
  to whisper.cpp's format (8-bit) by `.github/workflows/model.yml`, which also measures it on
  EveryAyah recitations (about 13 % word error, greedy decoding).
