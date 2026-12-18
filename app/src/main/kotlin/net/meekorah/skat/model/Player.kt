package net.meekorah.skat.model

/** A player at the Skat table. */
data class Player(
    val name: String,
    val scores: List<Int> = emptyList()
) {
    val total: Int get() = scores.sum()
}
