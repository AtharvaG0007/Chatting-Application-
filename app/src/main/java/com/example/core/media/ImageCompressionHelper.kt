package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class NormalizedPoint(val x: Float, val y: Float)

data class DoodleStroke(
    val colorArgb: Int,
    val points: List<NormalizedPoint>
)

data class StickerStamp(
    val id: String = UUID.randomUUID().toString(),
    val emoji: String,
    val normX: Float,
    val normY: Float
)

enum class CameraFilter(val label: String, val matrixValues: FloatArray) {
    Normal(
        "Normal",
        floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    Mocha(
        "Mocha",
        floatArrayOf(
            1.08f, 0.06f, 0f, 0f, 8f,
            0.04f, 0.96f, 0f, 0f, 2f,
            0f, 0f, 0.84f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    Golden(
        "Golden",
        floatArrayOf(
            1.18f, 0.08f, 0f, 0f, 12f,
            0.04f, 1.06f, 0f, 0f, 4f,
            0f, 0f, 0.82f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    Noir(
        "Noir",
        floatArrayOf(
            0.33f, 0.59f, 0.11f, 0f, -8f,
            0.33f, 0.59f, 0.11f, 0f, -8f,
            0.33f, 0.59f, 0.11f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    Vintage(
        "Vintage",
        floatArrayOf(
            0.95f, 0.25f, 0.1f, 0f, 10f,
            0.15f, 0.88f, 0.08f, 0f, 6f,
            0.08f, 0.15f, 0.72f, 0f, 2f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    Emerald(
        "Emerald",
        floatArrayOf(
            0.86f, 0f, 0.04f, 0f, -6f,
            0.05f, 1.12f, 0.06f, 0f, 6f,
            0f, 0.08f, 1.02f, 0f, 4f,
            0f, 0f, 0f, 1f, 0f
        )
    ),
    Dreamy(
        "Dreamy",
        floatArrayOf(
            1.08f, 0.04f, 0.12f, 0f, 8f,
            0.02f, 0.96f, 0.08f, 0f, 4f,
            0.1f, 0.06f, 1.16f, 0f, 14f,
            0f, 0f, 0f, 1f, 0f
        )
    )
}

object ImageCompressionHelper {
    private const val MAX_DIM_PX = 460
    private const val MAX_BASE64_LENGTH = 82_000

    suspend fun compressUriToDataUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
            compressBytesToDataUri(bytes)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun compressFileToDataUri(file: File): String? = withContext(Dispatchers.IO) {
        try {
            if (!file.exists()) return@withContext null
            compressBytesToDataUri(file.readBytes())
        } catch (_: Exception) {
            null
        }
    }

    suspend fun renderAndCompressEditedPhoto(
        file: File,
        filter: CameraFilter,
        strokes: List<DoodleStroke>,
        stickers: List<StickerStamp>
    ): String? = withContext(Dispatchers.IO) {
        try {
            if (!file.exists()) return@withContext null
            val rawBytes = file.readBytes()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > MAX_DIM_PX * 2 || bounds.outHeight / sampleSize > MAX_DIM_PX * 2) {
                sampleSize *= 2
            }
            val original = BitmapFactory.decodeByteArray(
                rawBytes,
                0,
                rawBytes.size,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            ) ?: return@withContext null

            val scaled = scaleBitmap(original, MAX_DIM_PX)
            if (scaled !== original) original.recycle()

            val outBitmap = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outBitmap)

            // 1. Draw base photo with chosen Snapchat-style ColorMatrix filter
            val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            if (filter != CameraFilter.Normal) {
                photoPaint.colorFilter = ColorMatrixColorFilter(ColorMatrix(filter.matrixValues))
            }
            canvas.drawBitmap(scaled, 0f, 0f, photoPaint)
            scaled.recycle()

            // 2. Bake freehand doodle strokes onto the photo
            if (strokes.isNotEmpty()) {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = (outBitmap.width * 0.016f).coerceIn(4f, 12f)
                }
                strokes.forEach { stroke ->
                    if (stroke.points.size >= 2) {
                        strokePaint.color = stroke.colorArgb
                        val path = Path()
                        val first = stroke.points.first()
                        path.moveTo(first.x * outBitmap.width, first.y * outBitmap.height)
                        stroke.points.drop(1).forEach { pt ->
                            path.lineTo(pt.x * outBitmap.width, pt.y * outBitmap.height)
                        }
                        canvas.drawPath(path, strokePaint)
                    }
                }
            }

            // 3. Bake emoji sticker stamps onto the photo
            if (stickers.isNotEmpty()) {
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = (outBitmap.width * 0.14f).coerceIn(36f, 80f)
                    textAlign = Paint.Align.CENTER
                }
                stickers.forEach { stamp ->
                    canvas.drawText(
                        stamp.emoji,
                        stamp.normX * outBitmap.width,
                        stamp.normY * outBitmap.height + (textPaint.textSize * 0.35f),
                        textPaint
                    )
                }
            }

            val encoded = encodeBitmapUnderLimit(outBitmap)
            outBitmap.recycle()
            encoded
        } catch (_: Exception) {
            null
        }
    }

    suspend fun copyUriToPrivateFile(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, "media").apply { mkdirs() }
            val outFile = File(dir, "pick_${UUID.randomUUID()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            outFile
        } catch (_: Exception) {
            null
        }
    }

    const val MAX_DATA_URI_LENGTH = 262_144

    /**
     * Computes a power-of-2 BitmapFactory.Options.inSampleSize that keeps the decoded
     * dimensions close to (and not unnecessarily larger than) [maxDimPx].
     */
    fun computeInSampleSize(srcWidth: Int, srcHeight: Int, maxDimPx: Int): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || maxDimPx <= 0) return 1
        var sampleSize = 1
        while ((srcWidth / sampleSize) > maxDimPx * 2 || (srcHeight / sampleSize) > maxDimPx * 2) {
            sampleSize *= 2
        }
        return sampleSize
    }

    fun decodeDataUriToBitmap(dataUri: String, maxDimPx: Int = 512): Bitmap? {
        if (dataUri.isBlank() || dataUri.length > MAX_DATA_URI_LENGTH) return null
        return try {
            val isJpeg = dataUri.startsWith("data:image/jpeg", ignoreCase = true) ||
                dataUri.startsWith("data:image/jpg", ignoreCase = true)
            val base64Part = dataUri.substringAfter("base64,", dataUri)
            val decoded = Base64.decode(base64Part, Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(decoded, 0, decoded.size, bounds)
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = if (isJpeg) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(decoded, 0, decoded.size, opts)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun decodeFileToBitmapDownsampled(filePath: String, maxDimPx: Int = 1440): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(filePath, opts)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun compressBytesToDataUri(rawBytes: ByteArray): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIM_PX)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val original = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null

        val scaled = scaleBitmap(original, MAX_DIM_PX)
        if (scaled !== original) original.recycle()

        val result = encodeBitmapUnderLimit(scaled)
        scaled.recycle()
        return result
    }

    private fun encodeBitmapUnderLimit(bitmap: Bitmap): String? {
        var quality = 74
        var encoded = encodeJpeg(bitmap, quality)
        while (encoded.length > MAX_BASE64_LENGTH && quality > 24) {
            quality -= 12
            encoded = encodeJpeg(bitmap, quality)
        }
        if (encoded.length > MAX_BASE64_LENGTH) {
            val smaller = scaleBitmap(bitmap, 240)
            encoded = encodeJpeg(smaller, 42)
            if (smaller !== bitmap) smaller.recycle()
        }
        return if (encoded.length <= MAX_BASE64_LENGTH) {
            "data:image/jpeg;base64,$encoded"
        } else {
            null
        }
    }

    private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= maxDim) return src
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val matrix = Matrix().apply { postScale(ratio, ratio) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private fun encodeJpeg(bitmap: Bitmap, quality: Int): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}

/**
 * Shared, bounded in-memory cache for decoded Base64 ImageBitmaps (avatars, chat photos,
 * custom wallpapers) with size-bucketed keys, downsampling, RGB_565 for JPEGs, and
 * oversized payload protection so scrolling and recomposition do not jank or spike RAM.
 */
object BitmapDataUriCache {
    const val DEFAULT_MAX_DIM_PX = 512
    private const val MAX_CACHE_BYTES = 12 * 1024 * 1024 // 12 MB budget for low-end devices

    private data class CacheEntry(
        val image: androidx.compose.ui.graphics.ImageBitmap,
        val byteCount: Int
    )

    private val cache = object : android.util.LruCache<String, CacheEntry>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: CacheEntry): Int {
            return value.byteCount.coerceAtLeast(1024)
        }
    }

    private fun bucketMaxDim(maxDimPx: Int): Int {
        return when {
            maxDimPx <= 96 -> 96
            maxDimPx <= 192 -> 192
            maxDimPx <= 256 -> 256
            maxDimPx <= 384 -> 384
            maxDimPx <= 512 -> 512
            else -> 1024
        }
    }

    private fun keyFor(dataUri: String, maxDimPx: Int): String {
        val len = dataUri.length
        val hash = dataUri.hashCode()
        val tail = if (len > 24) dataUri.substring(len - 24) else dataUri
        return "${bucketMaxDim(maxDimPx)}_${len}_${hash}_$tail"
    }

    fun getCachedOrNull(
        dataUri: String,
        maxDimPx: Int = DEFAULT_MAX_DIM_PX
    ): androidx.compose.ui.graphics.ImageBitmap? {
        if (dataUri.isBlank() || dataUri.length > ImageCompressionHelper.MAX_DATA_URI_LENGTH) return null
        val key = keyFor(dataUri, maxDimPx)
        synchronized(cache) {
            return cache.get(key)?.image
        }
    }

    suspend fun getOrDecodeAsync(
        dataUri: String,
        maxDimPx: Int = DEFAULT_MAX_DIM_PX
    ): androidx.compose.ui.graphics.ImageBitmap? {
        if (dataUri.isBlank() || dataUri.length > ImageCompressionHelper.MAX_DATA_URI_LENGTH) return null
        getCachedOrNull(dataUri, maxDimPx)?.let { return it }
        return withContext(Dispatchers.Default) {
            getOrDecode(dataUri, maxDimPx)
        }
    }

    fun getOrDecode(
        dataUri: String,
        maxDimPx: Int = DEFAULT_MAX_DIM_PX
    ): androidx.compose.ui.graphics.ImageBitmap? {
        if (dataUri.isBlank() || dataUri.length > ImageCompressionHelper.MAX_DATA_URI_LENGTH) return null
        val bucket = bucketMaxDim(maxDimPx)
        val key = keyFor(dataUri, bucket)
        synchronized(cache) {
            cache.get(key)?.let { return it.image }
        }
        val bitmap = ImageCompressionHelper.decodeDataUriToBitmap(dataUri, bucket) ?: return null
        val entry = CacheEntry(
            image = bitmap.asImageBitmap(),
            byteCount = bitmap.allocationByteCount.coerceAtLeast(1024)
        )
        synchronized(cache) {
            cache.put(key, entry)
        }
        return entry.image
    }

    fun clear() {
        synchronized(cache) {
            cache.evictAll()
        }
    }
}
