package app.waraqa.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.waraqa.R

/**
 * The app's colours: the tiles of Iznik, by a lamp behind glass (24:35). Turquoise is what is lit,
 * cobalt the light under the glass, gold the word being said, coral red mistakes alone; at night a
 * deep blue-green, by day a pale one under white glass.
 *
 * The control layer (bars, cards, menus) is glass ([app.waraqa.ui.components.glass]); the Qur'an's
 * text stands on the plain [background].
 */
@Immutable
data class Palette(
    val isDark: Boolean,
    /** The plain ground under everything, the text's included. */
    val background: Color,
    /** A flat translucent pane: lists, cards that hold no action. */
    val surface: Color,
    /** The same, a step lighter: what is pressed on a pane or a card; the unfilled part of a bar. */
    val surfaceHigh: Color,
    val text: Color,
    val textDim: Color,
    val textFaint: Color,
    /** What is lit, as letters or thin lines: a section's title, a progress, an āya's end mark. */
    val accent: Color,
    /** What is written on the lamp. */
    val onPrimary: Color,
    /** What is chosen (a tab, a segment): a gradient from [selected] to [selectedEnd], and its text. */
    val selected: Color,
    val selectedEnd: Color,
    val onSelected: Color,
    /** Mistakes and failures only (a word recited wrongly, a download that failed). */
    val error: Color,
    /** The word being recited while listening, and the word to say in Recite. */
    val wordMark: Color,
    /** The stars that fill with light (what is learnt), and a progress' line. */
    val star: Color,
    // The glass: its sheen from the upper corner down, its lit edge, the colour pooled at its foot.
    val glassTop: Color,
    val glassEnd: Color,
    val rim: Color,
    val rimFaint: Color,
    val pool: Color,
    /** A sheet's glass, thicker; what dims the screen behind it. */
    val sheet: Color,
    val scrim: Color,
    val shadow: Color,
    // The lamp (the screen's main action), from its light to its edge, and what it casts.
    val lampLight: Color,
    val lamp: Color,
    val lampEdge: Color,
    val lampGlow: Color,
    /** The window's panes ([app.waraqa.ui.components.Vitrail]): emerald, turquoise, cobalt, coral, white. */
    val panes: List<Color>,
) {
    /** A line that only separates. */
    val outline: Color get() = textFaint.copy(alpha = 0.5f)
    val track: Color get() = surfaceHigh
}

val DarkPalette = Palette(
    isDark = true,
    background = Color(0xFF04151E),
    surface = Color(0x11D0F4FF),
    surfaceHigh = Color(0x1DD0F4FF),
    text = Color(0xFFF1F6F4),
    textDim = Color(0xFFADC4CA),
    textFaint = Color(0xFF7F9AA2),
    accent = Color(0xFF66E2D8),
    onPrimary = Color(0xFF03231F),
    selected = Color(0x4D66E2D8),
    selectedEnd = Color(0x2166E2D8),
    onSelected = Color(0xFFBDFBF3),
    error = Color(0xFFFF8C7A),
    wordMark = Color(0xFFFFD573),
    star = Color(0xFF66E2D8),
    glassTop = Color(0x28FFFFFF),
    glassEnd = Color(0x0DFFFFFF),
    rim = Color(0x75FFFFFF),
    rimFaint = Color(0x08FFFFFF),
    pool = Color(0x2E66E2D8),
    sheet = Color(0xC408222E),
    scrim = Color(0x8A020A10),
    shadow = Color(0x5C000000),
    lampLight = Color(0xFFDBFFF9),
    lamp = Color(0xFF57D6CB),
    lampEdge = Color(0xFF1C938B),
    lampGlow = Color(0x4D57D6CB),
    panes = listOf(Color(0xFF1EA79F), Color(0xFF3AD3CF), Color(0xFF3271E6), Color(0xFFEA6146), Color(0xFFDFE9EA)),
)

val LightPalette = Palette(
    isDark = false,
    background = Color(0xFFEBF2F4),
    surface = Color(0x8FFFFFFF),
    surfaceHigh = Color(0xCCFFFFFF),
    text = Color(0xFF0C2533),
    textDim = Color(0xFF3F5966),
    textFaint = Color(0xFF577079),
    accent = Color(0xFF0A6A70),
    onPrimary = Color(0xFFF4FDFF),
    selected = Color(0x3B14628F),
    selectedEnd = Color(0x1F14628F),
    onSelected = Color(0xFF0B4A72),
    error = Color(0xFFB2331F),
    wordMark = Color(0xFF8A5400),
    star = Color(0xFF17989A),
    glassTop = Color(0xCCFFFFFF),
    glassEnd = Color(0x75FFFFFF),
    rim = Color(0xFFFFFFFF),
    rimFaint = Color(0x40FFFFFF),
    pool = Color(0x1F14628F),
    sheet = Color(0xD1F4FAFC),
    scrim = Color(0x4D0A2636),
    shadow = Color(0x260E3246),
    lampLight = Color(0xFF2F8FC0),
    lamp = Color(0xFF125A86),
    lampEdge = Color(0xFF093C5C),
    lampGlow = Color(0x47125A86),
    panes = listOf(Color(0xFF159A94), Color(0xFF2BB9B6), Color(0xFF2766D4), Color(0xFFDF5A40), Color(0xFF7FA9C4)),
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

/** Shorthand for the current palette. */
val P: Palette
    @Composable
    @ReadOnlyComposable
    get() = LocalPalette.current

object Fonts {
    /**
     * Source Serif 4 (OFL; tools/fonts/make.py): names and titles. It writes the transliteration's
     * letters well (Faḍāʾil, Āl ʿImrān).
     */
    val Serif = FontFamily(
        Font(R.font.serif_regular, FontWeight.Normal),
        Font(R.font.serif_semibold, FontWeight.SemiBold),
    )
    /** Source Sans 3 (OFL): everything else in Latin letters. */
    val Sans = FontFamily(
        Font(R.font.sans_regular, FontWeight.Normal),
        Font(R.font.sans_medium, FontWeight.Medium),
        Font(R.font.sans_semibold, FontWeight.SemiBold),
    )
    /** Amiri Quran (OFL): designed for Unicode Qur'an text such as Tanzil's Uthmani script. */
    val Quran = FontFamily(Font(R.font.amiri_quran, FontWeight.Normal))
}

object Type {
    /** A screen's title: large, light, a book's title. */
    val display = TextStyle(fontFamily = Fonts.Serif, fontWeight = FontWeight.Normal, fontSize = 35.sp, lineHeight = 41.sp, letterSpacing = (-0.01).em)
    /** A sheet's title. */
    val displaySmall = TextStyle(fontFamily = Fonts.Serif, fontWeight = FontWeight.Normal, fontSize = 27.sp, lineHeight = 33.sp, letterSpacing = (-0.01).em)
    /** A figure that says it all (minutes, words, āyāt). */
    val figure = TextStyle(fontFamily = Fonts.Serif, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 36.sp, fontFeatureSettings = "lnum")
    /** Figures that change in place (an āya's number, minutes): of equal widths. */
    val clock = TextStyle(fontFamily = Fonts.Sans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp, fontFeatureSettings = "tnum, lnum")
    /** A passage's or a sūra's name, in a list or over a text. */
    val name = TextStyle(fontFamily = Fonts.Serif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 23.sp)
    val title = TextStyle(fontFamily = Fonts.Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp)
    val body = TextStyle(fontFamily = Fonts.Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp)
    /** Secondary lines under a title, descriptions. */
    val label = TextStyle(fontFamily = Fonts.Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp, fontFeatureSettings = "lnum")
    val labelBold = label.copy(fontWeight = FontWeight.SemiBold)
    val button = TextStyle(fontFamily = Fonts.Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp)
    val input = TextStyle(fontFamily = Fonts.Sans, fontWeight = FontWeight.Medium, fontSize = 17.sp)

    /** Qur'an text: generous line height so ḥarakāt and waqf marks never collide. */
    fun quran(size: Int) = TextStyle(
        fontFamily = Fonts.Quran,
        fontSize = size.sp,
        lineHeight = (size * 2.1f).sp,
        textDirection = TextDirection.Rtl,
        textAlign = TextAlign.Right,
    )
    val arabicTitle = TextStyle(fontFamily = Fonts.Quran, fontSize = 26.sp, lineHeight = 44.sp, textDirection = TextDirection.Rtl)
    /** The translation of the meanings, set as a book's text. */
    val translation = TextStyle(fontFamily = Fonts.Serif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp)
}

/** [dark]: the night, otherwise the day (see [app.waraqa.data.ThemeMode]). */
@Composable
fun WaraqaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    // (Material's own widgets are hardly used: its scheme only gives ripples and text handles their colours.)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = p.accent, onPrimary = p.onPrimary,
        background = p.background, onBackground = p.text,
        surface = p.background, onSurface = p.text,
        onSurfaceVariant = p.textDim, outline = p.outline,
    )
    val typography = Typography(
        bodyLarge = Type.body,
        bodyMedium = Type.body,
        titleMedium = Type.title,
        labelSmall = Type.label,
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = typography) {
            CompositionLocalProvider(LocalContentColor provides p.text, content = content)
        }
    }
}
