package com.app.finnote.ui.component

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.app.finnote.R
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Sisa budget bulan ini sebagai arc gauge setengah lingkaran yang tenang.
 * Level, angka, dan warna berasal dari satu nilai; animasi halus via spring.
 */
class PocketGaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val sim = PocketSim(COLUMNS)
    private val palette = PocketPalette(context)
    private val integerFormat = NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID"))

    private val inkColor = ContextCompat.getColor(context, R.color.black)

    // Arc paints
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ARC_STROKE
        strokeCap = Paint.Cap.ROUND
        color = inkColor
        alpha = 24
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ARC_STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val boldFace: Typeface = ResourcesCompat.getFont(context, R.font.inter_bold) ?: Typeface.DEFAULT_BOLD
    private val mediumFace: Typeface = ResourcesCompat.getFont(context, R.font.inter_medium) ?: Typeface.DEFAULT
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = mediumFace; textAlign = Paint.Align.CENTER }
    private val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = boldFace; textAlign = Paint.Align.LEFT }
    private val rpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = mediumFace; textAlign = Paint.Align.LEFT }

    private val arcRect = RectF()

    private var limit = 0
    private var remaining = 0
    private var overBy = 0
    private var hasBound = false
    private var levelTarget = 0f
    private var amountTarget = 0f
    private var amountShown = 0f

    private var lastFrameNanos = 0L
    private var activeUntilMs = 0L
    private var scale = 1f
    private var textBase = floatArrayOf(0f, 0f)
    private var cachedAmountInt = -1
    private var cachedDigits = ""
    private var measuredRpWidth = 0f
    private var measuredDigitWidth = 0f
    private var measuredTotalWidth = 0f
    init {
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        rescaleText()
    }

    /** Mengikat sisa budget; [animate] mengikuti setelan animasi sistem. */
    fun bind(remaining: Int, limit: Int, expense: Int, animate: Boolean) {
        val safeRemaining = remaining.coerceAtLeast(0)
        val safeLimit = limit.coerceAtLeast(0)
        val newOverBy = if (safeLimit > 0) (expense - safeLimit).coerceAtLeast(0) else 0
        // Same numbers (revisit, duplicate emit): keep pixels, don't restart 2.5s of frames.
        if (hasBound && safeRemaining == this.remaining && safeLimit == this.limit && newOverBy == overBy) {
            return
        }
        val firstBind = !hasBound
        this.remaining = safeRemaining
        this.limit = safeLimit
        overBy = newOverBy
        levelTarget = PocketGaugeMath.level(this.remaining, this.limit)
        amountTarget = (if (overBy > 0) overBy else this.remaining).toFloat()
        hasBound = true
        updateDescription()

        if (!animate) {
            sim.snapTo(levelTarget)
            amountShown = amountTarget
        } else if (firstBind) {
            sim.snapTo(0f)
            amountShown = 0f
        }
        wake(ACTIVE_MS)
        invalidate()
    }

    fun currentLevel(): Float = levelTarget

    private fun animationsEnabled(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()

    private fun wake(ms: Long) {
        activeUntilMs = maxOf(activeUntilMs, android.os.SystemClock.uptimeMillis() + ms)
        postInvalidateOnAnimation()
    }

    private fun rescaleText() {
        val density = resources.displayMetrics.density
        val fontScale = resources.configuration.fontScale
        val small = 12f * density * min(fontScale, 1.3f)
        val amount = 34f * density * min(fontScale, 1.15f)
        textBase = floatArrayOf(small, amount)
    }

    private fun updateDescription() {
        val percent = (PocketGaugeMath.level(remaining, limit) * 100f).roundToInt()
        contentDescription = when {
            limit <= 0 -> context.getString(R.string.pocket_desc_unset)
            overBy > 0 -> context.getString(R.string.pocket_desc_over, rupiah(limit), rupiah(overBy))
            else -> context.getString(R.string.pocket_desc, rupiah(remaining), rupiah(limit), percent)
        }
    }

    private fun rupiah(amount: Int): String = "Rp" + integerFormat.format(amount)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val spec = MeasureSpec.getSize(widthMeasureSpec)
        val width = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            (LW * resources.displayMetrics.density).roundToInt()
        } else spec
        setMeasuredDimension(width, (width * LH / LW).roundToInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        scale = w / LW
    }

    private fun advance(dt: Float) {
        val animated = animationsEnabled()
        if (animated) {
            sim.advance(dt, levelTarget, 0f)
            amountShown += (amountTarget - amountShown) * (1f - exp(-dt * 8f))
            if (abs(amountTarget - amountShown) < 1f) amountShown = amountTarget
        } else {
            sim.snapTo(levelTarget)
            amountShown = amountTarget
        }
    }

    private fun needsFrame(nowMs: Long): Boolean {
        if (!animationsEnabled()) return false
        return nowMs < activeUntilMs ||
            amountShown != amountTarget ||
            !sim.isSettled(levelTarget, 0f)
    }

    override fun onDraw(canvas: Canvas) {
        val nowNanos = System.nanoTime()
        val nowMs = android.os.SystemClock.uptimeMillis()
        val elapsed = if (lastFrameNanos == 0L) 0f else ((nowNanos - lastFrameNanos) / 1e9f).coerceAtMost(0.25f)
        lastFrameNanos = nowNanos
        advance(elapsed)

        canvas.save()
        canvas.scale(scale, scale)
        drawGauge(canvas)
        canvas.restore()

        if (needsFrame(nowMs)) postInvalidateOnAnimation() else lastFrameNanos = 0L
    }

    private fun drawGauge(canvas: Canvas) {
        val level = sim.level.value.coerceIn(0f, 1f)
        val color = palette.liquid(level)

        // Arc bounding rect
        arcRect.set(
            ARC_CX - ARC_R, ARC_CY - ARC_R,
            ARC_CX + ARC_R, ARC_CY + ARC_R
        )

        // Track (background arc)
        canvas.drawArc(arcRect, 180f, 180f, false, trackPaint)

        // Filled arc
        if (level > 0.004f) {
            arcPaint.color = color
            val sweepAngle = 180f * level
            canvas.drawArc(arcRect, 180f, sweepAngle, false, arcPaint)
        }

        // Text content inside arc
        drawContent(canvas)
    }

    private fun drawContent(canvas: Canvas) {
        val unit = if (scale > 0f) 1f / scale else 1f
        val small = textBase[0] * unit
        val cx = ARC_CX

        labelPaint.color = inkColor
        rpPaint.color = inkColor
        amountPaint.color = inkColor

        if (limit <= 0) {
            labelPaint.alpha = 255
            labelPaint.textSize = textBase[1] * 0.52f * unit
            labelPaint.typeface = boldFace
            canvas.drawText(context.getString(R.string.pocket_unset_title), cx, ARC_CY - 14f, labelPaint)
            labelPaint.typeface = mediumFace
            labelPaint.textSize = small
            labelPaint.alpha = 140
            canvas.drawText(context.getString(R.string.pocket_unset_hint), cx, ARC_CY + 14f, labelPaint)
            return
        }

        // "Sisa budget" or "Melewati batas" label
        labelPaint.alpha = 140
        labelPaint.textSize = small
        val label = if (overBy > 0) R.string.pocket_label_over else R.string.pocket_label_remaining
        canvas.drawText(context.getString(label), cx, ARC_CY - 36f, labelPaint)
        // Amount calculation
        val amountInt = amountShown.roundToInt()
        if (amountInt != cachedAmountInt) {
            cachedAmountInt = amountInt
            cachedDigits = integerFormat.format(amountInt)
        }
        val digits = cachedDigits
        var amountSize = textBase[1] * unit
        val rpGap = 4f
        var rpSize = amountSize * 0.44f
        computeAmountLayout(digits, amountSize, rpSize, rpGap)
        val maxWidth = ARC_R * 2f - 28f
        if (measuredTotalWidth > maxWidth) {
            val k = maxWidth / measuredTotalWidth
            amountSize *= k
            rpSize *= k
            computeAmountLayout(digits, amountSize, rpSize, rpGap * k)
        }
        var x = cx - measuredTotalWidth / 2f
        val baseline = ARC_CY - 4f

        // "Rp" currency prefix, vertically centered relative to digits
        rpPaint.textSize = rpSize
        rpPaint.alpha = 160
        val rpY = baseline - (amountSize * 0.12f)
        canvas.drawText("Rp", x, rpY, rpPaint)
        x += measuredRpWidth + rpGap

        // Digits
        amountPaint.textSize = amountSize
        amountPaint.alpha = 255
        val digitWidth = measuredDigitWidth
        val dotWidth = amountPaint.measureText(".")
        for (i in 0 until digits.length) {
            val ch = digits[i]
            if (ch == '.' || ch == ',') {
                canvas.drawText(digits, i, i + 1, x, baseline, amountPaint)
                x += dotWidth
            } else {
                val w = amountPaint.measureText(digits, i, i + 1)
                canvas.drawText(digits, i, i + 1, x + (digitWidth - w) / 2f, baseline, amountPaint)
                x += digitWidth
            }
        }

        // Sub-label below
        labelPaint.alpha = 130
        labelPaint.textSize = small * 0.95f
        canvas.drawText(context.getString(R.string.pocket_of_limit, rupiah(limit)), cx, ARC_CY + 22f, labelPaint)
    }
    private fun computeAmountLayout(digits: String, amountSize: Float, rpSize: Float, gap: Float) {
        rpPaint.textSize = rpSize
        measuredRpWidth = rpPaint.measureText("Rp")
        amountPaint.textSize = amountSize
        measuredDigitWidth = amountPaint.measureText("0")
        val dotWidth = amountPaint.measureText(".")
        var total = measuredRpWidth + gap
        for (i in 0 until digits.length) {
            val ch = digits[i]
            total += if (ch == '.' || ch == ',') dotWidth else measuredDigitWidth
        }
        measuredTotalWidth = total
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        wake(ACTIVE_MS)
    }

    private companion object {
        const val LW = 272f
        const val LH = 148f
        const val ARC_CX = LW / 2f // 136
        const val ARC_CY = 108f
        const val ARC_R = 82f
        const val ARC_STROKE = 13f
        const val COLUMNS = 44
        const val ACTIVE_MS = 2500L
    }
}
