package app.project.lofa.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import app.project.lofa.R
import app.project.lofa.databinding.FragmentBoardPreviewBinding
import app.project.lofa.game.CELL_COUNT
import app.project.lofa.theme.CustomThemeRules
import java.io.File
import kotlin.random.Random

/**
 * Layar S10 (Board Preview): menampilkan pratinjau papan 16×8 read-only menggunakan
 * foto draft dari S8 (atau warna bernomor 1..24 untuk slot yang belum diisi) + 1 pasang Tile Palu.
 */
class BoardPreviewFragment : Fragment() {

    private var _binding: FragmentBoardPreviewBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentBoardPreviewBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val themeName = arguments?.getString(ARG_THEME_NAME).orEmpty()
            .ifBlank { getString(R.string.s8_name_hint) }
        val paths = arguments?.getStringArrayList(ARG_IMAGE_PATHS).orEmpty()
        val files = paths.map { File(it) }
        val count = files.size.coerceAtMost(CustomThemeRules.MAX_IMAGES)

        binding.btnBack.setOnClickListener {
            (activity as? AppNavigator)?.navigateBack()
        }

        binding.tvPreviewTitle.text = getString(R.string.s10_title_format, themeName)
        binding.tvPreviewMeta.text = getString(
            R.string.s10_meta_measuring,
            count,
            CustomThemeRules.MAX_IMAGES,
        )
        binding.tvPreviewBadge.isVisible = count < CustomThemeRules.MAX_IMAGES

        binding.boardPreview.onTileSizeMeasured = { dp ->
            _binding?.tvPreviewMeta?.text = getString(
                R.string.s10_meta_format,
                count,
                CustomThemeRules.MAX_IMAGES,
                dp,
            )
        }
        binding.boardPreview.setCustomTileFiles(files, useNumberFallback = true)
        binding.boardPreview.setPreviewGrid(buildPreviewGrid())
    }

    /**
     * Susun 128 sel (64 pasang): 1 pasang Palu + 63 pasang tile normal.
     * Semua 24 jenis dijamin muncul minimal 2 pasang (4 tile) + 15 jenis mendapat 1 pasang tambahan.
     */
    private fun buildPreviewGrid(): IntArray {
        val cells = MutableList(CELL_COUNT) { 0 }
        var idx = 0

        // 1 pasang Tile Palu (sesuai L1–L7 & desain Figma S10)
        repeat(2) { cells[idx++] = BoardView.HAMMER_PREVIEW_KIND }

        // 24 jenis × 2 pasang (4 tile) = 96 sel
        for (kind in 0 until CustomThemeRules.MAX_IMAGES) {
            repeat(4) { cells[idx++] = kind }
        }

        // Sisa 15 pasang (30 sel) dibagi ke 15 jenis acak deterministik
        val rng = Random(PREVIEW_SEED)
        val extraKinds = (0 until CustomThemeRules.MAX_IMAGES).shuffled(rng).take((CELL_COUNT - idx) / 2)
        extraKinds.forEach { kind ->
            repeat(2) { cells[idx++] = kind }
        }

        cells.shuffle(rng)
        return cells.toIntArray()
    }

    override fun onDestroyView() {
        _binding?.boardPreview?.onTileSizeMeasured = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_THEME_NAME = "theme_name"
        private const val ARG_IMAGE_PATHS = "image_paths"
        private const val PREVIEW_SEED = 2026

        fun newInstance(themeName: String, imagePaths: List<String>) = BoardPreviewFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_THEME_NAME, themeName)
                putStringArrayList(ARG_IMAGE_PATHS, ArrayList(imagePaths))
            }
        }
    }
}
