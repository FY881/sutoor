package app.sutoor.reader.reader

import android.content.Context
import android.content.Intent
import app.sutoor.reader.data.AnnKind
import app.sutoor.reader.data.Annotation

/** Free export: Markdown text via the share sheet (TXT/MD). More formats (PDF, DOCX, Obsidian, Notion, Anki) live in the notes export, free for everyone. */
object Export {
    fun markdown(title: String, list: List<Annotation>): String = buildString {
        append("# ").append(title).append("\n\n")
        list.sortedBy { it.progression }.forEach { a ->
            val pct = (a.progression * 100).toInt()
            when (a.kind) {
                AnnKind.BOOKMARK -> append("- 🔖 ").append(a.chapter ?: "").append(" ($pct%)\n")
                else -> {
                    a.chapter?.takeIf { it.isNotBlank() }?.let { append("**").append(it).append("** · $pct%\n\n") }
                    a.text?.let { append("> ").append(it.trim().replace("\n", "\n> ")).append("\n\n") }
                    a.note?.takeIf { it.isNotBlank() }?.let { append(it.trim()).append("\n\n") }
                    append("---\n\n")
                }
            }
        }
        append("\n_سطور · Sutoor_\n")
    }

    fun share(c: Context, title: String, list: List<Annotation>) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TEXT, markdown(title, list))
        c.startActivity(Intent.createChooser(i, title))
    }
}
