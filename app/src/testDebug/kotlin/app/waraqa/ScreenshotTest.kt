package app.waraqa

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.waraqa.core.progress.Event
import app.waraqa.core.progress.Mode
import app.waraqa.core.srs.Rating
import app.waraqa.ui.AppRoot
import app.waraqa.ui.AppViewModel
import app.waraqa.ui.Tab
import app.waraqa.ui.components.neededAudio
import app.waraqa.ui.theme.WaraqaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders the main screens with Robolectric's native graphics, in French (the website's language)
 * and in both themes (`<screen>.png` night, `<screen>-paper.png` day, in the same state), so
 * layouts and the Qur'an text rendering can be checked without a phone. Run by
 * .github/workflows/screenshots.yml, which turns them into the website's WebPs in docs/screenshots.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w400dp-h880dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val out = File(System.getProperty("waraqa.screenshots") ?: "build/screenshots").apply { mkdirs() }

    /** The theme drawn: black, or paper. */
    private var dark by mutableStateOf(true)

    /** [name] in black, then `[name]-paper` in paper: the same state, lined up pixel for pixel. */
    private fun both(name: String) {
        ui { dark = true }
        shot(name)
        ui { dark = false }
        shot("$name-paper")
        ui { dark = true }
    }

    /**
     * Lets the UI settle (the test clock is advanced by hand: infinite dot animations would
     * otherwise keep Compose busy forever), then draws the window into a bitmap.
     */
    private fun shot(name: String) {
        repeat(4) {
            rule.mainClock.advanceTimeBy(250)
            Thread.sleep(100)
            rule.waitForIdle()
        }
        rule.runOnUiThread {
            val window = rule.activity.window
            val bitmap = Bitmap.createBitmap(window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888)
            // (Copied from the window, drawn as a GPU would: drawn into a software canvas, the
            // glass has no blur. Robolectric's hardware mode, set in app/build.gradle.kts.)
            android.view.PixelCopy.request(window, bitmap, { copied -> check(copied == android.view.PixelCopy.SUCCESS) { "Not copied: $copied" } }, android.os.Handler(android.os.Looper.getMainLooper()))
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            FileOutputStream(File(out, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        // What a reader of the screen is given (text | description): the labels tools/smoke/tour.py looks for.
        val labels = ArrayList<String>()
        // (As Compose gives them to Android: nothing under a node that clears what is in it. That list isn't public.)
        val children = SemanticsNode::class.java.methods.first { it.name.startsWith("getReplacedChildren") }
        @Suppress("UNCHECKED_CAST")
        fun read(node: SemanticsNode) {
            val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            val said = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
            if (text.isNotEmpty() || said.isNotEmpty()) labels += "$text | $said"
            (children.invoke(node) as List<SemanticsNode>).forEach(::read)
        }
        read(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        File(out, "$name.txt").writeText(labels.joinToString("\n"))
    }

    /** If the test stalls, writes every thread's stack to hang.txt next to the screenshots. */
    private fun watchdog(afterMs: Long) = Thread {
        try {
            Thread.sleep(afterMs)
        } catch (_: InterruptedException) {
            return@Thread
        }
        val dump = Thread.getAllStackTraces().entries.joinToString("\n\n") { (t, stack) ->
            "${t.name} (${t.state})\n" + stack.joinToString("\n") { "    at $it" }
        }
        File(out, "hang.txt").writeText(dump)
    }.apply {
        isDaemon = true
        start()
    }

    private fun ui(block: () -> Unit) {
        rule.runOnUiThread(block)
        rule.mainClock.advanceTimeBy(100)
        rule.waitForIdle()
    }

    /** [text] is on the screen (whole, wherever it is said). */
    private fun shown(text: String) = org.junit.Assert.assertTrue(text, rule.onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty())

    @Test
    fun screens() {
        File(out, "hang.txt").delete()
        val watchdog = watchdog(300_000)
        Graph.player.connectable = false
        // (No microphone here: Recite's screen is shown as opened, not listening.)
        app.waraqa.recite.ReciteSession.listensAtOnce = false
        // The speech models "downloaded", so Recite shows its screen rather than the download card.
        listOf(app.waraqa.recite.SpeechModel.DEFAULT, app.waraqa.recite.SpeechModel.CTC).forEach { model ->
            File(rule.activity.noBackupFilesDir, "${model.dir}/${model.file}").apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(1))
            }
        }
        val vm = AppViewModel()
        rule.mainClock.autoAdvance = false
        rule.setContent { WaraqaTheme(dark = dark) { AppRoot(vm) } }
        val deadline = System.currentTimeMillis() + 60_000
        while (!(Graph.content.content.value != null && Graph.progress.loaded.value)) {
            check(System.currentTimeMillis() < deadline) { "Content didn't load" }
            rule.mainClock.advanceTimeBy(100)
            Thread.sleep(50)
            rule.waitForIdle()
        }
        val content = Graph.content.content.value!!

        // The first start asks whether diagnostics may be sent; nothing is until then, and "no" is kept.
        org.junit.Assert.assertFalse(Graph.settings.current.run { diagnosticsAsked || sendDiagnostics })
        both("question")
        rule.onNode(androidx.compose.ui.test.hasText("Non, ne rien envoyer")).performClick()
        ui {}
        org.junit.Assert.assertTrue(Graph.settings.current.run { diagnosticsAsked && !sendDiagnostics })
        repeat(4) { ui {} }

        // A little history so progress rings, strength marks and stats have something to show.
        ui {
            val now = System.currentTimeMillis()
            val day = 86_400_000L
            for (d in 12 downTo 1) Graph.progress.record(Event.Listen(now - d * day, "2:255", (5 + d) * 60_000L, 3))
            for (k in listOf("2:255", "112:1", "112:2")) {
                Graph.progress.record(Event.Rate(now - 3 * day, k, Rating.GOOD, Mode.LEARN, 20_000))
                Graph.progress.record(Event.Rate(now - 3 * day + 700_000, k, Rating.GOOD, Mode.LEARN, 15_000))
            }
            Graph.progress.record(Event.Rate(now - day, "112:3", Rating.HARD, Mode.LEARN, 30_000))
        }
        // The review reminder on, so its setting shows.
        ui { Graph.settings.update { it.copy(remindReviews = true) } }
        // The passages shown already on the phone (there is no network here: "waiting for network").
        ui {
            val s = Graph.settings.current
            for (id in listOf("kursi", "tawba-end", "ikhlas")) {
                for (ref in neededAudio(content.fadila(id)!!, s)) {
                    val file = Graph.audio.file(s.reciterInfo, ref).apply { parentFile?.mkdirs(); writeBytes(ByteArray(1)) }
                    Graph.audio.added(s.reciterInfo, ref, file)
                }
            }
        }

        // Each screen in both themes, one after the other, so the pair shows the same state.
        ui { vm.selectTab(Tab.HOME) }
        both("home")
        ui { vm.selectTab(Tab.FADAIL) }
        both("fadail")
        ui { vm.openFadila("kursi") }
        both("kursi")
        // The reading view: āya text, āya-end markers, translation.
        rule.onNodeWithTag("reading").performScrollToIndex(1)
        both("kursi-text")
        // Listening: the word being recited lit (as if 2:255 were playing at its seventh word),
        // and the bar holding the passage, paused (the app listening: its button is Play).
        ui {
            Graph.listening.value = true
            val kursi = content.fadila("kursi")!!
            val ayat = kursi.ayat
            app.waraqa.ui.components.PlayingWord.preview.value = app.waraqa.core.quran.AyahRef(2, 255) to 6
            Graph.playingPreview.value = app.waraqa.playback.NowPlaying(
                app.waraqa.playback.PlaySession("kursi", "Āyat al-Kursī", ayat, 0, ayat.lastIndex),
                app.waraqa.core.playback.PlanSpec(ayat, repeatEach = 3),
                Graph.settings.current.reciterInfo,
                app.waraqa.core.playback.PlanItem.Ayah(app.waraqa.core.playback.Cursor(rep = 2), ayat[0], 3),
                null,
            )
        }
        both("listen")
        val play = rule.activity.getString(R.string.player_listen)
        val recite = rule.activity.getString(R.string.recite)
        rule.onNodeWithTag("dock-button").assertContentDescriptionEquals(play)
        // The same bar on a tab (what is listened to, a tap opens it), under another text, and back
        // on the passage: paused, it stays Play everywhere (2.10.2 gave the microphone back on a text).
        ui { vm.fadila = null }
        both("fadail-listening")
        rule.onNodeWithTag("dock-button").assertContentDescriptionEquals(play)
        ui { vm.openSura(36) }
        rule.onNodeWithTag("dock-button").assertContentDescriptionEquals(play)
        rule.onNodeWithTag("player-open").assert(androidx.compose.ui.test.hasText("Āyat al-Kursī", substring = true))
        ui { vm.openFadila("kursi") }
        rule.onNodeWithTag("dock-button").assertContentDescriptionEquals(play)
        // A recitation begun: the app no longer listens, the button recites.
        ui { Graph.listening.value = false }
        rule.onNodeWithTag("dock-button").assertContentDescriptionEquals(recite)
        ui {
            app.waraqa.ui.components.PlayingWord.preview.value = null
            Graph.playingPreview.value = null
        }
        rule.onNodeWithTag("reading").performScrollToIndex(0)
        ui { vm.openFadila("tawba-end") }
        both("tawba-end")
        // The Qur'an section: the sūras, and one open.
        ui {
            vm.fadila = null
            vm.selectTab(Tab.QURAN)
        }
        both("quran")
        // By juzʾ; then a search of the text (words typed plainly, found in the muṣḥaf's spelling).
        rule.onNodeWithText(rule.activity.getString(R.string.quran_view_juz)).performSemanticsAction(SemanticsActions.OnClick)
        both("quran-juz")
        rule.onNodeWithText(rule.activity.getString(R.string.quran_view_suras)).performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("search").performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("الحي القيوم")) }
        both("quran-search")
        rule.onNodeWithTag("search").performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("")) }
        // A sūra to read; then opened where a juzʾ begins, an āya kept as a favourite.
        ui { vm.openSura(18) }
        both("sura")
        // The way anywhere else, from the bar over the text: the search and the lists.
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.reader_go)).performSemanticsAction(SemanticsActions.OnClick)
        both("go")
        ui { rule.activity.onBackPressedDispatcher.onBackPressed() }
        // The colours of tajwīd: one āya's rules (from the āya's sheet), and from there their legend, where they are chosen.
        rule.onNodeWithText(content.text(app.waraqa.core.quran.AyahRef(18, 2)), substring = true).performSemanticsAction(SemanticsActions.OnClick)
        both("sura-aya")
        rule.onNodeWithText(rule.activity.getString(R.string.tajweed_of_aya)).performSemanticsAction(SemanticsActions.OnClick)
        both("tajweed-aya")
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.tajweed_open)).performSemanticsAction(SemanticsActions.OnClick)
        both("tajweed")
        ui { rule.activity.onBackPressedDispatcher.onBackPressed() }
        // The full player, behind the one bar the app listens from; then a passage's, with its repeats.
        rule.onNodeWithTag("player-open").performSemanticsAction(SemanticsActions.OnClick)
        both("player")
        ui { rule.activity.onBackPressedDispatcher.onBackPressed() }
        ui { vm.openFadila("kursi") }
        rule.onNodeWithTag("player-open").performSemanticsAction(SemanticsActions.OnClick)
        both("player-passage")
        ui { rule.activity.onBackPressedDispatcher.onBackPressed() }
        ui { vm.openSura(18) }
        ui {
            if (app.waraqa.core.quran.AyahRef(18, 76) !in Graph.favorites) Graph.favorites.toggle(app.waraqa.core.quran.AyahRef(18, 76))
            vm.openSura(18, 75)
        }
        both("sura-part")
        // The text never leaves the place it is read at for the āya recited elsewhere (it did: a search
        // result opened while the sūra played was left at once); it follows the recitation it shows.
        fun recited(aya: Int) = ui {
            val ayat = app.waraqa.core.playback.QuranListening.ayat(18, 110)
            Graph.playingPreview.value = app.waraqa.playback.NowPlaying(
                app.waraqa.playback.PlaySession(app.waraqa.core.playback.QuranListening.id(18), "Al-Kahf", ayat, 0, ayat.lastIndex),
                app.waraqa.core.playback.PlanSpec(ayat, repeatEach = 1),
                Graph.settings.current.reciterInfo,
                app.waraqa.core.playback.PlanItem.Ayah(app.waraqa.core.playback.Cursor(), ayat[aya - 1], 1),
                null,
            )
        }
        fun at(aya: Int) {
            rule.mainClock.advanceTimeBy(2_000)
            shown("Al-Kahf $aya")
        }
        recited(10)
        at(75)
        recited(11)
        at(75)
        ui { vm.openSura(18, 40) }
        at(40)
        recited(12)
        at(40)
        // Recited where it is read, it is followed: on to an āya further down, the text goes there.
        recited(40)
        at(40)
        recited(48)
        at(48)
        ui { Graph.playingPreview.value = null }
        // How the text is shown, chosen from its bar: an āya at a time, the muṣḥaf's pages, the text running on; its size, its colours.
        rule.onNodeWithTag("layout").performSemanticsAction(SemanticsActions.OnClick)
        both("sura-layout")
        rule.onNodeWithText(rule.activity.getString(R.string.layout_pages)).performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(1_000)
        // Back closes the sheet, not the text it has just laid out anew.
        ui { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.mainClock.advanceTimeBy(1_000)
        org.junit.Assert.assertEquals("sura:18", vm.fadila)
        rule.onNodeWithText(rule.activity.getString(R.string.layout_pages)).assertDoesNotExist()
        // The pages, each whole on the screen: Āyat al-Kursī's (the āya asked for lit); the last, three sūras on it.
        ui { vm.openSura(2, 255) }
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Juzʾ 3 · Ḥizb 5 · page 42", substring = true).assertExists()
        both("sura-pages")
        // The first page, set apart: al-Fātiḥa's lines in the middle, as they are.
        ui { vm.openSura(1) }
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Juzʾ 1 · Ḥizb 1 · page 1", substring = true).assertExists()
        both("sura-pages-start")
        ui { vm.openSura(112) }
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("page 604", substring = true).assertExists()
        both("sura-pages-end")
        // Turning back a page (the next is to the left, as in a muṣḥaf): page 603 has no al-Ikhlāṣ, so the sūra open is its first.
        rule.onNodeWithTag("pages").performTouchInput { swipeLeft() }
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
        rule.onNodeWithText("page 603", substring = true).assertExists()
        org.junit.Assert.assertEquals("sura:109", vm.fadila)
        // The text running on, at the size chosen, its pages marked by a fine line; opened at an āya, it is at the top.
        ui { Graph.settings.update { it.copy(quranLayout = app.waraqa.data.QuranLayout.FLOW) } }
        ui { vm.openSura(2, 5) }
        rule.mainClock.advanceTimeBy(1_000)
        shown("Al-Baqara 5")
        both("sura-flow")
        ui { vm.openSura(18, 40) }
        at(40)
        ui { Graph.settings.update { it.copy(quranLayout = app.waraqa.data.QuranLayout.AYAT) } }
        ui {
            vm.fadila = null
            vm.selectTab(Tab.STATS)
        }
        both("stats")
        // The settings, a page for each thing.
        for ((page, name) in listOf(
            app.waraqa.ui.SettingsPage.ROOT to "settings", app.waraqa.ui.SettingsPage.GOAL to "settings-goal", app.waraqa.ui.SettingsPage.RECITE to "settings-recite",
            app.waraqa.ui.SettingsPage.AUDIO to "settings-audio", app.waraqa.ui.SettingsPage.APP to "settings-app",
        )) {
            ui { vm.openSettings(page) }
            both(name)
            ui { vm.closeSettings() }
        }
        ui { vm.learn(content.fadila("ikhlas")!!) }
        both("learn")
        // A step later on: only the first word, the rest behind the glass.
        ui { Graph.sessions.update { it.copy(learn = it.learn!!.copy(step = app.waraqa.core.progress.LearnStep.FIRST_WORDS)) } }
        both("learn-first-word")
        ui { vm.review() }
        both("review")
        rule.onNodeWithText(rule.activity.getString(R.string.reveal)).performSemanticsAction(SemanticsActions.OnClick)
        both("review-revealed")
        // Recite mode after three recognised chunks, the last one skipping "wa-lam". Reciting
        // freely nothing is marked: the recitation waits at the word left out.
        fun reciteIkhlas() = ui {
            vm.recite(content.fadila("ikhlas")!!)
            Graph.recite.value!!.run {
                onHeard("قل هو الله أحد")
                onHeard("الله الصمد")
                onHeard("لم يلد يولد")
            }
        }
        fun marked() = Graph.recite.value!!.ui.value.status.flatten().count { it == app.waraqa.core.recite.WordStatus.WRONG || it == app.waraqa.core.recite.WordStatus.MISSED }
        reciteIkhlas()
        both("recite")
        Graph.recite.value!!.ui.value.let { r ->
            org.junit.Assert.assertEquals(0, marked())
            org.junit.Assert.assertTrue(r.waiting)
            // (112:3's third word, وَلَمْ.)
            org.junit.Assert.assertEquals(2 to 2, r.next)
        }
        // As the recogniser gives it: each utterance read again and again as it grows, then whole.
        // Followed, it is not "lost" (2.9.0 said so after two utterances: it counted the words
        // the whole reading added to the partial ones, none); two phrases of something else are.
        ui {
            Graph.closeRecite()
            vm.flow = null
        }
        ui {
            vm.recite(content.fadila("ikhlas")!!)
            Graph.recite.value!!.run {
                heardAs("قل", "قل هو الله", "قل هو الله أحد")
                heardAs("الله", "الله الصمد", "الله الصمد")
                heardAs("لم يلد", "لم يلد ولم يولد", "لم يلد ولم يولد")
            }
        }
        Graph.recite.value!!.ui.value.let { r ->
            org.junit.Assert.assertFalse(r.lost)
            org.junit.Assert.assertFalse(r.waiting)
            org.junit.Assert.assertEquals(3 to 0, r.next)
        }
        ui { Graph.recite.value!!.run { heardAs("إنا أعطيناك الكوثر"); heardAs("فصل لربك وانحر") } }
        org.junit.Assert.assertTrue(Graph.recite.value!!.ui.value.lost)
        ui { Graph.recite.value!!.heardAs("ولم يكن", "ولم يكن له كفوا أحد") }
        org.junit.Assert.assertFalse(Graph.recite.value!!.ui.value.lost)
        ui {
            Graph.closeRecite()
            vm.flow = null
        }
        // An āya already recited said again, then on from where the recitation had got to: it
        // goes back, and is taken up again there without saying what lies between (the owner,
        // 13 Nov: stuck at the āya said again).
        ui {
            vm.recite(content.fadila("ikhlas")!!)
            Graph.recite.value!!.run {
                heardAs("قل", "قل هو الله", "قل هو الله أحد")
                heardAs("الله", "الله الصمد", "الله الصمد")
                heardAs("لم يلد", "لم يلد ولم يولد", "لم يلد ولم يولد")
                heardAs("قل", "قل هو الله", "قل هو الله أحد")
            }
        }
        org.junit.Assert.assertEquals(1 to 0, Graph.recite.value!!.ui.value.next)
        ui { Graph.recite.value!!.heardAs("ولم", "ولم يكن له", "ولم يكن له كفوا") }
        Graph.recite.value!!.ui.value.let { r ->
            org.junit.Assert.assertEquals(3 to 4, r.next)
            org.junit.Assert.assertFalse(r.lost)
            org.junit.Assert.assertEquals(14, r.status.flatten().count { it == app.waraqa.core.recite.WordStatus.OK })
        }
        ui {
            Graph.closeRecite()
            vm.flow = null
        }
        reciteIkhlas()
        // Listening: the button alive with the voice, and the notice in its line (nothing covers the text).
        ui { Graph.recite.value!!.previewListening(level = 0.75f, waiting = true) }
        both("recite-listening")
        rule.onNodeWithTag("recite-notice").assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.recite_wait)).assertExists()
        ui { Graph.recite.value!!.previewListening(level = 0.2f, muffled = true) }
        both("recite-muffled")
        rule.onNodeWithText(rule.activity.getString(R.string.recite_muffled)).assertExists()
        // Strict: the word left out is marked, and the recitation waits at it all the same.
        ui {
            Graph.closeRecite()
            vm.flow = null
            Graph.settings.update { it.copy(reciteLevel = app.waraqa.recite.ReciteLevel.STRICT) }
        }
        reciteIkhlas()
        both("recite-strict")
        org.junit.Assert.assertEquals(1, marked())
        org.junit.Assert.assertEquals(2 to 2, Graph.recite.value!!.ui.value.next)
        // Said right, the recitation goes on, and the word stays marked.
        ui { Graph.recite.value!!.onHeard("ولم يولد") }
        org.junit.Assert.assertEquals(1, marked())
        org.junit.Assert.assertEquals(3 to 0, Graph.recite.value!!.ui.value.next)
        // The level's choice, from the screen's own button.
        rule.onNodeWithTag("recite-level").performSemanticsAction(SemanticsActions.OnClick)
        both("recite-level")
        ui { rule.activity.onBackPressedDispatcher.onBackPressed() }
        // The same with the check of the long vowels on: a madd not held, underlined in its rule's colour.
        ui {
            Graph.closeRecite()
            vm.flow = null
        }
        ui {
            Graph.settings.update { it.copy(reciteLevel = app.waraqa.recite.ReciteLevel.TAJWEED) }
            Graph.openRecite("sura:1", listOf(app.waraqa.core.quran.AyahRef(1, 6), app.waraqa.core.quran.AyahRef(1, 7), app.waraqa.core.quran.AyahRef(2, 2)))
            vm.flow = app.waraqa.ui.PracticeFlow.Recite("sura:1")
            Graph.recite.value!!.run {
                onHeard(content.text(app.waraqa.core.quran.AyahRef(1, 6)))
                onHeard(content.text(app.waraqa.core.quran.AyahRef(1, 7)))
                previewTajweed(listOf(app.waraqa.core.tajweed.TajweedCheck.Finding(0, 11, app.waraqa.core.tajweed.Rule.MADD_LAZIM, app.waraqa.core.tajweed.TajweedCheck.Fault.TOO_SHORT, 0.5f, 0.3f)), timed = 1, unclear = mapOf(1 to 3))
            }
        }
        both("recite-tajweed")
        // How it went: the words right, and what to work on.
        ui { Graph.recite.value!!.onHeard(content.text(app.waraqa.core.quran.AyahRef(2, 2))) }
        org.junit.Assert.assertTrue(Graph.recite.value!!.ui.value.done)
        both("recite-done")
        ui { Graph.settings.update { it.copy(reciteLevel = app.waraqa.recite.ReciteLevel.FREE) } }
        ui {
            Graph.closeRecite()
            vm.flow = null
        }
        // The bar's one button, held: the choice between listening and reciting, floating above it.
        ui { vm.selectTab(Tab.QURAN) }
        rule.onNodeWithTag("dock-button").performSemanticsAction(SemanticsActions.OnLongClick)
        both("dock-menu")
        org.junit.Assert.assertTrue(Graph.settings.current.barMenuSeen)
        ui { rule.activity.onBackPressedDispatcher.onBackPressed() }
        ui { vm.reciteAnywhere() }
        both("recite-anywhere")
        // A phrase six sūras say: the places are listed, and nothing is followed yet.
        ui { Graph.recite.value!!.onHeard("ومما رزقناهم ينفقون") }
        org.junit.Assert.assertTrue(Graph.recite.value!!.ui.value.locating)
        org.junit.Assert.assertTrue(Graph.recite.value!!.ui.value.candidates.size > 1)
        both("recite-places")
        // What is said next tells them apart: al-Anfāl, followed from the phrase's first word (8:3's last three).
        ui { Graph.recite.value!!.onHeard("أولئك هم المؤمنون حقا لهم درجات عند ربهم") }
        Graph.recite.value!!.ui.value.let { u ->
            org.junit.Assert.assertEquals("sura:8", u.id)
            org.junit.Assert.assertFalse(u.locating)
            org.junit.Assert.assertEquals(app.waraqa.core.quran.AyahRef(8, 4), u.targets[u.next!!.first].ref)
            // (8:3: its last three words said, those before them neither said nor missed.)
            org.junit.Assert.assertEquals(app.waraqa.core.recite.WordStatus.PENDING, u.status[2].first())
            org.junit.Assert.assertEquals(app.waraqa.core.recite.WordStatus.OK, u.status[2].last())
        }
        both("recite-found")
        // Closed, the sūra found is open at the āya reached: reciting is also how a passage is found.
        ui { vm.closeRecite() }
        rule.mainClock.advanceTimeBy(1_500)
        shown("Al-Anfāl 4")
        ui { vm.fadila = null }
        // From a sūra's page (its bar's microphone): the page stays shown where it was read while the place is looked for.
        ui { vm.reciteAnywhere(near = app.waraqa.core.quran.AyahRef(18, 10), show = true) }
        Graph.recite.value!!.ui.value.let { u ->
            org.junit.Assert.assertTrue(u.locating)
            org.junit.Assert.assertEquals("sura:18", u.id)
            org.junit.Assert.assertEquals(9, u.view)
        }
        both("recite-page")
        // Recited from another āya of it: followed there. Closed before anything is found, nothing opens.
        ui { Graph.recite.value!!.onHeard(content.text(app.waraqa.core.quran.AyahRef(18, 13))) }
        Graph.recite.value!!.ui.value.let { u ->
            org.junit.Assert.assertFalse(u.locating)
            org.junit.Assert.assertEquals(app.waraqa.core.quran.AyahRef(18, 14), u.targets[u.next!!.first].ref)
        }
        ui {
            Graph.closeRecite()
            vm.flow = null
        }
        // Begun with the isti'ādha and the basmala, as the recogniser wrote the owner's (13 Nov):
        // they are no place (2.9.0 went to an-Naḥl 98 on them); al-Baqara after them is.
        ui { vm.reciteAnywhere() }
        ui { Graph.recite.value!!.heardAs("أَعَوذُ بِٱللَِّ", "أَعَوذُ بِٱللَِّ مِنَ ٱلشَّيْطَـٰنِ ٱلرَّجِيمِ") }
        org.junit.Assert.assertTrue(Graph.recite.value!!.ui.value.locating)
        ui { Graph.recite.value!!.heardAs("بِسْنللَهٱلرَّحيممِِ ذَٰلِكَ ٱلْكِتَـٰبُ لَا رَيْبَ فِيهِ هُدًى لِّلْمُتَّقِينَ") }
        Graph.recite.value!!.ui.value.let { u ->
            org.junit.Assert.assertEquals("sura:2", u.id)
            org.junit.Assert.assertEquals(app.waraqa.core.quran.AyahRef(2, 3), u.targets[u.next!!.first].ref)
        }
        // A place found is a guess until the reciter goes on from it: another passage said
        // instead takes its place by itself.
        ui { Graph.recite.value!!.heardAs(content.text(app.waraqa.core.quran.AyahRef(18, 13))) }
        Graph.recite.value!!.ui.value.let { u ->
            org.junit.Assert.assertEquals("sura:18", u.id)
            org.junit.Assert.assertEquals(app.waraqa.core.quran.AyahRef(18, 14), u.targets[u.next!!.first].ref)
            org.junit.Assert.assertNull(u.elsewhere)
        }
        // Gone on from: it is theirs. Another passage is then only offered, the recitation stays.
        ui { Graph.recite.value!!.heardAs(content.text(app.waraqa.core.quran.AyahRef(18, 14))) }
        ui { Graph.recite.value!!.heardAs(content.text(app.waraqa.core.quran.AyahRef(36, 12))) }
        Graph.recite.value!!.ui.value.let { u ->
            org.junit.Assert.assertEquals("sura:18", u.id)
            org.junit.Assert.assertEquals(app.waraqa.core.quran.AyahRef(18, 15), u.targets[u.next!!.first].ref)
            org.junit.Assert.assertEquals(app.waraqa.core.quran.AyahRef(36, 12), u.elsewhere)
        }
        ui {
            Graph.closeRecite()
            vm.flow = null
        }
        // "Recite from here" on an āya: no looking, the sūra from that āya.
        ui { vm.reciteAnywhere(start = app.waraqa.core.quran.AyahRef(36, 2)) }
        Graph.recite.value!!.ui.value.let { u ->
            org.junit.Assert.assertEquals("sura:36", u.id)
            org.junit.Assert.assertEquals(app.waraqa.core.quran.AyahRef(36, 2), u.targets[u.next!!.first].ref)
        }
        ui {
            Graph.closeRecite()
            vm.flow = null
        }
        // Which passages show: the list with its switches, al-Kahf switched off.
        ui {
            Graph.hideFadila("kahf", hide = true)
            vm.openSettings(app.waraqa.ui.SettingsPage.PASSAGES)
        }
        both("passages")
        ui {
            Graph.hideFadila("kahf", hide = false)
            vm.closeSettings()
        }
        // The better model not there yet: offered, the one on the phone reads meanwhile.
        ui { Graph.speechCtc.delete() }
        reciteIkhlas()
        both("recite-model")
        watchdog.interrupt()
    }
}
