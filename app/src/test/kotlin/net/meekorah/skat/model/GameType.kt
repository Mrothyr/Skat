package net.meekorah.skat.model

/** Official Skat game types including all Null variants (test reference only). */
enum class GameType {
    FARBSPIEL, GRAND, NULL, NULL_HAND, NULL_OUVERT, NULL_OUVERT_HAND;

    val isNull: Boolean get() = this >= NULL
}
