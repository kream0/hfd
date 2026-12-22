package app.waraqa.ui.screens

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.playback.QuranListening
import app.waraqa.core.playback.Reciters
import app.waraqa.core.progress.LearnOrder
import app.waraqa.data.AppLanguage
import app.waraqa.data.AppLocale
import app.waraqa.data.AppSettings
import app.waraqa.data.Backup
import app.waraqa.data.Content
import app.waraqa.data.ThemeMode
import app.waraqa.data.TranslationChoice
import app.waraqa.diag.Diag
import app.waraqa.playback.Sample
import app.waraqa.recite.ReciteEngine
import app.waraqa.recite.ReciteLevel
import app.waraqa.recite.SpeechModel
import app.waraqa.recite.TilawaModel
import app.waraqa.recite.Whisper
import app.waraqa.ui.SettingsPage
import app.waraqa.ui.components.ChoiceRow
import app.waraqa.ui.components.FillStar
import app.waraqa.ui.components.Group
import app.waraqa.ui.components.Ic
import app.waraqa.ui.components.Light
import app.waraqa.ui.components.LitScreen
import app.waraqa.ui.components.LocalSheets
import app.waraqa.ui.components.Make
import app.waraqa.ui.components.PillButton
import app.waraqa.ui.components.RoundBtn
import app.waraqa.ui.components.ScreenBack
import app.waraqa.ui.components.Segmented
import app.waraqa.ui.components.SettingBlock
import app.waraqa.ui.components.SettingLine
import app.waraqa.ui.components.SettingLink
import app.waraqa.ui.components.SheetSpec
import app.waraqa.ui.components.Stepper
import app.waraqa.ui.components.Toggle
import app.waraqa.ui.components.TopLine
import app.waraqa.ui.components.levelBody
import app.waraqa.ui.components.levelName
import app.waraqa.ui.components.paneItem
import app.waraqa.ui.components.screenLocale
import app.waraqa.ui.components.scrolledPx
import app.waraqa.ui.components.softEdges
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import app.waraqa.update.UpdateState
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The settings: a first page that says what is set, and a short page for each thing. */
@Composable
fun SettingsScreen(page: SettingsPage, onOpen: (SettingsPage) -> Unit, onBack: () -> Unit) {
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val content by Graph.content.content.collectAsStateWithLifecycle()
    ScreenBack(onBack = onBack)
    // (A page's own place in its list: the next page begins at its top.)
    key(page) {
        val list = rememberLazyListState()
        val c = content
        LitScreen(Light.TITLE, scrolled = { list.scrolledPx() }) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                TopLine(
                    Ic.Back, stringResource(R.string.detail_back), onBack, stringResource(page.title), large = true,
                    subtitle = if (page == SettingsPage.PASSAGES && c != null) { { Text(stringResource(R.string.fadail_edit_count, c.fadail.size, c.allFadail.size), style = Type.label, color = P.textDim) } } else null,
                    trailing = {
                        if (page == SettingsPage.PASSAGES && c != null && c.hidden.isNotEmpty()) {
                            PillButton(stringResource(R.string.fadail_edit_all), { c.hidden.forEach { Graph.hideFadila(it, hide = false) } }, make = Make.Glass, height = 48.dp)
                        }
                    },
                )
                val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(
                    Modifier.fillMaxSize().softEdges(top = 12.dp).testTag("settings"), state = list,
                    contentPadding = PaddingValues(top = 12.dp, bottom = foot + 28.dp),
                ) {
                    when (page) {
                        SettingsPage.ROOT -> item { Root(settings, c, onOpen) }
                        SettingsPage.GOAL -> item { GoalPage(settings) }
                        SettingsPage.PASSAGES -> if (c != null) passagesShown(c)
                        SettingsPage.RECITE -> item { RecitePage(settings) }
                        SettingsPage.AUDIO -> audioPage(settings)
                        SettingsPage.APP -> item { AppPage(settings) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Root(settings: AppSettings, content: Content?, onOpen: (SettingsPage) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Group(stringResource(R.string.settings_group_learn)) {
            SettingLink(Ic.Goal, stringResource(R.string.settings_goal_row), stringResource(R.string.settings_goal_value, settings.dailyGoalMin, settings.learnRepeats)) { onOpen(SettingsPage.GOAL) }
            SettingLink(
                Ic.Bell, stringResource(R.string.settings_reminders),
                if (settings.remindReviews) stringResource(R.string.settings_reminders_on, hhmm(settings.reviewsAt)) else stringResource(R.string.settings_reminders_off),
            ) { onOpen(SettingsPage.GOAL) }
            SettingLink(Ic.Star, stringResource(R.string.fadail_edit_title), content?.let { stringResource(R.string.settings_count, it.fadail.size, it.allFadail.size) }.orEmpty()) { onOpen(SettingsPage.PASSAGES) }
        }
        Group(stringResource(R.string.settings_group_recite)) {
            SettingLink(Ic.Mic, stringResource(R.string.settings_recite_page), stringResource(R.string.settings_recite_value, stringResource(levelName(settings.reciteLevel)), stringResource(engineName(settings.reciteEngine)))) { onOpen(SettingsPage.RECITE) }
            val (_, bytes) = audioOnPhone()
            SettingLink(Ic.Sound, stringResource(R.string.settings_audio_page), if (bytes > 0) stringResource(R.string.settings_audio_value, settings.reciterInfo.short, size(bytes)) else settings.reciterInfo.short) { onOpen(SettingsPage.AUDIO) }
        }
        Group(stringResource(R.string.settings_app_page)) {
            SettingLink(Ic.Moon, stringResource(R.string.settings_look), stringResource(themeName(settings.theme)) + ", " + languageName(settings.language)) { onOpen(SettingsPage.APP) }
            SettingLink(Ic.Save, stringResource(R.string.settings_backup), stringResource(R.string.settings_backup_value)) { onOpen(SettingsPage.APP) }
            SettingLink(Ic.Download, stringResource(R.string.settings_updates), updateStatus()) { onOpen(SettingsPage.APP) }
        }
    }
}

@Composable
private fun GoalPage(settings: AppSettings) = Pages {
    Group {
        SettingBlock(stringResource(R.string.settings_goal), stringResource(R.string.settings_goal_body)) {
            val options = AppSettings.GOALS
            val at = options.indexOf(settings.dailyGoalMin).coerceAtLeast(0)
            fun set(i: Int) = Graph.settings.update { it.copy(dailyGoalMin = options[i.coerceIn(options.indices)]) }
            Stepper(
                stringResource(R.string.sleep_minutes, options[at]), at > 0, at < options.lastIndex,
                stringResource(R.string.less), stringResource(R.string.more), { set(at - 1) }, { set(at + 1) },
            )
        }
    }
    Group { RemindersSection(settings) }
    Group {
        SettingBlock(stringResource(R.string.learn_order), stringResource(R.string.learn_order_body)) {
            Segmented(LearnOrder.entries.map { stringResource(it.shortLabel) }, settings.learnOrder.ordinal, { i -> Graph.settings.update { it.copy(learnOrder = LearnOrder.entries[i]) } })
        }
    }
    Group {
        SettingBlock(stringResource(R.string.settings_learn_repeats), stringResource(R.string.settings_learn_repeats_body)) {
            val options = AppSettings.LEARN_REPEATS
            Segmented(options.map { "× $it" }, options.indexOf(settings.learnRepeats).coerceAtLeast(0), { i -> Graph.settings.update { it.copy(learnRepeats = options[i]) } })
        }
    }
}

@Composable
private fun RecitePage(settings: AppSettings) = Pages {
    val tilawa = settings.reciteEngine == ReciteEngine.TILAWA
    Group {
        SettingBlock(stringResource(R.string.recite_level), stringResource(if (tilawa) R.string.recite_level_tilawa else levelBody(settings.reciteLevel))) {
            Segmented(ReciteLevel.entries.map { stringResource(levelName(it)) }, settings.reciteLevel.ordinal, { i -> Graph.settings.update { it.copy(reciteLevel = ReciteLevel.entries[i]) } })
        }
    }
    Group {
        Text(stringResource(R.string.settings_recite_engine), style = Type.title, color = P.text, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 13.dp, bottom = 8.dp))
        Column(Modifier.padding(start = 6.dp, end = 6.dp, bottom = 4.dp)) {
            listOf(
                Triple(ReciteEngine.BEST, R.string.recite_engine_best_body, (SpeechModel.CTC.bytes / 1_000_000).toInt()),
                Triple(ReciteEngine.TILAWA, R.string.recite_engine_tilawa_body, TilawaModel.MB),
                Triple(ReciteEngine.WHISPER, R.string.recite_engine_whisper_body, (SpeechModel.DEFAULT.bytes / 1_000_000).toInt()),
            ).filter { (engine) -> engine != ReciteEngine.WHISPER || Whisper.runs }.forEach { (engine, what, mb) ->
                ChoiceRow(
                    stringResource(engineName(engine)), stringResource(what), on = engine == settings.reciteEngine,
                    onClick = { Graph.settings.update { it.copy(reciteEngine = engine) } }, note = stringResource(R.string.megabytes, mb),
                )
            }
        }
    }
    Group {
        SettingLine(stringResource(R.string.settings_diagnostics), stringResource(R.string.settings_diagnostics_body, Diag.session)) {
            Toggle(settings.sendDiagnostics, { on -> Graph.settings.update { it.copy(sendDiagnostics = on, diagnosticsAsked = true) } })
        }
        if (settings.sendDiagnostics) {
            SettingLine(stringResource(R.string.settings_recordings), stringResource(R.string.settings_recordings_body)) {
                Toggle(settings.sendRecordings, { on -> Graph.settings.update { it.copy(sendRecordings = on) } })
            }
        }
    }
}

/** The reciters, for the passages or for the Qur'an section, each heard at a tap; what is on the phone. */
private fun LazyListScope.audioPage(settings: AppSettings) {
    item(key = "reciters") { Reciting(settings) }
    item(key = "rest") {
        Pages {
            Group {
                SettingLine(stringResource(R.string.basmala_setting), stringResource(R.string.basmala_setting_body)) {
                    Toggle(settings.basmala, { on -> Graph.settings.update { it.copy(basmala = on) } })
                }
            }
            Group {
                val scope = rememberCoroutineScope()
                val (files, bytes) = audioOnPhone()
                SettingLine(stringResource(R.string.settings_audio), stringResource(R.string.settings_audio_body, files, size(bytes))) {
                    PillButton(stringResource(R.string.settings_audio_delete), {
                        scope.launch {
                            withContext(Dispatchers.IO) { Graph.audio.deleteAll() }
                            Graph.toast(R.string.settings_audio_deleted)
                        }
                    }, enabled = files > 0, height = 44.dp)
                }
            }
        }
    }
}

@Composable
private fun Reciting(settings: AppSettings) {
    val context = LocalContext.current
    var quran by rememberSaveable { mutableIntStateOf(0) }
    val heard by Sample.of.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { Sample.stop() } }
    val content by Graph.content.content.collectAsStateWithLifecycle()
    // How many sūras a whole-sūra recitation is cut into āyāt for: said only while some are missing.
    val cut = remember(content) {
        val sizes = content?.suras?.map { it.ayas }.orEmpty()
        Reciters.ALL.filter { it.timings != null }.associateWith { r ->
            val t = Graph.timings.of(r)
            sizes.indices.count { i -> QuranListening.has(r, t, QuranListening.ayat(i + 1, sizes[i])) }
        }.filterValues { it < sizes.size }
    }
    Column(Modifier.fillMaxWidth()) {
        Segmented(listOf(stringResource(R.string.reciters_passages), stringResource(R.string.reciters_quran)), quran, { quran = it }, Modifier.padding(horizontal = 12.dp), make = Make.Glass)
        Spacer(Modifier.height(12.dp))
        val chosen = if (quran == 1) settings.quranChoice.id else settings.reciter
        Reciters.ALL.forEachIndexed { i, r ->
            val on = r.id == chosen
            Row(
                Modifier
                    .fillMaxWidth()
                    .paneItem(i, Reciters.ALL.size)
                    .clickable(role = Role.RadioButton) { Graph.settings.update { if (quran == 1) it.copy(quranReciter = r.id) else it.copy(reciter = r.id) } }
                    .semantics { selected = on }
                    .heightIn(min = 60.dp)
                    .padding(start = 14.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FillStar(if (on) 1f else 0f, 30.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name, style = Type.title.copy(fontSize = 16.5.sp), color = P.text)
                    val partial = cut[r]?.takeIf { quran == 1 }?.let { ", " + stringResource(R.string.quran_reciter_suras, it, content?.suras?.size ?: 114) }.orEmpty()
                    Text(r.style + partial, style = Type.label, color = P.textDim)
                }
                val here = heard == r.id
                RoundBtn(
                    if (here) Ic.Stop else Ic.Play, if (here) stringResource(R.string.reciter_sample_stop) else stringResource(R.string.reciter_sample, r.name),
                    { Sample.toggle(context, r) }, make = Make.Flat, size = 44.dp, iconSize = 19.dp, tint = if (here) P.accent else P.text,
                )
            }
        }
    }
}

@Composable
private fun AppPage(settings: AppSettings) = Pages {
    val context = LocalContext.current
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    Group {
        SettingBlock(stringResource(R.string.settings_theme), null) {
            Segmented(ThemeMode.entries.map { stringResource(themeName(it)) }, settings.theme.ordinal, { i -> Graph.settings.update { it.copy(theme = ThemeMode.entries[i]) } })
        }
    }
    Group {
        SettingBlock(stringResource(R.string.settings_language), null) {
            val order = listOf(AppLanguage.SYSTEM, AppLanguage.FR, AppLanguage.EN)
            Segmented(order.map { languageName(it) }, order.indexOf(settings.language), { i ->
                val language = order[i]
                Graph.settings.update { it.copy(language = language) }
                AppLocale.apply(context.applicationContext, language)
                // Below Android 13 the activity takes it on being recreated.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) (context as? Activity)?.recreate()
            })
        }
        SettingBlock(stringResource(R.string.settings_translation_language), null) {
            Segmented(
                listOf(stringResource(R.string.translation_auto), stringResource(R.string.translation_fr), stringResource(R.string.translation_en)),
                settings.translation.ordinal, { i -> Graph.settings.update { it.copy(translation = TranslationChoice.entries[i]) } },
            )
        }
    }
    Group {
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) scope.launch {
                runCatching { Backup.export(context, uri) }
                    .onSuccess { Graph.toast(R.string.backup_exported) }
                    .onFailure { Graph.toast(R.string.backup_failed, it.message.orEmpty()) }
            }
        }
        val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                runCatching { Backup.import(context, uri) }
                    .onSuccess { Graph.toast(R.string.backup_imported, it) }
                    .onFailure { Graph.toast(R.string.backup_failed, it.message.orEmpty()) }
            }
        }
        SettingBlock(stringResource(R.string.settings_backup), stringResource(R.string.settings_backup_body)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.settings_export), { exporter.launch(Backup.fileName()) }, Modifier.weight(1f), height = 48.dp)
                PillButton(stringResource(R.string.settings_import), { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, Modifier.weight(1f), height = 48.dp)
            }
        }
    }
    Group {
        val state by Graph.updater.state.collectAsStateWithLifecycle()
        SettingLine(stringResource(R.string.app_name) + " " + Graph.updater.currentVersion, updateStatus()) {
            when (state) {
                is UpdateState.Ready -> PillButton(stringResource(R.string.update_install), { (context as? Activity)?.let { Graph.updater.install(it) } }, make = Make.Lamp, height = 44.dp)
                is UpdateState.Available -> PillButton(stringResource(R.string.update_get), { Graph.updater.startDownload() }, height = 44.dp)
                UpdateState.Checking, is UpdateState.Downloading -> Unit
                else -> PillButton(stringResource(R.string.update_check), { Graph.updater.check(manual = true) }, height = 44.dp)
            }
        }
        SettingLine(stringResource(R.string.update_auto_title), stringResource(R.string.update_auto_body)) {
            Toggle(settings.autoUpdate, { on -> Graph.settings.update { it.copy(autoUpdate = on) } })
        }
    }
    Group {
        SettingLine(stringResource(R.string.settings_sources), null, onClick = { sheets(sourcesSheet(context)) }) {
            Icon(Ic.Forward, contentDescription = null, tint = P.textFaint, modifier = Modifier.size(18.dp))
        }
    }
}

private fun sourcesSheet(context: Context) = SheetSpec(
    title = context.getString(R.string.settings_sources),
    content = {
        val uri = LocalUriHandler.current
        Column {
            Text(stringResource(R.string.settings_sources_body), style = Type.label.copy(lineHeight = 21.sp), color = P.textDim)
            Spacer(Modifier.height(16.dp))
            PillButton(stringResource(R.string.settings_tanzil_link), { runCatching { uri.openUri("https://tanzil.net") } }, Modifier.fillMaxWidth())
        }
    },
)

@Composable
private fun Pages(content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }

/** The āyāt on the phone and their size. */
@Composable
private fun audioOnPhone(): Pair<Int, Long> {
    val files by Graph.audio.files.collectAsStateWithLifecycle()
    var bytes by remember { mutableLongStateOf(0L) }
    LaunchedEffect(files.size) { bytes = withContext(Dispatchers.IO) { Graph.audio.totalBytes() } }
    return files.size to bytes
}

@Composable
private fun size(bytes: Long): String = stringResource(R.string.megabytes, ((bytes + 500_000) / 1_000_000).toInt())

private fun engineName(engine: ReciteEngine): Int = when (engine) {
    ReciteEngine.BEST -> R.string.settings_recite_engine_new
    ReciteEngine.WHISPER -> R.string.settings_recite_engine_whisper
    ReciteEngine.TILAWA -> R.string.settings_recite_engine_tilawa
}

private fun themeName(theme: ThemeMode): Int = when (theme) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.PAPER -> R.string.theme_paper
}

/** Each language in its own name. */
@Composable
private fun languageName(language: AppLanguage): String = when (language) {
    AppLanguage.SYSTEM -> stringResource(R.string.language_system)
    AppLanguage.FR -> "Français"
    AppLanguage.EN -> "English"
}

@Composable
private fun updateStatus(): String {
    val state by Graph.updater.state.collectAsStateWithLifecycle()
    return when (val s = state) {
        UpdateState.Idle, UpdateState.UpToDate -> Graph.updater.lastChecked.let { last ->
            if (last > 0) stringResource(R.string.update_status_up_to_date, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, screenLocale()).format(Date(last)))
            else stringResource(R.string.update_status_never)
        }
        UpdateState.Checking -> stringResource(R.string.update_status_checking)
        is UpdateState.Available -> stringResource(R.string.update_status_available, s.remote.versionName)
        is UpdateState.Downloading -> stringResource(R.string.update_status_downloading, s.remote.versionName, (s.progress * 100).toInt())
        is UpdateState.Ready -> stringResource(R.string.update_status_ready, s.remote.versionName)
        is UpdateState.Failed -> stringResource(R.string.update_status_failed, s.message)
    }
}

private val LearnOrder.shortLabel: Int
    get() = when (this) {
        LearnOrder.SHORTEST -> R.string.order_shortest_short
        LearnOrder.START -> R.string.order_start_short
        LearnOrder.END -> R.string.order_end_short
    }
