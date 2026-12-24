package com.app.finnote.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.fragment.app.viewModels
import com.app.finnote.R
import com.app.finnote.MainActivity
import com.app.finnote.ui.component.NumericKeypadView
import com.app.finnote.ui.component.StatusPillView
import com.app.finnote.model.Transaction
import com.app.finnote.ui.haptic.AppHaptics
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.app.finnote.ui.viewmodel.TransactionSaveState
import com.app.finnote.ui.viewmodel.TransactionViewModel
import com.app.finnote.ui.viewmodel.vmFactory
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.app.finnote.model.ExpenseCategories
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class TransactionFormFragment : Fragment() {
    private val primaryExpenseCategories = ExpenseCategories.primary + MORE_CATEGORY
    private val secondaryExpenseCategories = ExpenseCategories.secondary
    private val incomeCategories = listOf(
        "Gaji",
        "Freelance",
        "Uang Saku",
        "Bonus",
        "Jual Barang",
        "Lainnya"
    )
    private val categoryIcons = mapOf(
        "Makan & Minum" to R.drawable.ic_cat_food,
        "Transport" to R.drawable.ic_cat_transport,
        "Belanja" to R.drawable.ic_cat_shopping,
        "Tagihan" to R.drawable.ic_cat_bills,
        "Kos/Sewa" to R.drawable.ic_cat_home,
        "Pendidikan" to R.drawable.ic_cat_education,
        "Hiburan" to R.drawable.ic_cat_entertainment,
        "Kesehatan" to R.drawable.ic_cat_health,
        "Hadiah" to R.drawable.ic_cat_gift,
        "Gaji" to R.drawable.ic_cat_salary,
        "Freelance" to R.drawable.ic_cat_freelance,
        "Uang Saku" to R.drawable.ic_cat_allowance,
        "Bonus" to R.drawable.ic_cat_bonus,
        "Jual Barang" to R.drawable.ic_cat_sell,
        "Lainnya" to R.drawable.ic_cat_other
    )

    private var transactionType = TYPE_EXPENSE
    private var selectedCategory: String? = null
    private var isCategoryExpanded = false
    private var initialFormState: FormState? = null
    private var isRestoringDraft = false
    private var hasAttemptedSave = false
    private val isSaving: Boolean
        get() = viewModel.saveState.value is TransactionSaveState.Saving
    private var isLoading = false
    private var loadFailed = false
    private var isNavigating = false
    private var discardDialog: BottomSheetDialog? = null
    private var draftState: Bundle? = null
    private var editTransactionId: Int = -1
    private var isEditMode: Boolean = false
    private val selectedDate = Calendar.getInstance()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val displayDateFormat = SimpleDateFormat("dd MMMM yyyy", Locale.forLanguageTag("id-ID"))
    private val rupiahInput = RupiahAmountInput()
    private val delightInterpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)

    private val viewModel: TransactionViewModel by viewModels { vmFactory }

    private lateinit var typeToggle: MaterialButtonToggleGroup
    private lateinit var btnExpense: MaterialButton
    private lateinit var btnIncome: MaterialButton
    private lateinit var amountCard: MaterialCardView
    private lateinit var titleCard: MaterialCardView
    private lateinit var categoryCard: MaterialCardView
    private lateinit var tilAmount: TextInputLayout
    private lateinit var tilTitle: TextInputLayout
    private lateinit var tilDate: TextInputLayout
    private lateinit var etAmount: EditText
    private lateinit var etTitle: EditText
    private lateinit var etDate: EditText
    private lateinit var etDescription: EditText
    private lateinit var dateRow: View
    private lateinit var chipGroupCategory: ChipGroup
    private lateinit var tvCategoryValue: TextView
    private lateinit var tvAmountError: TextView
    private lateinit var tvTitleError: TextView
    private lateinit var tvCategoryError: TextView
    private lateinit var tvSaveError: TextView
    private lateinit var saveBar: View
    private lateinit var btnSave: MaterialButton
    private lateinit var numericKeypad: NumericKeypadView
    private var isSystemImeVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        draftState = savedInstanceState?.getBundle(KEY_DRAFT)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_transaction_form, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        bindViews(view)
        configureTypeLayout()
        applyInsets(view)
        setupInitialState(draftState)
        initialFormState = draftState?.getBundle(KEY_INITIAL_STATE)?.let(FormState::fromBundle)
            ?: captureFormState()
        setupListeners(view)
        restoreDraft(draftState)
        updateSaveState()
        view.limitTransactionContentWidth(header = view.findViewById(R.id.headerContainer),
            content = view.findViewById(R.id.addTransactionContent), footer = saveBar)
        viewModel.saveState.observe(viewLifecycleOwner) {
            updateSaveState()
            renderTransactionStatus()
            val feedback = viewModel.consumeSaveFeedback()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                when (feedback) {
                    is TransactionSaveState.Saved -> AppHaptics.perform(view, HapticEvent.Success)
                    TransactionSaveState.Failed -> AppHaptics.perform(view, HapticEvent.Error)
                    else -> Unit
                }
            }
            completeSavedTransactionIfReady()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                renderTransactionStatus()
                completeSavedTransactionIfReady()
            }
        }
        // Android restores the view hierarchy after onViewCreated; those callbacks are not edits.
        isRestoringDraft = true
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        isRestoringDraft = false
        updateSaveState()
    }

    private fun configureTypeLayout() {
        // ToggleGroup forces single-line children during inflation; restore wrapping explicitly.
        btnExpense.maxLines = 2
        btnExpense.ellipsize = null
        btnIncome.maxLines = 2
        btnIncome.ellipsize = null
        val configuration = resources.configuration
        if (configuration.fontScale >= 1.3f && configuration.screenWidthDp < 480) {
            typeToggle.orientation = LinearLayout.VERTICAL
            btnExpense.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            btnIncome.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun bindViews(view: View) {
        typeToggle = view.findViewById(R.id.typeToggle)
        btnExpense = view.findViewById(R.id.btnTypeExpense)
        btnIncome = view.findViewById(R.id.btnTypeIncome)
        amountCard = view.findViewById(R.id.amountCard)
        titleCard = view.findViewById(R.id.titleCard)
        categoryCard = view.findViewById(R.id.categoryCard)
        tilAmount = view.findViewById(R.id.tilAmount)
        tilTitle = view.findViewById(R.id.tilTitle)
        tilDate = view.findViewById(R.id.tilDate)
        etAmount = view.findViewById(R.id.etAmount)
        etTitle = view.findViewById(R.id.etTitle)
        etDate = view.findViewById(R.id.etDate)
        etDescription = view.findViewById(R.id.etDescription)
        dateRow = view.findViewById(R.id.dateCard)
        chipGroupCategory = view.findViewById(R.id.chipGroupCategory)
        tvCategoryValue = view.findViewById(R.id.tvCategoryValue)
        tvAmountError = view.findViewById(R.id.tvAmountError)
        tvTitleError = view.findViewById(R.id.tvTitleError)
        tvCategoryError = view.findViewById(R.id.tvCategoryError)
        tvSaveError = view.findViewById(R.id.tvSaveError)
        saveBar = view.findViewById(R.id.saveBar)
        btnSave = view.findViewById(R.id.btnSaveTransaction)
        numericKeypad = view.findViewById(R.id.numericKeypad)
    }

    private fun applyInsets(view: View) {
        val header = view.findViewById<View>(R.id.headerContainer)
        val windowLocation = IntArray(2)
        val initialHeaderPaddingTop = header.paddingTop
        val initialHeaderHeight = header.layoutParams.height
        val initialPaddingBottom = view.paddingBottom
        val initialSaveBarBottom = saveBar.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(view) { form, insets ->
            val statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val isKeyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            form.getLocationInWindow(windowLocation)
            val keyboardOverlap = if (isKeyboardVisible) {
                (windowLocation[1] + form.height - (form.rootView.height - ime.bottom))
                    .coerceAtLeast(0)
            } else {
                0
            }
            header.setPadding(
                header.paddingLeft,
                initialHeaderPaddingTop + statusBars.top,
                header.paddingRight,
                header.paddingBottom
            )
            if (initialHeaderHeight > 0) {
                header.layoutParams = header.layoutParams.apply {
                    height = initialHeaderHeight + statusBars.top
                }
            }
            form.setPadding(
                form.paddingLeft,
                form.paddingTop,
                form.paddingRight,
                initialPaddingBottom + keyboardOverlap
            )
            isSystemImeVisible = isKeyboardVisible
            if (isKeyboardVisible && numericKeypad.isOpen()) {
                numericKeypad.hide(clearFocus = false, animate = false)
            }
            numericKeypad.applyBottomInset(navBars.bottom)
            updateBottomChromeVisibility()
            saveBar.setPadding(
                saveBar.paddingLeft,
                saveBar.paddingTop,
                saveBar.paddingRight,
                initialSaveBarBottom + navBars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    private fun updateBottomChromeVisibility() {
        val formView = view ?: return
        if (saveBar.parent === formView) {
            saveBar.visibility = if (isSystemImeVisible || numericKeypad.isOpen()) View.GONE else View.VISIBLE
        }
    }

    private fun scrollAmountIntoView() {
        val scroll = view?.findViewById<NestedScrollView>(R.id.addTransactionScroll) ?: return
        scroll.post {
            if (view == null) return@post
            scroll.smoothScrollTo(0, (amountCard.top - 12.dpToPxInt()).coerceAtLeast(0))
        }
    }

    private fun setupInitialState(savedInstanceState: Bundle?) {
        editTransactionId = arguments?.getInt(ARG_TRANSACTION_ID, -1) ?: -1
        isEditMode = editTransactionId != -1

        if (isEditMode && (savedInstanceState == null || savedInstanceState.getBoolean(KEY_LOADING))) {
            isLoading = true
            viewLifecycleOwner.lifecycleScope.launch {
                val existing = viewModel.getTransactionById(editTransactionId)
                isLoading = false
                loadFailed = existing == null
                if (existing != null) {
                    isRestoringDraft = true
                    transactionType = existing.type
                    selectedCategory = existing.category
                    isCategoryExpanded = transactionType == TYPE_EXPENSE && selectedCategory in secondaryExpenseCategories
                    etTitle.setText(existing.title)
                    etAmount.setText(rupiahInput.format(existing.amount.toLong()))
                    etDescription.setText(existing.description)
                    runCatching { dateFormat.parse(existing.date) }.getOrNull()?.let {
                        selectedDate.time = it
                    }
                    etDate.setText(formatDateLabel())
                    typeToggle.check(if (transactionType == TYPE_INCOME) R.id.btnTypeIncome else R.id.btnTypeExpense)
                    renderCategoryHeaderValue()
                    renderCategoryChips()
                    updateTypeButtonAccessibility()
                    updateDateA11yLabel()
                    isRestoringDraft = false
                    initialFormState = captureFormState()
                }
                updateSaveState()
            }
        }

        typeToggle.check(if (transactionType == TYPE_INCOME) R.id.btnTypeIncome else R.id.btnTypeExpense)
        if (savedInstanceState == null) {
            etDate.setText(formatDateLabel())
        }
        updateDateA11yLabel()
        
        val tvHeaderTitle = view?.findViewById<TextView>(R.id.tvHeaderTitle)
        if (isEditMode) {
            tvHeaderTitle?.setText(R.string.edit_transaction_title)
        } else {
            tvHeaderTitle?.setText(R.string.add_transaction_title)
        }

        renderCategoryHeaderValue()
        renderCategoryChips()
        updateTypeButtonAccessibility()
    }

    private fun setupListeners(view: View) {
        view.findViewById<ImageView>(R.id.btnBack).setOnHapticClickListener {
            handleBack()
        }
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    handleBack()
                }
            }
        )

        typeToggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val newTransactionType = if (checkedId == R.id.btnTypeIncome) TYPE_INCOME else TYPE_EXPENSE
            transactionType = newTransactionType
            if (isRestoringDraft) {
                updateTypeButtonAccessibility()
                return@addOnButtonCheckedListener
            }
            selectedCategory = null
            isCategoryExpanded = false
            clearSaveError()
            renderCategoryHeaderValue()
            tvCategoryError.visibility = View.GONE
            renderCategoryChips()
            updateTypeButtonAccessibility()
            updateSaveState()
        }

        btnExpense.setOnHapticClickListener { }
        btnIncome.setOnHapticClickListener { }
        rupiahInput.bind(etAmount) {
            if (etAmount.hasFocus()) {
                tvAmountError.visibility = View.GONE
                ViewCompat.setStateDescription(tilAmount, null)
            }
            clearSaveError()
            updateSaveState()
        }
        etTitle.addTextChangedListener(formWatcher)
        etDescription.addTextChangedListener(formWatcher)
        numericKeypad.attachTo(
            field = etAmount,
            maxAmount = MAX_AMOUNT,
            actionLabel = getString(R.string.keypad_next),
            onAction = {
                etTitle.requestFocus()
                ContextCompat.getSystemService(requireContext(), InputMethodManager::class.java)
                    ?.showSoftInput(etTitle, InputMethodManager.SHOW_IMPLICIT)
            },
            onFocusChanged = { hasFocus ->
                if (!hasFocus) {
                    validateAmount(showError = true)
                } else {
                    scrollAmountIntoView()
                }
            },
            onVisibilityChanged = { visible ->
                updateBottomChromeVisibility()
                if (visible) scrollAmountIntoView()
            }
        )
        etTitle.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) validateTitle(showError = true)
        }
        etTitle.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveTransaction()
                true
            } else {
                false
            }
        }
        dateRow.setOnHapticClickListener { showDatePicker() }
        etDate.setOnHapticClickListener { showDatePicker() }
        btnSave.setOnClickListener {
            playSavePressDelight()
            saveTransaction()
        }
    }

    fun getVisibleCategories(): List<String> {
        return when {
            transactionType == TYPE_INCOME -> incomeCategories
            isCategoryExpanded -> primaryExpenseCategories.filterNot { it == MORE_CATEGORY } + secondaryExpenseCategories
            else -> primaryExpenseCategories
        }
    }

    fun showMoreCategories() {
        isCategoryExpanded = true
        renderCategoryChips()
    }

    private fun currentCategoryPalette(): CategoryChipPalette {
        return if (transactionType == TYPE_INCOME) {
            CategoryChipPalette(
                bgRes = R.color.add_transaction_category_income_bg,
                strokeRes = R.color.add_transaction_category_income_stroke,
                textRes = R.color.add_transaction_category_income_text,
                iconRes = R.color.add_transaction_category_income_icon,
                badgeBgRes = R.color.income_tint,
                badgeTextRes = R.color.selected_income
            )
        } else {
            CategoryChipPalette(
                bgRes = R.color.add_transaction_category_expense_bg,
                strokeRes = R.color.add_transaction_category_expense_stroke,
                textRes = R.color.add_transaction_category_expense_text,
                iconRes = R.color.add_transaction_category_expense_icon,
                badgeBgRes = R.color.expense_tint,
                badgeTextRes = R.color.selected_expense
            )
        }
    }

    private fun renderCategoryHeaderValue() {
        val category = selectedCategory?.takeIf { it.isNotBlank() }
        if (category == null) {
            tvCategoryValue.text = getString(R.string.add_transaction_category_placeholder)
            tvCategoryValue.background = null
            tvCategoryValue.backgroundTintList = null
            tvCategoryValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_muted_accessible))
            tvCategoryValue.setPadding(0, 0, 0, 0)
            return
        }

        val palette = currentCategoryPalette()
        val horizontalPadding = 10.dpToPxInt()
        val verticalPadding = 4.dpToPxInt()
        tvCategoryValue.text = category
        tvCategoryValue.setBackgroundResource(R.drawable.bg_category_badge)
        tvCategoryValue.backgroundTintList = ContextCompat.getColorStateList(requireContext(), palette.badgeBgRes)
        tvCategoryValue.setTextColor(ContextCompat.getColor(requireContext(), palette.badgeTextRes))
        tvCategoryValue.setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
    }

    private fun updateCategoryChipStroke(chip: Chip, isChecked: Boolean) {
        val strokeDimen = if (isChecked) {
            R.dimen.add_transaction_chip_stroke_selected
        } else {
            R.dimen.add_transaction_chip_stroke
        }
        chip.chipStrokeWidth = resources.getDimension(strokeDimen)
    }

    private fun renderCategoryChips() {
        val context = requireContext()
        val palette = currentCategoryPalette()
        val interMedium = ResourcesCompat.getFont(context, R.font.inter_medium)
        val iconSize = resources.getDimension(R.dimen.add_transaction_chip_icon_size)
        val horizontalPadding = resources.getDimension(R.dimen.add_transaction_chip_padding_horizontal)
        val iconPadding = resources.getDimension(R.dimen.add_transaction_chip_icon_padding)
        val chipRadius = resources.getDimension(R.dimen.add_transaction_chip_radius)

        chipGroupCategory.removeAllViews()
        getVisibleCategories().forEach { category ->
            val isMoreAction = transactionType == TYPE_EXPENSE && !isCategoryExpanded && category == MORE_CATEGORY
            val chip = Chip(context).apply {
                text = if (isMoreAction) getString(R.string.add_transaction_category_more_label) else category
                isCheckable = !isMoreAction
                setEnsureMinTouchTargetSize(true)
                minHeight = resources.getDimensionPixelSize(R.dimen.add_transaction_chip_min_height)
                chipMinHeight = resources.getDimension(R.dimen.add_transaction_chip_min_height)
                shapeAppearanceModel = shapeAppearanceModel.toBuilder()
                    .setAllCornerSizes(chipRadius)
                    .build()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = interMedium
                includeFontPadding = false
                chipStartPadding = horizontalPadding
                chipEndPadding = horizontalPadding
                iconStartPadding = 0f
                textStartPadding = iconPadding
                textEndPadding = 0f
                chipIconSize = iconSize
                isChipIconVisible = true
                checkedIcon = null
                isCheckedIconVisible = false

                if (isMoreAction) {
                    chipIcon = ContextCompat.getDrawable(context, R.drawable.ic_cat_expand)
                    chipIconTint = ContextCompat.getColorStateList(context, R.color.deep_teal)
                    setTextColor(ContextCompat.getColor(context, R.color.deep_teal))
                    chipBackgroundColor = ContextCompat.getColorStateList(context, R.color.broken_white)
                    chipStrokeColor = ContextCompat.getColorStateList(context, R.color.divider_mist)
                    chipStrokeWidth = resources.getDimension(R.dimen.add_transaction_chip_stroke)
                } else {
                    val iconRes = categoryIcons[category] ?: R.drawable.ic_cat_other
                    chipIcon = ContextCompat.getDrawable(context, iconRes)
                    chipIconTint = ContextCompat.getColorStateList(context, palette.iconRes)
                    setTextColor(ContextCompat.getColorStateList(context, palette.textRes))
                    chipBackgroundColor = ContextCompat.getColorStateList(context, palette.bgRes)
                    chipStrokeColor = ContextCompat.getColorStateList(context, palette.strokeRes)
                    isChecked = selectedCategory == category
                    updateCategoryChipStroke(this, isChecked)
                }
            }
            updateCategoryChipA11y(chip, category, chip.isChecked, isMoreAction)
            if (isMoreAction) {
                chip.setOnHapticClickListener {
                    showMoreCategories()
                }
                chipGroupCategory.addView(chip)
                return@forEach
            }
            chip.setOnHapticClickListener { }
            chip.setOnCheckedChangeListener { currentChip, isChecked ->
                val typedChip = currentChip as Chip
                updateCategoryChipStroke(typedChip, isChecked)
                if (isChecked) {
                    selectedCategory = category
                    renderCategoryHeaderValue()
                    tvCategoryError.visibility = View.GONE
                    ViewCompat.setStateDescription(chipGroupCategory, null)
                    playCategorySelectedDelight(typedChip)
                    clearSaveError()
                } else if (selectedCategory == category) {
                    selectedCategory = null
                    renderCategoryHeaderValue()
                    clearSaveError()
                }
                updateCategoryChipA11y(typedChip, category, isChecked, isMoreAction = false)
                updateSaveState()
            }
            chipGroupCategory.addView(chip)
        }
    }

    private fun updateTypeButtonAccessibility() {
        val expenseSelected = transactionType == TYPE_EXPENSE
        val incomeSelected = transactionType == TYPE_INCOME
        updateTypeButtonA11y(btnExpense, getString(R.string.home_expense_label), expenseSelected)
        updateTypeButtonA11y(btnIncome, getString(R.string.home_income_label), incomeSelected)
    }

    private fun updateTypeButtonA11y(button: MaterialButton, label: String, isSelected: Boolean) {
        button.contentDescription = label
        ViewCompat.setStateDescription(
            button,
            getString(
                if (isSelected) R.string.add_transaction_state_selected
                else R.string.add_transaction_state_unselected
            )
        )
    }

    private fun updateCategoryChipA11y(
        chip: Chip,
        category: String,
        isChecked: Boolean,
        isMoreAction: Boolean
    ) {
        if (isMoreAction) {
            chip.contentDescription = getString(R.string.add_transaction_category_more_desc)
            ViewCompat.setStateDescription(chip, null)
            return
        }

        chip.contentDescription = category
        ViewCompat.setStateDescription(
            chip,
            getString(
                if (isChecked) R.string.add_transaction_state_selected
                else R.string.add_transaction_state_unselected
            )
        )
    }

    private fun showDatePicker() {
        numericKeypad.hide(clearFocus = true, animate = false)
        DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                selectedDate.set(year, month, dayOfMonth)
                etDate.setText(formatDateLabel())
                updateDateA11yLabel()
                tilDate.error = null
                clearSaveError()
                updateSaveState()
            },
            selectedDate.get(Calendar.YEAR),
            selectedDate.get(Calendar.MONTH),
            selectedDate.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun formatDateLabel(): String {
        val today = Calendar.getInstance()
        val isToday = selectedDate.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            selectedDate.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
        return if (isToday) getString(R.string.add_transaction_today) else displayDateFormat.format(selectedDate.time)
    }

    private fun updateDateA11yLabel() {
        dateRow.contentDescription = getString(R.string.add_transaction_date_row_desc, etDate.text.toString())
    }

    private fun playSavePressDelight() {
        if (shouldReduceMotion()) return

        btnSave.animate()
            .scaleX(0.985f)
            .scaleY(0.985f)
            .setDuration(SAVE_PRESS_DOWN_DURATION_MS)
            .setInterpolator(delightInterpolator)
            .withEndAction {
                btnSave.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(SAVE_PRESS_UP_DURATION_MS)
                    .setInterpolator(delightInterpolator)
                    .start()
            }
            .start()
    }

    private fun playCategorySelectedDelight(chip: Chip) {
        if (shouldReduceMotion()) return

        chip.animate().cancel()
        chip.scaleX = 0.98f
        chip.scaleY = 0.98f
        chip.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(CATEGORY_SELECT_DURATION_MS)
            .setInterpolator(delightInterpolator)
            .start()
    }

    private fun shouldReduceMotion(): Boolean {
        return try {
            Settings.Global.getFloat(
                requireContext().contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    private fun Int.dpToPxInt(): Int {
        return (this * resources.displayMetrics.density).toInt()
    }

    private fun saveTransaction() {
        if (isSaving || isLoading || loadFailed || isNavigating ||
            viewModel.saveState.value is TransactionSaveState.Saved) return
        hasAttemptedSave = true
        val amount = parseAmount()
        val category = selectedCategory
        if (!validateFormForSave(amount, category)) {
            AppHaptics.perform(requireView(), HapticEvent.Error)
            (activity as? MainActivity)?.showTransactionStatus(
                StatusPillView.Status.Error, R.string.add_transaction_validation_error)
            return
        }

        AppHaptics.perform(requireView(), HapticEvent.PrimaryAction)
        viewModel.saveTransaction(
            Transaction(
                id = if (isEditMode) editTransactionId else 0,
                title = etTitle.text.toString().trim(),
                amount = amount!!.toInt(),
                date = dateFormat.format(selectedDate.time),
                type = transactionType,
                category = category!!,
                description = etDescription.text.toString().trim()
            ),
            isEdit = isEditMode
        )
    }

    private fun updateSaveState() {
        val state = viewModel.saveState.value
        val completed = state is TransactionSaveState.Saved
        val enabled = !isLoading && !loadFailed && !isSaving && !completed && !isNavigating
        if (etAmount.isEnabled != enabled) {
            etAmount.isEnabled = enabled
            etTitle.isEnabled = enabled
            etDescription.isEnabled = enabled
            etDate.isEnabled = enabled
            dateRow.isEnabled = enabled
            btnExpense.isEnabled = enabled
            btnIncome.isEnabled = enabled
            for (index in 0 until chipGroupCategory.childCount) {
                chipGroupCategory.getChildAt(index).isEnabled = enabled
            }
        }
        if (!enabled) {
            numericKeypad.hide(clearFocus = false, animate = false)
        }
        updateRequiredTrail(
            validateAmount(showError = false),
            validateTitle(showError = false),
            selectedCategory != null
        )
        btnSave.isEnabled = enabled
        btnSave.setText(when {
            isLoading -> R.string.add_transaction_loading
            isSaving || completed -> R.string.add_transaction_saving
            else -> R.string.add_transaction_save
        })
        tvSaveError.setText(if (loadFailed) R.string.add_transaction_load_error else R.string.add_transaction_save_error)
        tvSaveError.visibility = if (loadFailed || state is TransactionSaveState.Failed) View.VISIBLE else View.GONE
        if (state is TransactionSaveState.Failed) hideKeyboard()
    }

    private fun renderTransactionStatus() {
        val host = activity as? MainActivity ?: return
        when (viewModel.saveState.value) {
            TransactionSaveState.Saving ->
                host.showTransactionStatus(StatusPillView.Status.Loading, R.string.add_transaction_saving)
            TransactionSaveState.Failed ->
                host.showTransactionStatus(StatusPillView.Status.Error,
                    R.string.transaction_status_save_failed, R.string.transaction_status_input_kept) {
                    if (view != null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) saveTransaction()
                }
            else -> Unit
        }
    }

    private fun completeSavedTransactionIfReady() {
        if (viewModel.saveState.value !is TransactionSaveState.Saved) return
        if (isNavigating || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            parentFragmentManager.isStateSaved) return
        isNavigating = true
        initialFormState = captureFormState()
        hideKeyboard()
        (activity as? MainActivity)?.showTransactionStatus(StatusPillView.Status.Success,
            if (isEditMode) R.string.transaction_status_updated else R.string.transaction_status_saved)
        if (parentFragmentManager.backStackEntryCount > 0) {
            parentFragmentManager.popBackStack()
        } else {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, HomeFragment())
                .commit()
        }
        viewModel.consumeSaveResult()
    }

    private fun hideKeyboard() {
        numericKeypad.hide(clearFocus = false, animate = false)
        WindowInsetsControllerCompat(requireActivity().window, requireView())
            .hide(WindowInsetsCompat.Type.ime())
    }

    private fun validateFormForSave(amount: Long?, category: String?): Boolean {
        val amountValid = validateAmount(showError = true)
        val titleValid = validateTitle(showError = true)
        val categoryValid = validateCategory(showError = true)
        val isValid = amountValid && titleValid && categoryValid && amount != null && category != null

        updateRequiredTrail(amountValid, titleValid, categoryValid)
        if (!isValid) {
            animateMissingRequiredCards(amountValid, titleValid, categoryValid)
            focusFirstInvalidField(amountValid, titleValid, categoryValid)
        }
        return isValid
    }

    private fun updateRequiredTrail(
        amountValid: Boolean,
        titleValid: Boolean,
        categoryValid: Boolean
    ) {
        applyRequiredState(
            card = amountCard,
            showMissing = hasAttemptedSave && !amountValid
        )
        applyRequiredState(
            card = titleCard,
            showMissing = hasAttemptedSave && !titleValid
        )
        applyRequiredState(
            card = categoryCard,
            showMissing = hasAttemptedSave && !categoryValid
        )
    }

    private fun applyRequiredState(
        card: MaterialCardView,
        showMissing: Boolean
    ) {
        val context = requireContext()
        val strokeColor = ContextCompat.getColor(
            context,
            if (showMissing) R.color.pale_red else R.color.divider_mist
        )
        card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.white))
        card.setStrokeColor(strokeColor)
        card.strokeWidth = if (showMissing) 2.dpToPxInt() else 1.dpToPxInt()
    }

    private fun animateMissingRequiredCards(
        amountValid: Boolean,
        titleValid: Boolean,
        categoryValid: Boolean
    ) {
        if (shouldReduceMotion()) return

        listOf(
            amountCard to amountValid,
            titleCard to titleValid,
            categoryCard to categoryValid
        ).forEach { (card, isValid) ->
            if (isValid) return@forEach
            card.animate().cancel()
            card.scaleX = 0.99f
            card.scaleY = 0.99f
            card.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(REQUIRED_CARD_PULSE_DURATION_MS)
                .setInterpolator(delightInterpolator)
                .start()
        }
    }

    private fun focusFirstInvalidField(
        amountValid: Boolean,
        titleValid: Boolean,
        categoryValid: Boolean
    ) {
        when {
            !amountValid -> etAmount.requestFocus()
            !titleValid -> etTitle.requestFocus()
            !categoryValid -> chipGroupCategory.requestFocus()
        }
    }

    private fun validateAmount(showError: Boolean): Boolean {
        val amount = parseAmount()
        val isValid = amount != null && amount in 1..MAX_AMOUNT
        if (showError) {
            val error = when {
                isValid -> null
                amount != null && amount > MAX_AMOUNT ||
                    amount == null && etAmount.text.any { it.isDigit() } -> {
                    getString(R.string.add_transaction_amount_too_large_error)
                }
                else -> getString(R.string.add_transaction_amount_error)
            }
            tvAmountError.text = error.orEmpty()
            tvAmountError.visibility = if (error == null) View.GONE else View.VISIBLE
            ViewCompat.setStateDescription(tilAmount, error)
        }
        return isValid
    }

    private fun validateTitle(showError: Boolean): Boolean {
        val isValid = etTitle.text.toString().trim().isNotBlank()
        if (showError) {
            tvTitleError.visibility = if (isValid) View.GONE else View.VISIBLE
            ViewCompat.setStateDescription(
                tilTitle,
                if (isValid) null else getString(R.string.add_transaction_title_error)
            )
        }
        return isValid
    }

    private fun validateCategory(showError: Boolean): Boolean {
        val isValid = selectedCategory != null
        if (showError) {
            tvCategoryError.visibility = if (isValid) View.GONE else View.VISIBLE
            val stateDescription = if (isValid) null else getString(R.string.add_transaction_category_error)
            ViewCompat.setStateDescription(chipGroupCategory, stateDescription)
            if (!isValid) {
                chipGroupCategory.requestFocus()
            }
        }
        return isValid
    }

    private fun parseAmount(): Long? = etAmount.readRupiahAmount()

    private val formWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            if (etTitle.hasFocus()) {
                tvTitleError.visibility = View.GONE
                ViewCompat.setStateDescription(tilTitle, null)
            }
            clearSaveError()
            updateSaveState()
        }

        override fun afterTextChanged(s: Editable?) = Unit
    }

    private fun clearSaveError() {
        if (!isRestoringDraft && viewModel.saveState.value is TransactionSaveState.Failed) {
            viewModel.consumeSaveResult()
            (activity as? MainActivity)?.dismissTransactionStatus()
        }
    }

    private fun captureFormState() = FormState(
        type = transactionType,
        category = selectedCategory,
        date = dateFormat.format(selectedDate.time),
        amount = etAmount.text.toString().filter { it.isDigit() }.trimStart('0'),
        title = etTitle.text.toString().trim(),
        description = etDescription.text.toString().trim()
    )

    private fun handleBack() {
        if (numericKeypad.isOpen()) {
            numericKeypad.hide(clearFocus = true, animate = true)
            return
        }
        requestLeave { parentFragmentManager.popBackStack() }
    }

    fun requestLeave(onLeave: () -> Unit) {
        if (parentFragmentManager.isStateSaved) return
        if (isSaving) {
            renderTransactionStatus()
            return
        }
        if (initialFormState == null || captureFormState() == initialFormState ||
            viewModel.saveState.value is TransactionSaveState.Saved) {
            onLeave()
            return
        }

        discardDialog?.dismiss()

        val sheetView = layoutInflater.inflate(R.layout.bottom_sheet_discard_transaction, null)
        val sheetContent = sheetView.findViewById<View>(R.id.discardSheetContent)
        val initialPaddingBottom = sheetContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(sheetContent) { currentView, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            currentView.setPadding(
                currentView.paddingLeft,
                currentView.paddingTop,
                currentView.paddingRight,
                initialPaddingBottom + navBars.bottom
            )
            insets
        }

        val dialog = BottomSheetDialog(requireContext()).apply {
            setContentView(sheetView)
            setCanceledOnTouchOutside(true)
            setOnDismissListener { discardDialog = null }
        }
        discardDialog = dialog

        sheetView.findViewById<MaterialButton>(R.id.btnDiscardKeepEditing).setOnHapticClickListener {
            dialog.dismiss()
        }
        sheetView.findViewById<MaterialButton>(R.id.btnDiscardConfirm).setOnHapticClickListener(HapticEvent.DestructiveAction) {
            initialFormState = captureFormState()
            dialog.dismiss()
            onLeave()
        }

        dialog.show()
        dialog.window?.apply {
            WindowCompat.setDecorFitsSystemWindows(this, false)
            setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
            )
        }
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT)
                (parent as? View)?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
        ViewCompat.requestApplyInsets(sheetContent)
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.let {
            com.google.android.material.bottomsheet.BottomSheetBehavior.from(it).apply {
                skipCollapsed = true
                state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
            }
        }
    }

    override fun onDestroyView() {
        draftState = captureDraft()
        discardDialog?.dismiss()
        discardDialog = null
        if (!isNavigating) (activity as? MainActivity)?.dismissTransactionStatus()
        super.onDestroyView()
    }

    private fun restoreDraft(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return

        isRestoringDraft = true
        transactionType = savedInstanceState.getString(KEY_TYPE, TYPE_EXPENSE)
        selectedCategory = savedInstanceState.getString(KEY_CATEGORY)
        isCategoryExpanded = savedInstanceState.getBoolean(KEY_CATEGORY_EXPANDED, false) ||
            (transactionType == TYPE_EXPENSE && selectedCategory in secondaryExpenseCategories)
        selectedDate.timeInMillis = savedInstanceState.getLong(KEY_DATE, selectedDate.timeInMillis)

        typeToggle.check(if (transactionType == TYPE_INCOME) R.id.btnTypeIncome else R.id.btnTypeExpense)
        etAmount.setText(savedInstanceState.getString(KEY_AMOUNT).orEmpty())
        etTitle.setText(savedInstanceState.getString(KEY_TITLE).orEmpty())
        etDescription.setText(savedInstanceState.getString(KEY_DESCRIPTION).orEmpty())
        etDate.setText(formatDateLabel())
        updateDateA11yLabel()
        renderCategoryHeaderValue()
        renderCategoryChips()
        updateTypeButtonAccessibility()
        isRestoringDraft = false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (view != null) draftState = captureDraft()
        outState.putBundle(KEY_DRAFT, draftState)
    }

    private fun captureDraft(): Bundle = Bundle().apply {
        putString(KEY_TYPE, transactionType)
        putString(KEY_CATEGORY, selectedCategory)
        putBoolean(KEY_CATEGORY_EXPANDED, isCategoryExpanded)
        putBundle(KEY_INITIAL_STATE, initialFormState?.toBundle())
        putBoolean(KEY_LOADING, isLoading)
        putLong(KEY_DATE, selectedDate.timeInMillis)
        putString(KEY_AMOUNT, etAmount.text.toString())
        putString(KEY_TITLE, etTitle.text.toString())
        putString(KEY_DESCRIPTION, etDescription.text.toString())
    }

    private data class CategoryChipPalette(
        val bgRes: Int,
        val strokeRes: Int,
        val textRes: Int,
        val iconRes: Int,
        val badgeBgRes: Int,
        val badgeTextRes: Int
    )

    private data class FormState(
        val type: String,
        val category: String?,
        val date: String,
        val amount: String,
        val title: String,
        val description: String
    ) {
        fun toBundle() = Bundle().apply {
            putString(KEY_TYPE, type)
            putString(KEY_CATEGORY, category)
            putString(KEY_DATE, date)
            putString(KEY_AMOUNT, amount)
            putString(KEY_TITLE, title)
            putString(KEY_DESCRIPTION, description)
        }

        companion object {
            fun fromBundle(bundle: Bundle) = FormState(
                type = bundle.getString(KEY_TYPE, TYPE_EXPENSE),
                category = bundle.getString(KEY_CATEGORY),
                date = bundle.getString(KEY_DATE).orEmpty(),
                amount = bundle.getString(KEY_AMOUNT).orEmpty(),
                title = bundle.getString(KEY_TITLE).orEmpty(),
                description = bundle.getString(KEY_DESCRIPTION).orEmpty()
            )
        }
    }

    companion object {
        private const val MAX_AMOUNT = 999_999_999L
        private const val SAVE_PRESS_DOWN_DURATION_MS = 70L
        private const val SAVE_PRESS_UP_DURATION_MS = 140L
        private const val CATEGORY_SELECT_DURATION_MS = 160L
        private const val REQUIRED_CARD_PULSE_DURATION_MS = 180L
        private const val MORE_CATEGORY = "Lainnya"
        private const val TYPE_EXPENSE = "expense"
        private const val TYPE_INCOME = "income"
        private const val KEY_TYPE = "add_transaction_type"
        private const val KEY_CATEGORY = "add_transaction_category"
        private const val KEY_CATEGORY_EXPANDED = "add_transaction_category_expanded"
        private const val KEY_INITIAL_STATE = "add_transaction_initial_state"
        private const val KEY_DATE = "add_transaction_date"
        private const val KEY_AMOUNT = "add_transaction_amount"
        private const val KEY_TITLE = "add_transaction_title"
        private const val KEY_DESCRIPTION = "add_transaction_description"
        private const val KEY_LOADING = "add_transaction_loading"
        private const val KEY_DRAFT = "transaction_draft"
        private const val ARG_TRANSACTION_ID = "transaction_id"

        fun newInstance(transactionId: Int = -1): TransactionFormFragment {
            val fragment = TransactionFormFragment()
            val args = Bundle()
            args.putInt(ARG_TRANSACTION_ID, transactionId)
            fragment.arguments = args
            return fragment
        }

    }
}
