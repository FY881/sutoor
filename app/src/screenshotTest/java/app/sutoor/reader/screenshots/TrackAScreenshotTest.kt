package app.sutoor.reader.screenshots

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.BookFormat
import app.sutoor.reader.formats.Archives
import app.sutoor.reader.library.*
import app.sutoor.reader.library.ui.*
import app.sutoor.reader.privacy.SettingsA
import app.sutoor.reader.privacy.ui.*
import app.sutoor.reader.sync.ImportOther
import app.sutoor.reader.sync.Opds
import app.sutoor.reader.sync.ui.*
import app.sutoor.reader.ui.SutoorTheme
import app.sutoor.reader.ui.glass.GlassBackdrop
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun b(id: Long, title: String, author: String?, f: BookFormat = BookFormat.EPUB, p: Double = 0.0, path: String = "/storage/emulated/0/Books", size: Long = 820_000) = Book(
    id = id, key = "k$id", uri = "file://$path/$title.${f.name.lowercase()}", fileName = "$title.${f.name.lowercase()}", title = title, author = author, format = f,
    size = size, folder = path.substringAfterLast('/'), addedAt = id, lastReadAt = if (p > 0) id * 10 else 0, progression = p, locator = null, favorite = false,
    toRead = false, haveRead = false, coverPath = null, missing = false,
)

private val sample = listOf(
    b(1, "مقدمة ابن خلدون", "ابن خلدون", p = 0.42, path = "/storage/emulated/0/Books/تراث"),
    b(2, "الأيام", "طه حسين", p = 0.9, path = "/storage/emulated/0/Books/تراث"),
    b(3, "أولاد حارتنا", "نجيب محفوظ", BookFormat.FB2, path = "/storage/emulated/0/Books/روايات"),
    b(4, "The Call of the Wild", "Jack London", path = "/storage/emulated/0/Books"),
    b(5, "Relativity", "Albert Einstein", BookFormat.PDF, 0.6, path = "/storage/emulated/0/Download"),
    b(6, "ألف ليلة وليلة — الجزء الأول من الحكايات", null, BookFormat.MOBI, path = "/storage/emulated/0/Books/روايات"),
)

/**
 * [track-a] Screenshots of every Track A screen (library tools, formats, sync/backup, privacy), Arabic RTL in the
 * teal and light themes, plus an English pass. Pure screen composables fed with sample data.
 */
abstract class TrackAShots {
    @get:Rule val compose = createComposeRule()
    private var current by mutableStateOf<Pair<String, @Composable () -> Unit>?>(null)
    private var started = false
    abstract val suffix: String
    open val themes = listOf("teal", "light")

    protected fun shot(name: String, content: @Composable () -> Unit) {
        for (t in themes) {
            current = "${name}_$t" to { SutoorTheme(appTheme = t) { content() } }
            if (!started) { started = true; compose.setContent { current?.let { (n, c) -> key(n) { c() } } } }
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/a_${name}_$t$suffix.png")
        }
    }

    private val st = SettingsA(appLock = true, offline = false, autoBackup = "weekly", backupTree = "x", lastBackupAt = System.currentTimeMillis() - 3_600_000)

    @Test fun hub() = shot("hub") { HubScreen({}, {}) }

    @Test fun folders() {
        val root = FolderTree.build(sample)
        shot("folders") { FoldersScreen(root, FolderTree.find(root, "/storage/emulated/0/Books")!!, "الأيام", true, {}, {}, {}, {}, {}, {}, {}, {}) }
    }

    @Test fun duplicates() = shot("duplicates") { DuplicatesScreen(listOf(listOf(sample[1], sample[1].copy(id = 9, progression = 0.1, uri = "file:///storage/emulated/0/Download/الأيام.epub"))), null, {}) {} }

    @Test fun smart() {
        val list = SmartRules.presets.take(3).mapIndexed { i, (_, r) -> SmartCollection(i + 1L, listOf("بدأتها ولم أنهها", "أُضيفت هذا الشهر", "قصص مصوّرة")[i], r) }
        shot("smart") { SmartScreen(list, mapOf(1L to 4, 2L to 12, 3L to 0), {}, {}, {}, {}) }
    }

    @Test fun tags() = shot("tags") { TagsScreen(listOf(Tag(1, "فلسفة", 9, 7), Tag(2, "للمراجعة", 1, 3), Tag(3, "Classics", 7, 12), Tag(4, "هدايا", 4, 2)), {}, {}, {}, {}) }

    @Test fun search() {
        val hits = listOf(SearchHit("book", 2, 2, ""), SearchHit("book", 1, 1, ""), SearchHit("highlight", 11, 1, "…الاجتماع [الإنساني] ضروري…"), SearchHit("note", 12, 2, "فكرة عن [الأيام] والطفولة"))
        shot("search") { SearchScreen("الايام", {}, hits, sample.associateBy { it.id }, false, {}) {} }
    }

    @Test fun profiles() = shot("profiles") { ProfilesScreen(listOf(Profile(1, "سارة", "🦊", 3, false), Profile(2, "يوسف", "🚀", 6, true)), 1, {}, {}, {}, {}) }

    @Test fun readingList() = shot("readinglist") { ReadingListScreen(listOf("fav" to "المفضلة", "toread" to "للقراءة", "col:1" to "روايات عربية"), {}, {}, {}, {}) }

    @Test fun archive() = shot("archive") {
        ArchiveScreen("x" to listOf(Archives.Entry("كتب/الأيام.epub", 640_000, false), Archives.Entry("كتب/Relativity.pdf", 1_300_000, false), Archives.Entry("readme.txt", 1200, false), Archives.Entry("cover.jpg", 90_000, false)), null, {}, {}, {}) {}
    }

    @Test fun backup() = shot("backup") { BackupScreen("weekly", true, "Sutoor Backups", 5, st.lastBackupAt, false, {}, {}, {}, {}, {}, {}, {}) }

    @Test fun sync() = shot("sync") { SyncScreen("https://cloud.example.com/remote.php/dav/files/omar", {}, "omar", {}, "••••••••", {}, "••••••••••", {}, 0, "تمت المزامنة: 42 كتاب، 118 اقتباس", false, false, {}) {} }

    @Test fun wifi() = shot("wifi") { WifiScreen("http://192.168.1.23:8080/?k=k7m2qa", true, listOf("الأيام.epub", "Relativity.pdf"), false, {}, {}, {}) }

    @Test fun opds() {
        val feed = Opds.Feed("Project Gutenberg", listOf(
            Opds.Entry("1", "Popular", null, null, null, Opds.Link("u", "subsection", "application/atom+xml", null), emptyList(), null),
            Opds.Entry("2", "Pride and Prejudice", "Jane Austen", "A novel of manners…", "en", null, listOf(Opds.Link("u", "http://opds-spec.org/acquisition", "application/epub+zip", null)), null),
            Opds.Entry("3", "ألف ليلة وليلة", "مجهول", "حكايات شهرزاد", "ar", null, listOf(Opds.Link("u", "http://opds-spec.org/acquisition", "application/pdf", null)), null),
        ), "next", "t{searchTerms}", null)
        shot("opds_catalogs") { OpdsScreen(Opds.defaults, null, false, null, "", {}, false, {}, {}, {}, {}, {}, {}) {} }
        shot("opds_feed") { OpdsScreen(Opds.defaults, feed, false, null, "", {}, false, {}, {}, {}, {}, {}, {}) {} }
    }

    @Test fun importOther() = shot("import") {
        ImportOtherScreen(ImportOther.Found("moon+", List(14) { ImportOther.Progress("b$it", 0.5) }, emptyList()) to ImportOther.Result(11, 37, listOf("Dune.epub", "Snow.fb2")), false, {}) {}
    }

    @Test fun privacy() = shot("privacy") { PrivacyScreen(st, true, 3, false, 2, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }

    @Test fun vault() = shot("vault") { VaultScreen(sample.take(2), {}, {}, {}, {}) }

    @Test fun kids() = shot("kids") { KidsScreen(false, 6, true, {}, {}, {}, {}) }

    @Test fun myData() = shot("mydata") {
        MyDataScreen(st, mapOf("books" to 214, "annotations" to 532, "collections" to 6, "smart_collections" to 3, "profiles" to 2),
            listOf(NetEvent(System.currentTimeMillis() - 600_000, "www.gutenberg.org", "opds:download", 734_000), NetEvent(System.currentTimeMillis() - 7_200_000, "cloud.example.com", "sync:webdav", 18_200)), {}, {}, {}) {}
    }

    @Test fun generatedCovers() = shot("covers") {
        GlassBackdrop {
            Column(Modifier.padding(16.dp).statusBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                sample.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { GeneratedCover(it.title, it.author, null, Modifier.size(110.dp, 165.dp)) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { sample.forEach { GeneratedCover(it.title, it.author, null, Modifier.size(48.dp, 72.dp), compact = true) } }
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-w411dp-h891dp-xxhdpi")
class TrackAScreenshotTest : TrackAShots() { override val suffix = "" }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TrackAScreenshotEnTest : TrackAShots() { override val suffix = "_en"; override val themes = listOf("light") }
