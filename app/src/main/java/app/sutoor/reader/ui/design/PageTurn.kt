package app.sutoor.reader.ui.design

/**
 * §3.4 / #30 page-turn styles — design tokens and rules only.
 * The actual slide/fade/curl rendering lives in Track B's reader (reader/b, CurlOverlay) and is not duplicated here;
 * the integrator can feed [PageTurnRules.effective] into it so modes (Quran respect, focus, reduce motion) win.
 */
enum class PageTurnStyle(val id: String) {
    SLIDE("slide"), FADE("fade"), CURL("curl"), NONE("none");
    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } ?: SLIDE }
}

object PageTurnRules {
    /**
     * Effective style (pure → unit-tested):
     *  - continuous scroll never animates page turns;
     *  - Quran-respect mode → none; reduce motion → 90 ms fade (§3.2);
     *  - curl is Plus — otherwise falls back to slide.
     */
    fun effective(chosen: PageTurnStyle, scrolling: Boolean, reducedMotion: Boolean, quranMode: Boolean, plus: Boolean): PageTurnStyle = when {
        scrolling -> PageTurnStyle.NONE
        quranMode -> PageTurnStyle.NONE
        chosen == PageTurnStyle.NONE -> PageTurnStyle.NONE
        reducedMotion -> PageTurnStyle.FADE
        chosen == PageTurnStyle.CURL && !plus -> PageTurnStyle.SLIDE
        else -> chosen
    }

    /** Arabic/Hebrew/Persian books curl from the LEFT edge (a real Arabic book), Latin ones from the right. */
    fun curlFromLeft(bookRtl: Boolean) = bookRtl

    fun fadeMillis(reduced: Boolean) = if (reduced) Motion.REDUCED_FADE else Motion.PAGE_FADE
}
