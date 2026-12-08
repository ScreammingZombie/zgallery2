package com.pvm.zombiegallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// Muestra la imagen con un rectangulo de recorte que se mueve y se agranda con el dedo.
class CropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var bmp: Bitmap? = null
    private val dest = RectF()
    private val crop = RectF()

    private val paintImg = Paint(Paint.FILTER_BITMAP_FLAG)
    private val paintDim = Paint().apply { color = 0xAA000000.toInt() }
    private val paintLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF7ED321.toInt()
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
    }
    private val paintThird = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x667ED321
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val paintHandle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF7ED321.toInt()
        style = Paint.Style.FILL
    }

    private val touch = dp(30f)
    private val minSize = dp(40f)
    private var mode = NONE
    private var lastX = 0f
    private var lastY = 0f

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    fun setBitmap(b: Bitmap) {
        bmp = b
        layoutImage()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutImage()
    }

    private fun layoutImage() {
        val b = bmp ?: return
        if (width <= 0 || height <= 0) return
        val s = min(width.toFloat() / b.width, height.toFloat() / b.height)
        val w = b.width * s
        val h = b.height * s
        dest.set((width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f)
        crop.set(dest)
    }

    // Zona elegida, en pixeles de la imagen.
    fun cropRect(): Rect? {
        val b = bmp ?: return null
        if (dest.width() <= 0f) return null
        val s = b.width / dest.width()
        val l = ((crop.left - dest.left) * s).roundToInt().coerceIn(0, b.width - 1)
        val t = ((crop.top - dest.top) * s).roundToInt().coerceIn(0, b.height - 1)
        val r = ((crop.right - dest.left) * s).roundToInt().coerceIn(l + 1, b.width)
        val bt = ((crop.bottom - dest.top) * s).roundToInt().coerceIn(t + 1, b.height)
        return Rect(l, t, r, bt)
    }

    fun isFullImage(): Boolean {
        val b = bmp ?: return true
        val r = cropRect() ?: return true
        return r.left <= 1 && r.top <= 1 && r.right >= b.width - 1 && r.bottom >= b.height - 1
    }

    override fun onDraw(canvas: Canvas) {
        val b = bmp ?: return
        canvas.drawBitmap(b, null, dest, paintImg)
        canvas.drawRect(dest.left, dest.top, dest.right, crop.top, paintDim)
        canvas.drawRect(dest.left, crop.bottom, dest.right, dest.bottom, paintDim)
        canvas.drawRect(dest.left, crop.top, crop.left, crop.bottom, paintDim)
        canvas.drawRect(crop.right, crop.top, dest.right, crop.bottom, paintDim)

        val w3 = crop.width() / 3f
        val h3 = crop.height() / 3f
        for (i in 1..2) {
            canvas.drawLine(crop.left + w3 * i, crop.top, crop.left + w3 * i, crop.bottom, paintThird)
            canvas.drawLine(crop.left, crop.top + h3 * i, crop.right, crop.top + h3 * i, paintThird)
        }
        canvas.drawRect(crop, paintLine)

        val r = dp(7f)
        val cx = crop.centerX()
        val cy = crop.centerY()
        canvas.drawCircle(crop.left, crop.top, r, paintHandle)
        canvas.drawCircle(crop.right, crop.top, r, paintHandle)
        canvas.drawCircle(crop.left, crop.bottom, r, paintHandle)
        canvas.drawCircle(crop.right, crop.bottom, r, paintHandle)
        canvas.drawCircle(cx, crop.top, r, paintHandle)
        canvas.drawCircle(cx, crop.bottom, r, paintHandle)
        canvas.drawCircle(crop.left, cy, r, paintHandle)
        canvas.drawCircle(crop.right, cy, r, paintHandle)
    }

    private fun near(x: Float, y: Float, px: Float, py: Float) = abs(x - px) <= touch && abs(y - py) <= touch

    private fun hit(x: Float, y: Float): Int {
        if (near(x, y, crop.left, crop.top)) return TL
        if (near(x, y, crop.right, crop.top)) return TR
        if (near(x, y, crop.left, crop.bottom)) return BL
        if (near(x, y, crop.right, crop.bottom)) return BR
        if (near(x, y, crop.centerX(), crop.top)) return T
        if (near(x, y, crop.centerX(), crop.bottom)) return B
        if (near(x, y, crop.left, crop.centerY())) return L
        if (near(x, y, crop.right, crop.centerY())) return R
        if (crop.contains(x, y)) return MOVE
        return NONE
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                mode = hit(e.x, e.y)
                lastX = e.x
                lastY = e.y
                return mode != NONE
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - lastX
                val dy = e.y - lastY
                lastX = e.x
                lastY = e.y
                drag(dx, dy)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> mode = NONE
        }
        return true
    }

    private fun drag(dx0: Float, dy0: Float) {
        if (mode == MOVE) {
            var dx = dx0
            var dy = dy0
            if (crop.left + dx < dest.left) dx = dest.left - crop.left
            if (crop.right + dx > dest.right) dx = dest.right - crop.right
            if (crop.top + dy < dest.top) dy = dest.top - crop.top
            if (crop.bottom + dy > dest.bottom) dy = dest.bottom - crop.bottom
            crop.offset(dx, dy)
            return
        }
        if (mode == TL || mode == L || mode == BL) {
            crop.left = (crop.left + dx0).coerceIn(dest.left, crop.right - minSize)
        }
        if (mode == TR || mode == R || mode == BR) {
            crop.right = (crop.right + dx0).coerceIn(crop.left + minSize, dest.right)
        }
        if (mode == TL || mode == T || mode == TR) {
            crop.top = (crop.top + dy0).coerceIn(dest.top, crop.bottom - minSize)
        }
        if (mode == BL || mode == B || mode == BR) {
            crop.bottom = (crop.bottom + dy0).coerceIn(crop.top + minSize, dest.bottom)
        }
    }

    companion object {
        private const val NONE = 0
        private const val MOVE = 1
        private const val TL = 2
        private const val TR = 3
        private const val BL = 4
        private const val BR = 5
        private const val L = 6
        private const val T = 7
        private const val R = 8
        private const val B = 9
    }
}
