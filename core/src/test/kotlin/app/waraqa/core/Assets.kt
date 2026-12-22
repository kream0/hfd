package app.waraqa.core

import app.waraqa.core.fadail.FadailFile
import app.waraqa.core.quran.QuranText
import app.waraqa.core.quran.SuraFile
import java.io.File

/** The app's bundled assets, as the unit tests see them. */
object Assets {
    val dir: File = File(System.getProperty("waraqa.assets") ?: "../app/src/main/assets")

    fun file(path: String): File = File(dir, path).also { require(it.exists()) { "Missing asset $it" } }

    val suras by lazy { WaraqaJson.decodeFromString(SuraFile.serializer(), file("quran/suras.json").readText()).suras }
    val quran by lazy { QuranText.fromTanzil(file("quran/quran-uthmani.txt").readLines()) }
    val fadail by lazy { WaraqaJson.decodeFromString(FadailFile.serializer(), file("fadail.json").readText()) }
}
