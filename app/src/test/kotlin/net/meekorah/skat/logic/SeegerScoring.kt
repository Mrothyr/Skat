// Hand-written reference implementation of the official rules. It lives in the test sources only:
// the app computes everything from table definitions (docs/tischdefinition). Tests compare both.
package net.meekorah.skat.logic

import net.meekorah.skat.model.Round

/**
 * Seeger / Seeger-Fabian scoring system for Skat (Skatordnung).
 *
 * - Won: soloist gets +50 + gameValue.
 * - Lost (or Überreizt): soloist gets -50 - 2 x gameValue.
 * - Lost: every other player at the table (including a sitting-out dealer)
 *   is credited a bonus: 40 with three players (Seeger), 30 with four or
 *   five players (Seeger-Fabian).
 * - Won: all other players get 0.
 */
object SeegerScoring {

    const val WIN_BONUS = 50
    const val LOSS_PENALTY = 50
    const val OPPONENT_BONUS_THREE = 40
    const val OPPONENT_BONUS_FABIAN = 30

    fun opponentBonus(playerCount: Int): Int =
        if (playerCount <= 3) OPPONENT_BONUS_THREE else OPPONENT_BONUS_FABIAN

    /**
     * Returns a list of score deltas for all players in a round.
     *
     * @param round The completed round (game value already calculated).
     * @param playerCount Total number of players at the table.
     * @return List of score changes indexed by player position.
     */
    fun scoreDeltas(round: Round, playerCount: Int): List<Int> {
        val value = round.gameValue
        val lost = !round.won || round.ueberreizt
        val soloistDelta = if (lost) -LOSS_PENALTY - 2 * value else WIN_BONUS + value
        val otherDelta = if (lost) opponentBonus(playerCount) else 0

        return List(playerCount) { index ->
            if (index == round.soloistIndex) soloistDelta else otherDelta
        }
    }
}
