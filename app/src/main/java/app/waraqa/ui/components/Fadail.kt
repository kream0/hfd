package app.waraqa.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.waraqa.R
import app.waraqa.core.fadail.Fadila
import app.waraqa.ui.text
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type

/** "2:255 · 1 āya" style summary of where a faḍīla's text is. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun rangesLabel(f: Fadila): String {
    // Whole sūras read better as their numbers ("32 · 67", "112–114") than as āya ranges.
    val refs = if ("sura" in f.tags) suraList(f.ranges.map { it.sura })
    else f.ranges.joinToString(" · ") { it.toString() }
    return refs + " · " + pluralStringResource(R.plurals.ayat_count, f.size, f.size)
}

/** A passage's name without its first words, when it has both ("Āl ʿImrān 18–19 · « Shahida llāh »"). */
val Fadila.name: String
    @Composable get() = title.text.substringBefore(" · ")

/** Under the name: where the text is, or its first words when the name already says where. */
@Composable
fun whereLabel(f: Fadila): String {
    val words = title(f).substringAfter(" · ", "")
    return if (words.isEmpty()) rangesLabel(f) else words + " · " + pluralStringResource(R.plurals.ayat_count, f.size, f.size)
}

@Composable
private fun title(f: Fadila): String = f.title.text

/** "32 · 67", "113 · 114", and runs of three or more as "112–114". */
private fun suraList(suras: List<Int>): String {
    val runs = mutableListOf<IntRange>()
    for (s in suras) {
        val last = runs.lastOrNull()
        if (last != null && s == last.last + 1) runs[runs.lastIndex] = last.first..s else runs += s..s
    }
    return runs.flatMap { r -> if (r.count() >= 3) listOf("${r.first}–${r.last}") else r.map { it.toString() } }
        .joinToString(" · ")
}

/** A passage in a list: its star, filled as far as it is learnt, its name, where it is, and its Arabic name. */
@Composable
fun FadilaRow(f: Fadila, progress: Float, onClick: () -> Unit, modifier: Modifier = Modifier, detail: String? = null) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 68.dp).padding(start = 16.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FillStar(progress, 36.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, style = Type.name, color = P.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail ?: whereLabel(f), style = Type.label, color = P.textDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        val arabic = f.title.ar.orEmpty()
        // (The two long ones, a verse's words and the closing's, a little smaller.)
        ArabicName(arabic, if (arabic.length > 16) 19 else 22, Modifier.widthIn(max = 146.dp))
    }
}

/** A name in Arabic, beside the Latin one. */
@Composable
fun ArabicName(text: String, size: Int, modifier: Modifier = Modifier, color: Color = P.textDim) {
    if (text.isEmpty()) return
    Text(text, style = Type.arabicTitle.copy(fontSize = size.sp, lineHeight = (size * 2f).sp), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}
