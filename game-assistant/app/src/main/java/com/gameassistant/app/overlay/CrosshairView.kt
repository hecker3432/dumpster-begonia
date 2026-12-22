package com.gameassistant.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.gameassistant.app.data.CrosshairStyle

class CrosshairView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var style: CrosshairStyle = CrosshairStyle.CROSS
        set(value) {
            field = value
            invalidate()
        }

    var reticleColor: Int = 0xFF00E5FF.toInt()
        set(value) {
            field = value
            updatePaints()
            invalidate()
        }

    var sizeDp: Int = 22
        set(value) {
            field = value
            invalidate()
        }

    var thicknessDp: Int = 2
        set(value) {
            field = value
            updatePaints()
            invalidate()
        }

    var reticleAlpha: Int = 220
        set(value) {
            field = value
            updatePaints()
            invalidate()
        }

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val chevronPath = Path()

    init {
        updatePaints()
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private fun updatePaints() {
        val strokePx = dp(thicknessDp.toFloat()).coerceAtLeast(2f)
        mainPaint.color = reticleColor
        mainPaint.alpha = reticleAlpha.coerceIn(30, 255)
        mainPaint.strokeWidth = strokePx

        outlinePaint.alpha = (reticleAlpha * 0.65f).toInt().coerceIn(20, 200)
        outlinePaint.strokeWidth = strokePx + dp(1.5f)

        fillPaint.color = reticleColor
        fillPaint.alpha = reticleAlpha.coerceIn(30, 255)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = dp(sizeDp.toFloat()) / 2f
        val gap = dp(3.5f).coerceAtMost(r * 0.4f)

        when (style) {
            CrosshairStyle.DOT -> {
                val dotR = dp(thicknessDp.toFloat() + 1.5f)
                outlinePaint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, dotR + dp(1f), outlinePaint)
                outlinePaint.style = Paint.Style.STROKE
                canvas.drawCircle(cx, cy, dotR, fillPaint)
            }

            CrosshairStyle.CROSS -> {
                drawCrossLines(canvas, cx, cy, r, gap)
            }

            CrosshairStyle.CIRCLE_DOT -> {
                canvas.drawCircle(cx, cy, r * 0.75f, outlinePaint)
                canvas.drawCircle(cx, cy, r * 0.75f, mainPaint)
                canvas.drawCircle(cx, cy, dp(thicknessDp.toFloat() + 0.8f), fillPaint)
            }

            CrosshairStyle.SCOPE -> {
                canvas.drawCircle(cx, cy, r * 0.82f, outlinePaint)
                canvas.drawCircle(cx, cy, r * 0.82f, mainPaint)
                drawCrossLines(canvas, cx, cy, r, gap)
                canvas.drawCircle(cx, cy, dp(1.8f), fillPaint)
            }

            CrosshairStyle.CHEVRON -> {
                chevronPath.reset()
                chevronPath.moveTo(cx - r * 0.65f, cy + r * 0.45f)
                chevronPath.lineTo(cx, cy - r * 0.25f)
                chevronPath.lineTo(cx + r * 0.65f, cy + r * 0.45f)
                canvas.drawPath(chevronPath, outlinePaint)
                canvas.drawPath(chevronPath, mainPaint)
                canvas.drawCircle(cx, cy - r * 0.25f, dp(1.8f), fillPaint)
            }
        }
    }

    private fun drawCrossLines(canvas: Canvas, cx: Float, cy: Float, r: Float, gap: Float) {
        // Outline
        canvas.drawLine(cx - r, cy, cx - gap, cy, outlinePaint)
        canvas.drawLine(cx + gap, cy, cx + r, cy, outlinePaint)
        canvas.drawLine(cx, cy - r, cx, cy - gap, outlinePaint)
        canvas.drawLine(cx, cy + gap, cx, cy + r, outlinePaint)
        // Main
        canvas.drawLine(cx - r, cy, cx - gap, cy, mainPaint)
        canvas.drawLine(cx + gap, cy, cx + r, cy, mainPaint)
        canvas.drawLine(cx, cy - r, cx, cy - gap, mainPaint)
        canvas.drawLine(cx, cy + gap, cx, cy + r, mainPaint)
    }
}
