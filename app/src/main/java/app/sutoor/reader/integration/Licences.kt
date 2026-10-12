package app.sutoor.reader.integration

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.sutoor.reader.ui.glass.Glass

/**
 * [integrator] In-app open-source licences (Settings ▸ About). Kept in sync with docs/LICENSES.md.
 * Names are proper nouns and licence ids, so they are shown as-is in every language (left-to-right).
 */
object Licences {
    data class Entry(val name: String, val licence: String, val note: String? = null)

    val code = listOf(
        Entry("Readium Kotlin Toolkit 3.4", "BSD-3-Clause"),
        Entry("PDFium / PdfiumAndroid", "BSD-3-Clause · Apache-2.0"),
        Entry("PdfBox-Android (Tom Roush)", "Apache-2.0"),
        Entry("Tesseract4Android + tessdata_fast (ara, eng)", "Apache-2.0"),
        Entry("Jetpack Compose, AndroidX, Material 3", "Apache-2.0"),
        Entry("AndroidX Media3 (ExoPlayer, Session)", "Apache-2.0"),
        Entry("AndroidX WorkManager, Biometric", "Apache-2.0"),
        Entry("Apache Commons Compress", "Apache-2.0"),
        Entry("XZ for Java (Tukaani)", "0BSD / public domain"),
        Entry("ZXing core", "Apache-2.0"),
        Entry("Haze (Chris Banes)", "Apache-2.0"),
        Entry("jsoup", "MIT"),
        Entry("Kotlin, kotlinx.coroutines", "Apache-2.0"),
        Entry("Microsoft Fluent Emoji 3D", "MIT"),
        Entry("Material Symbols", "Apache-2.0"),
    )
    val fonts = listOf(
        Entry("Noto Naskh Arabic, Amiri, Scheherazade New, Cairo, Literata", "SIL OFL 1.1"),
        Entry("OpenDyslexic (via Readium)", "SIL OFL 1.1"),
    )
    val data = listOf(
        Entry("Tanzil Quran Text (Uthmani, v1.1) + Quran metadata", "CC BY 3.0",
            "Copyright (C) 2007-2021 Tanzil Project · tanzil.net — used verbatim, without change"),
    )
    val all get() = code + fonts + data
}

@Composable
fun LicencesList() {
    val c = Glass.colors
    Column(Modifier.padding(top = 4.dp)) {
        Licences.all.forEach { e ->
            Text("${e.name} — ${e.licence}", style = Glass.type.footnote.copy(textDirection = TextDirection.Ltr), color = c.textSecondary, modifier = Modifier.padding(vertical = 1.dp))
            e.note?.let { Text(it, style = Glass.type.caption.copy(textDirection = TextDirection.Ltr), color = c.textSecondary.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 2.dp)) }
        }
    }
}
