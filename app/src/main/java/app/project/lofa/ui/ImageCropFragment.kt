package app.project.lofa.ui

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.project.lofa.R
import app.project.lofa.databinding.FragmentImageCropBinding
import app.project.lofa.theme.DecodeCropResult
import app.project.lofa.theme.SaveWebpResult
import app.project.lofa.theme.ThemeImageProcessor

/** Layar S9 (Image Crop): crop 1:1 satu per satu untuk single/multi-select -> output 256x256 WebP. */
class ImageCropFragment : Fragment() {

    private var _binding: FragmentImageCropBinding? = null
    private val binding get() = _binding!!

    private lateinit var themeId: String
    private lateinit var uris: List<String>
    private lateinit var hashes: List<String>
    private var isReplace = false

    private var currentIndex = 0
    private var currentBitmap: Bitmap? = null
    private var isBusy = false
    private var loadFailed = false
    private var updatingSeek = false

    private val savedFiles = ArrayList<String>()
    private val savedHashes = ArrayList<String>()

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (!isBusy) finishAndDeliver()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeId = requireArguments().getString(ARG_THEME_ID).orEmpty()
        uris = requireArguments().getStringArrayList(ARG_URIS).orEmpty()
        hashes = requireArguments().getStringArrayList(ARG_HASHES).orEmpty()
        isReplace = requireArguments().getBoolean(ARG_IS_REPLACE, false)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentImageCropBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)
        binding.btnCropSave.enablePrimaryPressShift()

        setupListeners()
        if (uris.isEmpty()) {
            finishAndDeliver()
        } else {
            loadCurrentImage()
        }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { if (!isBusy) finishAndDeliver() }
        binding.btnCropCancel.setOnClickListener { if (!isBusy) advanceOrFinish() }
        binding.btnCropRetry.setOnClickListener { if (!isBusy) loadCurrentImage() }
        binding.btnRotate.setOnClickListener {
            val bmp = currentBitmap ?: return@setOnClickListener
            if (isBusy || loadFailed) return@setOnClickListener
            val rotated = ThemeImageProcessor.rotate90(bmp)
            if (rotated !== bmp) bmp.recycle()
            currentBitmap = rotated
            binding.cropView.updateBitmapAfterRotate(rotated)
        }
        binding.cropView.onZoomChanged = { frac ->
            updatingSeek = true
            binding.seekZoom.progress = (frac * SEEK_MAX).toInt()
            updatingSeek = false
        }
        binding.cropView.onLowResChanged = { isLow ->
            _binding?.layoutLowResWarn?.isVisible = isLow && !loadFailed
        }
        binding.seekZoom.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && !updatingSeek) {
                    binding.cropView.setZoomFraction(progress / SEEK_MAX.toFloat())
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        binding.btnCropSave.setOnClickListener { saveCurrentAndAdvance() }
    }

    private fun loadCurrentImage() {
        val uriStr = uris.getOrNull(currentIndex) ?: run {
            finishAndDeliver()
            return
        }
        val total = uris.size
        binding.tvCropProgress.isVisible = total > 1
        binding.tvCropProgress.text = "${currentIndex + 1} / $total"
        binding.tvMultiHint.isVisible = total > 1
        binding.tvMultiHint.text = getString(R.string.s9_multi_hint, currentIndex + 1, total)

        releaseCurrentBitmap()
        loadFailed = false
        binding.layoutLoadFailed.isVisible = false
        binding.btnCropRetry.isVisible = false
        binding.tvCropHint.isVisible = false
        binding.layoutLowResWarn.isVisible = false
        binding.layoutCropLoading.isVisible = true
        setActionEnabled(false)
        isBusy = true

        val appCtx = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                ThemeImageProcessor.decodeForCrop(appCtx, Uri.parse(uriStr))
            }
            if (_binding == null) {
                if (result is DecodeCropResult.Success) result.bitmap.recycle()
                return@launch
            }
            isBusy = false
            binding.layoutCropLoading.isVisible = false

            when (result) {
                is DecodeCropResult.Success -> {
                    currentBitmap = result.bitmap
                    binding.cropView.setSourceBitmap(
                        result.bitmap,
                        result.sourceScaleX,
                        result.sourceScaleY,
                    )
                    binding.tvCropHint.isVisible = true
                    setActionEnabled(true)
                }
                is DecodeCropResult.Error -> {
                    loadFailed = true
                    binding.layoutLoadFailed.isVisible = true
                    binding.btnCropRetry.isVisible = true
                    setActionEnabled(false)
                }
            }
        }
    }

    private fun saveCurrentAndAdvance() {
        val bmp = currentBitmap ?: return
        if (isBusy || loadFailed) return

        val cropRect = binding.cropView.getCropRectInBitmap()
        isBusy = true
        binding.layoutCropLoading.isVisible = true
        setActionEnabled(false)

        val appCtx = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                ThemeImageProcessor.saveCroppedWebP(appCtx, themeId, bmp, cropRect)
            }
            if (_binding == null) return@launch
            isBusy = false
            binding.layoutCropLoading.isVisible = false

            when (result) {
                is SaveWebpResult.Success -> {
                    savedFiles.add(result.fileName)
                    savedHashes.add(hashes[currentIndex])
                    advanceOrFinish()
                }
                is SaveWebpResult.Error -> {
                    setActionEnabled(true)
                    ThemeErrorDialog.show(requireContext(), result.reason)
                }
            }
        }
    }

    private fun advanceOrFinish() {
        if (currentIndex + 1 < uris.size) {
            currentIndex++
            loadCurrentImage()
        } else {
            finishAndDeliver()
        }
    }

    private fun finishAndDeliver() {
        releaseCurrentBitmap()
        val bundle = Bundle().apply {
            putStringArrayList(RESULT_FILES, savedFiles)
            putStringArrayList(RESULT_HASHES, savedHashes)
            putBoolean(RESULT_IS_REPLACE, isReplace)
        }
        parentFragmentManager.setFragmentResult(REQUEST_KEY, bundle)
        (activity as? AppNavigator)?.navigateBack()
    }

    private fun setActionEnabled(canSave: Boolean) {
        binding.btnCropSave.isEnabled = canSave
        binding.btnCropSave.isClickable = canSave
        binding.btnCropSave.alpha = if (canSave) 1f else 0.45f
        binding.btnRotate.isEnabled = canSave
        binding.btnRotate.alpha = if (canSave) 1f else 0.45f
        binding.seekZoom.isEnabled = canSave
    }

    private fun releaseCurrentBitmap() {
        _binding?.cropView?.clearBitmap()
        currentBitmap?.let { if (!it.isRecycled) it.recycle() }
        currentBitmap = null
    }

    override fun onDestroyView() {
        releaseCurrentBitmap()
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val REQUEST_KEY = "s9_crop_result"
        const val RESULT_FILES = "files"
        const val RESULT_HASHES = "hashes"
        const val RESULT_IS_REPLACE = "is_replace"

        private const val ARG_THEME_ID = "theme_id"
        private const val ARG_URIS = "uris"
        private const val ARG_HASHES = "hashes"
        private const val ARG_IS_REPLACE = "is_replace"
        private const val SEEK_MAX = 1000

        fun newInstance(
            themeId: String,
            uris: List<String>,
            hashes: List<String>,
            isReplace: Boolean,
        ) = ImageCropFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_THEME_ID, themeId)
                putStringArrayList(ARG_URIS, ArrayList(uris))
                putStringArrayList(ARG_HASHES, ArrayList(hashes))
                putBoolean(ARG_IS_REPLACE, isReplace)
            }
        }
    }
}
