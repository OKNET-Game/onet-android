package lat.pam.oknet.engine

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import lat.pam.oknet.R
import lat.pam.oknet.game.Mechanic

/**
 * 10 mekanik gerak tile setelah match berhasil (PRD §4.8 & §8).
 */
enum class LevelMechanic(val compactionRule: Mechanic) {
    STATIC(Mechanic.STILL),
    DOWN(Mechanic.DOWN),
    UP(Mechanic.UP),
    RIGHT(Mechanic.RIGHT),
    LEFT(Mechanic.LEFT),
    SPLIT_HORIZONTAL(Mechanic.SPLIT_LEFT_RIGHT),
    SPLIT_VERTICAL(Mechanic.SPLIT_UP_DOWN),
    CONVERGE_HORIZONTAL(Mechanic.CONVERGE_HORIZONTAL),
    CONVERGE_VERTICAL(Mechanic.CONVERGE_VERTICAL),
    DIAGONAL_UP_RIGHT(Mechanic.DIAGONAL_UP_RIGHT)
}

/**
 * Definisi konfigurasi statis untuk setiap level 1..10.
 */
data class LevelInfo(
    val level: Int,
    val mechanic: LevelMechanic,
    @StringRes val shortNameRes: Int,
    @StringRes val descriptionRes: Int,
    @DrawableRes val iconRes: Int,
    val hammerPairs: Int,
    val durationSeconds: Int = DEFAULT_DURATION_SECONDS
) {
    val compactionRule: Mechanic get() = mechanic.compactionRule
    val durationMs: Long get() = durationSeconds * 1000L

    companion object {
        const val DEFAULT_DURATION_SECONDS = 360
    }
}

/**
 * Katalog resmi 10 level OKnet (PRD §8).
 */
object LevelCatalog {

    val levels: List<LevelInfo> = listOf(
        LevelInfo(1, LevelMechanic.STATIC, R.string.mech_1_short, R.string.mech_1_desc, R.drawable.ic_mech_static, 1),
        LevelInfo(2, LevelMechanic.DOWN, R.string.mech_2_short, R.string.mech_2_desc, R.drawable.ic_mech_down, 1),
        LevelInfo(3, LevelMechanic.UP, R.string.mech_3_short, R.string.mech_3_desc, R.drawable.ic_mech_up, 1),
        LevelInfo(4, LevelMechanic.RIGHT, R.string.mech_4_short, R.string.mech_4_desc, R.drawable.ic_mech_right, 1),
        LevelInfo(5, LevelMechanic.LEFT, R.string.mech_5_short, R.string.mech_5_desc, R.drawable.ic_mech_left, 1),
        LevelInfo(6, LevelMechanic.SPLIT_HORIZONTAL, R.string.mech_6_short, R.string.mech_6_desc, R.drawable.ic_mech_split_horizontal, 1),
        LevelInfo(7, LevelMechanic.SPLIT_VERTICAL, R.string.mech_7_short, R.string.mech_7_desc, R.drawable.ic_mech_split_vertical, 1),
        LevelInfo(8, LevelMechanic.CONVERGE_HORIZONTAL, R.string.mech_8_short, R.string.mech_8_desc, R.drawable.ic_mech_converge_horizontal, 2),
        LevelInfo(9, LevelMechanic.CONVERGE_VERTICAL, R.string.mech_9_short, R.string.mech_9_desc, R.drawable.ic_mech_converge_vertical, 2),
        LevelInfo(10, LevelMechanic.DIAGONAL_UP_RIGHT, R.string.mech_10_short, R.string.mech_10_desc, R.drawable.ic_mech_diagonal, 2)
    )

    fun getLevel(level: Int): LevelInfo = levels.firstOrNull { it.level == level } ?: levels.first()
}
