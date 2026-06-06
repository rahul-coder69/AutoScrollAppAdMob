package com.autoscrollapp.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.TypedValue
import android.view.View

/**
 * The visual for the floating bubble: a 56dp blue circle with a white
 * swipe-up glyph. Drawn manually so the overlay has no layout dependencies.
 */
@SuppressLint("ViewConstructor")
class FloatingButtonView(context: Context) : View(context) {

    /** Diameter in pixels (56dp). */
    val sizePx: Int = dp(56f).toInt()

    /** When true the bubble shows a "paused" glyph instead of the up-chevron. */
    var paused: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** When true (auto-scroll inactive) the bubble dims slightly. */
    var monitoring: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4F8EF7")
        style = Paint.Style.FILL
    }

    private val pausedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF9800")
        style = Paint.Style.FILL
    }

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#552196F3")
        style = Paint.Style.FILL
    }

    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val fillIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(sizePx, sizePx)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = (width / 2f) - dp(3f)

        canvas.drawCircle(cx, cy + dp(2f), radius, shadowPaint)
        val basePaint = if (paused) pausedPaint else circlePaint
        val prevAlpha = basePaint.alpha
        basePaint.alpha = if (monitoring) 255 else 150
        canvas.drawCircle(cx, cy, radius, basePaint)
        basePaint.alpha = prevAlpha

        if (paused) {
            drawPauseGlyph(canvas, cx, cy)
        } else {
            drawUpGlyph(canvas, cx, cy)
        }
    }

    private fun drawUpGlyph(canvas: Canvas, cx: Float, cy: Float) {
        val armWidth = dp(9f)
        val armHeight = dp(7f)
        val topY = cy - dp(5f)
        canvas.drawLine(cx - armWidth, topY + armHeight, cx, topY, iconPaint)
        canvas.drawLine(cx + armWidth, topY + armHeight, cx, topY, iconPaint)
        canvas.drawLine(cx, topY + dp(1f), cx, cy + dp(7f), iconPaint)
    }

    private fun drawPauseGlyph(canvas: Canvas, cx: Float, cy: Float) {
        val barW = dp(3.5f)
        val barH = dp(7f)
        val gap = dp(3.5f)
        canvas.drawRect(cx - gap - barW, cy - barH, cx - gap, cy + barH, fillIconPaint)
        canvas.drawRect(cx + gap, cy - barH, cx + gap + barW, cy + barH, fillIconPaint)
    }

    private fun dp(value: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics
    )
}
