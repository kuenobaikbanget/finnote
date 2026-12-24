package com.app.finnote.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.PopupMenu
import androidx.appcompat.app.AlertDialog
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withResumed
import com.app.finnote.R
import com.app.finnote.MainActivity
import com.app.finnote.ui.component.StatusPillView
import com.app.finnote.model.Transaction
import com.app.finnote.ui.haptic.AppHaptics
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.app.finnote.ui.viewmodel.TransactionDeleteState
import com.app.finnote.ui.viewmodel.TransactionViewModel
import com.app.finnote.ui.viewmodel.vmFactory
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

class TransactionDetailFragment : Fragment() {

    companion object {
        private const val ARG_TRANSACTION_ID = "transaction_id"

        fun newInstance(id: Int): TransactionDetailFragment {
            val fragment = TransactionDetailFragment()
            val args = Bundle()
            args.putInt(ARG_TRANSACTION_ID, id)
            fragment.arguments = args
            return fragment
        }
    }

    private var transactionId: Int = -1
    private var transaction: Transaction? = null
    private var deleteDialog: AlertDialog? = null
    private var isNavigating = false

    private val viewModel: TransactionViewModel by viewModels { vmFactory }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_transaction_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        transactionId = arguments?.getInt(ARG_TRANSACTION_ID, -1) ?: -1
        isNavigating = false
        applyTopBarInsets(view)

        val moreButton = view.findViewById<View>(R.id.btnMore)
        moreButton.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            transaction = viewModel.getTransactionById(transactionId)
            if (transaction != null) {
                setupUI(view)
                renderDeleteState()
            } else {
                viewLifecycleOwner.lifecycle.withResumed {
                    parentFragmentManager.popBackStack()
                }
            }
        }

        viewModel.deleteState.observe(viewLifecycleOwner) {
            renderDeleteState()
            renderDeleteStatus()
            val feedback = viewModel.consumeDeleteFeedback()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                val target = deleteDialog?.window?.decorView ?: view
                when (feedback) {
                    TransactionDeleteState.Deleted -> AppHaptics.perform(target, HapticEvent.Success)
                    TransactionDeleteState.Failed -> AppHaptics.perform(target, HapticEvent.Error)
                    else -> Unit
                }
            }
            completeDeletionIfReady()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                renderDeleteStatus()
                completeDeletionIfReady()
            }
        }

        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = requestLeave { returnToPreviousSurface() }
            })

        view.findViewById<ImageView>(R.id.btnBack).setOnHapticClickListener {
            requestLeave { returnToPreviousSurface() }
        }

        view.findViewById<View>(R.id.btnMore).setOnHapticClickListener { anchor ->
            val popup = PopupMenu(requireContext(), anchor)
            popup.menuInflater.inflate(R.menu.menu_transaction_detail, popup.menu)
            popup.setOnMenuItemClickListener { item ->
                AppHaptics.perform(anchor, HapticEvent.Tap)
                when (item.itemId) {
                    R.id.action_edit -> {
                        val fragment = TransactionFormFragment.newInstance(transactionId)
                        parentFragmentManager.beginTransaction()
                            .replace(R.id.fragmentContainer, fragment)
                            .addToBackStack(null)
                            .commit()
                        true
                    }
                    R.id.action_delete -> {
                        showDeleteConfirmationDialog()
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }
    }

    private fun showDeleteConfirmationDialog() {
        if (deleteDialog != null) return
        val dialogView = layoutInflater.inflate(R.layout.dialog_delete_transaction, null)
        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setView(dialogView)
            .show()
        deleteDialog = dialog
        dialog.setOnDismissListener { deleteDialog = null }

        dialog.window?.setBackgroundDrawable(
            ContextCompat.getDrawable(requireContext(), R.drawable.bg_dialog_delete)
        )

        val btnCancel = dialogView.findViewById<View>(R.id.btnCancelDelete)
        val btnConfirm = dialogView.findViewById<View>(R.id.btnConfirmDelete)
        val ivWarning = dialogView.findViewById<ImageView>(R.id.ivWarningIcon)

        // Micro-interaction: warning icon slight rotation on dialog display
        ivWarning?.postDelayed({
            ivWarning.animate()
                .rotation(200f)
                .setDuration(150)
                .withEndAction {
                    ivWarning.animate()
                        .rotation(180f)
                        .setDuration(150)
                        .start()
                }
                .start()
        }, 100)

        btnCancel.setOnHapticClickListener {
            dialog.dismiss()
        }

        btnConfirm.setOnHapticClickListener(HapticEvent.DestructiveAction) {
            dialog.dismiss()
            viewModel.deleteTransaction(transactionId)
        }
        renderDeleteState()
    }

    private fun renderDeleteState() {
        val state = viewModel.deleteState.value
        val busy = state == TransactionDeleteState.Deleting || state == TransactionDeleteState.Deleted
        view?.findViewById<View>(R.id.btnMore)?.isEnabled = transaction != null && !busy
        view?.findViewById<View>(R.id.btnBack)?.isEnabled = !busy
        view?.findViewById<View>(R.id.tvDeleteError)?.visibility =
            if (state == TransactionDeleteState.Failed) View.VISIBLE else View.GONE
        deleteDialog?.apply {
            setCancelable(!busy)
            setCanceledOnTouchOutside(!busy)
            findViewById<View>(R.id.btnCancelDelete)?.isEnabled = !busy
            findViewById<TextView>(R.id.btnConfirmDelete)?.apply {
                isEnabled = !busy
                setText(if (busy) R.string.dialog_delete_pending else R.string.dialog_delete_confirm)
            }
        }
    }

    private fun renderDeleteStatus() {
        val host = activity as? MainActivity ?: return
        when (viewModel.deleteState.value) {
            TransactionDeleteState.Deleting ->
                host.showTransactionStatus(StatusPillView.Status.Loading, R.string.dialog_delete_pending)
            TransactionDeleteState.Failed ->
                host.showTransactionStatus(StatusPillView.Status.Error,
                    R.string.transaction_status_delete_failed, R.string.transaction_delete_error) {
                    if (view != null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                        viewModel.deleteTransaction(transactionId)
                }
            else -> Unit
        }
    }

    fun requestLeave(onLeave: () -> Unit) {
        if (viewModel.deleteState.value == TransactionDeleteState.Deleting) renderDeleteStatus()
        else if (!parentFragmentManager.isStateSaved) onLeave()
    }

    private fun returnToPreviousSurface() {
        if (parentFragmentManager.backStackEntryCount > 0) parentFragmentManager.popBackStack()
        else parentFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, TransactionFragment()).commit()
    }

    private fun completeDeletionIfReady() {
        if (viewModel.deleteState.value != TransactionDeleteState.Deleted || isNavigating ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            parentFragmentManager.isStateSaved) return
        isNavigating = true
        deleteDialog?.dismiss()
        (activity as? MainActivity)?.showTransactionStatus(
            StatusPillView.Status.Success, R.string.transaction_delete_success)
        returnToPreviousSurface()
    }

    override fun onDestroyView() {
        deleteDialog?.dismiss()
        deleteDialog = null
        if (!isNavigating) (activity as? MainActivity)?.dismissTransactionStatus()
        super.onDestroyView()
    }


    private fun setupUI(view: View) {
        val transaction = transaction ?: return
        val isIncome = transaction.type == "income"

        val currencyFormatter = NumberFormat.getCurrencyInstance(
            Locale.forLanguageTag("id-ID")
        ).apply {
            maximumFractionDigits = 0
        }

        val tvAmount = view.findViewById<TextView>(R.id.tvAmount)
        tvAmount.text = currencyFormatter.format(transaction.amount)

        val ivIcon = view.findViewById<ImageView>(R.id.ivIcon)
        val typeColor = ContextCompat.getColor(
            requireContext(),
            if (isIncome) R.color.chart_income_green else R.color.expense_coral_accessible
        )
        ivIcon.rotation = if (isIncome) 0f else 180f
        ivIcon.setColorFilter(typeColor)

        // Type labels
        val typeLabel = if (isIncome) {
            getString(R.string.home_income_label)
        } else {
            getString(R.string.home_expense_label)
        }
        view.findViewById<TextView>(R.id.tvType).apply {
            text = typeLabel
            setTextColor(typeColor)
        }
        view.findViewById<TextView>(R.id.tvTypeDetail).text = typeLabel

        val tvCategory = view.findViewById<TextView>(R.id.tvCategory)
        val tvCategoryDetail = view.findViewById<TextView>(R.id.tvCategoryDetail)
        if (transaction.category.isNotBlank()) {
            tvCategory.text = transaction.category
            tvCategory.backgroundTintList = ContextCompat.getColorStateList(
                requireContext(), if (isIncome) R.color.income_tint else R.color.expense_tint
            )
            tvCategory.setTextColor(typeColor)
            tvCategory.visibility = View.VISIBLE
            tvCategoryDetail.text = transaction.category
            tvCategoryDetail.setTextColor(typeColor)
        } else {
            tvCategory.backgroundTintList = null
            tvCategory.visibility = View.GONE
            tvCategoryDetail.text = "-"
            tvCategoryDetail.setTextColor(ContextCompat.getColor(requireContext(), R.color.black))
        }

        // Detail rows
        view.findViewById<TextView>(R.id.tvTitle).text = transaction.title
        view.findViewById<TextView>(R.id.tvDate).text = formatDate(transaction.date)

        // Description section
        val descriptionSection = view.findViewById<LinearLayout>(R.id.descriptionSection)
        val tvDescription = view.findViewById<TextView>(R.id.tvDescription)
        if (transaction.description.isNotBlank()) {
            tvDescription.text = transaction.description
            descriptionSection.visibility = View.VISIBLE
        } else {
            descriptionSection.visibility = View.GONE
        }
    }

    private fun applyTopBarInsets(view: View) {
        val headerContainer = view.findViewById<View>(R.id.headerContainer)
        val initialPaddingLeft = headerContainer.paddingLeft
        val initialPaddingTop = headerContainer.paddingTop
        val initialPaddingRight = headerContainer.paddingRight
        val initialPaddingBottom = headerContainer.paddingBottom
        val initialHeight = headerContainer.layoutParams.height

        ViewCompat.setOnApplyWindowInsetsListener(headerContainer) { header, insets ->
            val statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            header.setPadding(
                initialPaddingLeft,
                initialPaddingTop + statusBars.top,
                initialPaddingRight,
                initialPaddingBottom
            )
            if (initialHeight > 0) {
                header.layoutParams = header.layoutParams.apply {
                    height = initialHeight + statusBars.top
                }
            }
            insets
        }
        ViewCompat.requestApplyInsets(headerContainer)
    }

    private fun formatDate(date: String): String {
        return try {
            val inputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val outputFormat = SimpleDateFormat("dd MMMM yyyy", Locale.forLanguageTag("id-ID"))
            val parsedDate = inputFormat.parse(date)
            if (parsedDate != null) outputFormat.format(parsedDate) else date
        } catch (_: Exception) {
            date
        }
    }
}
