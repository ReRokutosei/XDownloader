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
import androidx.annotation.StringRes
import app.local.xdownloader.R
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

enum class HeightAlignMode(@StringRes val labelRes: Int) {
    MIN(R.string.align_min_height),
    MAX(R.string.align_max_height),
}

enum class StitchRotation(val degrees: Int) {
    ROTATE_LEFT_90(-90),
    NONE(0),
    ROTATE_RIGHT_90(90);

    val swapsDimensions: Boolean get() = this != NONE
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
    val scaledDims: List<ImageDim>,
    val estimatedBytes: Long,
    val rotation: StitchRotation = StitchRotation.NONE,
) {
    val outputWidth: Long get() = if (rotation.swapsDimensions) totalHeight else totalWidth
    val outputHeight: Long get() = if (rotation.swapsDimensions) totalWidth else totalHeight
}

object ImageStitcher {

    fun plan(
        dims: List<ImageDim>,
        alignMode: HeightAlignMode,
        rotation: StitchRotation = StitchRotation.NONE,
    ): StitchPlan? {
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
            scaledDims = scaled,
            estimatedBytes = estBytes,
            rotation = rotation,
        )
    }

    fun validatePlan(
        context: Context,
        plan: StitchPlan,
        format: StitchOutputFormat,
    ): String? {
        if (plan.outputWidth > Int.MAX_VALUE || plan.outputHeight > Int.MAX_VALUE) {
            return context.getString(R.string.error_stitch_dimension_limit, plan.outputWidth, plan.outputHeight)
        }
        if (plan.outputWidth > format.maxDimension || plan.outputHeight > format.maxDimension) {
            return context.getString(R.string.error_stitch_format_limit, format.label, format.maxDimension)
        }
        val maxBytes = calculateMemoryLimitBytes(context)
        if (plan.estimatedBytes > maxBytes) {
            val needMb = plan.estimatedBytes / (1024 * 1024)
            val limitMb = maxBytes / (1024 * 1024)
            return context.getString(R.string.error_stitch_memory_limit, needMb, limitMb)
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

    fun readImageDimensions(context: Context, file: File): ImageDim {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) {
            throw IllegalStateException(context.getString(R.string.error_read_image_dimensions, file.name))
        }
        return ImageDim(opts.outWidth, opts.outHeight)
    }

    suspend fun stitchToMediaStore(
        context: Context,
        files: List<File>,
        format: StitchOutputFormat,
        quality: Int,
        alignMode: HeightAlignMode,
        rotation: StitchRotation = StitchRotation.NONE,
        fileName: String,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit,
    ): Uri = withContext(Dispatchers.Default) {
        if (files.size < 2) {
            throw IllegalArgumentException(context.getString(R.string.error_stitch_min_images))
        }

        val realDims = files.map { readImageDimensions(context, it) }
        val plan = plan(realDims, alignMode, rotation)
            ?: throw IllegalStateException(context.getString(R.string.error_stitch_calc_size))

        validatePlan(context, plan, format)?.let { reason ->
            throw IllegalStateException(reason)
        }

        val totalW = plan.totalWidth.toInt()
        val totalH = plan.totalHeight.toInt()
        val outputW = plan.outputWidth.toInt()
        val outputH = plan.outputHeight.toInt()

        onStatus(context.getString(R.string.status_stitching))
        val result = Bitmap.createBitmap(outputW, outputH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(result)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            try {
                canvas.save()
                when (rotation) {
                    StitchRotation.ROTATE_RIGHT_90 -> {
                        canvas.translate(totalH.toFloat(), 0f)
                        canvas.rotate(90f)
                    }
                    StitchRotation.ROTATE_LEFT_90 -> {
                        canvas.translate(0f, totalW.toFloat())
                        canvas.rotate(-90f)
                    }
                    StitchRotation.NONE -> Unit
                }
                var currentX = 0
                val decodeOpts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                for (i in files.indices) {
                    val file = files[i]
                    val targetDim = plan.scaledDims[i]
                    val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                        ?: throw IllegalStateException(context.getString(R.string.error_stitch_decode_failed, i + 1))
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
                canvas.restore()
            } finally {
                canvas.setBitmap(null)
            }

            onStatus(context.getString(R.string.status_encoding))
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
            ?: throw IllegalStateException(context.getString(R.string.error_create_mediastore_image))
        try {
            val out = resolver.openOutputStream(uri)
                ?: throw IllegalStateException(context.getString(R.string.error_open_output_stream))
            val ok = out.use { stream ->
                bitmap.compress(format.toCompressFormat(), quality, stream)
            }
            if (!ok) {
                throw IllegalStateException(context.getString(R.string.error_image_encode_failed))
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
