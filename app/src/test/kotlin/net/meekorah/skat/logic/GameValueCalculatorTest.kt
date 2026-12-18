package net.meekorah.skat.logic

import net.meekorah.skat.model.GameType
import net.meekorah.skat.model.Round
import net.meekorah.skat.model.Suit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameValueCalculatorTest {

    private fun round(
        gameType: GameType = GameType.FARBSPIEL,
        suit: Suit? = Suit.KREUZ,
        sppielen: Int = 2,
        reizwert: Int = 18,
        hand: Boolean = false,
        schneider: Boolean = false,
        schneiderAngesagt: Boolean = false,
        schwarz: Boolean = false,
        schwarzAngesagt: Boolean = false,
        ouvert: Boolean = false
    ) = GameValueCalculator.calculate(
        Round(
            number = 1, soloistIndex = 0, gameType = gameType, suit = suit, sppielen = sppielen,
            hand = hand, schneider = schneider, schneiderAngesagt = schneiderAngesagt,
            schwarz = schwarz, schwarzAngesagt = schwarzAngesagt, ouvert = ouvert, reizwert = reizwert
        )
    )

    @Test fun farbspielBaseValues() {
        assertEquals(18, round(suit = Suit.KARO).gameValue)
        assertEquals(20, round(suit = Suit.HERZ).gameValue)
        assertEquals(22, round(suit = Suit.PIK).gameValue)
        assertEquals(24, round(suit = Suit.KREUZ).gameValue)
    }

    @Test fun grandBaseValue() {
        assertEquals(48, round(gameType = GameType.GRAND, suit = null).gameValue)
    }

    @Test fun handAddsOne() {
        assertEquals(48, round(sppielen = 3, hand = true).gameValue) // 12 * (3 + 1)
    }

    @Test fun schwarzImpliesSchneider() {
        assertEquals(48, round(schwarz = true).gameValue) // 12 * (2 + 1 + 1)
    }

    @Test fun announcementsRequireHand() {
        assertEquals(24, round(schneiderAngesagt = true, ouvert = true).gameValue)
    }

    @Test fun schwarzAngesagtImpliesSchneiderAngesagt() {
        assertEquals(60, round(hand = true, schwarzAngesagt = true).gameValue) // 12 * (2+1+1+1)
    }

    @Test fun nullFixedValues() {
        assertEquals(23, round(gameType = GameType.NULL, suit = null).gameValue)
        assertEquals(35, round(gameType = GameType.NULL_HAND, suit = null).gameValue)
        assertEquals(46, round(gameType = GameType.NULL_OUVERT, suit = null).gameValue)
        assertEquals(59, round(gameType = GameType.NULL_OUVERT_HAND, suit = null).gameValue)
    }

    @Test fun ueberreiztUsesNextMultipleOfBase() {
        val r = round(suit = Suit.KARO, reizwert = 20) // 18 < 20 -> 3 * 9
        assertTrue(r.ueberreizt)
        assertEquals(27, r.gameValue)
    }

    @Test fun notUeberreiztWhenValueReachesBid() {
        assertFalse(round(suit = Suit.KARO, reizwert = 18).ueberreizt)
    }

    @Test fun nullUeberreizt() {
        val r = round(gameType = GameType.NULL, suit = null, reizwert = 24)
        assertTrue(r.ueberreizt)
        assertEquals(23, r.gameValue)
    }
}
