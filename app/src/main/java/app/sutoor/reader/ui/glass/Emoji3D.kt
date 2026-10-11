package app.sutoor.reader.ui.glass

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R

/**
 * Realistic 3D emoji bundled from Microsoft Fluent Emoji (MIT, © Microsoft Corporation,
 * github.com/microsoft/fluentui-emoji). Apple's emoji font cannot legally be bundled; Fluent 3D is the
 * closest freely-licensed realistic set. 160×160 WebP in res/drawable-nodpi (generated list — see docs/DESIGN.md).
 */
enum class E3(@DrawableRes val res: Int, val fluentName: String) {
    AlarmClock(R.drawable.emoji3d_alarm_clock, "Alarm clock"),
    ArtistPalette(R.drawable.emoji3d_artist_palette, "Artist palette"),
    BarChart(R.drawable.emoji3d_bar_chart, "Bar chart"),
    Bell(R.drawable.emoji3d_bell, "Bell"),
    BlueBook(R.drawable.emoji3d_blue_book, "Blue book"),
    Bookmark(R.drawable.emoji3d_bookmark, "Bookmark"),
    BookmarkTabs(R.drawable.emoji3d_bookmark_tabs, "Bookmark tabs"),
    Books(R.drawable.emoji3d_books, "Books"),
    Bullseye(R.drawable.emoji3d_bullseye, "Bullseye"),
    Calendar(R.drawable.emoji3d_calendar, "Calendar"),
    CardIndexDividers(R.drawable.emoji3d_card_index_dividers, "Card index dividers"),
    ChartIncreasing(R.drawable.emoji3d_chart_increasing, "Chart increasing"),
    CheckMark(R.drawable.emoji3d_check_mark, "Check mark button"),
    ClappingHands(R.drawable.emoji3d_clapping_hands, "Clapping hands"),
    ClosedBook(R.drawable.emoji3d_closed_book, "Closed book"),
    Cloud(R.drawable.emoji3d_cloud, "Cloud"),
    CrescentMoon(R.drawable.emoji3d_crescent_moon, "Crescent moon"),
    CrossMark(R.drawable.emoji3d_cross_mark, "Cross mark"),
    Crown(R.drawable.emoji3d_crown, "Crown"),
    CrystalBall(R.drawable.emoji3d_crystal_ball, "Crystal ball"),
    Dizzy(R.drawable.emoji3d_dizzy, "Dizzy"),
    Droplet(R.drawable.emoji3d_droplet, "Droplet"),
    Eye(R.drawable.emoji3d_eye, "Eye"),
    Fire(R.drawable.emoji3d_fire, "Fire"),
    FlexedBiceps(R.drawable.emoji3d_flexed_biceps, "Flexed biceps"),
    FoldedHands(R.drawable.emoji3d_folded_hands, "Folded hands"),
    Folder(R.drawable.emoji3d_folder, "File folder"),
    FountainPen(R.drawable.emoji3d_fountain_pen, "Fountain pen"),
    Gear(R.drawable.emoji3d_gear, "Gear"),
    Gem(R.drawable.emoji3d_gem, "Gem stone"),
    Gift(R.drawable.emoji3d_gift, "Wrapped gift"),
    Glasses(R.drawable.emoji3d_glasses, "Glasses"),
    Globe(R.drawable.emoji3d_globe, "Globe with meridians"),
    GlowingStar(R.drawable.emoji3d_glowing_star, "Glowing star"),
    GraduationCap(R.drawable.emoji3d_graduation_cap, "Graduation cap"),
    GreenBook(R.drawable.emoji3d_green_book, "Green book"),
    Headphone(R.drawable.emoji3d_headphone, "Headphone"),
    HighVoltage(R.drawable.emoji3d_high_voltage, "High voltage"),
    HotBeverage(R.drawable.emoji3d_hot_beverage, "Hot beverage"),
    Hourglass(R.drawable.emoji3d_hourglass, "Hourglass done"),
    Hundred(R.drawable.emoji3d_hundred, "Hundred points"),
    InboxTray(R.drawable.emoji3d_inbox_tray, "Inbox tray"),
    Key(R.drawable.emoji3d_key, "Key"),
    Label(R.drawable.emoji3d_label, "Label"),
    Laptop(R.drawable.emoji3d_laptop, "Laptop"),
    Ledger(R.drawable.emoji3d_ledger, "Ledger"),
    LightBulb(R.drawable.emoji3d_light_bulb, "Light bulb"),
    Link(R.drawable.emoji3d_link, "Link"),
    Locked(R.drawable.emoji3d_locked, "Locked"),
    Magnifier(R.drawable.emoji3d_magnifier, "Magnifying glass tilted left"),
    Medal1st(R.drawable.emoji3d_medal_1st, "1st place medal"),
    Memo(R.drawable.emoji3d_memo, "Memo"),
    MobilePhone(R.drawable.emoji3d_mobile_phone, "Mobile phone"),
    MusicalNotes(R.drawable.emoji3d_musical_notes, "Musical notes"),
    NerdFace(R.drawable.emoji3d_nerd_face, "Nerd face"),
    NightStars(R.drawable.emoji3d_night_stars, "Night with stars"),
    Notebook(R.drawable.emoji3d_notebook, "Notebook"),
    OpenBook(R.drawable.emoji3d_open_book, "Open book"),
    OpenFolder(R.drawable.emoji3d_open_folder, "Open file folder"),
    OrangeBook(R.drawable.emoji3d_orange_book, "Orange book"),
    Package(R.drawable.emoji3d_package, "Package"),
    PageFacingUp(R.drawable.emoji3d_page_facing_up, "Page facing up"),
    Paperclip(R.drawable.emoji3d_paperclip, "Paperclip"),
    PartyPopper(R.drawable.emoji3d_party_popper, "Party popper"),
    Pencil(R.drawable.emoji3d_pencil, "Pencil"),
    Pushpin(R.drawable.emoji3d_pushpin, "Pushpin"),
    Rainbow(R.drawable.emoji3d_rainbow, "Rainbow"),
    RedHeart(R.drawable.emoji3d_red_heart, "Red heart"),
    Rocket(R.drawable.emoji3d_rocket, "Rocket"),
    Scroll(R.drawable.emoji3d_scroll, "Scroll"),
    Seedling(R.drawable.emoji3d_seedling, "Seedling"),
    SleepingFace(R.drawable.emoji3d_sleeping_face, "Sleeping face"),
    SmilingFace(R.drawable.emoji3d_smiling_face, "Smiling face with smiling eyes"),
    Sparkles(R.drawable.emoji3d_sparkles, "Sparkles"),
    SpeechBalloon(R.drawable.emoji3d_speech_balloon, "Speech balloon"),
    SportsMedal(R.drawable.emoji3d_sports_medal, "Sports medal"),
    Star(R.drawable.emoji3d_star, "Star"),
    StarStruck(R.drawable.emoji3d_star_struck, "Star-struck"),
    Sun(R.drawable.emoji3d_sun, "Sun"),
    SunBehindCloud(R.drawable.emoji3d_sun_behind_cloud, "Sun behind cloud"),
    SunglassesFace(R.drawable.emoji3d_sunglasses_face, "Smiling face with sunglasses"),
    Sunrise(R.drawable.emoji3d_sunrise, "Sunrise"),
    Teacher(R.drawable.emoji3d_teacher, "Teacher"),
    ThinkingFace(R.drawable.emoji3d_thinking_face, "Thinking face"),
    ThumbsUp(R.drawable.emoji3d_thumbs_up, "Thumbs up"),
    Trophy(R.drawable.emoji3d_trophy, "Trophy"),
    Warning(R.drawable.emoji3d_warning, "Warning"),
    Wastebasket(R.drawable.emoji3d_wastebasket, "Wastebasket"),
    WavingHand(R.drawable.emoji3d_waving_hand, "Waving hand"),
    WritingHand(R.drawable.emoji3d_writing_hand, "Writing hand");
}

/** A 3D emoji with an optional soft contact shadow (like iOS stickers sitting on glass). */
@Composable
fun Emoji3D(e: E3, size: Dp = 24.dp, modifier: Modifier = Modifier, contentDescription: String? = null, shadow: Boolean = size >= 40.dp) {
    val m = if (shadow) modifier.drawBehind {
        val r = this.size.minDimension
        drawOval(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent), center = Offset(this.size.width / 2f, this.size.height * 0.94f), radius = r * 0.42f),
            topLeft = Offset(this.size.width * 0.12f, this.size.height * 0.84f), size = androidx.compose.ui.geometry.Size(this.size.width * 0.76f, this.size.height * 0.2f),
        )
    } else modifier
    Image(androidx.compose.ui.graphics.ImageBitmap.imageResource(e.res), contentDescription, m.size(size), filterQuality = FilterQuality.High)
}
