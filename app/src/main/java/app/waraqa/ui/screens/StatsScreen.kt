package app.waraqa.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.progress.DayStats
import app.waraqa.core.progress.Stats
import app.waraqa.ui.AppViewModel
import app.waraqa.ui.components.FadilaRow
import app.waraqa.ui.components.Group
import app.waraqa.ui.components.Ic
import app.waraqa.ui.components.Light
import app.waraqa.ui.components.LitScreen
import app.waraqa.ui.components.Loader
import app.waraqa.ui.components.LocalFoot
import app.waraqa.ui.components.RoundBtn
import app.waraqa.ui.components.ScreenHeader
import app.waraqa.ui.components.SectionLabel
import app.waraqa.ui.components.formatInterval
import app.waraqa.ui.components.glass
import app.waraqa.ui.components.screenLocale
import app.waraqa.ui.components.starPath
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import app.waraqa.ui.uiLanguage
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** "42 min", "2 h 18". */
fun formatDuration(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes < 60) "$minutes min" else String.format(Locale.US, "%d h %02d", minutes / 60, minutes % 60)
}

/** How the learning goes: the days in a row over twenty weeks of stars, four figures, then each passage begun. */
@Composable
fun StatsScreen(app: AppViewModel) {
    val content by Graph.content.content.collectAsStateWithLifecycle()
    val progress by Graph.progress.state.collectAsStateWithLifecycle()
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val today = Stats.today(now, Graph.progress.zone)
    val goalMs = settings.dailyGoalMin * 60_000L
    val streak = remember(progress, goalMs, today) { Stats.streak(progress.days, goalMs, today) }
    val scroll = rememberScrollState()
    LitScreen(Light.TITLE, scrolled = { scroll.value }) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding().padding(bottom = LocalFoot.current + 28.dp)) {
            ScreenHeader(stringResource(R.string.tab_stats)) { RoundBtn(Ic.Tune, stringResource(R.string.tab_settings), { app.openSettings() }) }

            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 16.dp).glass(34.dp).padding(start = 10.dp, end = 10.dp, top = 18.dp, bottom = 12.dp)) {
                Row(Modifier.padding(horizontal = 11.dp)) {
                    Text(
                        if (streak.current == 0) stringResource(R.string.home_streak_none) else pluralStringResource(R.plurals.home_streak_days, streak.current, streak.current),
                        style = Type.displaySmall, color = P.text, modifier = Modifier.weight(1f).alignByBaseline(),
                    )
                    if (streak.best > 0) Text(stringResource(R.string.stats_best_value, streak.best), style = Type.label, color = P.textDim, modifier = Modifier.alignByBaseline())
                }
                Year(progress.days, today, goalMs, Modifier.fillMaxWidth().padding(top = 14.dp))
            }

            // Recitations checked by speech recognition (Recite) say how many words were right.
            val words = progress.ayat.values.sumOf { it.recitedWords }
            val right = words - progress.ayat.values.sumOf { it.recitedMistakes }
            val memorised = Stats.memorisedCount(progress, content?.shownAyat)
            val reviews = progress.days.values.sumOf { it.ratings }
            Column(Modifier.padding(start = 24.dp, end = 16.dp, top = 24.dp)) {
                Row {
                    Figure(memorised.toString(), pluralStringResource(R.plurals.stats_memorised, memorised), Modifier.weight(1f))
                    Figure(formatDuration(Stats.totalListenMs(progress)), stringResource(R.string.stats_listening), Modifier.weight(1f))
                }
                Row(Modifier.padding(top = 18.dp)) {
                    Figure(reviews.toString(), pluralStringResource(R.plurals.stats_reviews, reviews), Modifier.weight(1f))
                    if (words > 0) Figure(stringResource(R.string.stats_percent, right * 100 / words), stringResource(R.string.stats_recited), Modifier.weight(1f))
                    else progress.days.values.sumOf { it.listens }.let { n -> Figure(n.toString(), pluralStringResource(R.plurals.stats_listens, n), Modifier.weight(1f)) }
                }
            }

            val c = content
            if (c == null) {
                Loader(Modifier.align(Alignment.CenterHorizontally).padding(40.dp))
                return@Column
            }
            val lang = uiLanguage
            // The passages being learnt (all forty would mostly be empty stars).
            val started = remember(progress, c) { c.fadail.map { it to Stats.fadila(progress, it, Graph.progress.fsrs, now) }.filter { it.second.started > 0 } }
            if (started.isEmpty()) {
                SectionLabel(stringResource(R.string.stats_fadail), Modifier.padding(start = 24.dp, end = 20.dp, top = 24.dp))
                Text(stringResource(R.string.stats_none), style = Type.body, color = P.textDim, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp))
            } else {
                val endOfDay = Stats.endOfDay(now, Graph.progress.zone)
                Group(stringResource(R.string.stats_fadail)) {
                    started.forEach { (f, p) ->
                        val due = p.nextDue?.let { d ->
                            ", " + if (d <= endOfDay) stringResource(R.string.progress_due_today) else stringResource(R.string.progress_due_in, formatInterval(d - now, lang))
                        }.orEmpty()
                        FadilaRow(f, p.fraction, onClick = { app.openFadila(f.id) }, detail = pluralStringResource(R.plurals.ayat_known, p.memorised, p.memorised, p.total) + due)
                    }
                }
            }
        }
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = Type.figure, color = P.text, maxLines = 1)
        Text(label, style = Type.label.copy(fontSize = 14.5.sp), color = P.textDim, maxLines = 2, modifier = Modifier.padding(end = 8.dp))
    }
}

/**
 * Twenty weeks of practice, a star a day (columns = weeks, rows = Monday…Sunday): faint for none,
 * brighter as the day's practice nears its goal; each month in its own glass, named under it.
 */
@Composable
private fun Year(days: Map<Long, DayStats>, today: Long, goalMs: Long, modifier: Modifier) {
    val p = P
    val measurer = rememberTextMeasurer(8)
    val style = Type.label.copy(fontSize = 13.sp, lineHeight = 17.sp, color = p.textDim)
    val glass = remember(p) { listOf(p.panes[1], p.panes[2], p.panes[4], p.panes[3]) }
    val monday = today - (LocalDate.ofEpochDay(today).dayOfWeek.value - 1)
    val first = monday - (WEEKS - 1) * 7
    // Each month's name under the week its first day of the week falls in.
    val locale = screenLocale()
    val months = remember(first, locale) {
        (0 until WEEKS).map { LocalDate.ofEpochDay(first + it * 7) }.withIndex()
            .filter { (w, d) -> w == 0 || LocalDate.ofEpochDay(first + (w - 1) * 7).month != d.month }
            // (Two names side by side would touch: a first month of a single week goes unnamed.)
            .let { all -> all.filterIndexed { i, (w, _) -> i == all.lastIndex || all[i + 1].index - w > 2 } }
            .map { (w, d) -> w to d.month.getDisplayName(TextStyle.SHORT, locale) }
    }
    val label = stringResource(R.string.stats_calendar)
    Canvas(modifier.height(148.dp).semantics { contentDescription = label }) {
        val cell = minOf(size.width / WEEKS, 124.dp.toPx() / 7)
        val r = cell * 0.47f
        val x0 = (size.width - cell * WEEKS) / 2
        for (w in 0 until WEEKS) for (d in 0 until 7) {
            val day = first + w * 7 + d
            val ms = days[day]?.practiceMs ?: 0
            val done = (ms.toFloat() / maxOf(goalMs, 1)).coerceIn(0f, 1f)
            val path = starPath(Offset(x0 + (w + 0.5f) * cell, (d + 0.5f) * cell), r)
            val color = when {
                day > today -> p.text.copy(alpha = 0.03f)
                ms <= 0 -> p.text.copy(alpha = 0.085f)
                else -> glass[LocalDate.ofEpochDay(day).monthValue % glass.size].copy(alpha = 0.26f + 0.74f * done)
            }
            drawPath(path, color)
            if (day == today) drawPath(path, p.text, style = Stroke(1.2.dp.toPx()))
        }
        for ((w, name) in months) {
            val text = measurer.measure(name, style)
            drawText(text, topLeft = Offset((x0 + w * cell + 2.dp.toPx()).coerceAtMost(size.width - text.size.width), cell * 7 + 6.dp.toPx()))
        }
    }
}

private const val WEEKS = 20
