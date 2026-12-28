package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

enum class DocFilter(val labelAr: String) {
    ORIGINAL("أصلي"),
    MAGIC_COLOR("تحسين ذكي"),
    BW_SHARP("أبيض وأسود"),
    GRAYSCALE("رمادي"),
    LIGHTEN("إضاءة المستند")
}

object DocumentProcessor {

    suspend fun loadBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1800): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                val sample = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }.getOrNull()
        }

    suspend fun loadBitmapFromPath(path: String, maxDim: Int = 1600): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                val sample = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(path, opts)
            }.getOrNull()
        }

    fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        if (degrees % 360f == 0f) return source
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun applyFilter(source: Bitmap, filter: DocFilter): Bitmap {
        if (filter == DocFilter.ORIGINAL) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cm = ColorMatrix()

        when (filter) {
            DocFilter.ORIGINAL -> Unit
            DocFilter.MAGIC_COLOR -> {
                // Boost contrast and brightness slightly while preserving ink saturation
                val contrast = 1.38f
                val translate = (-0.5f * contrast + 0.54f) * 255f
                cm.set(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val sat = ColorMatrix().apply { setSaturation(1.18f) }
                cm.postConcat(sat)
                paint.colorFilter = ColorMatrixColorFilter(cm)
                canvas.drawBitmap(source, 0f, 0f, paint)
            }
            DocFilter.GRAYSCALE -> {
                cm.setSaturation(0f)
                val contrast = 1.25f
                val translate = (-0.5f * contrast + 0.53f) * 255f
                val cMatrix = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(cMatrix)
                paint.colorFilter = ColorMatrixColorFilter(cm)
                canvas.drawBitmap(source, 0f, 0f, paint)
            }
            DocFilter.LIGHTEN -> {
                val contrast = 1.15f
                val brightness = 28f
                cm.set(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, brightness,
                        0f, contrast, 0f, 0f, brightness,
                        0f, 0f, contrast, 0f, brightness,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                paint.colorFilter = ColorMatrixColorFilter(cm)
                canvas.drawBitmap(source, 0f, 0f, paint)
            }
            DocFilter.BW_SHARP -> {
                // True high-contrast grayscale + adaptive threshold for crisp document scan
                val w = source.width
                val h = source.height
                val pixels = IntArray(w * h)
                source.getPixels(pixels, 0, w, 0, 0, w, h)
                var lumSum = 0L
                val step = max(1, (w * h) / 4000)
                var count = 0
                var idx = 0
                while (idx < pixels.size) {
                    val p = pixels[idx]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    lumSum += (0.299 * r + 0.587 * g + 0.114 * b).toLong()
                    count++
                    idx += step
                }
                val mean = if (count > 0) (lumSum / count).toInt() else 128
                val threshold = (mean * 0.88).toInt().coerceIn(75, 195)
                for (i in pixels.indices) {
                    val p = pixels[i]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    val lum = (77 * r + 150 * g + 29 * b) shr 8
                    val v = when {
                        lum < threshold - 18 -> 18
                        lum > threshold + 18 -> 252
                        else -> ((lum - (threshold - 18)) * 234 / 36 + 18).coerceIn(0, 255)
                    }
                    pixels[i] = Color.rgb(v, v, v)
                }
                output.setPixels(pixels, 0, w, 0, 0, w, h)
            }
        }
        return output
    }

    suspend fun saveBitmapToPrivateStorage(context: Context, bitmap: Bitmap, prefix: String = "doc"): String =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "documents").apply { mkdirs() }
            val file = File(dir, "${prefix}_${System.currentTimeMillis()}_${(100..999).random()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            file.absolutePath
        }

    suspend fun exportPagesToPdf(
        context: Context,
        pagePaths: List<String>,
        fileBaseName: String
    ): File? = withContext(Dispatchers.IO) {
        if (pagePaths.isEmpty()) return@withContext null
        runCatching {
            val pdf = PdfDocument()
            val pageW = 1240 // ~150 DPI A4 width
            val pageH = 1754 // ~150 DPI A4 height

            pagePaths.forEachIndexed { index, path ->
                val bmp = loadBitmapFromPath(path, maxDim = 1600) ?: return@forEachIndexed
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, index + 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val margin = 36f
                val availW = pageW - margin * 2
                val availH = pageH - margin * 2
                val scale = min(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                val drawW = (bmp.width * scale).toInt()
                val drawH = (bmp.height * scale).toInt()
                val left = (pageW - drawW) / 2
                val top = (pageH - drawH) / 2
                canvas.drawBitmap(
                    bmp,
                    null,
                    Rect(left, top, left + drawW, top + drawH),
                    Paint(Paint.FILTER_BITMAP_FLAG)
                )
                pdf.finishPage(page)
                bmp.recycle()
            }

            val safeName = fileBaseName
                .replace(Regex("[^\\p{L}\\p{N}_-]"), "_")
                .take(40)
                .ifBlank { "document" }
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val pdfFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(pdfFile).use { out ->
                pdf.writeTo(out)
            }
            pdf.close()
            pdfFile
        }.getOrNull()
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w > maxDim || h > maxDim) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return max(1, sample)
    }
}
