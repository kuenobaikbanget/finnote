package com.app.finnote

import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import android.widget.FrameLayout
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnLayout
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.app.finnote.ui.AllTransactionsFragment
import com.app.finnote.ui.BudgetSpinFragment
import com.app.finnote.ui.HomeFragment
import com.app.finnote.ui.ProfileFragment
import com.app.finnote.ui.RecurringExpensesFragment
import com.app.finnote.ui.TransactionDetailFragment
import com.app.finnote.ui.TransactionFormFragment
import com.app.finnote.ui.TransactionFragment
import com.app.finnote.ui.component.BottomNavController
import com.app.finnote.ui.component.StatusPillView
import com.app.finnote.ui.haptic.AppHaptics
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.google.android.material.navigationrail.NavigationRailView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private var bottomNav: BottomNavController? = null
    private var navigationRail: NavigationRailView? = null
    private lateinit var statusPill: StatusPillView
    private val hostLocation = IntArray(2)
    private val headerLocation = IntArray(2)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val isLight = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = isLight
            isAppearanceLightNavigationBars = isLight
        }
        setContentView(R.layout.activity_main)
        statusPill = findViewById(R.id.transactionStatusPill)

        lifecycleScope.launch(Dispatchers.IO) {
            (application as FinNoteApp).repository.loadTransactions()
        }

        navigationRail = findViewById(R.id.navigationRail)
        val root = findViewById<View>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left, 0, safe.right, if (navigationRail != null) safe.bottom else 0)
            insets
        }
        findViewById<View>(R.id.customBottomNav)?.let { bottomNav ->
            val initialBottom = bottomNav.paddingBottom
            ViewCompat.setOnApplyWindowInsetsListener(bottomNav) { view, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
                view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, initialBottom + bars.bottom)
                insets
            }
        }
        navigationRail?.let { rail ->
            val initialTop = rail.paddingTop
            ViewCompat.setOnApplyWindowInsetsListener(rail) { view, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
                view.setPadding(view.paddingLeft, initialTop + bars.top, view.paddingRight, view.paddingBottom)
                insets
            }
            rail.setOnItemSelectedListener { item ->
                AppHaptics.perform(rail, HapticEvent.Tap)
                when (item.itemId) {
                    R.id.btnNavHome -> showTab(TAG_HOME) { HomeFragment() }
                    R.id.btnNavTransaction -> showTab(TAG_TRANSACTION) { TransactionFragment() }
                    R.id.btnNavProfile -> showTab(TAG_PROFILE) { ProfileFragment() }
                }
                // The accepted navigation updates selection; a cancelled discard keeps it unchanged.
                false
            }
            rail.findViewById<View>(R.id.btnRailAdd)
                ?.setOnHapticClickListener(HapticEvent.PrimaryAction) { openAddTransaction() }
        }
        if (navigationRail == null) {
            findViewById<View>(R.id.customBottomNav)?.let { nav ->
                bottomNav = BottomNavController(
                    root = nav,
                    onTabSelected = { tabId ->
                        when (tabId) {
                            R.id.btnNavTransaction -> showTab(TAG_TRANSACTION) { TransactionFragment() }
                            R.id.btnNavProfile -> showTab(TAG_PROFILE) { ProfileFragment() }
                            else -> showTab(TAG_HOME) { HomeFragment() }
                        }
                    },
                    onAddClicked = { openAddTransaction() },
                )
            }
        }
        supportFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentResumed(fm: FragmentManager, fragment: Fragment) {
                // A backstack pop restores every retained tab; only the visible one owns the nav.
                if (fragment.isHidden) return
                updateNavSelection(fragment)
                fragment.view?.doOnLayout { positionStatusPill() }
            }
        }, false)
        ViewCompat.requestApplyInsets(root)
        if (savedInstanceState == null) showTab(TAG_HOME) { HomeFragment() }
    }


    private fun showTab(tag: String, factory: () -> Fragment) {
        if (supportFragmentManager.isStateSaved) return
        val navigate = {
            statusPill.dismiss(immediate = true)
            val fm = supportFragmentManager
            fm.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
            val tx = fm.beginTransaction()
            // Retained tabs: hide the others instead of destroying them. Hiding an
            // already-hidden fragment is a no-op, so no active-tab bookkeeping needed.
            TAB_TAGS.forEach { other ->
                if (other != tag) fm.findFragmentByTag(other)?.let { tx.hide(it) }
            }
            var target = fm.findFragmentByTag(tag)
            if (target == null) {
                target = factory()
                tx.add(R.id.fragmentContainer, target, tag)
            } else {
                tx.show(target)
            }
            tx.commit()
            updateNavSelection(target)
        }
        val current = supportFragmentManager.fragments.firstOrNull { it.isVisible }
        when (current) {
            is TransactionFormFragment -> current.requestLeave(navigate)
            is TransactionDetailFragment -> current.requestLeave(navigate)
            else -> navigate()
        }
    }

    fun openProfile() = showTab(TAG_PROFILE) { ProfileFragment() }

    fun openHome() = showTab(TAG_HOME) { HomeFragment() }


    fun openAddTransaction() {
        val current = supportFragmentManager.fragments.firstOrNull { it.isVisible }
        if (current is TransactionFormFragment) return
        val navigate: () -> Unit = {
            statusPill.dismiss(immediate = true)
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, TransactionFormFragment())
                .addToBackStack(null)
                .commit()
            Unit
        }
        when (current) {
            is TransactionDetailFragment -> current.requestLeave(navigate)
            else -> navigate()
        }
    }

    fun showTransactionStatus(
        status: StatusPillView.Status,
        @StringRes title: Int,
        @StringRes detail: Int? = null,
        onRetry: (() -> Unit)? = null
    ) {
        positionStatusPill()
        statusPill.show(status, getString(title), detail?.let(::getString),
            if (onRetry != null) getString(R.string.transaction_status_retry) else null, onRetry)
    }

    fun dismissTransactionStatus() = statusPill.dismiss()

    private fun positionStatusPill() {
        val host = statusPill.parent as View
        val visibleView = (supportFragmentManager.fragments.firstOrNull { it.isVisible }
            ?: supportFragmentManager.findFragmentById(R.id.fragmentContainer))
            ?.view
        val header = visibleView?.findViewById<View>(R.id.headerContainer)
            ?: visibleView?.findViewById<View>(R.id.layoutLogo)
        host.getLocationInWindow(hostLocation)
        val safeInsets = ViewCompat.getRootWindowInsets(host)?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val safeTop = ((safeInsets?.top ?: 0) - hostLocation[1]).coerceAtLeast(0)
        val toolbarBottom = if (header != null && header.isLaidOut) {
            header.getLocationInWindow(headerLocation)
            headerLocation[1] + header.height - hostLocation[1]
        } else {
            safeTop + (56 * resources.displayMetrics.density).toInt()
        }
        statusPill.updateLayoutParams<FrameLayout.LayoutParams> {
            topMargin = toolbarBottom.coerceAtLeast(safeTop) + (8 * resources.displayMetrics.density).toInt()
        }
    }

    private fun updateNavSelection(fragment: Fragment) {
        val hideChromeNav = fragment is TransactionFormFragment || fragment is AllTransactionsFragment ||
            fragment is BudgetSpinFragment || fragment is RecurringExpensesFragment
        findViewById<View>(R.id.customBottomNav)?.visibility =
            if (hideChromeNav) View.GONE else View.VISIBLE
        navigationRail?.visibility = if (hideChromeNav) View.GONE else View.VISIBLE
        if (hideChromeNav) return
        val destination = when (fragment) {
            is HomeFragment -> R.id.btnNavHome
            is ProfileFragment -> R.id.btnNavProfile
            is TransactionFragment,
            is TransactionDetailFragment -> R.id.btnNavTransaction
            else -> return
        }
        bottomNav?.setSelected(destination)
        navigationRail?.menu?.findItem(destination)?.isChecked = true
    }

    private companion object {
        const val TAG_HOME = "tab_home"
        const val TAG_TRANSACTION = "tab_transaction"
        const val TAG_PROFILE = "tab_profile"
        val TAB_TAGS = listOf(TAG_HOME, TAG_TRANSACTION, TAG_PROFILE)
    }
}
