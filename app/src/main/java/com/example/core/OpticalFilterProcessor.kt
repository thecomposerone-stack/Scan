package com.example.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import androidx.camera.core.ImageProxy
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ColorChannel(val labelAr: String, val shortLabel: String) {
    RED("أحمر", "R"),
    GREEN("أخضر", "G"),
    BLUE("أزرق", "B")
}

enum class OpticalFilter(
    val labelAr: String,
    val descriptionAr: String
) {
    PSEUDO_THERMAL(
        labelAr = "حراري Ironbow",
        descriptionAr = "تنبيه: محاكاة بصرية لتحويل السطوع إلى ألوان حرارية وليست مستشعر حرارة حقيقي."
    ),
    LENS_GLINT(
        labelAr = "وميض العدسات",
        descriptionAr = "يقارن الإطارات المتتالية لالتقاط النقاط الساطعة الوامضة عند تحريك الفلاش أو زاوية الهاتف."
    ),
    EDGE_BOOST(
        labelAr = "إبراز الحواف",
        descriptionAr = "يعزّز التباين والحواف الدقيقة لإظهار الثقوب الصغيرة (Pinholes) داخل الديكورات والأسطح."
    ),
    CHANNEL_HIGH_PASS(
        labelAr = "عزل قناة HP",
        descriptionAr = "يعزل قناة لونية واحدة (R/G/B) ويُطبّق فلتر High-Pass لتقليل الوهج العام وكشف العدسات."
    ),
    REFERENCE_DIFF(
        labelAr = "مقارنة مرجع",
        descriptionAr = "ثبّت لقطة مرجعية للمشهد ثم حرّك الفلاش أو الزاوية لرصد أي فرق أو انعكاس غير طبيعي."
    ),
    IR_DETECT(
        labelAr = "أشعة IR",
        descriptionAr = "يعزّز ومضات الأشعة تحت الحمراء (البنفسجية/الوردية) الصادرة من كاميرات الرؤية الليلية."
    ),
    RED_GLINT(
        labelAr = "عاكس أحمر",
        descriptionAr = "يعزل القناة الحمراء لكشف اللمعان الدائري الحاد المنعكس من عدسات الكاميرات الدقيقة مع الفلاش."
    ),
    NIGHT_GREEN(
        labelAr = "رؤية ليلية",
        descriptionAr = "فلتر فوسفوري أخضر عالي التباين يبرز النقاط المضيئة الصغيرة في الغرف المظلمة."
    ),
    UV_BLUE(
        labelAr = "أزرق عاكس",
        descriptionAr = "يضخّم الانعكاس الأزرق والبنفسجي الصادر عن الطلاء الزجاجي لعدسات التجسس."
    ),
    NEGATIVE(
        labelAr = "سلبي عالي",
        descriptionAr = "يعكس ألوان الصورة لتظهر الفتحات السوداء والانعكاسات المخفية بوضوح فائق."
    ),
    NORMAL(
        labelAr = "طبيعي",
        descriptionAr = "عرض الكاميرا المباشر مع كاشف البقع اللامعة ونقاط الانعكاس."
    )
}

data class HotspotPoint(
    val normalizedX: Float, // 0f..1f
    val normalizedY: Float, // 0f..1f
    val intensity: Float    // 0f..1f
)

data class OpticalFrameResult(
    val bitmap: Bitmap,
    val rawFrameBitmap: Bitmap? = null,
    val hotspots: List<HotspotPoint>,
    val peakLuminance: Int,
    val irRatioPercent: Int,
    val diffRatioPercent: Int = 0
)

object OpticalFilterProcessor {

    private const val MIN_FRAME_INTERVAL_MS = 85L // ~12 FPS max to prevent overheating/CPU spikes
    private val lastProcessedMs = AtomicLong(0L)
    private val isProcessingFrame = AtomicBoolean(false)

    private val ironbowLut: IntArray by lazy { buildIronbowLut() }

    @Volatile
    private var previousFrame: Bitmap? = null

    @Volatile
    private var referenceFrame: Bitmap? = null

    /**
     * Throttle check ensuring we drop excess frames when CPU is busy or under minimum interval.
     */
    fun shouldProcessFrame(timestampMs: Long = System.currentTimeMillis()): Boolean {
        if (isProcessingFrame.get()) return false
        val prev = lastProcessedMs.get()
        return (timestampMs - prev) >= MIN_FRAME_INTERVAL_MS
    }

    fun hasReferenceFrame(): Boolean = referenceFrame != null && referenceFrame?.isRecycled == false

    fun captureReferenceFrame(bitmap: Bitmap) {
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        val old = referenceFrame
        referenceFrame = copy
        if (old != null && !old.isRecycled && old != copy) {
            runCatching { old.recycle() }
        }
    }

    fun clearReferenceFrame() {
        val old = referenceFrame
        referenceFrame = null
        if (old != null && !old.isRecycled) {
            runCatching { old.recycle() }
        }
    }

    fun clearPreviousFrame() {
        val old = previousFrame
        previousFrame = null
        if (old != null && !old.isRecycled) {
            runCatching { old.recycle() }
        }
    }

    /**
     * Builds a 256-entry Ironbow pseudo-thermal color lookup table:
     * dark navy/blue -> violet/magenta -> crimson/red -> orange/yellow -> white.
     */
    fun buildIronbowLut(): IntArray {
        val lut = IntArray(256)
        for (i in 0..255) {
            val t = i / 255f
            val r: Int
            val g: Int
            val b: Int
            when {
                t < 0.20f -> {
                    val f = t / 0.20f
                    r = (8 + f * 52).toInt()
                    g = (6 + f * 10).toInt()
                    b = (42 + f * 118).toInt()
                }
                t < 0.42f -> {
                    val f = (t - 0.20f) / 0.22f
                    r = (60 + f * 118).toInt()
                    g = (16 + f * 8).toInt()
                    b = (160 - f * 48).toInt()
                }
                t < 0.65f -> {
                    val f = (t - 0.42f) / 0.23f
                    r = (178 + f * 66).toInt()
                    g = (24 + f * 72).toInt()
                    b = (112 - f * 96).toInt()
                }
                t < 0.85f -> {
                    val f = (t - 0.65f) / 0.20f
                    r = (244 + f * 11).toInt()
                    g = (96 + f * 124).toInt()
                    b = (16 + f * 24).toInt()
                }
                else -> {
                    val f = (t - 0.85f) / 0.15f
                    r = 255
                    g = (220 + f * 35).toInt()
                    b = (40 + f * 215).toInt()
                }
            }
            lut[i] = Color.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
        }
        return lut
    }

    /**
     * Converts pixel luminance through the Ironbow LUT for pseudo-thermal visualization.
     */
    fun applyPseudoThermal(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val lut = ironbowLut
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val lum = ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255)
            pixels[i] = lut[lum]
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Compares consecutive frames to highlight sudden retro-reflective glints from hidden lenses.
     * Blends bright delta glints over a dimmed copy of the current frame using Canvas & Paint.
     */
    fun detectLensGlint(current: Bitmap, previous: Bitmap?, threshold: Int): Bitmap {
        val w = current.width
        val h = current.height
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        // Dim base frame slightly so retro-reflective glint bursts pop sharply
        val dimMatrix = ColorMatrix(
            floatArrayOf(
                0.42f, 0f, 0f, 0f, 0f,
                0f, 0.42f, 0f, 0f, 0f,
                0f, 0f, 0.50f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(dimMatrix)
        }
        canvas.drawBitmap(current, 0f, 0f, basePaint)

        if (previous == null || previous.isRecycled) {
            return output
        }

        val prevAligned = if (previous.width == w && previous.height == h) {
            previous
        } else {
            Bitmap.createScaledBitmap(previous, w, h, true)
        }

        val curPixels = IntArray(w * h)
        val prevPixels = IntArray(w * h)
        val overlayPixels = IntArray(w * h)
        current.getPixels(curPixels, 0, w, 0, 0, w, h)
        prevAligned.getPixels(prevPixels, 0, w, 0, 0, w, h)
        if (prevAligned != previous) prevAligned.recycle()

        val clampedThresh = threshold.coerceIn(18, 120)
        for (i in curPixels.indices) {
            val c = curPixels[i]
            val p = prevPixels[i]
            val cr = (c shr 16) and 0xFF
            val cg = (c shr 8) and 0xFF
            val cb = c and 0xFF
            val pr = (p shr 16) and 0xFF
            val pg = (p shr 8) and 0xFF
            val pb = p and 0xFF

            val cLum = (77 * cr + 150 * cg + 29 * cb) shr 8
            val pLum = (77 * pr + 150 * pg + 29 * pb) shr 8
            val jump = cLum - pLum

            if (jump >= clampedThresh && cLum >= 120) {
                val intensity = ((jump - clampedThresh) * 3 + 120).coerceIn(120, 255)
                overlayPixels[i] = Color.argb(intensity, 255, 59, 92) // glowing infrared crimson
            } else if (cLum >= 238 && abs(jump) >= (clampedThresh / 2)) {
                overlayPixels[i] = Color.argb(210, 0, 229, 200) // bright specular cyan glint
            } else {
                overlayPixels[i] = Color.TRANSPARENT
            }
        }

        val overlayBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(overlayPixels, 0, w, 0, 0, w, h)
        }
        val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(overlayBmp, 0f, 0f, overlayPaint)
        overlayBmp.recycle()
        return output
    }

    /**
     * Enhances contrast using ColorMatrix/ColorMatrixColorFilter and applies fast local
     * gradient edge boost to expose tiny pinhole apertures and lens rings.
     */
    fun applyEdgeBoost(bitmap: Bitmap, strength: Float): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val s = strength.coerceIn(0.25f, 1.0f)

        // Step 1: High-contrast grayscale via ColorMatrix
        val contrasted = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(contrasted)
        val contrastScale = 1.15f + s * 0.9f
        val translate = (-0.5f * contrastScale + 0.5f) * 255f
        val cm = ColorMatrix().apply { setSaturation(0f) }
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrastScale, 0f, 0f, 0f, translate,
                    0f, contrastScale, 0f, 0f, translate,
                    0f, 0f, contrastScale, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(bitmap, 0f, 0f, paint)

        // Step 2: Fast Sobel-like edge magnitude overlay highlighting circular pinholes
        val src = IntArray(w * h)
        val out = IntArray(w * h)
        contrasted.getPixels(src, 0, w, 0, 0, w, h)
        contrasted.recycle()

        val gain = 1.4f + s * 2.4f
        for (y in 0 until h) {
            val rowOff = y * w
            val yNext = if (y + 1 < h) (y + 1) * w else rowOff
            for (x in 0 until w) {
                val idx = rowOff + x
                val c = src[idx] and 0xFF
                val right = if (x + 1 < w) src[idx + 1] and 0xFF else c
                val down = src[yNext + x] and 0xFF
                val edge = ((abs(c - right) + abs(c - down)) * gain).toInt().coerceIn(0, 255)
                if (edge > 72) {
                    out[idx] = Color.rgb((edge * 0.25f).toInt(), edge, (edge * 0.88f).toInt())
                } else {
                    val base = (c * 0.24f).toInt()
                    out[idx] = Color.rgb(base, base + 6, base + 12)
                }
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Isolates a single R, G, or B channel while suppressing the others.
     */
    fun isolateChannel(bitmap: Bitmap, channel: ColorChannel): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = when (channel) {
            ColorChannel.RED -> ColorMatrix(
                floatArrayOf(
                    1.25f, 0f, 0f, 0f, -12f,
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorChannel.GREEN -> ColorMatrix(
                floatArrayOf(
                    0f, 0f, 0f, 0f, 0f,
                    0f, 1.25f, 0f, 0f, -12f,
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorChannel.BLUE -> ColorMatrix(
                floatArrayOf(
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 1.30f, 0f, -10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        return out
    }

    /**
     * Applies a fast 3x3 high-pass filter to reduce slow ambient glare and emphasize crisp specks/lenses.
     */
    fun applyHighPass(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val src = IntArray(w * h)
        val out = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)

        for (y in 0 until h) {
            val yUp = max(0, y - 1) * w
            val yMid = y * w
            val yDn = min(h - 1, y + 1) * w
            for (x in 0 until w) {
                val xL = max(0, x - 1)
                val xR = min(w - 1, x + 1)

                val center = src[yMid + x]
                val cr = (center shr 16) and 0xFF
                val cg = (center shr 8) and 0xFF
                val cb = center and 0xFF

                val n1 = src[yUp + x]
                val n2 = src[yDn + x]
                val n3 = src[yMid + xL]
                val n4 = src[yMid + xR]

                val avgR = (((n1 shr 16) and 0xFF) + ((n2 shr 16) and 0xFF) + ((n3 shr 16) and 0xFF) + ((n4 shr 16) and 0xFF)) / 4
                val avgG = (((n1 shr 8) and 0xFF) + ((n2 shr 8) and 0xFF) + ((n3 shr 8) and 0xFF) + ((n4 shr 8) and 0xFF)) / 4
                val avgB = ((n1 and 0xFF) + (n2 and 0xFF) + (n3 and 0xFF) + (n4 and 0xFF)) / 4

                // Boost high-frequency deviation above neutral dark baseline
                val hr = ((cr - avgR) * 3.8f + cr * 0.25f).toInt().coerceIn(0, 255)
                val hg = ((cg - avgG) * 3.8f + cg * 0.25f).toInt().coerceIn(0, 255)
                val hb = ((cb - avgB) * 3.8f + cb * 0.25f).toInt().coerceIn(0, 255)
                out[yMid + x] = Color.rgb(hr, hg, hb)
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Computes absolute pixel differences between a locked reference frame and the live frame.
     */
    fun computeFrameDelta(reference: Bitmap, current: Bitmap): Bitmap {
        val w = current.width
        val h = current.height
        val refAligned = if (reference.width == w && reference.height == h) {
            reference
        } else {
            Bitmap.createScaledBitmap(reference, w, h, true)
        }

        val refPixels = IntArray(w * h)
        val curPixels = IntArray(w * h)
        val outPixels = IntArray(w * h)
        refAligned.getPixels(refPixels, 0, w, 0, 0, w, h)
        current.getPixels(curPixels, 0, w, 0, 0, w, h)
        if (refAligned != reference) refAligned.recycle()

        for (i in curPixels.indices) {
            val r1 = (refPixels[i] shr 16) and 0xFF
            val g1 = (refPixels[i] shr 8) and 0xFF
            val b1 = refPixels[i] and 0xFF
            val r2 = (curPixels[i] shr 16) and 0xFF
            val g2 = (curPixels[i] shr 8) and 0xFF
            val b2 = curPixels[i] and 0xFF

            val dr = abs(r2 - r1)
            val dg = abs(g2 - g1)
            val db = abs(b2 - b1)
            val delta = max(dr, max(dg, db))

            outPixels[i] = when {
                delta >= 55 -> Color.rgb(255, min(255, delta * 2), 92) // strong anomaly/movement
                delta >= 26 -> Color.rgb(0, (delta * 3).coerceIn(0, 229), 200) // subtle reflection shift
                else -> {
                    val dim = ((77 * r2 + 150 * g2 + 29 * b2) shr 8) / 8
                    Color.rgb(dim, dim + 4, dim + 8)
                }
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Converts an RGBA_8888 ImageProxy to a downscaled rotated Bitmap, applies the active
     * optical filter pipeline with throttling, and detects localized IR / glint hotspots.
     */
    fun processImageProxy(
        imageProxy: ImageProxy,
        filter: OpticalFilter,
        sensitivity: Float = 0.65f,
        channel: ColorChannel = ColorChannel.RED
    ): OpticalFrameResult? {
        val now = System.currentTimeMillis()
        if (!shouldProcessFrame(now)) return null
        if (!isProcessingFrame.compareAndSet(false, true)) return null

        return try {
            lastProcessedMs.set(now)
            val plane = imageProxy.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * imageProxy.width
            val rawWidth = imageProxy.width + rowPadding / pixelStride
            val rawBmp = Bitmap.createBitmap(rawWidth, imageProxy.height, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            rawBmp.copyPixelsFromBuffer(buffer)

            val cropped = if (rowPadding > 0) {
                Bitmap.createBitmap(rawBmp, 0, 0, imageProxy.width, imageProxy.height).also {
                    rawBmp.recycle()
                }
            } else {
                rawBmp
            }

            val rotation = imageProxy.imageInfo.rotationDegrees.toFloat()
            val maxTarget = 320f
            val scale = min(1f, maxTarget / max(cropped.width, cropped.height).toFloat())
            val matrix = Matrix().apply {
                postScale(scale, scale)
                if (rotation != 0f) postRotate(rotation)
            }
            val working = Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, matrix, true)
            if (working != cropped) cropped.recycle()

            val result = processBitmap(
                source = working,
                filter = filter,
                sensitivity = sensitivity,
                channel = channel,
                keepRawCopy = (filter == OpticalFilter.REFERENCE_DIFF),
                recycleInput = false
            )

            // Update previous frame buffer for LENS_GLINT retro-reflection comparison
            val oldPrev = previousFrame
            previousFrame = working
            if (oldPrev != null && !oldPrev.isRecycled && oldPrev != working) {
                runCatching { oldPrev.recycle() }
            }

            result
        } catch (_: Exception) {
            null
        } finally {
            isProcessingFrame.set(false)
        }
    }

    fun processBitmap(
        source: Bitmap,
        filter: OpticalFilter,
        sensitivity: Float = 0.65f,
        channel: ColorChannel = ColorChannel.RED,
        keepRawCopy: Boolean = false,
        recycleInput: Boolean = false
    ): OpticalFrameResult {
        val maxDim = 420
        val scaled = if (max(source.width, source.height) > maxDim) {
            val s = maxDim.toFloat() / max(source.width, source.height).toFloat()
            Bitmap.createScaledBitmap(
                source,
                max(1, (source.width * s).toInt()),
                max(1, (source.height * s).toInt()),
                true
            ).also { if (recycleInput && it != source) source.recycle() }
        } else {
            source
        }

        val w = scaled.width
        val h = scaled.height
        val srcPixels = IntArray(w * h)
        scaled.getPixels(srcPixels, 0, w, 0, 0, w, h)

        var lumSum = 0L
        var peakLum = 0
        var irCandidatePixels = 0
        val gridCols = 14
        val gridRows = 18
        val cellW = max(1, w / gridCols)
        val cellH = max(1, h / gridRows)
        val cellMaxScore = FloatArray(gridCols * gridRows)
        val cellMaxX = IntArray(gridCols * gridRows)
        val cellMaxY = IntArray(gridCols * gridRows)

        for (y in 0 until h) {
            val rowOff = y * w
            val gy = min(gridRows - 1, y / cellH)
            for (x in 0 until w) {
                val p = srcPixels[rowOff + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val lum = (77 * r + 150 * g + 29 * b) shr 8
                lumSum += lum
                if (lum > peakLum) peakLum = lum

                val irTint = ((r + b) / 2 - g).coerceAtLeast(0)
                if (lum > 185 && irTint > 28) irCandidatePixels++

                val gx = min(gridCols - 1, x / cellW)
                val cIdx = gy * gridCols + gx
                val score = when (filter) {
                    OpticalFilter.IR_DETECT -> lum * 0.72f + irTint * 1.45f
                    OpticalFilter.RED_GLINT -> r * 1.15f + (r - g).coerceAtLeast(0) * 1.1f
                    OpticalFilter.UV_BLUE -> b * 1.1f + (b - r).coerceAtLeast(0) * 0.9f
                    OpticalFilter.CHANNEL_HIGH_PASS -> when (channel) {
                        ColorChannel.RED -> r.toFloat() * 1.2f
                        ColorChannel.GREEN -> g.toFloat() * 1.2f
                        ColorChannel.BLUE -> b.toFloat() * 1.2f
                    }
                    else -> lum.toFloat() + irTint * 0.5f
                }
                if (score > cellMaxScore[cIdx]) {
                    cellMaxScore[cIdx] = score
                    cellMaxX[cIdx] = x
                    cellMaxY[cIdx] = y
                }
            }
        }

        val meanLum = (lumSum / max(1, w * h)).toFloat()
        val contrastDelta = 95f - (sensitivity.coerceIn(0f, 1f) * 45f)
        val minAbsThreshold = 215f - (sensitivity.coerceIn(0f, 1f) * 55f)
        val hotspotThreshold = max(minAbsThreshold, meanLum + contrastDelta)

        val hotspots = mutableListOf<HotspotPoint>()
        for (i in cellMaxScore.indices) {
            val s = cellMaxScore[i]
            if (s >= hotspotThreshold) {
                val intensity = ((s - hotspotThreshold) / 90f).coerceIn(0.35f, 1f)
                hotspots.add(
                    HotspotPoint(
                        normalizedX = cellMaxX[i].toFloat() / w.toFloat(),
                        normalizedY = cellMaxY[i].toFloat() / h.toFloat(),
                        intensity = intensity
                    )
                )
            }
        }
        val topHotspots = hotspots.sortedByDescending { it.intensity }.take(5)

        var diffPercent = 0
        val outBitmap: Bitmap = when (filter) {
            OpticalFilter.PSEUDO_THERMAL -> applyPseudoThermal(scaled)
            OpticalFilter.LENS_GLINT -> {
                val thresh = (85f - sensitivity.coerceIn(0f, 1f) * 55f).toInt()
                detectLensGlint(scaled, previousFrame, thresh)
            }
            OpticalFilter.EDGE_BOOST -> applyEdgeBoost(scaled, sensitivity)
            OpticalFilter.CHANNEL_HIGH_PASS -> {
                val isolated = isolateChannel(scaled, channel)
                val hp = applyHighPass(isolated)
                isolated.recycle()
                hp
            }
            OpticalFilter.REFERENCE_DIFF -> {
                val ref = referenceFrame
                if (ref != null && !ref.isRecycled) {
                    val deltaBmp = computeFrameDelta(ref, scaled)
                    diffPercent = estimateDiffPercent(deltaBmp)
                    deltaBmp
                } else {
                    scaled.copy(Bitmap.Config.ARGB_8888, false)
                }
            }
            OpticalFilter.NORMAL -> scaled.copy(Bitmap.Config.ARGB_8888, false)
            OpticalFilter.IR_DETECT,
            OpticalFilter.RED_GLINT,
            OpticalFilter.NIGHT_GREEN,
            OpticalFilter.UV_BLUE,
            OpticalFilter.NEGATIVE -> applyLegacyPixelFilter(srcPixels, w, h, filter)
        }

        val rawCopy = if (keepRawCopy) scaled.copy(Bitmap.Config.ARGB_8888, false) else null
        if (recycleInput && !scaled.isRecycled) scaled.recycle()

        val irPercent = ((irCandidatePixels.toFloat() / max(1, w * h)) * 1000f).toInt().coerceIn(0, 100)
        return OpticalFrameResult(
            bitmap = outBitmap,
            rawFrameBitmap = rawCopy,
            hotspots = topHotspots,
            peakLuminance = peakLum,
            irRatioPercent = irPercent,
            diffRatioPercent = diffPercent
        )
    }

    private fun estimateDiffPercent(deltaBmp: Bitmap): Int {
        val w = deltaBmp.width
        val h = deltaBmp.height
        val px = IntArray(w * h)
        deltaBmp.getPixels(px, 0, w, 0, 0, w, h)
        var changed = 0
        for (i in px.indices step 4) {
            val r = (px[i] shr 16) and 0xFF
            val g = (px[i] shr 8) and 0xFF
            val b = px[i] and 0xFF
            if (r > 180 || (g > 150 && b > 150)) changed++
        }
        return ((changed.toFloat() / max(1, px.size / 4)) * 100f).toInt().coerceIn(0, 100)
    }

    private fun applyLegacyPixelFilter(
        srcPixels: IntArray,
        w: Int,
        h: Int,
        filter: OpticalFilter
    ): Bitmap {
        val outPixels = IntArray(w * h)
        for (y in 0 until h) {
            val rowOff = y * w
            val scanLineDim = if (filter == OpticalFilter.NIGHT_GREEN && (y % 4 == 0)) 0.86f else 1f
            for (x in 0 until w) {
                val idx = rowOff + x
                val p = srcPixels[idx]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val lum = (77 * r + 150 * g + 29 * b) shr 8

                outPixels[idx] = when (filter) {
                    OpticalFilter.IR_DETECT -> {
                        val irBoost = ((r + b) / 2 - g).coerceAtLeast(0)
                        val nr = ((r * 0.65f + irBoost * 2.6f) - 20f).toInt().coerceIn(0, 255)
                        val ng = ((g * 0.25f) + (if (lum > 228) (lum - 180) * 2 else 0)).toInt().coerceIn(0, 255)
                        val nb = ((b * 0.72f + irBoost * 2.8f) - 10f).toInt().coerceIn(0, 255)
                        Color.rgb(nr, ng, nb)
                    }
                    OpticalFilter.RED_GLINT -> {
                        val boosted = ((r - 22) * 1.45f).toInt().coerceIn(0, 255)
                        val flare = if (r > 210 && abs(r - g) < 50) 210 else (g * 0.14f).toInt()
                        Color.rgb(boosted, flare.coerceIn(0, 255), (b * 0.10f).toInt().coerceIn(0, 255))
                    }
                    OpticalFilter.NIGHT_GREEN -> {
                        val v = (((lum - 18) * 1.42f) * scanLineDim).toInt().coerceIn(0, 255)
                        val highlight = if (lum > 220) (lum - 200) * 3 else 0
                        Color.rgb(highlight.coerceIn(0, 255), v, (v * 0.34f).toInt().coerceIn(0, 255))
                    }
                    OpticalFilter.UV_BLUE -> {
                        val blueBoost = ((b - 10) * 1.42f).toInt().coerceIn(0, 255)
                        val cyan = ((g * 0.55f) + if (b > 205) 70 else 0).toInt().coerceIn(0, 255)
                        val redAccent = (if (r > 225 && b > 190) 190 else r * 0.18f).toInt().coerceIn(0, 255)
                        Color.rgb(redAccent, cyan, blueBoost)
                    }
                    OpticalFilter.NEGATIVE -> {
                        val ir = (255 - ((r - 128) * 1.25f + 128).toInt()).coerceIn(0, 255)
                        val ig = (255 - ((g - 128) * 1.25f + 128).toInt()).coerceIn(0, 255)
                        val ib = (255 - ((b - 128) * 1.25f + 128).toInt()).coerceIn(0, 255)
                        Color.rgb(ir, ig, ib)
                    }
                    else -> p
                }
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
    }
}
