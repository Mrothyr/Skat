package net.meekorah.skat.export

import net.meekorah.skat.logic.GameValueCalculator
import net.meekorah.skat.logic.SeegerScoring
import net.meekorah.skat.model.GameType
import net.meekorah.skat.model.Player
import net.meekorah.skat.model.Round
import net.meekorah.skat.model.Suit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.time.Instant
import javax.xml.parsers.DocumentBuilderFactory

class SpiellisteExportTest {

    private fun sampleRounds(): List<Round> = listOf(
        Round(1, 0, GameType.FARBSPIEL, Suit.KREUZ, sppielen = 3, hand = true, won = true, reizwert = 36),
        Round(2, 1, GameType.GRAND, null, sppielen = 2, schneider = true, won = false, reizwert = 18),
        Round(3, 2, GameType.NULL_OUVERT_HAND, null, won = true, reizwert = 59),
        Round(4, 0, GameType.FARBSPIEL, Suit.KARO, sppielen = 6, hand = true, schneiderAngesagt = true,
            schwarz = true, schwarzAngesagt = true, ouvert = true, won = true, reizwert = 1000)
    ).map { GameValueCalculator.calculate(it) }

    private fun players(rounds: List<Round>, count: Int): List<Player> {
        val deltas = rounds.map { SeegerScoring.scoreDeltas(it, count) }
        return List(count) { i -> Player("P$i", deltas.map { it[i] }) }
    }

    @Test fun qrRoundTripRestoresRounds() {
        val rounds = sampleRounds()
        val (count, decoded) = SpiellisteQr.decode(SpiellisteQr.encode(3, rounds))!!
        assertEquals(3, count)
        assertEquals(rounds.map { it.copy(reizwert = it.reizwert.coerceAtMost(1023)) }
            .map { GameValueCalculator.calculate(it) }, decoded)
    }

    @Test fun qrPayloadFitsSmallQrForSixtyRounds() {
        val rounds = List(60) { sampleRounds()[it % 4].copy(number = it + 1) }
        assertEquals(4 + (60 * 28 + 7) / 8, SpiellisteQr.encode(5, rounds).size) // 214 bytes
    }

    @Test fun qrRejectsGarbage() {
        assertEquals(null, SpiellisteQr.decode(byteArrayOf(1, 2, 3)))
        assertEquals(null, SpiellisteQr.decode(byteArrayOf('S'.code.toByte(), 9, 3, 0)))
    }

    @Test fun xmlIsWellFormedAndComplete() {
        val rounds = sampleRounds()
        val xml = SpiellisteXml.toXml(players(rounds, 3), rounds, Instant.parse("2026-01-01T12:00:00Z"))
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray()))
        val root = doc.documentElement
        assertEquals(SpiellisteXml.NAMESPACE, root.namespaceURI)
        assertEquals("seeger", root.getAttribute("scoring"))
        assertEquals(3, doc.getElementsByTagNameNS(SpiellisteXml.NAMESPACE, "player").length)
        val xmlRounds = doc.getElementsByTagNameNS(SpiellisteXml.NAMESPACE, "round")
        assertEquals(4, xmlRounds.length)
        val first = xmlRounds.item(0) as Element
        assertEquals("48", first.getAttribute("gameValue"))
        assertEquals("KREUZ", first.getAttribute("suit"))
        assertNotNull(first.getElementsByTagNameNS(SpiellisteXml.NAMESPACE, "score").item(2))
    }
}
