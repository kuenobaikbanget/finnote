package com.app.finnote.ui.component

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.provider.Settings
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import com.app.finnote.R

internal class StatusGlyphView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 2f * resources.displayMetrics.density
    }
    private val bounds = RectF()
    private val check = Path()
    private val successColor = ContextCompat.getColor(context, R.color.action_green_accessible)
    private val errorColor = ContextCompat.getColor(context, R.color.expense_coral_accessible)
    private var status = StatusPillView.Status.Loading
    private var spinner: ValueAnimator? = null
    private var angle = 0f
    var reveal: Float = 1f
        set(value) { field = value; invalidate() }

    fun setStatus(status: StatusPillView.Status) {
        stop()
        this.status = status
        reveal = 0f
        paint.color = if (status == StatusPillView.Status.Error) errorColor else successColor
        resume()
        invalidate()
    }

    fun resume() {
        val enabled = if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
            else Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        if (status != StatusPillView.Status.Loading || spinner != null || !isShown || !enabled) return
        spinner = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 900L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { angle = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    fun stop() { spinner?.cancel(); spinner = null }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); resume() }
    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) resume() else stop()
    }
    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val size = minOf(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val r = size * 0.38f
        bounds.set(cx - r, cy - r, cx + r, cy + r)
        when (status) {
            StatusPillView.Status.Loading -> {
                paint.alpha = 48
                canvas.drawOval(bounds, paint)
                paint.alpha = 255
                canvas.drawArc(bounds, angle - 90f, 100f, false, paint)
            }
            StatusPillView.Status.Success -> {
                paint.alpha = 36
                canvas.drawOval(bounds, paint)
                paint.alpha = 255
                val p = reveal
                check.reset()
                val x0 = cx - size * 0.22f
                val y0 = cy
                val x1 = cx - size * 0.05f
                val y1 = cy + size * 0.17f
                check.moveTo(x0, y0)
                if (p < 0.35f) {
                    check.lineTo(x0 + (x1 - x0) * p / 0.35f, y0 + (y1 - y0) * p / 0.35f)
                } else {
                    check.lineTo(x1, y1)
                    val t = (p - 0.35f) / 0.65f
                    check.lineTo(x1 + size * 0.34f * t, y1 - size * 0.37f * t)
                }
                canvas.drawPath(check, paint)
            }
            StatusPillView.Status.Error -> {
                paint.alpha = 255
                canvas.drawOval(bounds, paint)
                canvas.drawLine(cx, cy - size * 0.19f, cx, cy + size * 0.02f, paint)
                canvas.drawPoint(cx, cy + size * 0.2f, paint)
            }
        }
    }
}
