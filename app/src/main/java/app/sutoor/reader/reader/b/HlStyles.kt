package app.sutoor.reader.reader.b

import android.os.Parcel
import android.os.Parcelable
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.html.HtmlDecorationTemplate
import org.readium.r2.navigator.html.HtmlDecorationTemplates

/**
 * #87 Highlight styles beyond Readium's built-in Highlight/Underline: a wavy (squiggly) underline and a strike-through,
 * rendered in EPUB through custom [HtmlDecorationTemplate]s and in the Sutoor PDF engine by its own painter.
 * Parcelable is written by hand (the project does not use the parcelize plugin).
 */
class SquigglyStyle(override val tint: Int, override val isActive: Boolean = false) : Decoration.Style, Decoration.Style.Tinted, Decoration.Style.Activable {
    override fun describeContents() = 0
    override fun writeToParcel(dest: Parcel, flags: Int) { dest.writeInt(tint); dest.writeInt(if (isActive) 1 else 0) }
    override fun equals(other: Any?) = other is SquigglyStyle && other.tint == tint && other.isActive == isActive
    override fun hashCode() = tint * 31 + if (isActive) 1 else 0
    companion object CREATOR : Parcelable.Creator<SquigglyStyle> {
        override fun createFromParcel(p: Parcel) = SquigglyStyle(p.readInt(), p.readInt() == 1)
        override fun newArray(size: Int) = arrayOfNulls<SquigglyStyle>(size)
    }
}

class StrikeStyle(override val tint: Int, override val isActive: Boolean = false) : Decoration.Style, Decoration.Style.Tinted, Decoration.Style.Activable {
    override fun describeContents() = 0
    override fun writeToParcel(dest: Parcel, flags: Int) { dest.writeInt(tint); dest.writeInt(if (isActive) 1 else 0) }
    override fun equals(other: Any?) = other is StrikeStyle && other.tint == tint && other.isActive == isActive
    override fun hashCode() = tint * 37 + if (isActive) 1 else 0
    companion object CREATOR : Parcelable.Creator<StrikeStyle> {
        override fun createFromParcel(p: Parcel) = StrikeStyle(p.readInt(), p.readInt() == 1)
        override fun newArray(size: Int) = arrayOfNulls<StrikeStyle>(size)
    }
}

object HlStyles {
    private fun css(c: Int): String = "rgba(${(c shr 16) and 0xFF},${(c shr 8) and 0xFF},${c and 0xFF},1)"

    /** Readium's default templates plus Sutoor's squiggly and strike styles. */
    fun templates(): HtmlDecorationTemplates = HtmlDecorationTemplates.defaultTemplates().copy().apply {
        set(SquigglyStyle::class, HtmlDecorationTemplate(
            layout = HtmlDecorationTemplate.Layout.BOXES,
            element = { d ->
                val tint = (d.style as? Decoration.Style.Tinted)?.tint ?: 0xFFE53935.toInt()
                """<div class="sutoor-squiggly" style="--sq:${css(tint)}"/>"""
            },
            stylesheet = ".sutoor-squiggly{margin-top:0;border-bottom:0;background:linear-gradient(135deg,transparent 45%,var(--sq) 45%,var(--sq) 55%,transparent 55%) 0 100%/6px 4px repeat-x," +
                "linear-gradient(45deg,transparent 45%,var(--sq) 45%,var(--sq) 55%,transparent 55%) 3px 100%/6px 4px repeat-x;}",
        ))
        set(StrikeStyle::class, HtmlDecorationTemplate(
            layout = HtmlDecorationTemplate.Layout.BOXES,
            element = { d ->
                val tint = (d.style as? Decoration.Style.Tinted)?.tint ?: 0xFFE53935.toInt()
                """<div class="sutoor-strike" style="--st:${css(tint)}"/>"""
            },
            stylesheet = ".sutoor-strike{background:linear-gradient(transparent calc(50% - 1px),var(--st) calc(50% - 1px),var(--st) calc(50% + 1px),transparent calc(50% + 1px));}",
        ))
    }

    /** Decoration style for an annotation colour + style name (+ active when it has a note). */
    fun style(style: String?, tint: Int, active: Boolean): Decoration.Style = when (HlPalette.normalise(style)) {
        "underline" -> Decoration.Style.Underline(tint = tint, isActive = active)
        "squiggly" -> SquigglyStyle(tint, active)
        "strike" -> StrikeStyle(tint, active)
        else -> Decoration.Style.Highlight(tint = tint, isActive = active)
    }
}
