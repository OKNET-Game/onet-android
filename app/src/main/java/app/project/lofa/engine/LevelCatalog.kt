package app.project.lofa.engine

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.project.lofa.R
import app.project.lofa.game.Mechanic

/**
 * 10 mekanik gerak tile setelah match berhasil (PRD §4.8 & §8).
 */
enum class LevelMechanic(val compactionRule: app.project.lofa.game.Mechanic) {
    STATIC(_root_ide_package_.app.project.lofa.game.Mechanic.STILL),
    DOWN(_root_ide_package_.app.project.lofa.game.Mechanic.DOWN),
    UP(_root_ide_package_.app.project.lofa.game.Mechanic.UP),
    RIGHT(_root_ide_package_.app.project.lofa.game.Mechanic.RIGHT),
    LEFT(_root_ide_package_.app.project.lofa.game.Mechanic.LEFT),
    SPLIT_HORIZONTAL(_root_ide_package_.app.project.lofa.game.Mechanic.SPLIT_LEFT_RIGHT),
    SPLIT_VERTICAL(_root_ide_package_.app.project.lofa.game.Mechanic.SPLIT_UP_DOWN),
    CONVERGE_HORIZONTAL(_root_ide_package_.app.project.lofa.game.Mechanic.CONVERGE_HORIZONTAL),
    CONVERGE_VERTICAL(_root_ide_package_.app.project.lofa.game.Mechanic.CONVERGE_VERTICAL),
    DIAGONAL_UP_RIGHT(_root_ide_package_.app.project.lofa.game.Mechanic.DIAGONAL_UP_RIGHT)
}

/**
 * Definisi konfigurasi statis untuk setiap level 1..10.
 */
data class LevelInfo(
    val level: Int,
    val mechanic: app.project.lofa.engine.LevelMechanic,
    @StringRes val shortNameRes: Int,
    @StringRes val descriptionRes: Int,
    @DrawableRes val iconRes: Int,
    val hammerPairs: Int,
    val durationSeconds: Int = DEFAULT_DURATION_SECONDS
) {
    val compactionRule: app.project.lofa.game.Mechanic get() = mechanic.compactionRule
    val durationMs: Long get() = durationSeconds * 1000L

    companion object {
        const val DEFAULT_DURATION_SECONDS = 360
    }
}

/**
 * Katalog resmi 10 level OKnet (PRD §8).
 */
object LevelCatalog {

    val levels: List<app.project.lofa.engine.LevelInfo> = listOf(
        _root_ide_package_.app.project.lofa.engine.LevelInfo(
            1,
            _root_ide_package_.app.project.lofa.engine.LevelMechanic.STATIC,
            R.string.mech_1_short,
            R.string.mech_1_desc,
            R.drawable.ic_mech_static,
            1
        ),
        _root_ide_package_.app.project.lofa.engine.LevelInfo(
            2,
            _root_ide_package_.app.project.lofa.engine.LevelMechanic.DOWN,
            R.string.mech_2_short,
            R.string.mech_2_desc,
            R.drawable.ic_mech_down,
            1
        ),
        _root_ide_package_.app.project.lofa.engine.LevelInfo(
            3,
            _root_ide_package_.app.project.lofa.engine.LevelMechanic.UP,
            R.string.mech_3_short,
            R.string.mech_3_desc,
            R.drawable.ic_mech_up,
            1
        ),
        _root_ide_package_.app.project.lofa.engine.LevelInfo(
            4,
            _root_ide_package_.app.project.lofa.engine.LevelMechanic.RIGHT,
            R.string.mech_4_short,
            R.string.mech_4_desc,
            R.drawable.ic_mech_right,
            1
        ),
        _root_ide_package_.app.project.lofa.engine.LevelInfo(
            5,
            _root_ide_package_.app.project.lofa.engine.LevelMechanic.LEFT,
            R.string.mech_5_short,
            R.string.mech_5_desc,
            R.drawable.ic_mech_left,
            1
        ),
        _root_ide_package_.app.project.lofa.engine.LevelInfo(
            6,
            _root_ide_package_.app.project.lofa.engine.LevelMechanic.SPLIT_HORIZONTAL,
            R.string.mech_6_short,
            R.string.mech_6_desc,
            R.drawable.ic_mech_split_horizontal,
            1
        ),
        _root_ide_package_.app.project.lofa.engine.LevelInfo(
            7,
            _root_ide_package_.app.project.lofa.engine.LevelMechanic.SPLIT_VERTICAL,
            R.string.mech_7_short,
            R.string.mech_7_desc,
            R.drawable.ic_mech_split_vertical,
            1
        ),
        _root_ide_package_.app.project.lofa.engine.LevelInfo(
            8,
            _root_ide_package_.app.project.lofa.engine.LevelMechanic.CONVERGE_HORIZONTAL,
            R.string.mech_8_short,
            R.string.mech_8_desc,
            R.drawable.ic_mech_converge_horizontal,
            2
        ),
        _root_ide_package_.app.project.lofa.engine.LevelInfo(
            9,
            _root_ide_package_.app.project.lofa.engine.LevelMechanic.CONVERGE_VERTICAL,
            R.string.mech_9_short,
            R.string.mech_9_desc,
            R.drawable.ic_mech_converge_vertical,
            2
        ),
        _root_ide_package_.app.project.lofa.engine.LevelInfo(
            10,
            _root_ide_package_.app.project.lofa.engine.LevelMechanic.DIAGONAL_UP_RIGHT,
            R.string.mech_10_short,
            R.string.mech_10_desc,
            R.drawable.ic_mech_diagonal,
            2
        )
    )

    fun getLevel(level: Int): app.project.lofa.engine.LevelInfo = levels.firstOrNull { it.level == level } ?: levels.first()
}
