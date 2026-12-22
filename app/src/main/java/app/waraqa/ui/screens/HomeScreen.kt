package app.waraqa.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.fadail.Fadila
import app.waraqa.core.progress.DayStats
import app.waraqa.core.progress.LearnStep
import app.waraqa.core.progress.LearningPath
import app.waraqa.core.progress.Stats
import app.waraqa.core.quran.AyahRef
import app.waraqa.core.recite.Arabic
import app.waraqa.data.AppMode
import app.waraqa.ui.AppViewModel
import app.waraqa.ui.Tab
import app.waraqa.ui.components.ArabicName
import app.waraqa.ui.components.BookMark
import app.waraqa.ui.components.FadilaRow
import app.waraqa.ui.components.FillStar
import app.waraqa.ui.components.Group
import app.waraqa.ui.components.Ic
import app.waraqa.ui.components.Light
import app.waraqa.ui.components.LitScreen
import app.waraqa.ui.components.Loader
import app.waraqa.ui.components.LocalFoot
import app.waraqa.ui.components.Make
import app.waraqa.ui.components.PillButton
import app.waraqa.ui.components.RoundBtn
import app.waraqa.ui.components.SectionLabel
import app.waraqa.ui.components.glass
import app.waraqa.ui.components.name
import app.waraqa.ui.components.pane
import app.waraqa.ui.components.rangesLabel
import app.waraqa.ui.components.screenLocale
import app.waraqa.ui.text
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type

/**
 * The first screen: the window of forty stars, one lit for each passage learnt; under it what there
 * is to do today, in one card of glass, then the passages begun and the next ones.
 */
@Composable
fun HomeScreen(app: AppViewModel) {
    val content by Graph.content.content.collectAsStateWithLifecycle()
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val progress by Graph.progress.state.collectAsStateWithLifecycle()
    val session by Graph.sessions.session.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    LitScreen(Light.WINDOW, scrolled = { scroll.value }) {
        val c = content
        if (c == null) {
            Loader(Modifier.align(Alignment.Center))
            return@LitScreen
        }
        val now = System.currentTimeMillis()
        val zone = Graph.progress.zone
        val today = Stats.today(now, zone)
        val all = c.fadail
        val learnt = remember(progress, c) { c.fadail.associate { it.id to Stats.fadila(progress, it, Graph.progress.fsrs, now) } }
        fun progressOf(f: Fadila) = learnt[f.id]?.fraction ?: 0f
        // (Of the passages shown: a hidden one's āyāt aren't asked for.)
        val due = remember(progress, c.shownAyat) { Stats.due(progress, now, zone, c.shownAyat) }

        // A lesson or a test left unfinished: to take up again. (What was being listened to is the bar's.)
        val s = session
        val left: Left? = when {
            s == null -> null
            s.mode == AppMode.LEARN && s.learn != null && s.learn.step != LearnStep.DONE -> c.fadila(s.learn.fadilaId)?.let { f ->
                Left(f.title.text, stringResource(R.string.home_left_lesson, f.ayat[s.learn.index].toString())) { app.learn(f) }
            }
            s.mode == AppMode.TEST && s.test != null -> c.fadila(s.test.fadilaId)?.takeIf { s.test.index < it.size }?.let { f ->
                Left(f.title.text, stringResource(R.string.home_left_test)) { app.test(f) }
            }
            else -> null
        }
        // Learning first: carry on with the passages begun, then the next ones, in the order chosen
        // in the settings. (Not the one just offered to be resumed.)
        val resumed = if (s != null && s.mode == AppMode.LEARN && s.learn != null && s.learn.step != LearnStep.DONE) s.learn.fadilaId else null
        val words = remember(c) { { ref: AyahRef -> Arabic.words(c.text(ref)).size } }
        val order = settings.learnOrder
        val learning = remember(progress, all, resumed, order) { LearningPath.inProgress(all, progress, words, order).filter { it.id != resumed } }
        val next = remember(progress, all, order) { LearningPath.next(all, progress, words, order) }
        // One suggestion per text (the closing repeats al-Fātiḥa and the opening of al-Baqara).
        val tests = remember(progress, all) { all.filter { Stats.testSuggested(progress, it, now) }.distinctBy { f -> f.ayat.toSet() } }

        Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding().padding(bottom = LocalFoot.current + 28.dp)) {
            // The app's name, how many passages are known (the window's lit stars), the settings.
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                BookMark(42.dp)
                Spacer(Modifier.width(11.dp))
                Text(stringResource(R.string.app_name), style = Type.name.copy(fontSize = 25.sp, lineHeight = 32.sp), color = P.text, modifier = Modifier.weight(1f), maxLines = 1)
                val known = learnt.values.count { it.total > 0 && it.memorised == it.total }
                val said = stringResource(R.string.home_known, known, all.size)
                Row(
                    Modifier.height(48.dp).glass(24.dp).clickable { app.selectTab(Tab.STATS) }.clearAndSetSemantics { contentDescription = said }.padding(start = 13.dp, end = 17.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FillStar(known.toFloat() / maxOf(all.size, 1), 24.dp)
                    Spacer(Modifier.width(9.dp))
                    Text(stringResource(R.string.home_known_short, known, all.size), style = Type.title.copy(fontSize = 15.sp), color = P.text)
                }
                Spacer(Modifier.width(10.dp))
                RoundBtn(Ic.Tune, stringResource(R.string.tab_settings), { app.openSettings() })
            }

            // Today: the one thing to do, then the day's goal and the week.
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 52.dp).glass(34.dp).padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 12.dp)) {
                val first = learning.firstOrNull() ?: next.firstOrNull()
                val dueNames = if (due.isEmpty()) emptyList() else { val keys = due.toSet(); all.filter { f -> f.ayat.any { it in keys } }.map { it.title.text }.distinct() }
                val (label, what, detail) = when {
                    due.isNotEmpty() -> Triple(R.string.home_due, pluralStringResource(R.plurals.home_due_count, due.size, due.size), dueNames.joinToString(", "))
                    left != null -> Triple(R.string.home_continue, left.title, left.detail)
                    first != null -> Triple(R.string.home_learn_today, first.title.text, rangesLabel(first))
                    else -> Triple(R.string.home_goal, stringResource(R.string.review_empty), stringResource(R.string.review_empty_body))
                }
                Row(Modifier.padding(horizontal = 8.dp)) {
                    SectionLabel(stringResource(label), Modifier.weight(1f))
                    Text(dateLine(today), style = Type.label, color = P.textDim)
                }
                Row(Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            what, color = P.text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = if (due.isNotEmpty()) Type.display.copy(fontSize = 44.sp, lineHeight = 50.sp) else Type.displaySmall.copy(fontSize = 28.sp, lineHeight = 34.sp),
                        )
                        Text(detail, style = Type.label.copy(fontSize = 15.sp, lineHeight = 20.sp), color = P.textDim, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    when {
                        due.isNotEmpty() -> PillButton(stringResource(R.string.review), { app.review() }, make = Make.Lamp)
                        left != null -> PillButton(stringResource(R.string.learn_go_on), left.go, make = Make.Lamp)
                        first != null -> PillButton(stringResource(R.string.learn), { app.learn(first) }, make = Make.Lamp)
                    }
                }
                Today(app, progress.days, today, settings.dailyGoalMin)
            }

            // (Beside the reviews, which come first: what was left is taken up here.)
            if (left != null && due.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp).glass(26.dp, shadow = false).clickable(onClick = left.go).padding(start = 18.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(left.title, style = Type.name, color = P.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(left.detail, style = Type.label, color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(10.dp))
                    PillButton(stringResource(R.string.learn_go_on), left.go, height = 44.dp)
                }
            }

            if (tests.isNotEmpty()) {
                Group(stringResource(R.string.home_test_suggested)) { tests.forEach { f -> FadilaRow(f, progressOf(f), onClick = { app.test(f) }) } }
            }
            if (learning.isNotEmpty()) {
                SectionLabel(stringResource(R.string.home_learning), Modifier.padding(start = 24.dp, end = 20.dp, top = 22.dp, bottom = 9.dp))
                learning.chunked(2).forEachIndexed { i, pair ->
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = if (i > 0) 10.dp else 0.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { f ->
                            val p = learnt[f.id]
                            LearningTile(f, progressOf(f), if (p == null) rangesLabel(f) else pluralStringResource(R.plurals.ayat_known, p.memorised, p.memorised, p.total), Modifier.weight(1f).fillMaxHeight()) { app.learn(f) }
                        }
                    }
                }
            }
            if (next.isNotEmpty()) {
                Group(stringResource(R.string.home_next_plain)) { next.forEach { f -> FadilaRow(f, progressOf(f), onClick = { app.openFadila(f.id) }) } }
            }
        }
    }
}

/** What was left unfinished: which passage, what of it, and what takes it up again. */
private class Left(val title: String, val detail: String, val go: () -> Unit)

/** A passage begun, as a card: its star, its names, how far it is. */
@Composable
private fun LearningTile(f: Fadila, progress: Float, detail: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.glass(26.dp, shadow = false).clickable(onClick = onClick).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 38.dp), verticalAlignment = Alignment.CenterVertically) {
            FillStar(progress, 34.dp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { ArabicName(f.title.ar.orEmpty(), if (LocalConfiguration.current.screenWidthDp < 380) 17 else 20) }
        }
        Text(f.name, style = Type.name, color = P.text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        Text(detail, style = Type.label, color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The day's goal, the days in a row, and the week: a star a day, filled as far as its goal was reached. */
@Composable
private fun Today(app: AppViewModel, days: Map<Long, DayStats>, today: Long, goalMin: Int) {
    val goalMs = goalMin * 60_000L
    val streak = remember(days, goalMs, today) { Stats.streak(days, goalMs, today) }
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp).pane(22.dp).clickable { app.selectTab(Tab.STATS) }.padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.home_goal_value, ((days[today]?.practiceMs ?: 0) / 60_000).toInt(), goalMin), style = Type.title, color = P.text, maxLines = 1)
            Text(
                if (streak.current == 0) stringResource(R.string.home_streak_none) else pluralStringResource(R.plurals.home_streak_days, streak.current, streak.current),
                style = Type.label, color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            val date = java.time.LocalDate.ofEpochDay(today)
            val monday = today - (date.dayOfWeek.value - 1)
            for (day in monday..monday + 6) {
                val fraction = ((days[day]?.practiceMs ?: 0).toFloat() / maxOf(goalMs, 1)).coerceIn(0f, 1f)
                val initial = java.time.LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, screenLocale())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FillStar(fraction, 25.dp)
                    Text(
                        initial.uppercase(), color = if (day == today) P.text else P.textFaint,
                        style = Type.label.copy(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = if (day == today) FontWeight.SemiBold else FontWeight.Normal),
                    )
                }
            }
        }
    }
}

/** "mardi 11 novembre", in the app's language. */
@Composable
private fun dateLine(epochDay: Long): String =
    java.time.LocalDate.ofEpochDay(epochDay).format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", screenLocale()))
