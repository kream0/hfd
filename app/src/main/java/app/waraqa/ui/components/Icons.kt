package app.waraqa.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The app's icons, drawn for it: one round-ended line of 2 in a box of 24, filled only where they stand for a sound. */
object Ic {
    private class Part(val path: String, val width: Float = 2f, val filled: Boolean = false)

    private fun icon(name: String, vararg parts: Part): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            val ink = SolidColor(Color.Black)
            parts.forEach {
                addPath(
                    pathData = addPathNodes(it.path), fill = if (it.filled) ink else null,
                    stroke = ink, strokeLineWidth = it.width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    private fun lines(name: String, vararg paths: String): ImageVector = icon(name, *paths.map { Part(it) }.toTypedArray())

    /** A niche (miḥrāb): the first screen. */
    val Home by lazy { lines("home", "M5 21V11.5C5 7.5 8.6 6.4 12 2.8c3.4 3.6 7 4.7 7 8.7V21z", "M9.3 21v-6.2c0-1.9 1.5-2.4 2.7-3.9 1.2 1.5 2.7 2 2.7 3.9V21") }
    /** The eight-pointed star of the muṣḥaf's margins, for the passages. */
    val Star by lazy { lines("star", "M12 3l2.6 2.7h3.7v3.7L21 12l-2.7 2.6v3.7h-3.7L12 21l-2.6-2.7H5.7v-3.7L3 12l2.7-2.6V5.7h3.7z") }
    val Book by lazy { lines("book", "M12 6.2C10 4.8 7 4.3 3.5 4.6v13.6c3.5-.3 6.5.2 8.5 1.6 2-1.4 5-1.9 8.5-1.600V4.600C17 4.3 14 4.8 12 6.200z", "M12 6.200v13.6") }
    val Chart by lazy { icon("chart", Part("M5 20v-6M12 20V5M19 20v-9.5", width = 3.2f)) }
    val Tune by lazy { lines("tune", "M4 7h9M18 7h2M4 17h2M11 17h9", "M13,7a2.5,2.5 0 1,0 5,0a2.5,2.5 0 1,0 -5,0z", "M6,17a2.5,2.5 0 1,0 5,0a2.5,2.5 0 1,0 -5,0z") }
    val Mic by lazy { icon("mic", Part("M12,3h0a3,3 0 0 1 3,3v5a3,3 0 0 1 -3,3h-0a3,3 0 0 1 -3,-3v-5a3,3 0 0 1 3,-3z", filled = true), Part("M5.5 11.500a6.5 6.5 0 0 0 13 0M12 18v3")) }
    val Play by lazy { icon("play", Part("M8 5.200v13.600L19 12z", filled = true)) }
    val Pause by lazy { icon("pause", Part("M8.5 5.500v13M15.5 5.500v13", width = 4f)) }
    val Previous by lazy { icon("previous", Part("M19 6v12l-9-6z", filled = true), Part("M6 6v12")) }
    val Next by lazy { icon("next", Part("M5 6v12l9-6z", filled = true), Part("M18 6v12")) }
    val Search by lazy { lines("search", "M4.5,11a6.5,6.5 0 1,0 13,0a6.5,6.5 0 1,0 -13,0z", "M16 16l4.5 4.5") }
    val Back by lazy { lines("back", "M14.5 5l-7 7 7 7") }
    val Forward by lazy { lines("forward", "M9.5 5.500l6.5 6.5-6.5 6.5") }
    val Close by lazy { lines("close", "M6 6l12 12M18 6L6 18") }
    val Visible by lazy { lines("visible", "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z", "M9,12a3,3 0 1,0 6,0a3,3 0 1,0 -6,0z") }
    val Hidden by lazy { lines("hidden", "M9.5 5.900A9 9 0 0 1 12 5.500c6 0 9.5 6.5 9.5 6.500a17 17 0 0 1-3 3.700M6 7.600A17 17 0 0 0 2.5 12S6 18.5 12 18.500a9 9 0 0 0 4-.9M4 4l16 16") }
    val Hint by lazy { lines("hint", "M9 17h6M10 20.500h4M8.3 14.200A6 6 0 1 1 15.7 14.200c-.7.6-.7 1.3-.7 2.800H9c0-1.5 0-2.2-.7-2.800z") }
    /** Every passage, one after the other. */
    val Queue by lazy { icon("queue", Part("M4 6.500h12M4 12h8M4 17.500h8"), Part("M15.5 12.500v7l5.5-3.500z", filled = true)) }
    val Moon by lazy { lines("moon", "M19.5 14.500A8 8 0 1 1 9.5 4.500a6.5 6.5 0 0 0 10 10z") }
    val Repeat by lazy { lines("repeat", "M6 11V9.500A3 3 0 0 1 9 6.500h10M16 3.500l3 3-3 3M18 13v1.500a3 3 0 0 1-3 3H5M8 20.500l-3-3 3-3") }
    val BookmarkBorder by lazy { lines("bookmarkborder", "M7 4h10v16.500l-5-4-5 4z") }
    val Bookmark by lazy { icon("bookmark", Part("M7 4h10v16.500l-5-4-5 4z", filled = true)) }
    val Check by lazy { lines("check", "M5 12.500l4.5 4.500L19 7.5") }
    val Download by lazy { lines("download", "M12 4v11M7.5 11l4.5 4.5 4.5-4.500M5 20h14") }
    val Bell by lazy { lines("bell", "M6 16.500V11a6 6 0 0 1 12 0v5.500l1.5 1.500h-15zM10 20.500h4") }
    /** The colours of tajwīd: a drop. */
    val Palette by lazy { lines("palette", "M12 3.500c3.5 4.3 6 7.2 6 10.300a6 6 0 0 1-12 0c0-3.1 2.5-6 6-10.300z") }
    val Person by lazy { lines("person", "M8,8a4,4 0 1,0 8,0a4,4 0 1,0 -8,0z", "M4.5 20c1-4 4-5.5 7.5-5.500s6.5 1.5 7.5 5.5") }
    val Speed by lazy { lines("speed", "M4.5 17a8.5 8.5 0 1 1 15 0M12 14l4-5") }
    /** The silence between two āyāt. */
    val Gap by lazy { lines("gap", "M4 8v8M20 8v8M8 12h8M10.5 9.500L8 12l2.5 2.500M13.5 9.500L16 12l-2.5 2.5") }
    val Range by lazy { lines("range", "M4 5v14M20 5v14M8 9h8M8 15h5") }
    val Sound by lazy { lines("sound", "M4 9.500v5h3.500l5 4v-13l-5 4zM16 9a4 4 0 0 1 0 6M18.5 6.500a8 8 0 0 1 0 11") }
    /** The text running on. */
    val Flow by lazy { lines("flow", "M4 6h16M4 12h16M4 18h10") }
    /** A page of the muṣḥaf. */
    val Page by lazy { lines("page", "M7.5,3.5h9a2.5,2.5 0 0 1 2.5,2.5v12a2.5,2.5 0 0 1 -2.5,2.5h-9a2.5,2.5 0 0 1 -2.5,-2.5v-12a2.5,2.5 0 0 1 2.5,-2.5z", "M8.5 8h7M8.5 12h7M8.5 16h7") }
    /** An āya at a time: the text, then its translation. */
    val Ayat by lazy { lines("ayat", "M4 5.500h16M9 9.500h11M4 14.500h16M9 18.500h11") }
    val Save by lazy { lines("save", "M12 15V4M8 8l4-4 4 4M5 14v4a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-4") }
    val Goal by lazy { lines("goal", "M3.5,12a8.5,8.5 0 1,0 17,0a8.5,8.5 0 1,0 -17,0z", "M8.5,12a3.5,3.5 0 1,0 7,0a3.5,3.5 0 1,0 -7,0z") }
    val Test by lazy { lines("test", "M8 4h8v3H8zM8 5.500H6a1.5 1.5 0 0 0-1.5 1.500v12A1.5 1.5 0 0 0 6 20.500h12a1.5 1.5 0 0 0 1.5-1.500V7A1.5 1.5 0 0 0 18 5.500h-2M8.5 13.500l2.5 2.5 4.5-5") }
    val Stop by lazy { icon("stop", Part("M7.5,7.5h9v9h-9z", filled = true)) }
}
