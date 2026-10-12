package app.sutoor.reader.library.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.library.TrackA
import app.sutoor.reader.privacy.PrivacyGate
import app.sutoor.reader.privacy.ui.*
import app.sutoor.reader.sync.ui.*
import app.sutoor.reader.ui.SutoorTheme
import app.sutoor.reader.ui.glass.E3

/**
 * [track-a] Host of every Track A screen (library tools, formats, sync & backup, privacy). Opened from the drawer /
 * settings hook with a start page; pages form a simple back stack.
 */
class TrackAActivity : AppCompatActivity() {
    companion object {
        fun intent(c: Context, page: String = "hub") = Intent(c, TrackAActivity::class.java).putExtra("page", page)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val start = intent.getStringExtra("page") ?: "hub"
        setContent {
            val s by app.prefs.app.collectAsState()
            SutoorTheme(appTheme = s.appTheme, dynamic = s.dynamicColor, accent = s.accent) {
                var stack by rememberSaveable { mutableStateOf(listOf(start)) }
                val go: (String) -> Unit = { stack = stack + it }
                val back: () -> Unit = { if (stack.size > 1) stack = stack.dropLast(1) else finish() }
                BackHandler { back() }
                Page(stack.last(), go, back)
            }
        }
    }

    @Composable
    private fun Page(page: String, go: (String) -> Unit, back: () -> Unit) {
        when (page.substringBefore(':')) {
            "hub" -> HubScreen(go, back)
            "folders" -> FoldersRoute(back, page.substringAfter(':', ""))
            "duplicates" -> DuplicatesRoute(back)
            "smart" -> SmartRoute(back)
            "tags" -> TagsRoute(back)
            "search" -> SearchRoute(back)
            "profiles" -> ProfilesRoute(back)
            "readinglist" -> ReadingListRoute(back)
            "covers" -> CoversRoute(back)
            "archive" -> ArchiveRoute(back)
            "backup" -> BackupRoute(back)
            "sync" -> SyncRoute(back)
            "wifi" -> WifiRoute(back)
            "opds" -> OpdsRoute(back)
            "import" -> ImportOtherRoute(back)
            "privacy" -> PrivacyRoute(go, back)
            "vault" -> VaultRoute(back)
            "kids" -> KidsRoute(back)
            "mydata" -> MyDataRoute(back)
            else -> HubScreen(go, back)
        }
    }

    override fun onStop() {
        super.onStop()
        // the private shelf locks again when the app leaves the screen (#128)
        if (!isChangingConfigurations && TrackA.ready && TrackA.prefs.s.value.lockHiddenShelf) PrivacyGate.hiddenUnlocked = false
    }
}

/** Entry hub: every Track A feature in four groups. */
@Composable
fun HubScreen(go: (String) -> Unit, back: () -> Unit) {
    AScreen(stringResource(R.string.a_hub_title), back) {
        AGroup(stringResource(R.string.a_g_library)) {
            ARow(stringResource(R.string.a_search_all), stringResource(R.string.a_search_all_sub), E3.Magnifier) { go("search") }
            ARow(stringResource(R.string.a_folders), stringResource(R.string.a_folders_sub), E3.OpenFolder) { go("folders") }
            ARow(stringResource(R.string.a_smart), stringResource(R.string.a_smart_sub), E3.Sparkles) { go("smart") }
            ARow(stringResource(R.string.a_tags), stringResource(R.string.a_tags_sub), E3.Label) { go("tags") }
            ARow(stringResource(R.string.a_duplicates), stringResource(R.string.a_duplicates_sub), E3.CardIndexDividers) { go("duplicates") }
            ARow(stringResource(R.string.a_profiles), stringResource(R.string.a_profiles_sub), E3.SmilingFace) { go("profiles") }
            ARow(stringResource(R.string.a_readinglist), stringResource(R.string.a_readinglist_sub), E3.Scroll) { go("readinglist") }
            ARow(stringResource(R.string.a_ol), stringResource(R.string.a_ol_sub), E3.ArtistPalette) { go("covers") }
        }
        AGroup(stringResource(R.string.a_g_formats)) {
            ARow(stringResource(R.string.a_archive), stringResource(R.string.a_archive_sub), E3.Package) { go("archive") }
        }
        AGroup(stringResource(R.string.a_g_sync)) {
            ARow(stringResource(R.string.a_backup), stringResource(R.string.a_backup_sub), E3.InboxTray) { go("backup") }
            ARow(stringResource(R.string.a_sync), stringResource(R.string.a_sync_sub), E3.Cloud) { go("sync") }
            ARow(stringResource(R.string.a_wifi), stringResource(R.string.a_wifi_sub), E3.Laptop) { go("wifi") }
            ARow(stringResource(R.string.a_opds), stringResource(R.string.a_opds_sub), E3.Globe) { go("opds") }
            ARow(stringResource(R.string.a_import), stringResource(R.string.a_import_sub), E3.Link) { go("import") }
        }
        AGroup(stringResource(R.string.a_g_privacy)) {
            ARow(stringResource(R.string.a_privacy), stringResource(R.string.a_privacy_sub), E3.Locked) { go("privacy") }
            ARow(stringResource(R.string.a_mydata), stringResource(R.string.a_mydata_sub), E3.Eye) { go("mydata") }
        }
    }
}
