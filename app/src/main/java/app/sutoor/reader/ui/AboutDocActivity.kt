package app.sutoor.reader.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.data.Book
import app.sutoor.reader.reader.ReaderActivity
import app.sutoor.reader.reader.TextActions
import kotlinx.coroutines.launch

/** About Document opened from the reader's ⋮ menu (the library shows the same screen inline). */
class AboutDocActivity : AppCompatActivity() {
    private var pending: Pair<Book, FileOp>? = null
    private val pickTarget = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val op = pending; pending = null
        if (uri == null || op == null) return@registerForActivityResult
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        lifecycleScope.launch { val ok = app.library.copyTo(op.first, uri, op.second == FileOp.MOVE); Toast.makeText(this@AboutDocActivity, if (ok) R.string.done else R.string.op_failed, Toast.LENGTH_SHORT).show() }
    }
    private val rename = mutableStateOf<Book?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent.getLongExtra("id", -1)
        setContent {
            val s by app.prefs.app.collectAsState()
            SutoorTheme(appTheme = s.appTheme, dynamic = s.dynamicColor, accent = s.accent) {
                AboutDocScreen(id, onBack = { finish() }, onRead = { finish() }, actions = LibraryActions(
                    open = { finish() }, pickFile = {}, pickFolder = {}, grantAll = {}, rescan = {},
                    shareFiles = { l -> l.firstOrNull()?.let { b ->
                        val u = runCatching { app.library.shareUri(b) }.getOrNull() ?: return@let
                        TextActions.start(this, Intent.createChooser(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, u).setType(app.library.mimeOf(b)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), getString(R.string.share_file)))
                    } },
                    fileOp = { b, op ->
                        when (op) {
                            FileOp.MOVE, FileOp.COPY -> { pending = b to op; pickTarget.launch(null) }
                            FileOp.RENAME -> rename.value = b
                            FileOp.DELETE -> lifecycleScope.launch { app.library.deleteFile(b); finishAffinity(); startActivity(Intent(this@AboutDocActivity, MainActivity::class.java)) }
                        }
                    },
                    openAnnotation = { a -> startActivity(ReaderActivity.intent(this, a.bookId, a.locator).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); finish() },
                ))
                rename.value?.let { b ->
                    TextInputDialog(stringResource(R.string.rename_file), b.fileName, { rename.value = null }) { n -> if (n.isNotBlank()) lifecycleScope.launch { app.library.rename(b, n) } }
                }
            }
        }
    }
}
