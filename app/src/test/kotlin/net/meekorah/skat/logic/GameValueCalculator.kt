// Hand-written reference implementation of the official rules. It lives in the test sources only:
// the app computes everything from table definitions (docs/tischdefinition). Tests compare both.
package net.meekorah.skat.logic

import net.meekorah.skat.model.GameType
import net.meekorah.skat.model.Round
import net.meekorah.skat.model.Suit

/**
 * Calculates the game value for a Skat round according to official rules.
 *
 * - **Null variants:** Fixed values (23, 35, 46, 59).
 * - **Farbspiel/Grand:** Base value x multiplier.
 *   Multiplier = Spitzen + Spiel + Hand + Schneider + SchneiderAngesagt +
 *                Schwarz + SchwarzAngesagt + Ouvert.
 * - **Überreizt:** If the calculated game value < Reizwert, the soloist loses.
 *   The loss value is the smallest multiple of the base value >= Reizwert.
 */
object GameValueCalculator {

    /** Fixed values for Null game types. */
    private val NULL_VALUES = mapOf(
        GameType.NULL to 23,
        GameType.NULL_HAND to 35,
        GameType.NULL_OUVERT to 46,
        GameType.NULL_OUVERT_HAND to 59
    )

    /** Grand base value. */
    private const val GRAND_BASE = 24

    /**
     * Calculates the game value and returns an updated [Round] with
     * [Round.gameValue] and [Round.ueberreizt] set.
     */
    fun calculate(round: Round): Round {
        if (round.gameType.isNull) {
            return calculateNull(round)
        }
        return calculateSuit(round)
    }

    private fun calculateNull(round: Round): Round {
        val value = NULL_VALUES[round.gameType] ?: 23
        val ueberreizt = value < round.reizwert
        return round.copy(
            gameValue = value,
            ueberreizt = ueberreizt
        )
    }

    private fun calculateSuit(round: Round): Round {
        val baseValue = when (round.gameType) {
            GameType.GRAND -> GRAND_BASE
            GameType.FARBSPIEL -> round.suit?.baseValue ?: Suit.KARO.baseValue
            else -> return round // shouldn't reach here
        }

        // sppielen already includes "Spitzen + Spiel" (minimum 2)
        // Announcements and Ouvert are only valid with Hand; Schwarz implies Schneider.
        val hand = round.hand
        val schwarz = round.schwarz
        val schneider = round.schneider || schwarz
        val schwarzAngesagt = hand && round.schwarzAngesagt
        val schneiderAngesagt = hand && (round.schneiderAngesagt || schwarzAngesagt)
        val ouvert = hand && round.ouvert

        var multiplier = round.sppielen
        if (hand) multiplier++
        if (schneider) multiplier++
        if (schneiderAngesagt) multiplier++
        if (schwarz) multiplier++
        if (schwarzAngesagt) multiplier++
        if (ouvert) multiplier++

        val gameValue = baseValue * multiplier
        val ueberreizt = gameValue < round.reizwert

        val finalValue = if (ueberreizt) {
            // Smallest multiple of baseValue >= reizwert
            val multiples = ((round.reizwert + baseValue - 1) / baseValue)
            baseValue * multiples
        } else {
            gameValue
        }

        return round.copy(
            gameValue = finalValue,
            ueberreizt = ueberreizt
        )
    }
}
