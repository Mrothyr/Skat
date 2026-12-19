package net.meekorah.skat.model

/** Trump suits with their base multiplier for game value calculation (test reference only). */
enum class Suit(val baseValue: Int) {
    KARO(9), HERZ(10), PIK(11), KREUZ(12)
}
