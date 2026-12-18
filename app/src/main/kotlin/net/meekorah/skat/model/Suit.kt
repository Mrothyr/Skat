package net.meekorah.skat.model

import androidx.annotation.StringRes
import net.meekorah.skat.R

/** Trump suits with their base multiplier for game value calculation. */
enum class Suit(val baseValue: Int, @StringRes val labelRes: Int) {
    KARO(9, R.string.suit_karo),
    HERZ(10, R.string.suit_herz),
    PIK(11, R.string.suit_pik),
    KREUZ(12, R.string.suit_kreuz)
}
