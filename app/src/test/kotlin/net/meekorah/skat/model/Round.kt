// Hand-written reference implementation of the official rules. It lives in the test sources only:
// the app computes everything from table definitions (docs/tischdefinition). Tests compare both.
package net.meekorah.skat.model

/**
 * A single round of Skat.
 *
 * @property number 1-based round number.
 * @property soloistIndex Index into the player list of who played solo.
 * @property gameType The type of game played.
 * @property suit Trump suit (only for [GameType.FARBSPIEL]).
 * @property sppielen "Spitzen + Spiel" multiplier (minimum 2 for Farbspiel/Grand).
 * @property hand Whether the soloist played Hand (without picking up the Skat).
 * @property schneider Whether Schneider was achieved.
 * @property schneiderAngesagt Whether Schneider was announced.
 * @property schwarz Whether Schwarz was achieved.
 * @property schwarzAngesagt Whether Schwarz was announced.
 * @property ouvert Whether the soloist played open.
 * @property won Whether the soloist won.
 * @property reizwert The bid value.
 * @property gameValue Calculated game value (set by [net.meekorah.skat.logic.GameValueCalculator]).
 * @property ueberreizt Whether the soloist overbid (gameValue < reizwert).
 */
data class Round(
    val number: Int,
    val soloistIndex: Int,
    val gameType: GameType,
    val suit: Suit? = null,
    val sppielen: Int = 2,
    val hand: Boolean = false,
    val schneider: Boolean = false,
    val schneiderAngesagt: Boolean = false,
    val schwarz: Boolean = false,
    val schwarzAngesagt: Boolean = false,
    val ouvert: Boolean = false,
    val won: Boolean = true,
    val reizwert: Int = 18,
    val gameValue: Int = 0,
    val ueberreizt: Boolean = false
)
