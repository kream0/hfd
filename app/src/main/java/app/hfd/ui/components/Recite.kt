package app.hfd.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hfd.Graph
import app.hfd.R
import app.hfd.recite.ReciteLevel
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.hfd.core.progress.Hiding
import app.hfd.core.quran.AyahRef
import app.hfd.core.srs.Rating
import app.hfd.core.srs.SrsCard
import app.hfd.ui.ayahEnd
import app.hfd.ui.theme.P
import app.hfd.ui.theme.Type
import app.hfd.ui.uiLanguage
import java.util.Locale

/** How much of an āya shows while reciting from memory. */
enum class Visibility { FULL, FIRST_WORD, HIDDEN }

/**
 * An āya in a recitation card: whole, only its first word, or hidden behind a calm field of stars.
 * The text itself is never altered; hiding only chooses what to draw.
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
            when (visibility) {
                Visibility.FULL -> QuranText(
                    text,
                    word,
                    style = Type.quran(arabicSize),
                    color = P.text,
                    modifier = Modifier.fillMaxWidth(),
                    end = ayahEnd(ref.aya),
                )
                Visibility.FIRST_WORD -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(Hiding.firstWord(text), style = Type.quran(arabicSize), color = P.text)
                    Box(Modifier.weight(1f).height((arabicSize * 1.6f).dp).padding(horizontal = 12.dp)) {
                        StarField(Modifier.fillMaxWidth().height((arabicSize * 1.2f).dp), color = P.outline, spacing = 16.dp, radius = 2.6.dp)
                    }
                    Text(ayahEnd(ref.aya).trim(), style = Type.quran(arabicSize), color = P.textDim)
                }
                Visibility.HIDDEN -> Box(
                    Modifier.fillMaxWidth().height((arabicSize * 3.2f).dp).clip(RoundedCornerShape(18.dp)).background(P.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    StarField(Modifier.fillMaxWidth().height((arabicSize * 3.2f).dp), color = P.outline, spacing = 18.dp, radius = 2.6.dp)
                    Text(ayahEnd(ref.aya).trim(), style = Type.quran(arabicSize), color = P.textDim)
                }
            }
        }
        if (visibility == Visibility.FULL && !translation.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                translation,
                style = Type.translation.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left),
                color = P.textDim,
            )
        }
    }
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
            val accent = r == Rating.AGAIN
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (r == Rating.GOOD) P.primary else if (accent) P.error.copy(alpha = 0.16f) else P.surfaceHigh)
                    .clickable { onRate(r) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val fg = if (r == Rating.GOOD) P.onPrimary else if (accent) P.error else P.text
                Text(label, style = Type.button.copy(fontSize = 14.sp), color = fg, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                Text(formatInterval(next.due - now, lang), style = Type.label.copy(fontSize = 12.sp), color = if (r == Rating.GOOD) P.onPrimary else P.textDim, maxLines = 1)
            }
        }
    }
}

/** Small ring showing an āya's memorisation strength on the red → green scale. */
@Composable
fun StrengthRing(strength: Float, modifier: Modifier = Modifier) {
    ProgressRing(strength, modifier, color = P.saveColor(strength))
}

/** Big step dots at the top of the Learn flow. */
@Composable
fun StepDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            Box(
                Modifier
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (i <= current) P.accent else P.track)
                    .padding(horizontal = if (i == current) 12.dp else 3.dp),
            )
        }
    }
}

/** Pressable tonal box used for Flawless / Mistakes. */
@Composable
fun ChoiceButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = false) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (strong) P.primary else P.surfaceHigh)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.button, color = if (strong) P.onPrimary else P.text)
    }
}

/** What each [ReciteLevel] is called, and what it does with a mistake. */
fun levelName(level: ReciteLevel): Int = when (level) {
    ReciteLevel.FREE -> R.string.recite_level_free
    ReciteLevel.STRICT -> R.string.recite_level_strict
    ReciteLevel.TAJWEED -> R.string.recite_level_tajweed
}

private fun levelBody(level: ReciteLevel): Int = when (level) {
    ReciteLevel.FREE -> R.string.recite_level_free_body
    ReciteLevel.STRICT -> R.string.recite_level_strict_body
    ReciteLevel.TAJWEED -> R.string.recite_level_tajweed_body
}

/** The three levels, and under them what the one chosen does. */
@Composable
fun ReciteLevelChoice(level: ReciteLevel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Segmented(
            options = ReciteLevel.entries.map { stringResource(levelName(it)) },
            selected = level.ordinal,
            onSelect = { i -> Graph.settings.update { it.copy(reciteLevel = ReciteLevel.entries[i]) } },
        )
        Spacer(Modifier.height(8.dp))
        // (Tilawa follows by its own tracker: it neither waits at a word nor checks one as ours do.)
        val tilawa = Graph.settings.state.collectAsState().value.reciteEngine == app.hfd.recite.ReciteEngine.TILAWA
        if (tilawa) {
            Text(stringResource(R.string.recite_level_tilawa), style = Type.body, color = P.text)
        } else {
            Text(stringResource(levelBody(level)), style = Type.body, color = P.text)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.recite_level_always), style = Type.label, color = P.textDim)
        }
    }
}

/** The same in a sheet, from Recite's screen (it applies from the next word said). */
fun reciteLevelSheet(context: android.content.Context) = SheetSpec(
    title = context.getString(R.string.recite_level),
    content = {
        val settings by Graph.settings.state.collectAsState()
        ReciteLevelChoice(settings.reciteLevel, Modifier.padding(bottom = 12.dp))
    },
)
