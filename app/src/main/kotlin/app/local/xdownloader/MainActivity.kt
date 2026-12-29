package app.local.xdownloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import app.local.xdownloader.demo.DemoModeHook
import app.local.xdownloader.ui.XDownloaderApp
import app.local.xdownloader.ui.monochromeColors
import app.local.xdownloader.viewmodel.XDownloaderViewModel
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

class MainActivity : ComponentActivity() {

    private val viewModel: XDownloaderViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false

        if (savedInstanceState == null) {
            handleShareIntent(intent)
        }

        setContent {
            val isDark = isSystemInDarkTheme()
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
            val lightColors = remember { monochromeColors(isDark = false) }
            val darkColors = remember { monochromeColors(isDark = true) }
            val themeController = remember(isDark, lightColors, darkColors) {
                ThemeController(
                    colorSchemeMode = ColorSchemeMode.System,
                    lightColors = lightColors,
                    darkColors = darkColors,
                    isDark = isDark,
                )
            }
            MiuixTheme(controller = themeController) {
                XDownloaderApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (DemoModeHook.applyDemoState(intent, viewModel)) {
            return
        }
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                viewModel.handleIncomingText(sharedText)
            }
        }
    }
}
