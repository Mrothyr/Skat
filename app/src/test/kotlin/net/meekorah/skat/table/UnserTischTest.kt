package net.meekorah.skat.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Acceptance tests of the owner's table rules (ported from the Etappe-1 prototype) against the generic engine. */
class UnserTischTest {
    private val def = Examples.definition("unser-tisch")

    private fun engine(n: Int = 3) = TableEngine(def, List(n) { "Spieler ${it + 1}" }, "de")

    /** Kreuz, Spitzen+Spiel 2 -> 24. */
    private fun game(soloist: Int = 0, lost: Boolean = false, kontra: Boolean = false, re: Boolean = false, result: String? = null): GameInput {
        val f = mutableMapOf<String, Any>("soloist" to soloist, "suit" to "kreuz")
        if (lost || result != null) f["result"] = result ?: "lost"
        if (kontra) f["kontra"] = true
        if (re) f["re"] = true
        return GameInput("farbspiel", f)
    }

    private fun ramsch(losers: List<Int> = emptyList(), augen: Int = 0, jungfrau: Boolean = false, durchmarsch: Int? = null): GameInput {
        val f = mutableMapOf<String, Any>()
        if (durchmarsch != null) f["durchmarsch"] = durchmarsch else { f["verlierer"] = losers; f["augen"] = augen }
        if (jungfrau) f["jungfrau"] = true
        return GameInput("ramsch", f)
    }

    private fun TableEngine.play(vararg g: GameInput): List<GameResult> = g.map {
        val r = enter(it)
        if (r is EnterResult.Rejected) fail("rejected: ${r.reason} ${r.message}")
        (r as EnterResult.Ok).result
    }

    private fun TableEngine.rejects(g: GameInput, reason: Reason) {
        val r = enter(g)
        assertTrue("expected rejection, got $r", r is EnterResult.Rejected)
        assertEquals(reason, (r as EnterResult.Rejected).reason)
    }

    // ---- Kontra / Re / Bock

    @Test fun kontraDoublesAndReDoublesAgain() {
        assertEquals(48, engine().play(game(kontra = true))[0].value)
        assertEquals(96, engine().play(game(kontra = true, re = true))[0].value)
    }

    @Test fun reWithoutKontraIsIgnored() = assertEquals(24, engine().play(game(re = true))[0].value)

    @Test fun lostGameWithKontraUsesDoubledValue() =
        engine().play(game(1, lost = true, kontra = true))[0].let {
            assertEquals(listOf(0, -96, 0), it.deltas.toList())
            assertEquals(listOf(40, -50, 40), it.settlement.toList())
        }

    @Test fun nullGetsKontraAndRe() {
        val r = engine().play(GameInput("null", mapOf("soloist" to 0, "kontra" to true, "re" to true)))[0]
        assertEquals(92, r.value)
    }

    @Test fun wonKontraDoublesNextRoundOfNGames() {
        val r = engine().play(game(lost = true, kontra = true), game(), game(), game(), game())
        assertEquals(listOf(48, 48, 48, 48, 24), r.map { it.value })
        assertEquals(listOf(listOf("B"), listOf("B"), listOf("B")), r.subList(1, 4).map { it.markers })
    }

    @Test fun lostKontraDoesNotStartBock() {
        assertEquals(24, engine().play(game(kontra = true), game())[1].value)
    }

    @Test fun wonReStartsBock() {
        assertEquals(48, engine().play(game(kontra = true, re = true), game())[1].value)
    }

    @Test fun furtherWonKontraQueuesBehindExistingBlock() {
        val r = engine().play(game(lost = true, kontra = true), game(lost = true, kontra = true), game(), game(), game(), game(), game(), game())
        assertEquals(listOf(48, 96, 48, 48, 48, 48, 48, 24), r.map { it.value })
    }

    @Test fun bockCombinesWithKontra() = assertEquals(96, engine().play(game(lost = true, kontra = true), game(kontra = true))[1].value)

    @Test fun bockBadgeShownInsideBlock() {
        val r = engine().play(game(lost = true, kontra = true), game())
        assertEquals(emptyList<String>(), r[0].badges)
        assertEquals(listOf("Bock ×2"), r[1].badges)
    }

    // ---- Ramsch

    @Test fun ramschLoserLosesTwiceTheAugen() {
        val r = engine().play(ramsch(listOf(1), 45))[0]
        assertEquals(listOf(0, -90, 0), r.deltas.toList())
        assertEquals(45, r.value)
    }

    @Test fun jungfrauDoublesRamschValue() =
        assertEquals(listOf(0, 0, -180), engine().play(ramsch(listOf(2), 45, jungfrau = true))[0].deltas.toList())

    @Test fun durchmarschGivesAugenAndStartsBock() {
        val r = engine().play(ramsch(durchmarsch = 2), game())
        assertEquals(listOf(0, 0, 120), r[0].deltas.toList())
        assertEquals(48, r[1].value)
    }

    @Test fun ramschIsDoubledInsideBockBlock() =
        assertEquals(listOf(-120, 0, 0), engine().play(game(lost = true, kontra = true), ramsch(listOf(0), 30))[1].deltas.toList())

    @Test fun ramschNeedsALoserUnlessDurchmarsch() {
        engine().rejects(GameInput("ramsch", mapOf("augen" to 30)), Reason.VALIDATION)
    }

    // ---- Pflichtramsch

    @Test fun soloistWithSixtyAugenLosesAndForcesRamschNext() {
        val e = engine()
        assertEquals(listOf(-48, 0, 0), e.play(game(result = "geteilt"))[0].deltas.toList())
        assertEquals(1, e.obligationMessages().size)
        assertTrue(e.obligationMessages()[0].contains("Geteilter Arsch"))
    }

    @Test fun onlyRamschOrGrandHandAllowedWhilePflichtOpen() {
        val e = engine()
        e.play(game(result = "geteilt"))
        e.rejects(game(), Reason.OBLIGATION)
        // a rejected game changes nothing
        assertEquals(1, e.results.size)
        assertEquals(1, e.obligationMessages().size)
        e.rejects(GameInput("grand", mapOf("soloist" to 1)), Reason.OBLIGATION)
        e.play(GameInput("grand", mapOf("soloist" to 1, "hand" to true)))
        assertTrue(e.obligationMessages().isEmpty())
    }

    @Test fun obligationIsUsedUpByRamsch() {
        val e = engine()
        e.play(game(result = "geteilt"), ramsch(listOf(1), 40), game())
        assertTrue(e.obligationMessages().isEmpty())
    }

    @Test fun tieInRamschForcesAnotherRamsch() {
        val e = engine()
        assertEquals(listOf(-80, -80, 0), e.play(ramsch(listOf(0, 1), 40))[0].deltas.toList())
        assertEquals(1, e.obligationMessages().size)
    }

    @Test fun schnapszahlTriggersWhenReached() {
        val e = engine()
        // Pik (11) x (2 + Hand) = 33; the sheet shows game values only, the +50 comes with the settlement
        val r = e.play(GameInput("farbspiel", mapOf("soloist" to 1, "suit" to "pik", "hand" to true)))[0]
        assertEquals(33, r.totalsAfter[1])
        assertEquals(listOf("Pflichtramsch: Schnapszahl Spieler 2"), e.obligationMessages())
    }

    @Test fun schnapszahlNotRetriggeredWhileStayingOnIt() {
        val e = engine()
        e.play(GameInput("farbspiel", mapOf("soloist" to 1, "suit" to "pik", "hand" to true)), ramsch(listOf(0), 0))
        assertTrue(e.obligationMessages().isEmpty())
    }

    @Test fun negativeTotalCountsAsSchnapszahl() {
        val e = engine()
        // Ramsch loser with 22 Augen: -2 x 22 = -44
        e.play(ramsch(listOf(0), 22))
        assertEquals(-44, e.totals[0])
        assertEquals(listOf("Pflichtramsch: Schnapszahl Spieler 1"), e.obligationMessages())
    }

    @Test fun settlementPointsAreInvisibleToTheSheetUntilTheEnd() {
        val e = engine()
        // 11 won games of 24: the sheet shows 264 for player 0 and only the settlement holds the +50 each
        for (i in 1..11) e.play(game())
        assertEquals(listOf(264, 0, 0), e.totals)
        assertEquals(listOf(550, 0, 0), e.settlement)
        assertEquals(listOf(814, 0, 0), e.finalTotals)
    }

    @Test fun lastGameOfSheetIsRamschAndContinuesWhileChained() {
        val e = engine()
        for (i in 1..34) e.play(game(lost = true))
        assertTrue(e.obligationMessages().isEmpty())
        e.play(game(lost = true)) // game 35 -> obligation for game 36
        assertEquals(listOf("Pflichtramsch: Letztes Spiel "), e.obligationMessages())
        e.rejects(game(), Reason.OBLIGATION)
        e.play(ramsch(listOf(0, 1), 40)) // game 36 ends in a tie -> another Ramsch
        assertFalse(e.isSheetComplete)
        e.play(ramsch(listOf(2), 10)) // game 37, clean
        assertTrue(e.isSheetComplete)
        e.rejects(game(), Reason.SHEET_FULL)
    }

    @Test fun sheetEndsAfterLastRamschWithoutChain() {
        val e = engine()
        for (i in 1..35) e.play(game(lost = true))
        e.play(ramsch(listOf(1), 20))
        assertTrue(e.isSheetComplete)
        assertEquals(36, e.results.size)
    }

    // ---- Sächsische Spitze, input validation, 4 players

    @Test fun saechsischeSpitzeUsesGrandValue() {
        val r = engine().play(GameInput("saechsischeSpitze", mapOf("soloist" to 0, "faktor" to 3)))[0]
        assertEquals(72, r.value)
        val official = TableEngine(Examples.definition("skatordnung"), listOf("A", "B", "C"))
        official.rejects(GameInput("saechsischeSpitze", mapOf("soloist" to 0)), Reason.UNKNOWN_TYPE)
    }

    @Test fun inapplicableOrUnknownFieldsAreRejected() {
        val e = engine()
        e.rejects(GameInput("grand", mapOf("soloist" to 0, "suit" to "karo")), Reason.INVALID_FIELD)
        e.rejects(GameInput("grand", mapOf("soloist" to 0, "bogus" to 1)), Reason.INVALID_FIELD)
        e.rejects(GameInput("grand", mapOf("soloist" to 0, "faktor" to 1)), Reason.INVALID_FIELD)
        e.rejects(GameInput("grand", emptyMap()), Reason.INVALID_FIELD)
        e.rejects(GameInput("farbspiel", mapOf("soloist" to 3)), Reason.INVALID_FIELD)
        e.rejects(GameInput("farbspiel", mapOf("soloist" to 0, "result" to "dunno")), Reason.INVALID_FIELD)
        assertTrue(e.results.isEmpty())
    }

    @Test fun dealerSitsOutWithFourPlayers() {
        val e = engine(4)
        e.rejects(game(0), Reason.INVALID_FIELD) // game 1: dealer is player 0
        val r = e.play(game(1, lost = true))[0]
        assertEquals(listOf(0, -48, 0, 0), r.deltas.toList())
        assertEquals(listOf(30, -50, 30, 30), r.settlement.toList())
        assertEquals(0, r.dealer)
    }

    // ---- Heil Satanas

    @Test fun heilSatanasInvertsAllTotals() {
        val e = TableEngine(Examples.definition("heil-satanas"), listOf("A", "B", "C"), "de")
        // 6 x Karo Hand (27) + 7 x Grand Hand (72) = 666 on the sheet; the settlement is not negated
        val games = List(6) { GameInput("farbspiel", mapOf("soloist" to 0, "suit" to "karo", "hand" to true)) } +
            List(7) { GameInput("grand", mapOf("soloist" to 0, "hand" to true)) }
        val r = games.map { (e.enter(it) as EnterResult.Ok).result }
        assertEquals(listOf(-666, 0, 0), e.totals)
        assertEquals(listOf(650, 0, 0), e.settlement)
        assertEquals(72 - 1332, r.last().deltas[0])
        assertEquals(listOf("Heil Satanas"), r.last().notes)
    }
}

class EngineApiTest {
    private val def = Examples.definition("unser-tisch")
    private fun engine() = TableEngine(def, listOf("A", "B", "C"), "de")

    @Test fun detailsListFlaggedFieldsInFieldOrder() {
        val e = engine()
        val r = (e.enter(GameInput("farbspiel", mapOf("soloist" to 1, "suit" to "kreuz", "faktor" to 3))) as EnterResult.Ok).result
        assertEquals("Sol2 ♣ Kreuz ×3", r.details)
        val ramsch = (e.enter(GameInput("ramsch", mapOf("verlierer" to listOf(0, 2), "augen" to 30))) as EnterResult.Ok).result
        assertEquals("V1,3 A30", ramsch.details)
    }

    @Test fun previewDoesNotChangeTheTable() {
        val e = engine()
        val input = GameInput("farbspiel", mapOf("soloist" to 0, "kontra" to true, "result" to "lost"))
        val p = e.preview(input) as EnterResult.Ok
        assertEquals(48, p.result.value)
        assertEquals(0, e.results.size)
        assertEquals(listOf(0, 0, 0), e.totals)
        assertEquals(1, e.nextGameNo)
        e.enter(input)
        assertEquals(listOf(-96, 0, 0), e.totals)
        assertEquals(listOf(-50, 40, 40), e.settlement)
    }

    @Test fun fieldStatusReflectsApplicabilityAndEnabledState() {
        val e = engine()
        fun status(type: String, given: Map<String, Any>) = e.fieldStatus(type, given).associateBy { it.field.id }
        val s = status("farbspiel", emptyMap())
        assertTrue(s.getValue("kontra").applies)
        assertFalse(s.getValue("re").enabled)       // Re needs Kontra
        assertFalse(s.getValue("verlierer").applies) // Ramsch only
        assertFalse(s.getValue("schneiderAngesagt").enabled) // needs Hand
        assertTrue(status("farbspiel", mapOf("kontra" to true)).getValue("re").enabled)
        assertTrue(status("farbspiel", mapOf("hand" to true)).getValue("schneiderAngesagt").enabled)
        assertTrue(status("ramsch", emptyMap()).getValue("verlierer").applies)
        assertFalse(status("ramsch", mapOf("durchmarsch" to 1)).getValue("augen").enabled)
    }

    @Test fun availableTypesAndPlayerLimits() {
        assertEquals(listOf("farbspiel", "grand", "null", "saechsischeSpitze", "ramsch"), engine().availableGameTypes().map { it.id })
        try { TableEngine(def, listOf("A", "B")); fail() } catch (_: DefinitionError) { }
        try { TableEngine(def, List(6) { "P$it" }); fail() } catch (_: DefinitionError) { }
    }
}
