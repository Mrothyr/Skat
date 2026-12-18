package net.meekorah.skat.logic

import net.meekorah.skat.model.GameType
import net.meekorah.skat.model.Round
import org.junit.Assert.assertEquals
import org.junit.Test

class SeegerScoringTest {

    private fun round(won: Boolean, ueberreizt: Boolean = false, soloist: Int = 1) = Round(
        number = 1, soloistIndex = soloist, gameType = GameType.GRAND,
        won = won, gameValue = 48, ueberreizt = ueberreizt
    )

    @Test fun winGivesFiftyPlusValueAndNothingToOthers() {
        assertEquals(listOf(0, 98, 0), SeegerScoring.scoreDeltas(round(won = true), 3))
    }

    @Test fun lossThreePlayersGivesOpponentsForty() {
        assertEquals(listOf(40, -146, 40), SeegerScoring.scoreDeltas(round(won = false), 3))
    }

    @Test fun lossFourPlayersGivesAllOthersThirtyIncludingDealer() {
        assertEquals(listOf(30, -146, 30, 30), SeegerScoring.scoreDeltas(round(won = false), 4))
    }

    @Test fun lossFivePlayersGivesAllOthersThirty() {
        assertEquals(listOf(30, -146, 30, 30, 30), SeegerScoring.scoreDeltas(round(won = false), 5))
    }

    @Test fun ueberreiztCountsAsLossEvenIfWon() {
        assertEquals(listOf(40, -146, 40), SeegerScoring.scoreDeltas(round(won = true, ueberreizt = true), 3))
    }
}
