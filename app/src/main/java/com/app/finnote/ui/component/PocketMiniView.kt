package com.app.finnote.ui.component

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.app.finnote.R

/**
 * Arc mini gauge untuk header kompak saat di-scroll.
 * Menampilkan progress arc setengah lingkaran yang konsisten dengan PocketGaugeView.
 */
class PocketMiniView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val palette = PocketPalette(context)
    private val inkColor = ContextCompat.getColor(context, R.color.black)
    private val arcRect = RectF()

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = inkColor
        alpha = 50
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var level = 0f
    private var stroke = 2f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setLevel(value: Float) {
        val next = value.coerceIn(0f, 1f)
        if (next == level) return
        level = next
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val density = resources.displayMetrics.density
        stroke = 2.5f * density
        trackPaint.strokeWidth = stroke
        fillPaint.strokeWidth = stroke
        val inset = stroke / 2f
        val diameter = (w - stroke).coerceAtMost((h - stroke) * 2f)
        val cx = w / 2f
        val cy = h - inset

        arcRect.set(cx - diameter / 2f, cy - diameter / 2f, cx + diameter / 2f, cy + diameter / 2f)
    }

    override fun onDraw(canvas: Canvas) {
        // Track
        canvas.drawArc(arcRect, 180f, 180f, false, trackPaint)

        // Filled arc
        if (level > 0.01f) {
            fillPaint.color = palette.liquid(level)
            canvas.drawArc(arcRect, 180f, 180f * level, false, fillPaint)
        }
    }
}
