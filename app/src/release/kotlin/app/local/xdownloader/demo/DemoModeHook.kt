package app.local.xdownloader.demo

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import app.local.xdownloader.viewmodel.XDownloaderViewModel

object DemoModeHook {

    fun applyDemoState(intent: Intent?, viewModel: XDownloaderViewModel): Boolean = false

    fun loadAssetBitmap(context: Context, uri: String?): ImageBitmap? = null
}
