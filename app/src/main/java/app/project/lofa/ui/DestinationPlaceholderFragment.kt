package app.project.lofa.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import app.project.lofa.R
import app.project.lofa.databinding.FragmentDestinationPlaceholderBinding

/**
 * Layar tujuan sementara untuk memverifikasi seluruh tombol navigasi dari Home (S2) sebelum
 * masing-masing layar fitur (S3, S4, S7, S11, S12) diimplementasikan di issue terpisah.
 */
class DestinationPlaceholderFragment : Fragment() {

    enum class Destination {
        GAMEPLAY,
        THEME_LIST,
        LEADERBOARD,
        SETTINGS
    }

    private var _binding: FragmentDestinationPlaceholderBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDestinationPlaceholderBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        bindContent()
        binding.btnBack.setOnClickListener {
            (activity as? AppNavigator)?.navigateBack()
        }
    }

    fun refreshUserData() {
        if (_binding != null) {
            bindContent()
        }
    }

    private fun bindContent() {
        val destinationName = arguments?.getString(ARG_DESTINATION) ?: Destination.GAMEPLAY.name
        val destination = Destination.valueOf(destinationName)
        val level = arguments?.getInt(ARG_LEVEL, 1) ?: 1
        val user = (activity as? AppNavigator)?.currentUserData

        val (title, description) = when (destination) {
            Destination.GAMEPLAY -> {
                getString(R.string.dest_gameplay_title) to getString(R.string.dest_gameplay_desc, level)
            }
            Destination.THEME_LIST -> {
                getString(R.string.dest_themes_title) to getString(R.string.dest_themes_desc)
            }
            Destination.LEADERBOARD -> {
                val nickname = user?.nickname ?: getString(R.string.default_guest_nickname)
                val score = user?.cumulativeScore ?: 0
                getString(R.string.dest_leaderboard_title) to getString(
                    R.string.dest_leaderboard_live_desc,
                    nickname,
                    score
                )
            }
            Destination.SETTINGS -> {
                getString(R.string.dest_settings_title) to getString(R.string.dest_settings_desc)
            }
        }

        binding.tvDestTitle.text = title
        binding.tvDestDescription.text = description
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_DESTINATION = "arg_destination"
        private const val ARG_LEVEL = "arg_level"

        fun newInstance(destination: Destination, level: Int = 1): DestinationPlaceholderFragment {
            return DestinationPlaceholderFragment().apply {
                arguments = bundleOf(
                    ARG_DESTINATION to destination.name,
                    ARG_LEVEL to level
                )
            }
        }
    }
}
