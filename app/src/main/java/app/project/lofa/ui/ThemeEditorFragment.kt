package app.project.lofa.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.project.lofa.R
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.databinding.FragmentThemeEditorBinding
import app.project.lofa.theme.CustomThemeImage
import app.project.lofa.theme.CustomThemeRepository
import app.project.lofa.theme.CustomThemeRules
import app.project.lofa.theme.ThemeImageError
import app.project.lofa.theme.ThemeImageProcessor
import app.project.lofa.theme.ThemeManager
import app.project.lofa.theme.ThemeNameValidation

/** Layar S8 (Theme Editor): input nama real-time, grid 8 kolom (24 tile), tap Replace/Delete, hold & drag reorder. */
class ThemeEditorFragment : Fragment() {

    private var _binding: FragmentThemeEditorBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ThemeEditorViewModel by viewModels()
    private lateinit var themeRepo: CustomThemeRepository
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var adapter: ThemeEditorAdapter
    private lateinit var touchHelper: ItemTouchHelper

    private var pendingDeleteIndex: Int = -1
    private val hideToast = Runnable { _binding?.tvS8Toast?.isVisible = false }

    private val pickSingleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            persistReadPermission(uri)
            handlePickedUris(listOf(uri.toString()), isReplace = true)
        } else {
            viewModel.pendingReplaceIndex = -1
        }
    }

    private val pickMultipleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { persistReadPermission(it) }
            handlePickedUris(uris.map { it.toString() }, isReplace = false)
        }
    }

    private fun persistReadPermission(uri: Uri) {
        runCatching {
            requireContext().contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            val b = _binding ?: return
            when {
                b.overlayDeleteConfirm.isVisible -> {
                    b.overlayDeleteConfirm.isVisible = false
                    pendingDeleteIndex = -1
                }
                b.overlayDiscardConfirm.isVisible -> b.overlayDiscardConfirm.isVisible = false
                else -> attemptExit()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeRepo = CustomThemeRepository(requireContext().applicationContext)
        prefsRepo = UserPreferencesRepository(requireContext().applicationContext)
        viewModel.initIfNeeded(themeRepo, arguments?.getString(ARG_THEME_ID))

        parentFragmentManager.setFragmentResultListener(
            ImageCropFragment.REQUEST_KEY,
            this,
        ) { _, bundle ->
            val files = bundle.getStringArrayList(ImageCropFragment.RESULT_FILES).orEmpty()
            val hashes = bundle.getStringArrayList(ImageCropFragment.RESULT_HASHES).orEmpty()
            val isReplace = bundle.getBoolean(ImageCropFragment.RESULT_IS_REPLACE, false)
            if (files.isNotEmpty() && files.size == hashes.size) {
                val added = files.zip(hashes) { f, h -> CustomThemeImage(f, h) }
                if (isReplace && viewModel.pendingReplaceIndex in viewModel.draftImages.indices) {
                    viewModel.draftImages[viewModel.pendingReplaceIndex] = added.first()
                } else {
                    val room = (CustomThemeRules.MAX_IMAGES - viewModel.draftImages.size).coerceAtLeast(0)
                    viewModel.draftImages.addAll(added.take(room))
                }
            }
            viewModel.pendingReplaceIndex = -1
            if (_binding != null) renderState()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentThemeEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)

        setupRecycler()
        setupListeners()

        binding.etThemeName.setText(viewModel.draftName)
        binding.etThemeName.setSelection(viewModel.draftName.length)
        renderState()
    }

    private fun setupRecycler() {
        adapter = ThemeEditorAdapter(
            fileProvider = { fileName -> themeRepo.imageFile(viewModel.themeId, fileName) },
            onImageTap = { pos, anchor -> showImageMenu(anchor, pos) },
            onAddTap = { launchAddPicker() },
        )
        binding.rvImages.layoutManager = GridLayoutManager(requireContext(), GRID_COLUMNS)
        binding.rvImages.adapter = adapter
        binding.rvImages.itemAnimator = null

        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            0,
        ) {
            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
            ): Int {
                return if (viewHolder is ThemeEditorAdapter.ImageVH) {
                    makeMovementFlags(
                        ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
                        0,
                    )
                } else 0
            }

            override fun isLongPressDragEnabled(): Boolean = true

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    viewHolder.itemView.animate().scaleX(1.06f).scaleY(1.06f).alpha(0.9f).setDuration(120).start()
                }
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder,
            ): Boolean {
                if (target !is ThemeEditorAdapter.ImageVH) return false
                val from = viewHolder.adapterPosition
                val to = target.adapterPosition
                if (from !in viewModel.draftImages.indices || to !in viewModel.draftImages.indices) return false
                viewModel.swapImages(from, to)
                adapter.moveItem(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                viewHolder.itemView.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(120).start()
                recyclerView.post {
                    if (_binding != null) adapter.submitList(viewModel.draftImages)
                }
            }
        }
        touchHelper = ItemTouchHelper(callback)
        touchHelper.attachToRecyclerView(binding.rvImages)
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { attemptExit() }
        binding.etThemeName.doAfterTextChanged {
            viewModel.draftName = it?.toString().orEmpty()
            updateNameValidationUi()
        }
        binding.btnPreviewBoard.setOnClickListener {
            val paths = viewModel.draftImages.map {
                themeRepo.imageFile(viewModel.themeId, it.fileName).absolutePath
            }
            (activity as? AppNavigator)?.openBoardPreview(
                viewModel.draftName.ifBlank { getString(R.string.s8_name_hint) },
                paths,
            )
        }
        binding.btnSave.setOnClickListener { saveTheme() }

        binding.btnDeleteCancel.setOnClickListener {
            binding.overlayDeleteConfirm.isVisible = false
            pendingDeleteIndex = -1
        }
        binding.overlayDeleteConfirm.setOnClickListener {
            binding.overlayDeleteConfirm.isVisible = false
            pendingDeleteIndex = -1
        }
        binding.btnDeleteConfirm.setOnClickListener {
            if (pendingDeleteIndex in viewModel.draftImages.indices) {
                viewModel.draftImages.removeAt(pendingDeleteIndex)
            }
            pendingDeleteIndex = -1
            binding.overlayDeleteConfirm.isVisible = false
            renderState()
        }

        binding.btnDiscardCancel.setOnClickListener { binding.overlayDiscardConfirm.isVisible = false }
        binding.overlayDiscardConfirm.setOnClickListener { binding.overlayDiscardConfirm.isVisible = false }
        binding.btnDiscardConfirm.setOnClickListener { discardAndExit() }
    }

    private fun renderState() {
        adapter.submitList(viewModel.draftImages)
        binding.tvEmptyHint.isVisible = viewModel.draftImages.isEmpty()

        val count = viewModel.draftImages.size
        val complete = count == CustomThemeRules.MAX_IMAGES
        binding.tvImageCount.text = getString(R.string.s8_count_value, count, CustomThemeRules.MAX_IMAGES)
        binding.tvStatusBadge.setText(if (complete) R.string.s7_badge_complete else R.string.s7_badge_incomplete)
        binding.tvStatusBadge.setBackgroundResource(
            if (complete) R.drawable.bg_badge_active else R.drawable.bg_badge_invalid
        )
        binding.tvStatusBadge.setTextColor(
            ContextCompat.getColor(requireContext(), if (complete) R.color.ok_success else R.color.ok_danger)
        )
        binding.tvStatusDesc.text = if (complete) {
            getString(R.string.s8_ready_hint)
        } else {
            getString(R.string.s8_need_more_hint, CustomThemeRules.MAX_IMAGES - count)
        }

        updateNameValidationUi()
    }

    private fun updateNameValidationUi(): ThemeNameValidation {
        val raw = viewModel.draftName
        binding.tvNameCounter.text = "${raw.length}/${CustomThemeRules.MAX_NAME_LENGTH}"
        val validation = CustomThemeRules.validateName(
            raw = raw,
            existingThemes = viewModel.existingThemes,
            editingThemeId = if (viewModel.isNewTheme) null else viewModel.themeId,
        )
        val valid = validation is ThemeNameValidation.Valid
        binding.nameInputContainer.setBackgroundResource(
            if (valid || (raw.isEmpty() && viewModel.isNewTheme && !viewModel.hasUnsavedChanges())) {
                R.drawable.bg_s13_input_normal
            } else {
                R.drawable.bg_s13_input_error
            }
        )
        when (validation) {
            is ThemeNameValidation.Valid -> binding.tvNameError.isVisible = false
            ThemeNameValidation.Empty -> {
                binding.tvNameError.isVisible = true
                binding.tvNameError.setText(R.string.s8_name_error_empty)
            }
            ThemeNameValidation.TooLong -> {
                binding.tvNameError.isVisible = true
                binding.tvNameError.text = getString(R.string.s8_name_error_too_long, CustomThemeRules.MAX_NAME_LENGTH)
            }
            ThemeNameValidation.Duplicate -> {
                binding.tvNameError.isVisible = true
                binding.tvNameError.setText(R.string.s8_name_error_duplicate)
            }
        }
        binding.btnSave.isEnabled = valid
        binding.btnSave.alpha = if (valid) 1f else 0.55f
        return validation
    }

    private fun showImageMenu(anchor: View, position: Int) {
        PopupMenu(requireContext(), anchor).apply {
            menu.add(0, MENU_REPLACE, 0, getString(R.string.s8_menu_replace))
            menu.add(0, MENU_DELETE, 1, getString(R.string.s8_menu_delete))
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_REPLACE -> {
                        viewModel.pendingReplaceIndex = position
                        pickSingleLauncher.launch(IMAGE_MIME_TYPES)
                        true
                    }
                    MENU_DELETE -> {
                        pendingDeleteIndex = position
                        binding.overlayDeleteConfirm.isVisible = true
                        true
                    }
                    else -> false
                }
            }
            show()
        }
    }

    private fun launchAddPicker() {
        val remaining = CustomThemeRules.MAX_IMAGES - viewModel.draftImages.size
        if (remaining <= 0) {
            showToast(getString(R.string.s8_toast_limit_reached))
            return
        }
        viewModel.pendingReplaceIndex = -1
        if (remaining == 1) {
            pickSingleLauncher.launch(IMAGE_MIME_TYPES)
        } else {
            pickMultipleLauncher.launch(IMAGE_MIME_TYPES)
        }
    }

    private fun handlePickedUris(uriStrings: List<String>, isReplace: Boolean) {
        val remaining = if (isReplace) 1 else (CustomThemeRules.MAX_IMAGES - viewModel.draftImages.size)
        if (remaining <= 0) return

        val trimmed = if (uriStrings.size > remaining) {
            showToast(getString(R.string.s8_toast_limit_reached))
            uriStrings.take(remaining)
        } else {
            uriStrings
        }

        val existingHashes = viewModel.draftImages
            .filterIndexed { idx, _ -> !isReplace || idx != viewModel.pendingReplaceIndex }
            .map { it.hash }
            .toMutableSet()

        binding.layoutProcessing.isVisible = true
        val appCtx = requireContext().applicationContext

        viewLifecycleOwner.lifecycleScope.launch {
            val acceptedUris = mutableListOf<String>()
            val acceptedHashes = mutableListOf<String>()
            var duplicateCount = 0
            var corruptCount = 0

            withContext(Dispatchers.IO) {
                trimmed.forEach { uriStr ->
                    val hash = ThemeImageProcessor.computeSha256(appCtx, Uri.parse(uriStr))
                    when {
                        hash == null -> corruptCount++
                        hash in existingHashes -> duplicateCount++
                        else -> {
                            existingHashes.add(hash)
                            acceptedUris.add(uriStr)
                            acceptedHashes.add(hash)
                        }
                    }
                }
            }

            if (_binding == null) return@launch
            binding.layoutProcessing.isVisible = false

            if (corruptCount > 0 && acceptedUris.isEmpty()) {
                ThemeErrorDialog.show(requireContext(), ThemeImageError.CORRUPT_IMAGE)
                viewModel.pendingReplaceIndex = -1
                return@launch
            }
            if (duplicateCount > 0) {
                showToast(
                    if (duplicateCount == 1 && acceptedUris.isEmpty()) {
                        getString(R.string.s8_toast_duplicate_image)
                    } else {
                        getString(R.string.s8_toast_duplicates_skipped, duplicateCount)
                    }
                )
            }
            if (acceptedUris.isEmpty()) {
                viewModel.pendingReplaceIndex = -1
                return@launch
            }

            (activity as? AppNavigator)?.openImageCrop(
                themeId = viewModel.themeId,
                uris = acceptedUris,
                hashes = acceptedHashes,
                isReplace = isReplace,
            )
        }
    }

    private fun saveTheme() {
        val validation = updateNameValidationUi()
        if (validation !is ThemeNameValidation.Valid) return

        val themeToSave = viewModel.buildThemeToSave()
        themeRepo.upsertTheme(themeToSave)
        viewModel.saved = true

        val nav = activity as? AppNavigator
        val activeId = nav?.currentUserData?.activeThemeId
        viewLifecycleOwner.lifecycleScope.launch {
            if (activeId == themeToSave.id) {
                val (targetId, targetName) = if (themeToSave.isValid) {
                    themeToSave.id to themeToSave.name
                } else {
                    CustomThemeRules.DEFAULT_THEME_ID to CustomThemeRules.DEFAULT_THEME_NAME
                }
                val updated = prefsRepo.setActiveTheme(targetId, targetName)
                val activeTheme = ThemeManager.loadActiveTheme(requireContext(), targetId, targetName)
                nav?.onUserDataUpdated(updated, activeTheme)
            }
            if (isAdded) {
                nav?.navigateBack()
            }
        }
    }

    private fun attemptExit() {
        if (viewModel.hasUnsavedChanges()) {
            binding.overlayDiscardConfirm.isVisible = true
        } else {
            discardAndExit()
        }
    }

    private fun discardAndExit() {
        if (!viewModel.saved) {
            themeRepo.cleanupUnreferencedFiles(viewModel.themeId, viewModel.originalFileNames)
        }
        (activity as? AppNavigator)?.navigateBack()
    }

    private fun showToast(msg: String) {
        val b = _binding ?: return
        b.tvS8Toast.text = msg
        b.tvS8Toast.isVisible = true
        b.root.removeCallbacks(hideToast)
        b.root.postDelayed(hideToast, TOAST_MS)
    }

    override fun onDestroyView() {
        _binding?.root?.removeCallbacks(hideToast)
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_THEME_ID = "theme_id"
        private const val GRID_COLUMNS = 8
        private const val MENU_REPLACE = 1
        private const val MENU_DELETE = 2
        private const val TOAST_MS = 2600L
        private val IMAGE_MIME_TYPES = arrayOf("image/*")

        fun newInstance(themeId: String? = null) = ThemeEditorFragment().apply {
            arguments = Bundle().apply {
                if (themeId != null) putString(ARG_THEME_ID, themeId)
            }
        }
    }
}
