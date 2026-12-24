package com.app.finnote.ui.component

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.provider.Settings
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewParent
import android.view.animation.PathInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.app.finnote.R
import com.app.finnote.ui.haptic.AppHaptics
import com.app.finnote.ui.haptic.HapticEvent
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale

class NumericKeypadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val rupiahFormatter = NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID"))
    private val motionInterpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)

    private val btnCollapse: ImageButton
    private val btnAction: MaterialButton
    private val btnBackspace: ImageButton
    private val digitButtons: List<Pair<View, String>>

    private var targetField: EditText? = null
    private var maxAmount: Long = NumericKeypadEditor.DEFAULT_MAX_AMOUNT
    private var onActionCallback: (() -> Unit)? = null
    private var onVisibilityChanged: ((Boolean) -> Unit)? = null
    private var initialPaddingBottom = 0
    private var isShownState = false

    private var repeatingBackspace = false
    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (!repeatingBackspace) return
            if (performBackspace(playHaptic = true)) {
                postDelayed(this, BACKSPACE_REPEAT_INTERVAL_MS)
            } else {
                repeatingBackspace = false
            }
        }
    }

    init {
        LayoutInflater.from(context).inflate(R.layout.view_numeric_keypad, this, true)
        initialPaddingBottom = paddingBottom

        btnCollapse = findViewById(R.id.btnKeypadCollapse)
        btnAction = findViewById(R.id.btnKeypadAction)
        btnBackspace = findViewById(R.id.btnKeyBackspace)

        digitButtons = listOf(
            findViewById<TextView>(R.id.btnKey1) to "1",
            findViewById<TextView>(R.id.btnKey2) to "2",
            findViewById<TextView>(R.id.btnKey3) to "3",
            findViewById<TextView>(R.id.btnKey4) to "4",
            findViewById<TextView>(R.id.btnKey5) to "5",
            findViewById<TextView>(R.id.btnKey6) to "6",
            findViewById<TextView>(R.id.btnKey7) to "7",
            findViewById<TextView>(R.id.btnKey8) to "8",
            findViewById<TextView>(R.id.btnKey9) to "9",
            findViewById<TextView>(R.id.btnKey000) to "000",
            findViewById<TextView>(R.id.btnKey0) to "0"
        )

        applyCompactHeightIfNeeded()
        setupListeners()
    }

    private fun applyCompactHeightIfNeeded() {
        if (resources.configuration.screenHeightDp >= 480) return
        val compactKeyHeight = (48 * resources.displayMetrics.density).toInt()
        digitButtons.forEach { (view, _) ->
            view.updateLayoutParams { height = compactKeyHeight }
        }
        btnBackspace.updateLayoutParams { height = compactKeyHeight }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupListeners() {
        digitButtons.forEach { (button, digits) ->
            button.setOnClickListener {
                insertDigits(digits, button)
            }
        }

        btnBackspace.setOnClickListener {
            performBackspace(playHaptic = true)
        }
        btnBackspace.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    repeatingBackspace = false
                    removeCallbacks(startRepeatRunnable)
                    removeCallbacks(repeatRunnable)
                    postDelayed(startRepeatRunnable, BACKSPACE_REPEAT_DELAY_MS)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    stopBackspaceRepeat()
                    if (event.actionMasked == MotionEvent.ACTION_UP && repeatingBackspace) {
                        repeatingBackspace = false
                        view.isPressed = false
                        return@setOnTouchListener true
                    }
                }
            }
            false
        }

        btnCollapse.setOnClickListener {
            performKeyTapHaptic(it)
            hide(clearFocus = true, animate = true)
        }

        btnAction.setOnClickListener {
            AppHaptics.perform(it, HapticEvent.PrimaryAction)
            onActionCallback?.invoke()
        }
    }

    private val startRepeatRunnable = Runnable {
        if (!isAttachedToWindow || !isShownState) return@Runnable
        repeatingBackspace = true
        if (performBackspace(playHaptic = true)) {
            postDelayed(repeatRunnable, BACKSPACE_REPEAT_INTERVAL_MS)
        } else {
            repeatingBackspace = false
        }
    }

    private fun stopBackspaceRepeat() {
        removeCallbacks(startRepeatRunnable)
        removeCallbacks(repeatRunnable)
    }

    fun applyBottomInset(bottomInset: Int) {
        val targetBottom = initialPaddingBottom + bottomInset
        if (paddingBottom != targetBottom) {
            setPadding(paddingLeft, paddingTop, paddingRight, targetBottom)
        }
    }

    fun attachTo(
        field: EditText,
        maxAmount: Long = NumericKeypadEditor.DEFAULT_MAX_AMOUNT,
        actionLabel: CharSequence = context.getString(R.string.keypad_next),
        onAction: () -> Unit,
        onFocusChanged: ((Boolean) -> Unit)? = null,
        onVisibilityChanged: ((Boolean) -> Unit)? = null
    ) {
        this.targetField = field
        this.maxAmount = maxAmount
        this.onActionCallback = onAction
        this.onVisibilityChanged = onVisibilityChanged
        btnAction.text = actionLabel

        field.showSoftInputOnFocus = false
        field.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus && field.isEnabled) {
                hideSystemKeyboard(field)
                show(animate = true)
            } else {
                hide(clearFocus = false, animate = false)
            }
            onFocusChanged?.invoke(hasFocus)
        }
        field.setOnClickListener {
            if (!field.isEnabled) return@setOnClickListener
            AppHaptics.perform(field, HapticEvent.AmountEntry)
            hideSystemKeyboard(field)
            show(animate = true)
        }
        if (field.hasFocus() && field.isEnabled) {
            hideSystemKeyboard(field)
            show(animate = false)
        }
    }

    fun isOpen(): Boolean = isShownState && isVisible

    fun show(animate: Boolean = true) {
        val field = targetField
        if (field != null && !field.isEnabled) return
        hideSystemKeyboard(field ?: this)
        if (isShownState && visibility == View.VISIBLE) return

        isShownState = true
        this.animate().cancel()
        visibility = View.VISIBLE
        onVisibilityChanged?.invoke(true)

        if (animate && animationsEnabled()) {
            alpha = 0f
            translationY = (20 * resources.displayMetrics.density)
            this.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(SHOW_DURATION_MS)
                .setInterpolator(motionInterpolator)
                .start()
        } else {
            alpha = 1f
            translationY = 0f
        }
    }

    fun hide(clearFocus: Boolean = false, animate: Boolean = true) {
        stopBackspaceRepeat()
        repeatingBackspace = false
        val wasVisible = isShownState || visibility == View.VISIBLE
        isShownState = false

        if (clearFocus) {
            targetField?.let(::clearFieldFocusSafely)
        }

        if (!wasVisible) {
            visibility = View.GONE
            return
        }

        this.animate().cancel()
        onVisibilityChanged?.invoke(false)

        if (animate && animationsEnabled()) {
            this.animate()
                .alpha(0f)
                .translationY(16 * resources.displayMetrics.density)
                .setDuration(HIDE_DURATION_MS)
                .setInterpolator(motionInterpolator)
                .withEndAction {
                    if (!isShownState) {
                        visibility = View.GONE
                        alpha = 1f
                        translationY = 0f
                    }
                }
                .start()
        } else {
            visibility = View.GONE
            alpha = 1f
            translationY = 0f
        }
    }

    private fun insertDigits(digits: String, sourceView: View) {
        val field = targetField ?: return
        if (!field.isEnabled) return
        val currentText = field.text?.toString().orEmpty()
        val selStart = field.selectionStart.takeIf { it >= 0 } ?: currentText.length
        val selEnd = field.selectionEnd.takeIf { it >= 0 } ?: currentText.length

        when (val outcome = NumericKeypadEditor.insertDigits(currentText, selStart, selEnd, digits, maxAmount)) {
            NumericKeypadEditor.InsertOutcome.NoChange -> {
                performKeyTapHaptic(sourceView)
            }
            NumericKeypadEditor.InsertOutcome.ExceedsMax -> {
                AppHaptics.perform(sourceView, HapticEvent.Error)
            }
            is NumericKeypadEditor.InsertOutcome.Updated -> {
                performKeyTapHaptic(sourceView)
                applyEditResult(field, outcome.result)
            }
        }
    }

    private fun performBackspace(playHaptic: Boolean): Boolean {
        val field = targetField ?: return false
        if (!field.isEnabled) return false
        val currentText = field.text?.toString().orEmpty()
        val selStart = field.selectionStart.takeIf { it >= 0 } ?: currentText.length
        val selEnd = field.selectionEnd.takeIf { it >= 0 } ?: currentText.length

        val result = NumericKeypadEditor.deleteBackward(currentText, selStart, selEnd) ?: return false
        if (playHaptic) performKeyTapHaptic(btnBackspace)
        applyEditResult(field, result)
        return result.significantDigits.isNotEmpty()
    }

    private fun applyEditResult(field: EditText, result: NumericKeypadEditor.EditResult) {
        val formatted = result.significantDigits.toLongOrNull()?.let(rupiahFormatter::format)
            ?: result.significantDigits
        field.setText(formatted)
        val selection = NumericKeypadEditor.formattedSelectionIndex(formatted, result.cursorDigitIndex)
            .coerceIn(0, field.text?.length ?: 0)
        field.setSelection(selection)
    }

    private fun clearFieldFocusSafely(field: EditText) {
        if (!field.hasFocus()) return
        var parent: ViewParent? = field.parent
        while (parent is View) {
            if (parent.isFocusableInTouchMode && parent.isEnabled) {
                parent.requestFocus()
                return
            }
            parent = parent.parent
        }
        field.clearFocus()
    }

    private fun hideSystemKeyboard(anchor: View) {
        ContextCompat.getSystemService(context, InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(anchor.windowToken, 0)
        findActivity(anchor.context)?.window?.let { window ->
            WindowCompat.getInsetsController(window, anchor).hide(WindowInsetsCompat.Type.ime())
        }
    }

    private fun findActivity(ctx: Context): Activity? {
        var current = ctx
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    private fun performKeyTapHaptic(view: View) {
        if (!view.isAttachedToWindow || !view.isHapticFeedbackEnabled) return
        ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.KEYBOARD_TAP)
    }

    private fun animationsEnabled(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ValueAnimator.areAnimatorsEnabled()
        } else {
            try {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                ) != 0f
            } catch (_: Exception) {
                true
            }
        }
    }

    override fun onDetachedFromWindow() {
        stopBackspaceRepeat()
        repeatingBackspace = false
        animate().cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val SHOW_DURATION_MS = 160L
        const val HIDE_DURATION_MS = 120L
        const val BACKSPACE_REPEAT_DELAY_MS = 380L
        const val BACKSPACE_REPEAT_INTERVAL_MS = 65L
    }
}
