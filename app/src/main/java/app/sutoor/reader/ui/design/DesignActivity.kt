package app.sutoor.reader.ui.design

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.sutoor.reader.app
import app.sutoor.reader.ui.SutoorTheme

/** Track E hub: themes, custom theme, icons, motion & haptics, modes, surprises. */
class DesignActivity : AppCompatActivity() {
    companion object {
        fun intent(c: Context, page: String = "root") = Intent(c, DesignActivity::class.java).putExtra("page", page)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val page = intent.getStringExtra("page") ?: "root"
        setContent {
            val s by app.prefs.app.collectAsState()
            SutoorTheme(appTheme = s.appTheme, dynamic = s.dynamicColor, accent = s.accent) { DesignHub(initialPage = page, onBack = { finish() }) }
        }
    }
}
