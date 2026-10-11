package app.sutoor.reader.ui.design

/**
 * §3.6 / #140 — where Fluent 3D emoji (MIT) may and may not appear, and at which sizes.
 * Callers ask [allowed] before drawing an Emoji3D; [sizeDp] gives the one size for each placement.
 */
enum class EmojiPlacement(val sizeDp: Int, val allowed: Boolean) {
    // allowed
    DRAWER_SECTION(20, true),
    LIST_ROW(20, true),
    CHIP(28, true),
    CARD(48, true),
    EMPTY_STATE(48, true),
    WELCOME_CARD(48, true),
    BADGE(96, true),
    CELEBRATION(96, true),
    ADMIN_MESSAGE(28, true),
    // never
    BOOK_TEXT(0, false),
    DESTRUCTIVE_ACTION(0, false),
    READER_BARS(0, false),
}

object EmojiRules {
    /** Size ladder: 20dp rows · 28dp chips · 48dp cards · 96dp celebrations. */
    val sizes = listOf(20, 28, 48, 96)

    /**
     * Kids mode shows only a gentle curated subset (animals, books, stars, smiles — no fire, trophies-as-pressure,
     * skulls, money). Names are [app.sutoor.reader.ui.glass.E3] entry names.
     */
    val kidsSafe = setOf(
        "Books", "OpenBook", "GreenBook", "BlueBook", "OrangeBook", "ClosedBook", "Bookmark", "Star", "GlowingStar", "Sparkles", "Rainbow",
        "Sun", "Sunrise", "CrescentMoon", "NightStars", "SmilingFace", "StarStruck", "RedHeart", "Gift", "PartyPopper", "Rocket", "Pencil",
        "Memo", "CheckMark", "LightBulb", "Globe", "Seedling", "WavingHand", "ThumbsUp", "ClappingHands", "ArtistPalette", "MusicalNotes",
    )

    fun allowed(placement: EmojiPlacement, kidsMode: Boolean = false, emojiName: String? = null): Boolean {
        if (!placement.allowed) return false
        if (kidsMode && emojiName != null) return emojiName in kidsSafe
        return true
    }
}
