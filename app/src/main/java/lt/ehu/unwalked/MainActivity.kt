package lt.ehu.unwalked

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import java.io.File
import lt.ehu.unwalked.core.error.launchCatching
import lt.ehu.unwalked.core.ui.theme.DarkColors
import lt.ehu.unwalked.core.ui.theme.LightColors
import lt.ehu.unwalked.core.ui.theme.UnwalkedTheme
import lt.ehu.unwalked.data.feedback.VisitQuestions
import lt.ehu.unwalked.data.settings.ThemeMode
import lt.ehu.unwalked.navigation.UnwalkedApp
import timber.log.Timber

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(LightColors.background.toArgb(), DarkColors.background.toArgb()),
            navigationBarStyle = SystemBarStyle.auto(LightColors.panel.toArgb(), DarkColors.panel.toArgb()),
        )
        super.onCreate(savedInstanceState)
        val container = (application as UnwalkedApplication).container
        if (BuildConfig.DEBUG) importTrack(container, intent)
        askVisit(container, intent)
        setContent {
            val mode by container.preferences.theme.collectAsStateWithLifecycle()
            val dark = when (mode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(DarkColors.background.toArgb()) else SystemBarStyle.light(LightColors.background.toArgb(), DarkColors.background.toArgb()),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(DarkColors.panel.toArgb()) else SystemBarStyle.light(LightColors.panel.toArgb(), DarkColors.panel.toArgb()),
                )
            }
            UnwalkedTheme(dark) {
                UnwalkedApp(container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (BuildConfig.DEBUG) importTrack((application as UnwalkedApplication).container, intent)
        askVisit((application as UnwalkedApplication).container, intent)
    }

    private fun askVisit(container: AppContainer, intent: Intent) {
        if (intent.hasExtra(VisitQuestions.EXTRA_PLACE)) container.askVisit.value = intent.getLongExtra(VisitQuestions.EXTRA_PLACE, 0L)
    }

    private fun importTrack(container: AppContainer, intent: Intent) {
        val name = intent.getStringExtra(EXTRA_IMPORT_TRACK) ?: return
        val file = File(filesDir, name)
        if (!file.exists()) return
        lifecycleScope.launchCatching(container.errors) {
            val imported = container.history.importTrack(file.inputStream(), intent.getStringExtra(EXTRA_SOURCE) ?: "import")
            Timber.i("Imported %d fixes from %s", imported, name)
            if (imported > 0) container.dataVersion.value++
            Toast.makeText(this@MainActivity, "Imported $imported points", Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val EXTRA_IMPORT_TRACK = "import_track"
        const val EXTRA_SOURCE = "source"
    }
}
