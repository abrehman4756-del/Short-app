package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import com.example.model.AspectRatioOption
import com.example.model.CollageProjectState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

data class CollageSlot(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class CollageLayoutTemplate(
    val id: String,
    val name: String,
    val cellCount: Int,
    val slots: List<CollageSlot>
)

object CollageLayouts {

    val allTemplates: List<CollageLayoutTemplate> by lazy { buildOver100Layouts() }

    fun templatesForCount(count: Int): List<CollageLayoutTemplate> =
        allTemplates.filter { it.cellCount == count.coerceIn(1, 9) }

    fun findById(id: String): CollageLayoutTemplate =
        allTemplates.firstOrNull { it.id == id } ?: allTemplates.first()

    private fun buildOver100Layouts(): List<CollageLayoutTemplate> {
        val list = mutableListOf<CollageLayoutTemplate>()

        // 1 photo layouts (4)
        list += CollageLayoutTemplate("c1_full", "Full", 1, listOf(CollageSlot(0f, 0f, 1f, 1f)))
        list += CollageLayoutTemplate("c1_frame", "Frame", 1, listOf(CollageSlot(0.08f, 0.08f, 0.92f, 0.92f)))
        list += CollageLayoutTemplate("c1_polaroid", "Polaroid", 1, listOf(CollageSlot(0.08f, 0.06f, 0.92f, 0.78f)))
        list += CollageLayoutTemplate("c1_cine", "Cinema", 1, listOf(CollageSlot(0f, 0.16f, 1f, 0.84f)))

        // 2 photo layouts (14 variations with weighted splits + inset PIP)
        val ratios2 = listOf(0.5f, 0.35f, 0.65f, 0.42f, 0.58f)
        ratios2.forEachIndexed { idx, r ->
            list += CollageLayoutTemplate("c2_v_$idx", "Split V ${idx + 1}", 2, listOf(
                CollageSlot(0f, 0f, r, 1f),
                CollageSlot(r, 0f, 1f, 1f)
            ))
            list += CollageLayoutTemplate("c2_h_$idx", "Split H ${idx + 1}", 2, listOf(
                CollageSlot(0f, 0f, 1f, r),
                CollageSlot(0f, r, 1f, 1f)
            ))
        }
        list += CollageLayoutTemplate("c2_pip_br", "PIP Corner", 2, listOf(
            CollageSlot(0f, 0f, 1f, 1f),
            CollageSlot(0.56f, 0.56f, 0.95f, 0.95f)
        ))
        list += CollageLayoutTemplate("c2_pip_tl", "PIP Top", 2, listOf(
            CollageSlot(0f, 0f, 1f, 1f),
            CollageSlot(0.05f, 0.05f, 0.44f, 0.44f)
        ))
        list += CollageLayoutTemplate("c2_dual_card", "Cards", 2, listOf(
            CollageSlot(0.04f, 0.08f, 0.48f, 0.84f),
            CollageSlot(0.52f, 0.16f, 0.96f, 0.92f)
        ))
        list += CollageLayoutTemplate("c2_stack_step", "Stagger", 2, listOf(
            CollageSlot(0.05f, 0.05f, 0.72f, 0.65f),
            CollageSlot(0.28f, 0.35f, 0.95f, 0.95f)
        ))

        // 3 photo layouts (18 variations)
        val ratios3 = listOf(0.333f, 0.5f, 0.62f, 0.38f)
        ratios3.forEachIndexed { idx, r ->
            list += CollageLayoutTemplate("c3_hero_l_$idx", "Hero Left ${idx + 1}", 3, listOf(
                CollageSlot(0f, 0f, r, 1f),
                CollageSlot(r, 0f, 1f, 0.5f),
                CollageSlot(r, 0.5f, 1f, 1f)
            ))
            list += CollageLayoutTemplate("c3_hero_r_$idx", "Hero Right ${idx + 1}", 3, listOf(
                CollageSlot(0f, 0f, 1f - r, 0.5f),
                CollageSlot(0f, 0.5f, 1f - r, 1f),
                CollageSlot(1f - r, 0f, 1f, 1f)
            ))
            list += CollageLayoutTemplate("c3_hero_t_$idx", "Hero Top ${idx + 1}", 3, listOf(
                CollageSlot(0f, 0f, 1f, r),
                CollageSlot(0f, r, 0.5f, 1f),
                CollageSlot(0.5f, r, 1f, 1f)
            ))
            list += CollageLayoutTemplate("c3_hero_b_$idx", "Hero Bot ${idx + 1}", 3, listOf(
                CollageSlot(0f, 0f, 0.5f, 1f - r),
                CollageSlot(0.5f, 0f, 1f, 1f - r),
                CollageSlot(0f, 1f - r, 1f, 1f)
            ))
        }
        list += CollageLayoutTemplate("c3_cols", "3 Columns", 3, listOf(
            CollageSlot(0f, 0f, 0.333f, 1f),
            CollageSlot(0.333f, 0f, 0.666f, 1f),
            CollageSlot(0.666f, 0f, 1f, 1f)
        ))
        list += CollageLayoutTemplate("c3_rows", "3 Rows", 3, listOf(
            CollageSlot(0f, 0f, 1f, 0.333f),
            CollageSlot(0f, 0.333f, 1f, 0.666f),
            CollageSlot(0f, 0.666f, 1f, 1f)
        ))

        // 4 photo layouts (18 variations)
        val mid4 = listOf(0.5f, 0.36f, 0.64f)
        mid4.forEachIndexed { i, mx ->
            mid4.forEachIndexed { j, my ->
                list += CollageLayoutTemplate("c4_grid_${i}_$j", "Quad ${i * 3 + j + 1}", 4, listOf(
                    CollageSlot(0f, 0f, mx, my),
                    CollageSlot(mx, 0f, 1f, my),
                    CollageSlot(0f, my, mx, 1f),
                    CollageSlot(mx, my, 1f, 1f)
                ))
            }
        }
        list += CollageLayoutTemplate("c4_strip_v", "4 Strips V", 4, (0 until 4).map {
            CollageSlot(it * 0.25f, 0f, (it + 1) * 0.25f, 1f)
        })
        list += CollageLayoutTemplate("c4_strip_h", "4 Strips H", 4, (0 until 4).map {
            CollageSlot(0f, it * 0.25f, 1f, (it + 1) * 0.25f)
        })
        list += CollageLayoutTemplate("c4_hero_l", "4 Bento L", 4, listOf(
            CollageSlot(0f, 0f, 0.58f, 1f),
            CollageSlot(0.58f, 0f, 1f, 0.333f),
            CollageSlot(0.58f, 0.333f, 1f, 0.666f),
            CollageSlot(0.58f, 0.666f, 1f, 1f)
        ))
        list += CollageLayoutTemplate("c4_hero_t", "4 Bento T", 4, listOf(
            CollageSlot(0f, 0f, 1f, 0.58f),
            CollageSlot(0f, 0.58f, 0.333f, 1f),
            CollageSlot(0.333f, 0.58f, 0.666f, 1f),
            CollageSlot(0.666f, 0.58f, 1f, 1f)
        ))
        list += CollageLayoutTemplate("c4_offset_1", "4 Asymmetric A", 4, listOf(
            CollageSlot(0f, 0f, 0.65f, 0.45f),
            CollageSlot(0.65f, 0f, 1f, 0.65f),
            CollageSlot(0f, 0.45f, 0.35f, 1f),
            CollageSlot(0.35f, 0.45f, 0.65f, 1f).let { CollageSlot(0.35f, 0.65f, 1f, 1f) }
        ))
        list += CollageLayoutTemplate("c4_mosaic_center", "4 Focus", 4, listOf(
            CollageSlot(0f, 0f, 0.5f, 0.5f),
            CollageSlot(0.5f, 0f, 1f, 0.5f),
            CollageSlot(0f, 0.5f, 0.5f, 1f),
            CollageSlot(0.5f, 0.5f, 1f, 1f)
        ))

        // 5..9 photo layouts (12 variations each => 60 more => > 110 total!)
        for (count in 5..9) {
            list += makeSplitGrid(count, topHero = true, suffix = "top")
            list += makeSplitGrid(count, topHero = false, suffix = "bot")
            list += makeLeftHeroGrid(count, leftHero = true, suffix = "left")
            list += makeLeftHeroGrid(count, leftHero = false, suffix = "right")
            list += makeBentoWeighted(count, splitRatio = 0.38f, suffix = "b1")
            list += makeBentoWeighted(count, splitRatio = 0.50f, suffix = "b2")
            list += makeBentoWeighted(count, splitRatio = 0.62f, suffix = "b3")
            list += makeMultiRowVariants(count, rowWeights = listOf(0.45f, 0.55f), suffix = "r1")
            list += makeMultiRowVariants(count, rowWeights = listOf(0.60f, 0.40f), suffix = "r2")
            list += makeColumnStrips(count, suffix = "cols")
            list += makeRowStrips(count, suffix = "rows")
            list += makeEditorialMosaic(count, suffix = "ed")
        }
        return list
    }

    private fun makeSplitGrid(count: Int, topHero: Boolean, suffix: String): CollageLayoutTemplate {
        val slots = mutableListOf<CollageSlot>()
        val topCount = if (topHero) 1 else (count / 2)
        val botCount = count - topCount
        val splitY = if (topHero) 0.52f else 0.48f
        for (i in 0 until topCount) {
            slots += CollageSlot(i.toFloat() / topCount, 0f, (i + 1).toFloat() / topCount, splitY)
        }
        for (i in 0 until botCount) {
            slots += CollageSlot(i.toFloat() / botCount, splitY, (i + 1).toFloat() / botCount, 1f)
        }
        return CollageLayoutTemplate("c${count}_$suffix", "$count • $suffix", count, slots)
    }

    private fun makeLeftHeroGrid(count: Int, leftHero: Boolean, suffix: String): CollageLayoutTemplate {
        val slots = mutableListOf<CollageSlot>()
        val leftCount = if (leftHero) 1 else (count / 2)
        val rightCount = count - leftCount
        val splitX = if (leftHero) 0.52f else 0.48f
        for (i in 0 until leftCount) {
            slots += CollageSlot(0f, i.toFloat() / leftCount, splitX, (i + 1).toFloat() / leftCount)
        }
        for (i in 0 until rightCount) {
            slots += CollageSlot(splitX, i.toFloat() / rightCount, 1f, (i + 1).toFloat() / rightCount)
        }
        return CollageLayoutTemplate("c${count}_$suffix", "$count • $suffix", count, slots)
    }

    private fun makeBentoWeighted(count: Int, splitRatio: Float, suffix: String): CollageLayoutTemplate {
        val slots = mutableListOf<CollageSlot>()
        val rows = 2
        val perTop = count / rows
        val perBot = count - perTop
        for (i in 0 until perTop) {
            slots += CollageSlot(i.toFloat() / perTop, 0f, (i + 1).toFloat() / perTop, splitRatio)
        }
        for (i in 0 until perBot) {
            slots += CollageSlot(i.toFloat() / perBot, splitRatio, (i + 1).toFloat() / perBot, 1f)
        }
        return CollageLayoutTemplate("c${count}_$suffix", "$count • $suffix", count, slots)
    }

    private fun makeMultiRowVariants(count: Int, rowWeights: List<Float>, suffix: String): CollageLayoutTemplate {
        val slots = mutableListOf<CollageSlot>()
        val r1Count = ceil(count / 2.0).toInt()
        val r2Count = count - r1Count
        val ySplit = rowWeights[0]
        for (i in 0 until r1Count) {
            val w = 1f / r1Count
            slots += CollageSlot(i * w, 0f, (i + 1) * w, ySplit)
        }
        for (i in 0 until r2Count) {
            val w = 1f / r2Count
            slots += CollageSlot(i * w, ySplit, (i + 1) * w, 1f)
        }
        return CollageLayoutTemplate("c${count}_$suffix", "$count • $suffix", count, slots)
    }

    private fun makeColumnStrips(count: Int, suffix: String): CollageLayoutTemplate {
        val w = 1f / count
        val slots = (0 until count).map { i -> CollageSlot(i * w, 0f, (i + 1) * w, 1f) }
        return CollageLayoutTemplate("c${count}_$suffix", "$count • Columns", count, slots)
    }

    private fun makeRowStrips(count: Int, suffix: String): CollageLayoutTemplate {
        val h = 1f / count
        val slots = (0 until count).map { i -> CollageSlot(0f, i * h, 1f, (i + 1) * h) }
        return CollageLayoutTemplate("c${count}_$suffix", "$count • Rows", count, slots)
    }

    private fun makeEditorialMosaic(count: Int, suffix: String): CollageLayoutTemplate {
        val slots = mutableListOf<CollageSlot>()
        slots += CollageSlot(0f, 0f, 0.55f, 0.55f)
        slots += CollageSlot(0.55f, 0f, 1f, 0.35f)
        slots += CollageSlot(0.55f, 0.35f, 1f, 0.70f)
        val remaining = count - 3
        val bottomCount = remaining.coerceAtLeast(1)
        for (i in 0 until bottomCount) {
            val left = i.toFloat() / bottomCount
            val right = (i + 1).toFloat() / bottomCount
            val top = if (left < 0.55f && i == 0) 0.55f else 0.70f
            slots += CollageSlot(left, top, right, 1f)
        }
        return CollageLayoutTemplate("c${count}_$suffix", "$count • Editorial", count, slots.take(count))
    }
}

object CollageRenderer {
    suspend fun renderCollageBitmap(
        context: Context,
        state: CollageProjectState,
        longEdgePx: Int = 1800
    ): Bitmap = withContext(Dispatchers.Default) {
        val (wRatio, hRatio) = when (state.aspectRatio) {
            AspectRatioOption.CUSTOM -> state.customWidth.coerceIn(320, 4096) to state.customHeight.coerceIn(320, 4096)
            else -> state.aspectRatio.widthRatio to state.aspectRatio.heightRatio
        }
        val (width, height) = if (wRatio >= hRatio) {
            longEdgePx to ((longEdgePx * hRatio.toFloat()) / wRatio).toInt().coerceAtLeast(200)
        } else {
            ((longEdgePx * wRatio.toFloat()) / hRatio).toInt().coerceAtLeast(200) to longEdgePx
        }

        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val gradHex = state.backgroundGradientHex
        if (gradHex != null) {
            bgPaint.shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                state.backgroundColorHex.toInt(), gradHex.toInt(), Shader.TileMode.CLAMP
            )
        } else {
            bgPaint.color = state.backgroundColorHex.toInt()
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val borderPx = (state.outerBorderDp / 360f) * minOf(width, height)
        val spacingPx = (state.innerSpacingDp / 360f) * minOf(width, height)
        val radiusPx = (state.cornerRadiusDp / 360f) * minOf(width, height)
        val contentLeft = borderPx
        val contentTop = borderPx
        val contentWidth = (width - borderPx * 2f).coerceAtLeast(64f)
        val contentHeight = (height - borderPx * 2f).coerceAtLeast(64f)

        val template = CollageLayouts.findById(state.layoutId)
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (state.isFreestyle) {
            state.cells.forEach { cell ->
                val cw = cell.freeWidthFraction * contentWidth
                val ch = cell.freeHeightFraction * contentHeight
                val cx = contentLeft + cell.freeX * contentWidth
                val cy = contentTop + cell.freeY * contentHeight
                val rect = RectF(cx - cw / 2f, cy - ch / 2f, cx + cw / 2f, cy + ch / 2f)
                drawCell(context, canvas, rect, radiusPx, cell.imageUri, cell.zoom, cell.panX, cell.panY, cell.rotationDegrees, cellPaint)
            }
        } else {
            template.slots.forEachIndexed { index, slot ->
                val cell = state.cells.getOrNull(index)
                val halfGap = spacingPx / 2f
                val rect = RectF(
                    contentLeft + slot.left * contentWidth + (if (slot.left > 0.01f) halfGap else 0f),
                    contentTop + slot.top * contentHeight + (if (slot.top > 0.01f) halfGap else 0f),
                    contentLeft + slot.right * contentWidth - (if (slot.right < 0.99f) halfGap else 0f),
                    contentTop + slot.bottom * contentHeight - (if (slot.bottom < 0.99f) halfGap else 0f)
                )
                drawCell(
                    context, canvas, rect, radiusPx,
                    cell?.imageUri,
                    cell?.zoom ?: 1f,
                    cell?.panX ?: 0f,
                    cell?.panY ?: 0f,
                    cell?.rotationDegrees ?: 0f,
                    cellPaint
                )
            }
        }
        out
    }

    private fun drawCell(
        context: Context,
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        uriStr: String?,
        zoom: Float,
        panX: Float,
        panY: Float,
        rotationDeg: Float,
        paint: Paint
    ) {
        if (rect.width() <= 2f || rect.height() <= 2f) return
        canvas.save()
        if (rotationDeg != 0f) {
            canvas.rotate(rotationDeg, rect.centerX(), rect.centerY())
        }
        val clipPath = Path().apply {
            addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        val slotBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF23293D.toInt() }
        canvas.drawRect(rect, slotBg)

        if (!uriStr.isNullOrBlank()) {
            val bmp = PhotoEngine.decodeSampledBitmapSync(context, Uri.parse(uriStr), 1024)
            if (bmp != null) {
                val baseScale = maxOf(rect.width() / bmp.width, rect.height() / bmp.height) * zoom.coerceIn(0.5f, 4f)
                val drawW = bmp.width * baseScale
                val drawH = bmp.height * baseScale
                val left = rect.centerX() - drawW / 2f + panX * rect.width() * 0.5f
                val top = rect.centerY() - drawH / 2f + panY * rect.height() * 0.5f
                val dst = RectF(left, top, left + drawW, top + drawH)
                canvas.drawBitmap(bmp, null, dst, paint)
                bmp.recycle()
            }
        }
        canvas.restore()
    }
}
