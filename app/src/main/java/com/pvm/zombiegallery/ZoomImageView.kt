package com.pvm.zombiegallery

import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.abs
import kotlin.math.min

// Imagen con zoom de pellizco, arrastre y doble toque (vuelve al tamano original).
class ZoomImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : AppCompatImageView(context, attrs) {

    private val m = Matrix()
    private val vals = FloatArray(9)
    private val rect = RectF()
    private var baseScale = 1f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoomBy(detector.scaleFactor, detector.focusX, detector.focusY)
                return true
            }
        })

    private val gestures = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (isZoomed()) fit() else zoomBy(2.5f, e.x, e.y)
                return true
            }

            override fun onScroll(
                e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float
            ): Boolean {
                if (!isZoomed()) return false
                val moved = translate(-distanceX, -distanceY)
                parent?.requestDisallowInterceptTouchEvent(moved)
                return true
            }
        })

    init {
        scaleType = android.widget.ImageView.ScaleType.MATRIX
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        fit()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fit()
    }

    private fun scaleNow(): Float {
        m.getValues(vals)
        return vals[Matrix.MSCALE_X]
    }

    private fun transX(): Float {
        m.getValues(vals)
        return vals[Matrix.MTRANS_X]
    }

    private fun isZoomed(): Boolean = scaleNow() > baseScale * 1.02f

    // Vuelve al tamano original (la imagen entera, centrada).
    fun fit() {
        val d = drawable ?: return
        val vw = width.toFloat()
        val vh = height.toFloat()
        val dw = d.intrinsicWidth.toFloat()
        val dh = d.intrinsicHeight.toFloat()
        if (vw <= 0f || vh <= 0f || dw <= 0f || dh <= 0f) return
        baseScale = min(vw / dw, vh / dh)
        m.reset()
        m.postScale(baseScale, baseScale)
        m.postTranslate((vw - dw * baseScale) / 2f, (vh - dh * baseScale) / 2f)
        imageMatrix = m
    }

    private fun zoomBy(factor: Float, fx: Float, fy: Float) {
        val cur = scaleNow()
        if (cur <= 0f) return
        val target = (cur * factor).coerceIn(baseScale, baseScale * 8f)
        val real = target / cur
        m.postScale(real, real, fx, fy)
        clamp()
        imageMatrix = m
    }

    // Devuelve true si se movio en horizontal.
    private fun translate(dx: Float, dy: Float): Boolean {
        val before = transX()
        m.postTranslate(dx, dy)
        clamp()
        imageMatrix = m
        return abs(transX() - before) > 0.5f
    }

    private fun clamp() {
        val d = drawable ?: return
        rect.set(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        m.mapRect(rect)
        val vw = width.toFloat()
        val vh = height.toFloat()
        var dx = 0f
        var dy = 0f
        if (rect.width() <= vw) {
            dx = (vw - rect.width()) / 2f - rect.left
        } else if (rect.left > 0f) {
            dx = -rect.left
        } else if (rect.right < vw) {
            dx = vw - rect.right
        }
        if (rect.height() <= vh) {
            dy = (vh - rect.height()) / 2f - rect.top
        } else if (rect.top > 0f) {
            dy = -rect.top
        } else if (rect.bottom < vh) {
            dy = vh - rect.bottom
        }
        m.postTranslate(dx, dy)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (drawable == null) return super.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(isZoomed())
        }
        if (event.pointerCount > 1) parent?.requestDisallowInterceptTouchEvent(true)
        scaleDetector.onTouchEvent(event)
        if (!scaleDetector.isInProgress) gestures.onTouchEvent(event)
        return true
    }
}
