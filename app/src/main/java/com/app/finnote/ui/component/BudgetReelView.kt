package com.app.finnote.ui.component

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.app.finnote.R
import com.app.finnote.ui.haptic.AppHaptics
import com.app.finnote.ui.haptic.HapticEvent
import kotlin.math.min

internal class BudgetReelView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {
    private val side = color(R.color.broken_white)
    private val center = color(R.color.white)
    private val border = color(R.color.divider_mist)
    private val locked = color(R.color.nav_tab_active_bg)
    private val separator = color(R.color.deep_teal)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val amountPaint = numeralPaint(R.font.inter_bold, Typeface.DEFAULT_BOLD, R.color.black)
    private val hintPaint = numeralPaint(R.font.inter_medium, Typeface.DEFAULT, R.color.text_muted_accessible)
    private val faces = Array(3) { RectF() }
    private val clips = Array(3) { Path() }
    private val textSizes = Array(2) { FloatArray(6) }
    private val baselines = Array(2) { FloatArray(6) }
    private var travel = 0f
    private var rowHeight = 0f
    private var elapsed = 0f
    private var labelAmount = 0
    private var rollingLabels = false
    private var settled = false
    private var labels = buildLabels(0, rolling = false)
    private var animator: ValueAnimator? = null
    private val visibleBounds = Rect()

    val isVisibleForFeedback: Boolean
        get() = windowVisibility == VISIBLE && isShown && hasWindowFocus() &&
            findViewTreeLifecycleOwner()?.lifecycle?.currentState == Lifecycle.State.RESUMED &&
            getGlobalVisibleRect(visibleBounds)

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun show(value: Int, result: Boolean) {
        cancelSpin()
        settled = result
        updateLabels(value, rolling = result)
        invalidate()
    }

    fun spinTo(value: Int, onFinished: () -> Unit) {
        cancelSpin()
        settled = false
        elapsed = 0f
        updateLabels(value, rolling = true)
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ReelTimeline.durationMs
            interpolator = LinearInterpolator()
            addUpdateListener {
                val previous = elapsed
                elapsed = it.animatedFraction * ReelTimeline.durationMs
                val feedback = ReelTimeline.feedbackBetween(previous, elapsed)
                if (feedback != null && isVisibleForFeedback) AppHaptics.perform(this@BudgetReelView, feedback)
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    animator = null
                    settled = true
                    invalidate()
                    onFinished()
                }
            })
        }
        animator?.start()
    }

    private fun cancelSpin() {
        animator?.removeAllListeners()
        animator?.removeAllUpdateListeners()
        animator?.cancel()
        animator = null
    }

    override fun onDetachedFromWindow() {
        cancelSpin()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val inset = dp(0.5f)
        val gap = dp(12f)
        val reelWidth = (w - 2 * inset - 2 * gap) / 3
        rowHeight = dp(48f)
        travel = (h - 2 * inset + rowHeight) / 4f
        val available = (reelWidth - dp(12f)).coerceAtLeast(1f)
        for (band in textSizes.indices) {
            val textPaint = if (band == 1) amountPaint else hintPaint
            val target = if (band == 1) min(sp(30f), rowHeight * 0.85f) else min(sp(14f), travel * 0.55f)
            textPaint.textSize = target
            val digitWidth = textPaint.measureText("8")
            for (length in 1..5) {
                val size = target * min(1f, available / (length * digitWidth))
                textSizes[band][length] = size
                textPaint.textSize = size
                baselines[band][length] = (textPaint.ascent() + textPaint.descent()) / 2
            }
        }
        faces.forEachIndexed { index, rect ->
            val left = inset + index * (reelWidth + gap)
            rect.set(left, inset, left + reelWidth, h - inset)
            clips[index].reset()
            clips[index].addRoundRect(rect, dp(12f), dp(12f), Path.Direction.CW)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val mid = height / 2f
        val centerTop = mid - rowHeight / 2
        val centerBottom = mid + rowHeight / 2
        val bandInset = dp(4f)
        val bandRadius = dp(8f)
        val reelRadius = dp(12f)
        paint.strokeWidth = dp(1f)
        for (index in faces.indices) {
            val rect = faces[index]
            val stop = ReelTimeline.stopMs(index).toFloat()
            val isMoving = animator != null && elapsed < stop
            val isLocked = settled || (animator != null && !isMoving)
            canvas.save()
            canvas.clipPath(clips[index])
            paint.color = side
            canvas.drawRect(rect, paint)
            // A single mint band marks the value only after its reel stops.
            paint.color = if (isLocked) locked else center
            canvas.drawRoundRect(rect.left + bandInset, centerTop, rect.right - bandInset,
                centerBottom, bandRadius, bandRadius, paint)

            val reel = labels[index]
            if (isMoving) {
                // Constant travel until the reel's own landing window, then ease to rest.
                val tail = (elapsed - (stop - BRAKE_MS)).coerceAtLeast(0f)
                val distance = STEPS * (elapsed - tail * tail / (2f * BRAKE_MS)) / (stop - BRAKE_MS / 2)
                val step = distance.toInt()
                for (offset in -2..2) {
                    val y = mid + (distance - step + offset) * travel
                    val middle = y >= centerTop && y <= centerBottom
                    drawLabel(canvas, reel[step + 2 - offset], rect, y, middle)
                }
            } else {
                val target = if (isLocked) STEPS + 2 else 2
                drawLabel(canvas, reel[target + 1], rect, mid - travel, false)
                drawLabel(canvas, if (isLocked) reel[target] else if (index == 0) "–" else "–––", rect, mid, true)
                drawLabel(canvas, reel[target - 1], rect, mid + travel, false)
            }
            canvas.restore()
            paint.style = Paint.Style.STROKE
            paint.color = border
            canvas.drawRoundRect(rect, reelRadius, reelRadius, paint)
            paint.style = Paint.Style.FILL
            if (index < faces.lastIndex) {
                paint.color = separator
                canvas.drawCircle((rect.right + faces[index + 1].left) / 2, mid + dp(9f), dp(1.5f), paint)
            }
        }
    }

    private fun drawLabel(canvas: Canvas, label: String, rect: RectF, y: Float, main: Boolean) {
        val textPaint = if (main) amountPaint else hintPaint
        val band = if (main) 1 else 0
        val length = label.length
        textPaint.textSize = textSizes[band][length]
        canvas.drawText(label, rect.centerX(), y - baselines[band][length], textPaint)
    }

    private fun updateLabels(value: Int, rolling: Boolean) {
        if (labelAmount == value && rollingLabels == rolling) return
        labelAmount = value
        rollingLabels = rolling
        labels = buildLabels(value, rolling)
    }

    private fun buildLabels(value: Int, rolling: Boolean): Array<Array<String>> = Array(3) { index ->
        val group = when (index) {
            0 -> value / 1_000_000
            1 -> value / 1_000 % 1_000
            else -> value % 1_000
        }
        val size = if (rolling) STEPS + 5 else 5
        val centerIndex = if (rolling) STEPS + 2 else 2
        Array(size) { slot ->
            val offset = slot - centerIndex
            when (index) {
                0 -> {
                    val leading = group + offset
                    val n = if (leading < 0) leading.mod(10) else leading
                    if (n >= 1_000) "${n / 1_000}.${(n % 1_000).toString().padStart(3, '0')}" else n.toString()
                }
                1 -> ((group + offset * 97).mod(1_000)).toString().padStart(3, '0')
                else -> (if (rolling) (group + offset * 137).mod(1_000) else group).toString().padStart(3, '0')
            }
        }
    }

    private fun numeralPaint(font: Int, fallback: Typeface, textColor: Int) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ResourcesCompat.getFont(context, font) ?: fallback
            fontFeatureSettings = "tnum"
            textAlign = Paint.Align.CENTER
            color = this@BudgetReelView.color(textColor)
        }

    private fun color(id: Int) = ContextCompat.getColor(context, id)
    private fun dp(value: Float) = value * resources.displayMetrics.density
    private fun sp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    private companion object {
        const val BRAKE_MS = 280f
        const val STEPS = 16
    }
}

internal object ReelTimeline {
    private const val FIRST_STOP_MS = 1_400L
    private const val REEL_STAGGER_MS = 450L
    private const val TICK_INTERVAL_MS = 160
    fun stopMs(index: Int) = FIRST_STOP_MS + REEL_STAGGER_MS * index
    val durationMs = stopMs(2)

    // Follow the frame that actually lands, not a timer. Never replay missed beats
    // after a skipped frame, or duplicate the fragment's final confirmation.
    fun feedbackBetween(previous: Float, elapsed: Float): HapticEvent? {
        if (elapsed <= previous || elapsed >= durationMs) return null
        val phaseStart = when {
            elapsed >= stopMs(1) -> stopMs(1)
            elapsed >= stopMs(0) -> stopMs(0)
            else -> 0L
        }
        if (previous < phaseStart) return HapticEvent.ReelLock
        return if ((elapsed - phaseStart).toInt() / TICK_INTERVAL_MS >
            (previous - phaseStart).toInt() / TICK_INTERVAL_MS) HapticEvent.ReelTick else null
    }
}
