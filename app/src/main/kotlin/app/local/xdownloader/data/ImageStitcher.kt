package app.local.xdownloader.data

import android.app.ActivityManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

enum class StitchOutputFormat(
    val code: Int,
    val label: String,
    val extension: String,
    val mimeType: String,
    val maxDimension: Long,
    val supportsQuality: Boolean,
) {
    PNG(0, "PNG", "png", "image/png", Int.MAX_VALUE.toLong(), false),
    JPEG(1, "JPG", "jpg", "image/jpeg", 65_535L, true),
    WEBP(2, "WebP", "webp", "image/webp", 16_383L, true);

    fun toCompressFormat(): Bitmap.CompressFormat = when (this) {
        PNG -> Bitmap.CompressFormat.PNG
        JPEG -> Bitmap.CompressFormat.JPEG
        WEBP -> Bitmap.CompressFormat.WEBP_LOSSY
    }

    companion object {
        fun fromCode(code: Int): StitchOutputFormat =
            entries.firstOrNull { it.code == code } ?: PNG
    }
}

enum class HeightAlignMode(val label: String) {
    MIN("最小高度"),
    MAX("最大高度"),
}

data class ImageDim(
    val width: Int,
    val height: Int,
) {
    init {
        require(width > 0 && height > 0) { "Invalid image dimensions: ${width}x${height}" }
    }
}

data class StitchPlan(
    val totalWidth: Long,
    val totalHeight: Long,
    val hasHeightMismatch: Boolean,
    val targetHeight: Int,
    val scaledDims: List<ImageDim>,
    val estimatedBytes: Long,
)

object ImageStitcher {

    fun plan(dims: List<ImageDim>, alignMode: HeightAlignMode): StitchPlan? {
        if (dims.isEmpty()) return null
        val minH = dims.minOf { it.height }
        val maxH = dims.maxOf { it.height }
        val hasMismatch = minH != maxH
        val targetH = if (!hasMismatch) {
            minH
        } else {
            when (alignMode) {
                HeightAlignMode.MIN -> minH
                HeightAlignMode.MAX -> maxH
            }
        }
        val scaled = if (!hasMismatch) {
            dims
        } else {
            dims.map { d ->
                if (d.height == targetH) {
                    d
                } else {
                    val w = (d.width.toDouble() * targetH.toDouble() / d.height.toDouble())
                        .roundToInt()
                        .coerceAtLeast(1)
                    ImageDim(w, targetH)
                }
            }
        }
        val totalW = scaled.sumOf { it.width.toLong() }
        val totalH = targetH.toLong()
        val estBytes = totalW * totalH * 4L
        return StitchPlan(
            totalWidth = totalW,
            totalHeight = totalH,
            hasHeightMismatch = hasMismatch,
            targetHeight = targetH,
            scaledDims = scaled,
            estimatedBytes = estBytes,
        )
    }

    fun validatePlan(
        context: Context,
        plan: StitchPlan,
        format: StitchOutputFormat,
    ): String? {
        if (plan.totalWidth > Int.MAX_VALUE || plan.totalHeight > Int.MAX_VALUE) {
            return "尺寸超出限制 (${plan.totalWidth}×${plan.totalHeight})"
        }
        if (plan.totalWidth > format.maxDimension || plan.totalHeight > format.maxDimension) {
            return "超出 ${format.label} 上限 ${format.maxDimension}px"
        }
        val maxBytes = calculateMemoryLimitBytes(context)
        if (plan.estimatedBytes > maxBytes) {
            val needMb = plan.estimatedBytes / (1024 * 1024)
            val limitMb = maxBytes / (1024 * 1024)
            return "内存需求过大 (${needMb}MB / 上限 ${limitMb}MB)"
        }
        return null
    }

    private fun calculateMemoryLimitBytes(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return 512L * 1024L * 1024L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val availBudget = (info.availMem * 0.6).toLong()
        val hardCap = 768L * 1024L * 1024L
        return minOf(availBudget, hardCap).coerceAtLeast(256L * 1024L * 1024L)
    }

    fun readImageDimensions(file: File): ImageDim {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) {
            throw IllegalStateException("无法读取图片尺寸: ${file.name}")
        }
        return ImageDim(opts.outWidth, opts.outHeight)
    }

    suspend fun stitchToMediaStore(
        context: Context,
        files: List<File>,
        format: StitchOutputFormat,
        quality: Int,
        alignMode: HeightAlignMode,
        fileName: String,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit,
    ): Uri = withContext(Dispatchers.Default) {
        if (files.size < 2) {
            throw IllegalArgumentException("至少需要 2 张图片")
        }

        val realDims = files.map { readImageDimensions(it) }
        val plan = plan(realDims, alignMode)
            ?: throw IllegalStateException("无法计算拼接尺寸")

        validatePlan(context, plan, format)?.let { reason ->
            throw IllegalStateException(reason)
        }

        val totalW = plan.totalWidth.toInt()
        val totalH = plan.totalHeight.toInt()

        onStatus("拼接中")
        val result = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(result)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            try {
                var currentX = 0
                val decodeOpts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                for (i in files.indices) {
                    val file = files[i]
                    val targetDim = plan.scaledDims[i]
                    val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                        ?: throw IllegalStateException("解码图片失败: #${i + 1}")
                    try {
                        if (decoded.width == targetDim.width && decoded.height == targetDim.height) {
                            canvas.drawBitmap(decoded, currentX.toFloat(), 0f, null)
                        } else {
                            val dst = Rect(currentX, 0, currentX + targetDim.width, targetDim.height)
                            canvas.drawBitmap(decoded, null, dst, paint)
                        }
                        currentX += targetDim.width
                    } finally {
                        if (!decoded.isRecycled) {
                            decoded.recycle()
                        }
                    }
                    onProgress((i + 1).toFloat() / files.size.toFloat() * 0.7f)
                }
            } finally {
                canvas.setBitmap(null)
            }

            onStatus("编码中")
            withContext(Dispatchers.IO) {
                saveBitmapToMediaStore(
                    context = context,
                    bitmap = result,
                    format = format,
                    quality = quality.coerceIn(1, 100),
                    fileName = fileName,
                ).also {
                    onProgress(1f)
                }
            }
        } finally {
            if (!result.isRecycled) {
                result.recycle()
            }
        }
    }

    private fun saveBitmapToMediaStore(
        context: Context,
        bitmap: Bitmap,
        format: StitchOutputFormat,
        quality: Int,
        fileName: String,
    ): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/XDownloader")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("无法创建 MediaStore 图片条目")
        try {
            val out = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("无法打开输出流")
            val ok = out.use { stream ->
                bitmap.compress(format.toCompressFormat(), quality, stream)
            }
            if (!ok) {
                throw IllegalStateException("图片编码失败")
            }
            val done = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
            return uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }
}
