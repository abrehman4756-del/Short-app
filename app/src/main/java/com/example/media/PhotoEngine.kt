package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.ColorAdjustments
import com.example.model.HslAdjustments
import com.example.model.PhotoProjectState
import com.example.model.StickerKind
import com.example.model.StickerLayerItem
import com.example.model.TextAlignMode
import com.example.model.TextFontStyle
import com.example.model.TextLayerItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class FilterPreset(
    val name: String,
    val adjustments: ColorAdjustments
)

object PhotoEngine {

    val filterPresets: List<FilterPreset> = listOf(
        FilterPreset("Original", ColorAdjustments()),
        FilterPreset("Vivid", ColorAdjustments(contrast = 1.15f, saturation = 1.38f, sharpness = 0.25f)),
        FilterPreset("Cinema", ColorAdjustments(contrast = 1.22f, saturation = 0.88f, temperature = -0.15f, shadows = -0.12f, vignette = 0.35f)),
        FilterPreset("Golden", ColorAdjustments(brightness = 0.06f, saturation = 1.22f, temperature = 0.38f, highlights = 0.1f)),
        FilterPreset("Noir", ColorAdjustments(contrast = 1.35f, saturation = 0f, vignette = 0.45f)),
        FilterPreset("Retro 90s", ColorAdjustments(contrast = 0.92f, saturation = 0.78f, temperature = 0.22f, tint = 0.1f, vignette = 0.3f)),
        FilterPreset("Cyber", ColorAdjustments(contrast = 1.25f, saturation = 1.45f, temperature = -0.35f, tint = 0.32f)),
        FilterPreset("Crisp", ColorAdjustments(contrast = 1.18f, sharpness = 0.55f, highlights = 0.12f)),
        FilterPreset("Matte", ColorAdjustments(brightness = 0.05f, contrast = 0.82f, saturation = 0.85f, shadows = 0.2f)),
        FilterPreset("Sunset", ColorAdjustments(contrast = 1.12f, saturation = 1.28f, temperature = 0.42f, tint = 0.18f)),
        FilterPreset("Arctic", ColorAdjustments(brightness = 0.04f, contrast = 1.1f, saturation = 0.92f, temperature = -0.45f)),
        FilterPreset("Moody", ColorAdjustments(brightness = -0.08f, contrast = 1.28f, saturation = 0.72f, vignette = 0.5f))
    )

    fun decodeSampledBitmapSync(context: Context, uri: Uri, maxDim: Int = 1440): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val exifRotation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            }.getOrDefault(0f)

            if (exifRotation != 0f) {
                val m = Matrix().apply { postRotate(exifRotation) }
                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                if (rotated != raw) raw.recycle()
                rotated
            } else raw
        } catch (_: Exception) {
            null
        }
    }

    suspend fun loadBaseBitmap(context: Context, state: PhotoProjectState, maxDim: Int = 1600): Bitmap? =
        withContext(Dispatchers.IO) {
            val procPath = state.processedFilePath
            if (!procPath.isNullOrBlank()) {
                val f = File(procPath)
                if (f.exists()) {
                    return@withContext decodeSampledBitmapSync(context, Uri.fromFile(f), maxDim)
                }
            }
            val src = state.sourceUri ?: return@withContext null
            decodeSampledBitmapSync(context, Uri.parse(src), maxDim)
        }

    fun saveTempProcessedBitmap(context: Context, bitmap: Bitmap): File {
        val dir = File(context.filesDir, "photo_edits").apply { mkdirs() }
        val file = File(dir, "ai_photo_${UUID.randomUUID().toString().take(8)}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    suspend fun renderPhotoState(
        context: Context,
        sourceBitmap: Bitmap,
        state: PhotoProjectState
    ): Bitmap = withContext(Dispatchers.Default) {
        // 1. Crop
        val cLeft = (state.cropLeft.coerceIn(0f, 0.9f) * sourceBitmap.width).roundToInt()
        val cTop = (state.cropTop.coerceIn(0f, 0.9f) * sourceBitmap.height).roundToInt()
        val cRight = (state.cropRight.coerceIn(state.cropLeft + 0.08f, 1f) * sourceBitmap.width).roundToInt()
        val cBottom = (state.cropBottom.coerceIn(state.cropTop + 0.08f, 1f) * sourceBitmap.height).roundToInt()
        val cropped = Bitmap.createBitmap(
            sourceBitmap,
            cLeft,
            cTop,
            (cRight - cLeft).coerceAtLeast(16),
            (cBottom - cTop).coerceAtLeast(16)
        )

        // 2. Rotate & Flip
        val matrix = Matrix().apply {
            if (state.flipHorizontal || state.flipVertical) {
                postScale(if (state.flipHorizontal) -1f else 1f, if (state.flipVertical) -1f else 1f)
            }
            if (state.rotationDegrees != 0f) {
                postRotate(state.rotationDegrees)
            }
        }
        var working = if (!matrix.isIdentity) {
            Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, matrix, true).also {
                if (it != cropped) cropped.recycle()
            }
        } else cropped

        // 3. Resize if explicitly specified
        if (state.targetResizeWidth in 64..4096 && state.targetResizeHeight in 64..4096) {
            val resized = Bitmap.createScaledBitmap(working, state.targetResizeWidth, state.targetResizeHeight, true)
            if (resized != working) working.recycle()
            working = resized
        }

        // 4. Optional Background Replacement (solid backdrop behind semi-transparent or portrait)
        val output = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        state.backgroundReplacementHex?.let { bgHex ->
            canvas.drawColor(bgHex.toInt())
        }

        // 5. Optional Background Blur (radial focus blur)
        if (state.backgroundBlurRadius > 1f) {
            val blurredBg = fastBoxBlur(working, state.backgroundBlurRadius.toInt().coerceIn(2, 24))
            canvas.drawBitmap(blurredBg, 0f, 0f, null)
            blurredBg.recycle()
        }

        // 6. ColorMatrix (Brightness, Contrast, Saturation, Exposure, Temperature, Tint, HSL)
        val cm = buildColorMatrix(state.colorAdjustments, state.hslAdjustments)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }

        val drawSrc = if (state.blurRadius > 1f) {
            fastBoxBlur(working, state.blurRadius.toInt().coerceIn(2, 24))
        } else working

        if (state.backgroundBlurRadius > 1f && state.blurRadius <= 1f) {
            // Blend sharp center over blurred background
            val sharpCenter = Bitmap.createBitmap(drawSrc.width, drawSrc.height, Bitmap.Config.ARGB_8888)
            val cCanvas = Canvas(sharpCenter)
            cCanvas.drawBitmap(drawSrc, 0f, 0f, paint)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    drawSrc.width / 2f, drawSrc.height / 2f,
                    minOf(drawSrc.width, drawSrc.height) * 0.45f,
                    intArrayOf(0xFFFFFFFF.toInt(), 0xEEFFFFFF.toInt(), 0x00FFFFFF),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            val masked = Bitmap.createBitmap(drawSrc.width, drawSrc.height, Bitmap.Config.ARGB_8888)
            val mCanvas = Canvas(masked)
            mCanvas.drawOval(
                RectF(
                    drawSrc.width * 0.14f,
                    drawSrc.height * 0.12f,
                    drawSrc.width * 0.86f,
                    drawSrc.height * 0.88f
                ),
                maskPaint
            )
            val xfer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
            }
            mCanvas.drawBitmap(sharpCenter, 0f, 0f, xfer)
            canvas.drawBitmap(masked, 0f, 0f, null)
            sharpCenter.recycle()
            masked.recycle()
        } else {
            canvas.drawBitmap(drawSrc, 0f, 0f, paint)
        }

        if (drawSrc !== working) drawSrc.recycle()
        if (working !== sourceBitmap) working.recycle()

        // 7. Vignette overlay
        if (state.colorAdjustments.vignette > 0.02f) {
            val alpha = (state.colorAdjustments.vignette.coerceIn(0f, 1f) * 210).toInt()
            val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    output.width / 2f, output.height / 2f,
                    maxOf(output.width, output.height) * 0.65f,
                    intArrayOf(0x00000000, 0x00000000, (alpha shl 24)),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, output.width.toFloat(), output.height.toFloat(), vPaint)
        }

        // 8. Stickers & Text overlays
        drawStickersOnCanvas(context, canvas, output.width, output.height, state.stickerLayers)
        drawTextLayersOnCanvas(context, canvas, output.width, output.height, state.textLayers)

        output
    }

    fun buildColorMatrix(adj: ColorAdjustments, hsl: HslAdjustments = HslAdjustments()): ColorMatrix {
        val cm = ColorMatrix()

        // Saturation
        val satMatrix = ColorMatrix().apply {
            setSaturation((adj.saturation + hsl.saturationBoost).coerceIn(0f, 3f))
        }
        cm.postConcat(satMatrix)

        // Contrast + Brightness + Exposure + Highlights/Shadows approximation
        val contrast = adj.contrast.coerceIn(0.4f, 2.2f)
        val translate = ((adj.brightness + adj.exposure * 0.5f + hsl.lightnessBoost * 0.5f +
            (adj.highlights + adj.shadows) * 0.15f) * 255f) + (1f - contrast) * 128f

        // Temperature & Tint
        val rScale = contrast * (1f + adj.temperature * 0.22f + adj.tint * 0.1f)
        val gScale = contrast * (1f - adj.tint * 0.15f)
        val bScale = contrast * (1f - adj.temperature * 0.22f + adj.tint * 0.1f)

        val toneMatrix = ColorMatrix(
            floatArrayOf(
                rScale, 0f, 0f, 0f, translate,
                0f, gScale, 0f, 0f, translate,
                0f, 0f, bScale, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(toneMatrix)

        // Hue shift
        if (hsl.hueShift != 0f) {
            val angle = hsl.hueShift / 180f * Math.PI.toFloat()
            val cosVal = cos(angle.toDouble()).toFloat()
            val sinVal = sin(angle.toDouble()).toFloat()
            val lumR = 0.213f
            val lumG = 0.715f
            val lumB = 0.072f
            val hueMatrix = ColorMatrix(
                floatArrayOf(
                    lumR + cosVal * (1 - lumR) + sinVal * (-lumR), lumG + cosVal * (-lumG) + sinVal * (-lumG), lumB + cosVal * (-lumB) + sinVal * (1 - lumB), 0f, 0f,
                    lumR + cosVal * (-lumR) + sinVal * (0.143f), lumG + cosVal * (1 - lumG) + sinVal * (0.140f), lumB + cosVal * (-lumB) + sinVal * (-0.283f), 0f, 0f,
                    lumR + cosVal * (-lumR) + sinVal * (-(1 - lumR)), lumG + cosVal * (-lumG) + sinVal * (lumG), lumB + cosVal * (1 - lumB) + sinVal * (lumB), 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            cm.postConcat(hueMatrix)
        }
        return cm
    }

    fun fastBoxBlur(source: Bitmap, radius: Int): Bitmap {
        val w = (source.width / 2).coerceAtLeast(16)
        val h = (source.height / 2).coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val r = radius.coerceIn(1, 20)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        // Horizontal + Vertical separable box pass
        for (y in 0 until h) {
            for (x in 0 until w) {
                var aSum = 0; var rSum = 0; var gSum = 0; var bSum = 0; var count = 0
                val xStart = maxOf(0, x - r)
                val xEnd = minOf(w - 1, x + r)
                for (kx in xStart..xEnd step 2) {
                    val c = pixels[y * w + kx]
                    aSum += (c ushr 24) and 0xFF
                    rSum += (c ushr 16) and 0xFF
                    gSum += (c ushr 8) and 0xFF
                    bSum += c and 0xFF
                    count++
                }
                out[y * w + x] = ((aSum / count) shl 24) or ((rSum / count) shl 16) or ((gSum / count) shl 8) or (bSum / count)
            }
        }
        for (x in 0 until w) {
            for (y in 0 until h) {
                var aSum = 0; var rSum = 0; var gSum = 0; var bSum = 0; var count = 0
                val yStart = maxOf(0, y - r)
                val yEnd = minOf(h - 1, y + r)
                for (ky in yStart..yEnd step 2) {
                    val c = out[ky * w + x]
                    aSum += (c ushr 24) and 0xFF
                    rSum += (c ushr 16) and 0xFF
                    gSum += (c ushr 8) and 0xFF
                    bSum += c and 0xFF
                    count++
                }
                pixels[y * w + x] = ((aSum / count) shl 24) or ((rSum / count) shl 16) or ((gSum / count) shl 8) or (bSum / count)
            }
        }
        small.setPixels(pixels, 0, w, 0, 0, w, h)
        val upscaled = Bitmap.createScaledBitmap(small, source.width, source.height, true)
        small.recycle()
        return upscaled
    }

    fun resolveTypeface(context: Context, style: TextFontStyle): Typeface {
        val resId = when (style) {
            TextFontStyle.MODERN_SANS -> R.font.plus_jakarta_sans
            TextFontStyle.STUDIO_DISPLAY -> R.font.space_grotesk
            TextFontStyle.EDITORIAL_SERIF -> R.font.playfair_display
            TextFontStyle.SCRIPT_BRUSH -> R.font.pacifico
            TextFontStyle.BOLD_CONDENSED -> R.font.oswald
            TextFontStyle.TECH_MONO -> R.font.jetbrains_mono
        }
        return runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    fun drawTextLayersOnCanvas(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        layers: List<TextLayerItem>
    ) {
        val baseDensity = minOf(width, height) / 360f
        layers.forEach { layer ->
            canvas.save()
            val cx = layer.xFraction * width
            val cy = layer.yFraction * height
            canvas.translate(cx, cy)
            canvas.rotate(layer.rotationDegrees)
            canvas.scale(layer.scale, layer.scale)

            val tf = resolveTypeface(context, layer.fontStyle)
            val textSizePx = layer.fontSizeSp * baseDensity
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = tf
                textSize = textSizePx
                textAlign = when (layer.alignMode) {
                    TextAlignMode.LEFT -> Paint.Align.LEFT
                    TextAlignMode.CENTER -> Paint.Align.CENTER
                    TextAlignMode.RIGHT -> Paint.Align.RIGHT
                }
            }
            val lines = layer.text.split("\n")
            val lineHeight = textSizePx * 1.25f
            val maxW = lines.maxOfOrNull { paint.measureText(it) } ?: 0f
            val totalH = lines.size * lineHeight

            if ((layer.backgroundColorHex ushr 24) > 0) {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = layer.backgroundColorHex.toInt()
                }
                val pad = 12f * baseDensity
                val rectLeft = when (layer.alignMode) {
                    TextAlignMode.LEFT -> -pad
                    TextAlignMode.CENTER -> -maxW / 2f - pad
                    TextAlignMode.RIGHT -> -maxW - pad
                }
                canvas.drawRoundRect(
                    RectF(rectLeft, -totalH / 2f - pad * 0.5f, rectLeft + maxW + pad * 2f, totalH / 2f + pad * 0.5f),
                    10f * baseDensity, 10f * baseDensity, bgPaint
                )
            }

            lines.forEachIndexed { i, line ->
                val y = -totalH / 2f + (i + 0.8f) * lineHeight
                if (layer.hasShadow) {
                    paint.setShadowLayer(6f * baseDensity, 2f * baseDensity, 3f * baseDensity, 0xAA000000.toInt())
                } else {
                    paint.clearShadowLayer()
                }
                if (layer.outlineWidth > 0f) {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = layer.outlineWidth * baseDensity
                    paint.color = layer.outlineColorHex.toInt()
                    canvas.drawText(line, 0f, y, paint)
                }
                paint.style = Paint.Style.FILL
                paint.color = layer.textColorHex.toInt()
                canvas.drawText(line, 0f, y, paint)
            }
            canvas.restore()
        }
    }

    fun drawStickersOnCanvas(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        stickers: List<StickerLayerItem>
    ) {
        val baseSize = minOf(width, height) * 0.16f
        stickers.forEach { sticker ->
            canvas.save()
            val cx = sticker.xFraction * width
            val cy = sticker.yFraction * height
            canvas.translate(cx, cy)
            canvas.rotate(sticker.rotationDegrees)
            canvas.scale(sticker.scale, sticker.scale)

            when (sticker.kind) {
                StickerKind.EMOJI -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = baseSize
                        textAlign = Paint.Align.CENTER
                        alpha = (sticker.opacity.coerceIn(0f, 1f) * 255).toInt()
                    }
                    canvas.drawText(sticker.content, 0f, baseSize * 0.35f, p)
                }
                StickerKind.STUDIO_BADGE -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFFFF3D68.toInt()
                        alpha = (sticker.opacity.coerceIn(0f, 1f) * 255).toInt()
                    }
                    val rect = RectF(-baseSize * 0.9f, -baseSize * 0.35f, baseSize * 0.9f, baseSize * 0.35f)
                    canvas.drawRoundRect(rect, baseSize * 0.2f, baseSize * 0.2f, p)
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFFFFFFFF.toInt()
                        textSize = baseSize * 0.32f
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.DEFAULT_BOLD
                    }
                    canvas.drawText(sticker.content, 0f, baseSize * 0.11f, tp)
                }
                StickerKind.CUSTOM_IMAGE -> {
                    val bmp = decodeSampledBitmapSync(context, Uri.parse(sticker.content), 512)
                    if (bmp != null) {
                        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                            alpha = (sticker.opacity.coerceIn(0f, 1f) * 255).toInt()
                        }
                        val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                        val w = baseSize * 1.4f
                        val h = w / aspect
                        canvas.drawBitmap(bmp, null, RectF(-w / 2f, -h / 2f, w / 2f, h / 2f), p)
                        bmp.recycle()
                    }
                }
            }
            canvas.restore()
        }
    }
}
