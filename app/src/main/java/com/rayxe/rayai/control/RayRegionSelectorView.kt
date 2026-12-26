package com.rayxe.rayai.control

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen, user-driven region selector for a screenshot.
 * The user drags a rectangle; only that crop is passed to local OCR/image labeling.
 */
class RayRegionSelectorView(
    context: Context,
    private val source: Bitmap,
    private val onSelection: (Bitmap?, PointF?) -> Unit
) : View(context) {
    private val density = resources.displayMetrics.density
    private val imageToView = Matrix()
    private val viewToImage = Matrix()
    private val imageBounds = RectF()
    private val selectionBounds = RectF()
    private val cancelBounds = RectF()

    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val selectionFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(42, 83, 218, 251)
        style = Paint.Style.FILL
    }
    private val selectionStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(83, 218, 251)
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }
    private val instructionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 15f * density
        setShadowLayer(3f * density, 0f, 2f * density, Color.BLACK)
    }
    private val buttonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(40, 45, 60)
        style = Paint.Style.FILL
    }
    private val buttonTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 14f * density
        textAlign = Paint.Align.CENTER
    }

    private var selecting = false
    private var finished = false
    private var downX = 0f
    private var downY = 0f

    init {
        isFocusable = true
        isClickable = true
        contentDescription = "เลือกพื้นที่บนหน้าจอโดยลากนิ้วครอบบริเวณที่สนใจ"
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val scale = min(w.toFloat() / source.width, h.toFloat() / source.height)
        val displayWidth = source.width * scale
        val displayHeight = source.height * scale
        val left = (w - displayWidth) / 2f
        val top = (h - displayHeight) / 2f
        imageToView.reset()
        imageToView.setScale(scale, scale)
        imageToView.postTranslate(left, top)
        imageToView.invert(viewToImage)
        imageBounds.set(left, top, left + displayWidth, top + displayHeight)

        val margin = 16f * density
        val buttonWidth = 92f * density
        val buttonHeight = 42f * density
        cancelBounds.set(
            w - margin - buttonWidth,
            margin,
            w - margin,
            margin + buttonHeight
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(source, imageToView, imagePaint)

        if (selecting || !selectionBounds.isEmpty) {
            canvas.drawRect(selectionBounds, selectionFill)
            canvas.drawRect(selectionBounds, selectionStroke)
            drawCornerMarks(canvas, selectionBounds)
        }

        val margin = 16f * density
        canvas.drawText(
            "ลากนิ้วล้อมบริเวณที่ต้องการถาม RAY",
            margin,
            height - margin,
            instructionPaint
        )
        canvas.drawRoundRect(cancelBounds, 12f * density, 12f * density, buttonPaint)
        canvas.drawText(
            "ยกเลิก",
            cancelBounds.centerX(),
            cancelBounds.centerY() + 5f * density,
            buttonTextPaint
        )
    }

    private fun drawCornerMarks(canvas: Canvas, rect: RectF) {
        val length = 14f * density
        val stroke = Paint(selectionStroke).apply { strokeWidth = 4f * density }
        canvas.drawLine(rect.left, rect.top, rect.left + length, rect.top, stroke)
        canvas.drawLine(rect.left, rect.top, rect.left, rect.top + length, stroke)
        canvas.drawLine(rect.right, rect.top, rect.right - length, rect.top, stroke)
        canvas.drawLine(rect.right, rect.top, rect.right, rect.top + length, stroke)
        canvas.drawLine(rect.left, rect.bottom, rect.left + length, rect.bottom, stroke)
        canvas.drawLine(rect.left, rect.bottom, rect.left, rect.bottom - length, stroke)
        canvas.drawLine(rect.right, rect.bottom, rect.right - length, rect.bottom, stroke)
        canvas.drawLine(rect.right, rect.bottom, rect.right, rect.bottom - length, stroke)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (finished) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (cancelBounds.contains(event.x, event.y)) {
                    finish(null, null)
                    return true
                }
                if (!imageBounds.contains(event.x, event.y)) return false
                selecting = true
                downX = event.x
                downY = event.y
                selectionBounds.set(downX, downY, downX, downY)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!selecting) return false
                updateSelection(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!selecting) return false
                updateSelection(event.x, event.y)
                selecting = false
                val minimum = 24f * density
                if (selectionBounds.width() < minimum || selectionBounds.height() < minimum) {
                    selectionBounds.setEmpty()
                    invalidate()
                    return true
                }
                finish(createCrop(), selectedCenter())
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (selecting) {
                    selecting = false
                    selectionBounds.setEmpty()
                    invalidate()
                }
                return true
            }
        }
        return true
    }

    private fun updateSelection(x: Float, y: Float) {
        val boundedX = x.coerceIn(imageBounds.left, imageBounds.right)
        val boundedY = y.coerceIn(imageBounds.top, imageBounds.bottom)
        selectionBounds.set(
            min(downX, boundedX),
            min(downY, boundedY),
            max(downX, boundedX),
            max(downY, boundedY)
        )
        invalidate()
    }

    private fun createCrop(): Bitmap? {
        val mapped = RectF(selectionBounds)
        if (!viewToImage.mapRect(mapped)) return null

        val left = floor(mapped.left).toInt().coerceIn(0, source.width - 1)
        val top = floor(mapped.top).toInt().coerceIn(0, source.height - 1)
        val right = ceil(mapped.right).toInt().coerceIn(left + 1, source.width)
        val bottom = ceil(mapped.bottom).toInt().coerceIn(top + 1, source.height)
        val cropWidth = right - left
        val cropHeight = bottom - top
        if (cropWidth < 2 || cropHeight < 2) return null

        return runCatching {
            Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
        }.getOrNull()
    }


    private fun selectedCenter(): PointF? {
        if (selectionBounds.isEmpty) return null
        val mapped = RectF(selectionBounds)
        if (!viewToImage.mapRect(mapped)) return null
        val x = (mapped.centerX() / source.width).coerceIn(0f, 1f)
        val y = (mapped.centerY() / source.height).coerceIn(0f, 1f)
        return PointF(x, y)
    }

    fun dispose() {
        if (!source.isRecycled) source.recycle()
    }

    private fun finish(bitmap: Bitmap?, normalizedPoint: PointF?) {
        if (finished) {
            bitmap?.recycle()
            return
        }
        finished = true
        onSelection(bitmap, normalizedPoint)
    }
}
