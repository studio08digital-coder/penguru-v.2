package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

object JournalPhotoCodec {
    private const val MAX_DIMENSION_PX = 720
    const val MAX_BASE64_LENGTH = 140_000
    const val MAX_PHOTOS_PER_SECTION = 2

    private val indonesianLocale = Locale("id", "ID")

    fun formatFullDate(dateMillis: Long): String {
        val safeMillis = if (dateMillis > 0L) dateMillis else System.currentTimeMillis()
        val sdf = SimpleDateFormat("EEEE, dd MMM yyyy", indonesianLocale)
        return sdf.format(Date(safeMillis)).replaceFirstChar { it.uppercase(indonesianLocale) }
    }

    fun formatMonthYear(dateMillis: Long): String {
        val safeMillis = if (dateMillis > 0L) dateMillis else System.currentTimeMillis()
        val sdf = SimpleDateFormat("MMMM yyyy", indonesianLocale)
        return sdf.format(Date(safeMillis)).replaceFirstChar { it.uppercase(indonesianLocale) }
    }

    fun toDateKey(dateMillis: Long): String {
        val safeMillis = if (dateMillis > 0L) dateMillis else System.currentTimeMillis()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(safeMillis))
    }

    fun shiftDay(dateMillis: Long, deltaDays: Int): Long {
        val safeMillis = if (dateMillis > 0L) dateMillis else System.currentTimeMillis()
        return safeMillis + deltaDays * 86_400_000L
    }

    suspend fun encodeUriToBase64(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOptions)
                } ?: error("Foto tidak dapat dibuka.")

                val srcWidth = boundsOptions.outWidth
                val srcHeight = boundsOptions.outHeight
                require(srcWidth > 0 && srcHeight > 0) { "Format gambar tidak didukung." }

                var sampleSize = 1
                while (max(srcWidth / sampleSize, srcHeight / sampleSize) > MAX_DIMENSION_PX * 2) {
                    sampleSize *= 2
                }

                val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                } ?: error("Gagal memuat foto.")

                try {
                    compressBitmapToBase64(decoded)
                } finally {
                    if (!decoded.isRecycled) decoded.recycle()
                }
            }
        }

    suspend fun encodeLogoUriToBase64(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val maxLogoDim = 320
                val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOptions)
                } ?: error("Logo tidak dapat dibuka.")

                val srcWidth = boundsOptions.outWidth
                val srcHeight = boundsOptions.outHeight
                require(srcWidth > 0 && srcHeight > 0) { "Format gambar logo tidak didukung." }

                var sampleSize = 1
                while (max(srcWidth / sampleSize, srcHeight / sampleSize) > maxLogoDim * 2) {
                    sampleSize *= 2
                }

                val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                } ?: error("Gagal memuat logo.")

                val longestSide = max(decoded.width, decoded.height)
                val scaled = if (longestSide > maxLogoDim) {
                    val ratio = maxLogoDim.toFloat() / longestSide.toFloat()
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * ratio).roundToInt().coerceAtLeast(1),
                        (decoded.height * ratio).roundToInt().coerceAtLeast(1),
                        true
                    )
                } else {
                    decoded
                }

                try {
                    // Prefer PNG first to preserve transparent background on madrasah logos
                    val pngOut = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
                    val pngBase64 = Base64.encodeToString(pngOut.toByteArray(), Base64.NO_WRAP)
                    if (pngBase64.length <= MAX_BASE64_LENGTH) {
                        pngBase64
                    } else {
                        compressBitmapToBase64(scaled)
                    }
                } finally {
                    if (scaled !== decoded && !scaled.isRecycled) scaled.recycle()
                    if (!decoded.isRecycled) decoded.recycle()
                }
            }
        }

    suspend fun encodeBitmapToBase64(bitmap: Bitmap): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                compressBitmapToBase64(bitmap)
            }
        }

    private fun compressBitmapToBase64(source: Bitmap): String {
        val longestSide = max(source.width, source.height)
        val scaled = if (longestSide > MAX_DIMENSION_PX) {
            val ratio = MAX_DIMENSION_PX.toFloat() / longestSide.toFloat()
            val targetW = (source.width * ratio).roundToInt().coerceAtLeast(1)
            val targetH = (source.height * ratio).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else {
            source
        }

        try {
            val qualities = listOf(74, 62, 50, 38, 28, 20)
            var lastEncoded = ""
            for (q in qualities) {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, q, baos)
                val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                lastEncoded = encoded
                if (encoded.length <= MAX_BASE64_LENGTH) {
                    return encoded
                }
            }
            if (lastEncoded.length <= MAX_BASE64_LENGTH) return lastEncoded

            // Final fallback: shrink to 480px if still over ceiling
            val fallbackRatio = 480f / max(scaled.width, scaled.height).toFloat()
            val small = Bitmap.createScaledBitmap(
                scaled,
                (scaled.width * fallbackRatio).roundToInt().coerceAtLeast(1),
                (scaled.height * fallbackRatio).roundToInt().coerceAtLeast(1),
                true
            )
            try {
                val baos = ByteArrayOutputStream()
                small.compress(Bitmap.CompressFormat.JPEG, 45, baos)
                val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                require(encoded.length <= MAX_BASE64_LENGTH) {
                    "Ukuran foto terlalu besar. Silakan pilih foto lain."
                }
                return encoded
            } finally {
                if (!small.isRecycled) small.recycle()
            }
        } finally {
            if (scaled !== source && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
}
