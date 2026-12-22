package app.waraqa.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.recite.ReciteEngine
import app.waraqa.recite.ReciteLevel
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.waraqa.core.quran.AyahRef
import app.waraqa.core.srs.Rating
import app.waraqa.core.srs.SrsCard
import app.waraqa.ui.ayahEnd
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import app.waraqa.ui.uiLanguage
import java.util.Locale

/** How much of an āya shows while reciting from memory. */
enum class Visibility { FULL, FIRST_WORD, HIDDEN }

/**
 * An āya in a recitation card: whole, only its first word, or hidden behind frosted glass. The
 * text itself is never altered; hiding only chooses what can be read of it.
 */
@Composable
fun ReciteAyah(
    ref: AyahRef,
    text: String,
    visibility: Visibility,
    arabicSize: Int,
    translation: String? = null,
    modifier: Modifier = Modifier,
    word: Int? = null,
) {
    Column(modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            QuranText(
                text, word, style = Type.quran(arabicSize), color = P.text, modifier = Modifier.fillMaxWidth(), end = ayahEnd(ref.aya),
                hiddenFrom = when (visibility) { Visibility.FULL -> null; Visibility.FIRST_WORD -> 1; Visibility.HIDDEN -> 0 },
            )
        }
        if (visibility == Visibility.FULL && !translation.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(translation, style = Type.translation.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left), color = P.textDim)
        }
    }
}

/** The card of glass the āyāt of a practice are on. */
@Composable
fun ReciteCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass(34.dp).padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** "10 min", "3 d", "2 mo": how far a rating would push the next review. */
fun formatInterval(ms: Long, lang: String): String {
    val fr = lang == "fr"
    val minutes = ms / 60_000
    val days = ms / 86_400_000
    return when {
        minutes < 1 -> "<1 min"
        minutes < 60 -> "$minutes min"
        minutes < 60 * 24 -> "${minutes / 60} h"
        days < 31 -> "$days ${if (fr) "j" else "d"}"
        days < 365 -> "${days / 30} ${if (fr) "mois" else "mo"}"
        else -> String.format(Locale.US, "%.1f %s", days / 365.0, if (fr) "an" else "y")
    }
}

/** Again / Hard / Good / Easy, each with the interval it would give ([card] as it is now). */
@Composable
fun RatingButtons(card: SrsCard, onRate: (Rating) -> Unit, modifier: Modifier = Modifier) {
    val now = System.currentTimeMillis()
    val lang = uiLanguage
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in Rating.entries) {
            val next = Graph.progress.fsrs.review(card, r, now, fuzzSeed = 0)
            val label = when (r) {
                Rating.AGAIN -> stringResource(R.string.rate_again)
                Rating.HARD -> stringResource(R.string.rate_hard)
                Rating.GOOD -> stringResource(R.string.rate_good)
                Rating.EASY -> stringResource(R.string.rate_easy)
            }
            val good = r == Rating.GOOD
            Column(
                Modifier
                    .weight(1f)
                    .height(66.dp)
                    .then(if (good) Modifier.lamp(26.dp) else Modifier.glass(26.dp))
                    .clickable(role = Role.Button) { onRate(r) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val ink = if (good) P.onPrimary else if (r == Rating.AGAIN) P.error else P.text
                Text(label, style = Type.title.copy(fontSize = 15.sp), color = ink, maxLines = 1)
                Text(formatInterval(next.due - now, lang), style = Type.label.copy(fontSize = 13.sp, lineHeight = 17.sp), color = if (good) P.onPrimary.copy(alpha = 0.75f) else if (r == Rating.AGAIN) P.error.copy(alpha = 0.85f) else P.textDim, maxLines = 1)
            }
        }
    }
}

/** A lesson's steps: a star each, lit as they are done, a line of light from one to the next; the step one is at is larger, with its number. */
@Composable
fun StepTrack(count: Int, current: Int, modifier: Modifier = Modifier) {
    val lit = P.accent
    Row(modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            if (i > 0) Box(Modifier.weight(1f).padding(horizontal = 6.dp).height(2.dp).clip(CircleShape).background(lit.copy(alpha = if (i <= current) 1f else 0.2f)))
            FillStar(if (i <= current) 1f else 0f, if (i == current) 32.dp else 23.dp, text = if (i == current) "${i + 1}" else null)
        }
    }
}

/** Where one is among a few questions: a bar for each, lit up to this one (many: one bar). */
@Composable
fun QueueBar(total: Int, position: Int, modifier: Modifier = Modifier) {
    val lit = P.accent
    val track = P.track
    if (total > 14) {
        SeekBar(progress = (position + 1f) / total, modifier = modifier.fillMaxWidth(), height = 4.dp, thickness = 4.dp, showHead = false)
        return
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { i -> Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (i <= position) lit else track)) }
    }
}

/** What each [ReciteLevel] is called, and what it does with a mistake. */
fun levelName(level: ReciteLevel): Int = when (level) {
    ReciteLevel.FREE -> R.string.recite_level_free
    ReciteLevel.STRICT -> R.string.recite_level_strict
    ReciteLevel.TAJWEED -> R.string.recite_level_tajweed
}

fun levelBody(level: ReciteLevel): Int = when (level) {
    ReciteLevel.FREE -> R.string.recite_level_free_body
    ReciteLevel.STRICT -> R.string.recite_level_strict_body
    ReciteLevel.TAJWEED -> R.string.recite_level_tajweed_body
}

/** The three levels, each with what it does; under them, what none of them does. */
@Composable
fun ReciteLevelChoice(level: ReciteLevel, onChosen: () -> Unit = {}) {
    // (Tilawa follows by its own tracker: it neither waits at a word nor checks one as ours do.)
    val tilawa = Graph.settings.state.collectAsState().value.reciteEngine == ReciteEngine.TILAWA
    Column(Modifier.fillMaxWidth()) {
        ReciteLevel.entries.forEach { l ->
            ChoiceRow(stringResource(levelName(l)), stringResource(levelBody(l)).takeIf { !tilawa }, on = l == level, onClick = {
                Graph.settings.update { it.copy(reciteLevel = l) }
                onChosen()
            })
        }
        Text(
            stringResource(if (tilawa) R.string.recite_level_tilawa else R.string.recite_level_always), style = Type.label, color = P.textDim,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp),
        )
    }
}

/** The same in a sheet, from Recite's screen (it applies from the next word said). */
fun reciteLevelSheet(context: android.content.Context) = SheetSpec(
    title = context.getString(R.string.recite_level),
    content = {
        val settings by Graph.settings.state.collectAsState()
        val close = LocalSheetClose.current
        ReciteLevelChoice(settings.reciteLevel, onChosen = close)
    },
)
