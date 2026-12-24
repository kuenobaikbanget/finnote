package com.app.finnote.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.app.finnote.R
import com.app.finnote.data.DataStore
import com.app.finnote.ui.component.TopBarEffects
import com.app.finnote.ui.haptic.HapticEvent
import com.app.finnote.ui.haptic.setOnHapticClickListener
import com.app.finnote.ui.viewmodel.TransactionViewModel
import com.app.finnote.ui.viewmodel.vmFactory
import com.app.finnote.util.ThemeManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputLayout

class ProfileFragment : Fragment() {

    private var editDialog: BottomSheetDialog? = null
    private var pendingAvatarUri: Uri? = null

    private val viewModel: TransactionViewModel by viewModels { vmFactory }

    // Galeri picker
    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri ?: return@registerForActivityResult
        pendingAvatarUri = uri
        editDialog?.findViewById<ImageView>(R.id.ivEditAvatar)?.setImageURI(uri)
    }

    // Permission launcher (API 33+)
    private val requestPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) pickImage.launch("image/*") }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? = inflater.inflate(R.layout.fragment_profile, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        applyProfileInsets(view)
        bindProfile(view)
        bindStats(view)

        // Tap area nama / tombol pill Edit → buka sheet edit profil
        view.findViewById<View>(R.id.cardProfileEditPill)?.setOnHapticClickListener { showEditDialog() }
        view.findViewById<View>(R.id.profileCard).setOnHapticClickListener { showEditDialog() }
        view.findViewById<View>(R.id.tvProfileName).setOnHapticClickListener { showEditDialog() }
        // Tap avatar → langsung buka sheet edit profil (avatar di card adalah FrameLayout yang clickable)
        view.findViewById<View>(R.id.avatarContainer).setOnHapticClickListener { showEditDialog() }

        bindAppearance(view)
    }

    private fun bindAppearance(view: View) {
        val row = view.findViewById<View>(R.id.rowDarkMode) ?: return
        val darkSwitch = view.findViewById<SwitchMaterial>(R.id.switchDarkMode) ?: return
        // Status awal = tema efektif saat ini; listener dipasang setelahnya agar tidak menyimpan ulang.
        darkSwitch.isChecked = ThemeManager.isDark(requireContext())
        darkSwitch.setOnCheckedChangeListener { _, checked ->
            val mode = if (checked) DataStore.THEME_DARK else DataStore.THEME_LIGHT
            viewModel.setThemeMode(mode)
            ThemeManager.apply(mode)
        }
        // Baris penuh jadi target sentuh: teruskan ke switch agar haptic + state konsisten.
        row.setOnHapticClickListener { darkSwitch.toggle() }
    }

    private fun bindProfile(view: View) {
        val tvName = view.findViewById<TextView>(R.id.tvProfileName)
        val tvJoined = view.findViewById<TextView>(R.id.tvProfileJoined)
        val ivProfile = view.findViewById<ImageView>(R.id.ivProfile)

        val name = viewModel.getUserName()
        if (name.isBlank()) {
            // State belum diisi: tampil sebagai placeholder muted, bukan bold hitam
            tvName.text = getString(R.string.profile_setup_name_hint)
            tvName.setTextColor(resources.getColor(R.color.text_muted_accessible, null))
            tvName.setTypeface(tvName.typeface, android.graphics.Typeface.NORMAL)
            tvName.textSize = 15f
        } else {
            tvName.text = name
            tvName.setTextColor(resources.getColor(R.color.black, null))
            tvName.setTypeface(null, android.graphics.Typeface.BOLD)
            tvName.textSize = 18f
        }

        val joined = viewModel.getJoinedDate()
        if (joined.isNotBlank()) {
            tvJoined.visibility = View.VISIBLE
            tvJoined.text = getString(R.string.profile_joined_format, joined)
        } else {
            tvJoined.visibility = View.GONE
        }

        loadAvatar(ivProfile)
    }

    private fun loadAvatar(iv: ImageView) {
        val uri = viewModel.getAvatarUri()
        if (uri != null) {
            try {
                iv.setImageURI(Uri.parse(uri))
            } catch (_: Exception) {
                iv.setImageResource(R.drawable.ic_photo_profile_round)
            }
        } else {
            iv.setImageResource(R.drawable.ic_photo_profile_round)
        }
    }

    private fun applyProfileInsets(view: View) {
        val header = view.findViewById<View>(R.id.headerContainer)
        val headerContent = view.findViewById<View>(R.id.headerContent)
        val scrollContent = view.findViewById<View>(R.id.profileContent)
        val scrollView = view.findViewById<NestedScrollView>(R.id.profileScrollView)
        val leftPill = view.findViewById<MaterialCardView>(R.id.cardProfileLeftPill)

        TopBarEffects.applyPinnedHeaderInsets(header, scrollContent)
        TopBarEffects.bindFloatingHeaderOnScroll(
            scrollView = scrollView,
            headerContent = headerContent,
            leftPill = leftPill
        )
    }

    private fun bindStats(view: View) {
        val monthKey = viewModel.getCurrentMonthKey()
        viewModel.transactions.observe(viewLifecycleOwner) { txList ->
            view.findViewById<TextView>(R.id.tvTransactionCount).text =
                getString(R.string.profile_transaction_count_format, txList.size)
            val topCategory = txList
                .filter { it.type == "expense" && it.date.startsWith(monthKey) }
                .groupBy { it.category }
                .maxByOrNull { it.value.sumOf { t -> t.amount } }
                ?.key
            view.findViewById<TextView>(R.id.tvProfileTopCategory).text =
                topCategory ?: getString(R.string.profile_top_category_empty)
        }
        if (viewModel.transactions.value == null) viewModel.loadAll()
    }

    // ── Edit profile bottom sheet ─────────────────────────

    private fun showEditDialog() {
        val ctx = context ?: return
        if (!isAdded || isDetached) return

        pendingAvatarUri = null

        val sheetView = layoutInflater.inflate(R.layout.bottom_sheet_edit_profile, null)
        val sheetContent = sheetView.findViewById<View>(R.id.editProfileSheetContent)
        val initialPaddingBottom = sheetContent.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(sheetContent) { v, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(
                v.paddingLeft, v.paddingTop, v.paddingRight,
                initialPaddingBottom + maxOf(navBars.bottom, ime.bottom)
            )
            insets
        }

        val tilName = sheetView.findViewById<TextInputLayout>(R.id.tilEditName)
        val etName = tilName.editText!!
        val ivEditAvatar = sheetView.findViewById<ImageView>(R.id.ivEditAvatar)
        val avatarPickerCard = sheetView.findViewById<View>(R.id.avatarPickerCard)

        // Pre-populate
        etName.setText(viewModel.getUserName())
        etName.setSelection(etName.text?.length ?: 0)
        loadAvatar(ivEditAvatar)

        avatarPickerCard.setOnHapticClickListener { launchImagePicker() }

        val dialog = BottomSheetDialog(ctx).apply {
            setContentView(sheetView)
            setCanceledOnTouchOutside(true)
            setOnDismissListener { editDialog = null }
        }
        editDialog = dialog

        dialog.window?.apply {
            WindowCompat.setDecorFitsSystemWindows(this, false)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
            navigationBarColor = ContextCompat.getColor(ctx, R.color.white)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isNavigationBarContrastEnforced = false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                navigationBarDividerColor = ContextCompat.getColor(ctx, R.color.white)
            }
            WindowInsetsControllerCompat(this, decorView).isAppearanceLightNavigationBars = true
        }

        sheetView.findViewById<MaterialButton>(R.id.btnEditProfileSave).setOnHapticClickListener(HapticEvent.PrimaryAction) {
            val name = etName.text?.toString()?.trim().orEmpty()
            viewModel.setUserName(name)
            pendingAvatarUri?.let {
                requireContext().contentResolver.takePersistableUriPermission(
                    it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                viewModel.setAvatarUri(it.toString())
            }
            dialog.dismiss()
            view?.let { bindProfile(it); bindStats(it) }
        }
        sheetView.findViewById<MaterialButton>(R.id.btnEditProfileCancel).setOnHapticClickListener {
            dialog.dismiss()
        }

        etName.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                sheetView.findViewById<MaterialButton>(R.id.btnEditProfileSave).performClick()
                true
            } else false
        }

        dialog.show()
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.apply {
                setBackgroundColor(Color.TRANSPARENT)
                backgroundTintList = android.content.res.ColorStateList.valueOf(Color.TRANSPARENT)
                (parent as? View)?.setBackgroundColor(Color.TRANSPARENT)
            }
        ViewCompat.requestApplyInsets(sheetContent)
    }

    private fun launchImagePicker() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val perm = Manifest.permission.READ_MEDIA_IMAGES
            if (ContextCompat.checkSelfPermission(requireContext(), perm) == PackageManager.PERMISSION_GRANTED) {
                pickImage.launch("image/*")
            } else {
                requestPermission.launch(perm)
            }
        } else {
            val perm = Manifest.permission.READ_EXTERNAL_STORAGE
            if (ContextCompat.checkSelfPermission(requireContext(), perm) == PackageManager.PERMISSION_GRANTED) {
                pickImage.launch("image/*")
            } else {
                requestPermission.launch(perm)
            }
        }
    }

    override fun onDestroyView() {
        editDialog?.dismiss()
        editDialog = null
        super.onDestroyView()
    }
}
