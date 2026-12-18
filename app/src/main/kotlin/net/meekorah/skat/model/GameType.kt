package net.meekorah.skat.model

import androidx.annotation.StringRes
import net.meekorah.skat.R

/** Official Skat game types including all Null variants. */
enum class GameType(@StringRes val labelRes: Int) {
    FARBSPIEL(R.string.game_suit),
    GRAND(R.string.game_grand),
    NULL(R.string.null_plain),
    NULL_HAND(R.string.null_hand),
    NULL_OUVERT(R.string.null_ouvert),
    NULL_OUVERT_HAND(R.string.null_ouvert_hand);

    val isNull: Boolean get() = this >= NULL
}
