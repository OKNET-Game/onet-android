package app.project.lofa.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.project.lofa.R
import app.project.lofa.data.UserPreferencesRepository
import app.project.lofa.data.repository.ProgressRepository
import app.project.lofa.engine.LevelCatalog
import app.project.lofa.game.GameSession
import app.project.lofa.game.HintResult
import app.project.lofa.game.TapResult
import app.project.lofa.game.Tile
import app.project.lofa.theme.CustomThemeRepository
import app.project.lofa.theme.CustomThemeRules
import java.io.File

enum class Phase { PLAYING, RESOLVING, PAUSED, DIALOG, ENDED }
enum class Overlay { NONE, PAUSE, MIX, THEME, QUIT_CONFIRM, RESULT }
enum class EndReason { CLEARED, TIME_UP, NO_MOVES }

data class GameResult(
    val level: Int,
    val won: Boolean,
    val reason: EndReason,
    val score: Int,
    val totalScore: Int,
    val stars: Int,
    val remainingMs: Long,
    val pairsMatched: Int,
    val hammerPairsMatched: Int,
    val hammerPairsTotal: Int,
    val hintsUsed: Int,
    val mixUsed: Int,
    val newBest: Boolean,
    val hasNextLevel: Boolean,
)

/** Pilihan tema pada popup S4: Default + tema kustom dari CustomThemeRepository. */
data class ThemeOption(
    val id: String,
    val name: String,
    val owned: Int,
    val total: Int,
    val chars: List<Int>,
    val previewFiles: List<File> = emptyList(),
) {
    val complete: Boolean get() = owned >= total
    val isDefault: Boolean get() = id == CustomThemeRules.DEFAULT_THEME_ID
}

data class GameUiState(
    val level: Int,
    val score: Int = 0,
    val remainingMs: Long,
    val totalMs: Long,
    val frozen: Boolean = false,
    val selectedId: Int? = null,
    val hintsLeft: Int = 1,
    val mixLeft: Int = 1,
    val hammerPairsTotal: Int = 0,
    val showHammerTooltip: Boolean = false,
    val activeThemeId: String = CustomThemeRules.DEFAULT_THEME_ID,
    val activeTheme: String,
    val themeLoaded: Boolean = false,
    val themes: List<ThemeOption>,
    val soundEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val phase: Phase = Phase.PLAYING,
    val overlay: Overlay = Overlay.NONE,
    val banner: Boolean = false,
    val board: List<Tile?>,
    /** Naik setiap papan harus digambar ulang paksa (restart, selesai animasi). */
    val boardVersion: Int = 0,
    val result: GameResult? = null,
) {
    val timerFraction: Float get() = (remainingMs.toFloat() / totalMs).coerceIn(0f, 1f)
    /** PRD §4.4: sisa < 20% → merah + berdenyut. */
    val timerLow: Boolean get() = timerFraction < LOW_TIME_FRACTION

    companion object { const val LOW_TIME_FRACTION = 0.2f }
}

sealed interface GameEvent {
    data class Matched(val result: TapResult.Matched) : GameEvent
    data class Invalid(val firstId: Int, val secondId: Int) : GameEvent
    data class Hint(val firstId: Int, val secondId: Int) : GameEvent
    data class Shuffle(val newBoard: List<Tile?>) : GameEvent
    data class Toast(@StringRes val message: Int) : GameEvent
}

class GameViewModel(
    private val level: Int,
    private val repository: UserPreferencesRepository,
    private val sessionFactory: (Int) -> GameSession = { GameSession(it) },
    private val tickMs: Long = 100L,
    private val themeRepository: CustomThemeRepository? = null,
    private val progressRepository: ProgressRepository? = null,
) : ViewModel() {

    private val levelConfig = LevelCatalog.getLevel(level)
    private var session = sessionFactory(level)
    private var pausePending = false
    private var lastMatched: TapResult.Matched? = null
    private var tickJob: Job? = null
    private var shuffleBannerJob: Job? = null
    private var baseCumulativeScore: Int = 0

    private val _state = MutableStateFlow(
        initialState(
            activeThemeId = CustomThemeRules.DEFAULT_THEME_ID,
            activeTheme = CustomThemeRules.DEFAULT_THEME_NAME,
            themes = listOf(defaultThemeOption()),
        )
    )
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<GameEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<GameEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val loadedThemes = withContext(Dispatchers.IO) { loadThemesInternal() }
            val userResult = runCatching { repository.loadOrInitialize() }
            val userData = userResult.getOrNull()

            if (userData != null) {
                baseCumulativeScore = userData.cumulativeScore
                val resolved = loadedThemes.firstOrNull {
                    it.id == userData.activeThemeId && it.complete
                } ?: loadedThemes.first()
                val shouldShowHammerTip = level == 1 && !userData.hammerTooltipShown

                _state.update {
                    it.copy(
                        activeThemeId = resolved.id,
                        activeTheme = resolved.name,
                        themeLoaded = true,
                        themes = loadedThemes,
                        soundEnabled = userData.soundEnabled,
                        musicEnabled = userData.musicEnabled,
                        vibrationEnabled = userData.vibrationEnabled,
                        showHammerTooltip = shouldShowHammerTip,
                    )
                }
                if (shouldShowHammerTip) {
                    runCatching { repository.setHammerTooltipShown(true) }
                }
            } else {
                val fallback = loadedThemes.first()
                _state.update {
                    it.copy(
                        activeThemeId = fallback.id,
                        activeTheme = fallback.name,
                        themeLoaded = true,
                        themes = loadedThemes,
                    )
                }
            }
        }
        startTicker()
    }

    private fun initialState(
        activeThemeId: String,
        activeTheme: String,
        themes: List<ThemeOption>,
    ) = GameUiState(
        level = level,
        remainingMs = levelConfig.durationMs,
        totalMs = levelConfig.durationMs,
        hammerPairsTotal = session.hammerPairsTotal,
        activeThemeId = activeThemeId,
        activeTheme = activeTheme,
        themes = themes,
        board = session.board.snapshot(),
    )

    // ---- Tema -----------------------------------------------------------------------------

    /** Segarkan daftar tema kustom (dipanggil saat onStart agar perubahan dari S7/S8 ikut terbaca). */
    fun refreshThemes() {
        viewModelScope.launch {
            val loadedThemes = withContext(Dispatchers.IO) { loadThemesInternal() }
            _state.update { current ->
                val resolved = loadedThemes.firstOrNull {
                    it.id == current.activeThemeId && it.complete
                } ?: loadedThemes.first()
                current.copy(
                    themes = loadedThemes,
                    activeThemeId = if (current.themeLoaded) resolved.id else current.activeThemeId,
                    activeTheme = if (current.themeLoaded) resolved.name else current.activeTheme,
                )
            }
        }
    }

    private fun loadThemesInternal(): List<ThemeOption> {
        val defaultOption = defaultThemeOption()
        val repo = themeRepository ?: return listOf(defaultOption)
        val customOptions = runCatching { repo.loadThemes() }
            .getOrDefault(emptyList())
            .mapIndexed { index, theme ->
                val files = runCatching { repo.getImageFiles(theme) }.getOrDefault(emptyList())
                val existingFiles = files.filter { it.exists() }
                val owned = if (theme.isValid) {
                    existingFiles.size.coerceAtMost(CustomThemeRules.MAX_IMAGES)
                } else {
                    existingFiles.size.coerceAtMost(CustomThemeRules.MAX_IMAGES - 1)
                }
                ThemeOption(
                    id = theme.id,
                    name = theme.name,
                    owned = owned,
                    total = CustomThemeRules.MAX_IMAGES,
                    chars = FALLBACK_SWATCHES[index % FALLBACK_SWATCHES.size],
                    previewFiles = existingFiles.take(4),
                )
            }
        return listOf(defaultOption) + customOptions
    }

    private fun defaultThemeOption() = ThemeOption(
        id = CustomThemeRules.DEFAULT_THEME_ID,
        name = CustomThemeRules.DEFAULT_THEME_NAME,
        owned = CustomThemeRules.MAX_IMAGES,
        total = CustomThemeRules.MAX_IMAGES,
        chars = listOf(0, 1, 2, 3),
    )

    // ---- Timer ----------------------------------------------------------------------------

    /** Waktu hanya berkurang saat PLAYING; beku saat match/acak/dialog/jeda (PRD §4.4). */
    private fun startTicker() {
        tickJob?.cancel()
        tickJob = viewModelScope.launch {
            while (true) {
                delay(tickMs)
                val s = _state.value
                if (s.phase != Phase.PLAYING) continue
                val left = (s.remainingMs - tickMs).coerceAtLeast(0L)
                _state.update { it.copy(remainingMs = left) }
                if (left == 0L) {
                    finish(EndReason.TIME_UP)
                    break
                }
            }
        }
    }

    // ---- Input ----------------------------------------------------------------------------

    fun onTap(index: Int) {
        if (_state.value.phase != Phase.PLAYING) return // match sedang berjalan harus selesai dulu
        when (val r = session.tap(index)) {
            TapResult.Ignored -> Unit
            is TapResult.Selected -> _state.update { it.copy(selectedId = r.tileId) }
            is TapResult.Deselected -> _state.update { it.copy(selectedId = null) }
            is TapResult.Invalid -> {
                _state.update { it.copy(selectedId = null) }
                _events.tryEmit(GameEvent.Invalid(r.firstId, r.secondId))
            }
            is TapResult.Matched -> {
                lastMatched = r
                _state.update {
                    it.copy(
                        phase = Phase.RESOLVING,
                        frozen = true,
                        score = session.score,
                        showHammerTooltip = if (r.isHammer) false else it.showHammerTooltip,
                        selectedId = null,
                    )
                }
                _events.tryEmit(GameEvent.Matched(r))
            }
        }
    }

    /** Dipanggil View setelah animasi match (jalur → hapus → geser) selesai. */
    fun onMatchAnimationDone() {
        val r = lastMatched ?: return
        lastMatched = null
        _state.update { it.copy(board = r.boardAfter, boardVersion = it.boardVersion + 1) }
        when {
            r.cleared -> finish(EndReason.CLEARED)
            r.needsShuffle -> autoShuffle()
            else -> enterPlaying()
        }
    }

    fun onHint() {
        if (_state.value.phase != Phase.PLAYING) return
        when (val h = session.hint()) {
            HintResult.NoneLeft -> _events.tryEmit(GameEvent.Toast(R.string.game_toast_no_hints))
            HintResult.NeedsShuffle -> {
                _state.update { it.copy(phase = Phase.RESOLVING, frozen = true) }
                autoShuffle()
            }
            is HintResult.Show -> {
                _state.update { it.copy(hintsLeft = session.hintsLeft) }
                _events.tryEmit(GameEvent.Hint(h.firstId, h.secondId))
            }
        }
    }

    fun onMixClicked() {
        if (_state.value.phase != Phase.PLAYING) return
        if (session.mixLeft <= 0) {
            _events.tryEmit(GameEvent.Toast(R.string.game_toast_no_mix))
            return
        }
        _state.update { it.copy(phase = Phase.DIALOG, overlay = Overlay.MIX, frozen = true) }
    }

    fun onMixConfirm() {
        if (_state.value.overlay != Overlay.MIX) return
        val ok = session.mix()
        _state.update { it.copy(overlay = Overlay.NONE, mixLeft = session.mixLeft, selectedId = session.selectedId) }
        if (ok == true) {
            _state.update { it.copy(phase = Phase.RESOLVING, frozen = true) }
            _events.tryEmit(GameEvent.Shuffle(session.board.snapshot()))
        } else finish(EndReason.NO_MOVES)
    }

    fun onMixCancel() {
        if (_state.value.overlay == Overlay.MIX) closeDialog()
    }

    fun onThemeClicked() {
        if (_state.value.phase != Phase.PLAYING) return
        _state.update { it.copy(phase = Phase.DIALOG, overlay = Overlay.THEME, frozen = true) }
        refreshThemes()
    }

    fun onThemeConfirm(themeId: String) {
        if (_state.value.overlay != Overlay.THEME) return
        val option = _state.value.themes.firstOrNull { it.id == themeId }
        if (option != null && option.complete) {
            _state.update {
                it.copy(
                    activeThemeId = option.id,
                    activeTheme = option.name,
                )
            }
            viewModelScope.launch {
                runCatching { repository.setActiveTheme(option.id, option.name) }
            }
        }
        closeDialog()
    }

    fun onThemeCancel() {
        if (_state.value.overlay == Overlay.THEME) closeDialog()
    }

    fun onDismissHammerTooltip() {
        if (_state.value.showHammerTooltip) {
            _state.update { it.copy(showHammerTooltip = false) }
        }
    }

    fun onPauseClicked() {
        val s = _state.value
        when (s.phase) {
            Phase.PLAYING -> _state.update {
                it.copy(
                    phase = Phase.PAUSED,
                    overlay = Overlay.PAUSE,
                    frozen = true,
                    showHammerTooltip = false,
                )
            }
            Phase.RESOLVING -> pausePending = true // jeda setelah match/acak selesai
            else -> Unit
        }
    }

    fun onResume() {
        if (_state.value.phase == Phase.PAUSED) {
            _state.update { it.copy(phase = Phase.PLAYING, overlay = Overlay.NONE, frozen = false) }
        }
    }

    fun onToggleSound() {
        val next = !_state.value.soundEnabled
        _state.update { it.copy(soundEnabled = next) }
        viewModelScope.launch { runCatching { repository.setSoundEnabled(next) } }
    }

    fun onToggleMusic() {
        val next = !_state.value.musicEnabled
        _state.update { it.copy(musicEnabled = next) }
        viewModelScope.launch { runCatching { repository.setMusicEnabled(next) } }
    }

    fun onToggleVibration() {
        val next = !_state.value.vibrationEnabled
        _state.update { it.copy(vibrationEnabled = next) }
        viewModelScope.launch { runCatching { repository.setVibrationEnabled(next) } }
    }

    fun onQuitClicked() {
        if (_state.value.overlay == Overlay.PAUSE) {
            _state.update { it.copy(overlay = Overlay.QUIT_CONFIRM) }
        }
    }

    fun onQuitCancel() {
        if (_state.value.overlay == Overlay.QUIT_CONFIRM) {
            _state.update { it.copy(overlay = Overlay.PAUSE) }
        }
    }

    fun restart() {
        shuffleBannerJob?.cancel()
        lastMatched = null
        pausePending = false
        session = sessionFactory(level)
        _state.update {
            initialState(
                activeThemeId = it.activeThemeId,
                activeTheme = it.activeTheme,
                themes = it.themes,
            ).copy(
                themeLoaded = it.themeLoaded,
                soundEnabled = it.soundEnabled,
                musicEnabled = it.musicEnabled,
                vibrationEnabled = it.vibrationEnabled,
                boardVersion = it.boardVersion + 1,
            )
        }
        startTicker()
    }

    // ---- Internal -------------------------------------------------------------------------

    /** Dipanggil saat layar kembali tampil: animasi yang terhenti di background tidak boleh mengunci game. */
    fun recoverIfStuck() {
        if (_state.value.phase != Phase.RESOLVING) return
        if (lastMatched != null) onMatchAnimationDone() else onShuffleAnimationDone()
    }

    private fun closeDialog() {
        _state.update { it.copy(phase = Phase.PLAYING, overlay = Overlay.NONE, frozen = false) }
    }

    private fun enterPlaying() {
        _state.update { it.copy(phase = Phase.PLAYING, frozen = false, banner = false) }
        if (pausePending) {
            pausePending = false
            onPauseClicked()
        }
    }

    /** Auto-shuffle (PRD §4.6): banner + animasi, tidak memakai waktu maupun jatah Mix. */
    private fun autoShuffle() {
        if (!session.shuffle()) {
            finish(EndReason.NO_MOVES)
            return
        }
        _state.update { it.copy(phase = Phase.RESOLVING, frozen = true, banner = true, selectedId = null) }
        _events.tryEmit(GameEvent.Shuffle(session.board.snapshot()))
    }

    /** Dipanggil View setelah animasi acak selesai. */
    fun onShuffleAnimationDone() {
        _state.update { it.copy(board = session.board.snapshot(), boardVersion = it.boardVersion + 1) }
        shuffleBannerJob?.cancel()
        shuffleBannerJob = viewModelScope.launch {
            if (_state.value.banner) delay(BANNER_HOLD_MS)
            if (_state.value.phase == Phase.RESOLVING) enterPlaying()
        }
    }

    private fun finish(reason: EndReason) {
        tickJob?.cancel()
        val won = reason == EndReason.CLEARED
        val current = _state.value
        val left = current.timerFraction
        val stars = if (!won) 0 else when {
            left >= 0.5f -> 3
            left >= 0.25f -> 2
            else -> 1
        }
        val score = session.score
        val projectedTotal = baseCumulativeScore + if (won) score else 0
        _state.update {
            it.copy(
                phase = Phase.ENDED,
                frozen = true,
                overlay = Overlay.RESULT,
                banner = false,
                showHammerTooltip = false,
                score = score,
                hammerPairsTotal = session.hammerPairsTotal,
                result = GameResult(
                    level = level,
                    won = won,
                    reason = reason,
                    score = score,
                    totalScore = projectedTotal,
                    stars = stars,
                    remainingMs = current.remainingMs,
                    pairsMatched = session.pairsMatched,
                    hammerPairsMatched = session.hammerPairsMatched,
                    hammerPairsTotal = session.hammerPairsTotal,
                    hintsUsed = session.hintsUsed,
                    mixUsed = session.mixUsed,
                    newBest = false,
                    hasNextLevel = level < MAX_LEVEL,
                ),
            )
        }
        if (won) viewModelScope.launch {
            val timeRemainingSec = (current.remainingMs / 1000L).toInt().coerceIn(0, 360)
            val hammerMatched = session.hammerPairsMatched
            val (best, refreshedTotal) = withContext(NonCancellable) {
                val isBest = runCatching {
                    progressRepository?.submitOrQueueLevelResult(
                        level = level,
                        score = score,
                        stars = stars,
                        hammerMatched = hammerMatched,
                        timeRemainingSec = timeRemainingSec,
                    ) ?: repository.recordLevelResult(
                        level = level,
                        scoreGained = score,
                        stars = stars,
                        hammerMatched = hammerMatched,
                        timeRemainingSec = timeRemainingSec,
                    )
                }.getOrDefault(false)
                val total = runCatching { repository.loadOrInitialize().cumulativeScore }.getOrDefault(projectedTotal)
                isBest to total
            }
            baseCumulativeScore = refreshedTotal
            _state.update { s -> s.copy(result = s.result?.copy(newBest = best, totalScore = refreshedTotal)) }
        }
    }

    companion object {
        const val LEVEL_TIME_MS = 360_000L
        const val BANNER_HOLD_MS = 1_000L
        val MAX_LEVEL = LevelCatalog.levels.size
        val DEFAULT_THEME: String = CustomThemeRules.DEFAULT_THEME_NAME

        private val FALLBACK_SWATCHES = listOf(
            listOf(4, 5, 8, 12),
            listOf(13, 14, 17, 19),
            listOf(20, 22, 9, 7),
            listOf(1, 3, 10, 15),
        )

        fun factory(application: Application, level: Int): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val appCtx = application.applicationContext
                    val prefsRepo = UserPreferencesRepository(appCtx)
                    return GameViewModel(
                        level = level,
                        repository = prefsRepo,
                        themeRepository = CustomThemeRepository(appCtx),
                        progressRepository = ProgressRepository(prefsRepo),
                    ) as T
                }
            }
    }
}
