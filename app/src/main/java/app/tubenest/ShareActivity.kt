package app.tubenest

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.ui.DownloadSheet
import app.tubenest.ui.TubeNestTheme
import app.tubenest.ui.useFastestRefreshRate

/** Opens from YouTube's Share menu: only the quality sheet, with YouTube still visible behind it. */
class ShareActivity : ComponentActivity() {
    private var text by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useFastestRefreshRate()
        text = intent.getStringExtra(Intent.EXTRA_TEXT)
        setContent {
            val settings by App.of(this).settings.flow.collectAsStateWithLifecycle(null)
            val s = settings ?: return@setContent
            TubeNestTheme(s) {
                key(text) {
                    DownloadSheet(text, s) { queued ->
                        if (queued > 0) Toast.makeText(this, if (queued == 1) "Downloading. Follow it in your notifications." else "Downloading $queued files. Follow them in your notifications.", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
            }
        }
    }

    /** Another video was shared while the sheet was still open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        text = intent.getStringExtra(Intent.EXTRA_TEXT)
    }

    override fun onStart() {
        super.onStart()
        App.of(this).queue.onAppVisible()
    }
}
