package net.meekorah.skat.table

import net.meekorah.skat.logic.GameValueCalculator
import net.meekorah.skat.logic.SeegerScoring
import net.meekorah.skat.model.GameType
import net.meekorah.skat.model.Round
import net.meekorah.skat.model.Suit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * The shipped official definition must compute exactly what the hand-written reference core computes
 * (docs/tischdefinition/spec.md section 13, point 5). Randomized, seeded for reproducibility.
 */
class ReferenceEquivalenceTest {
    private val official = Examples.definition("skatordnung")

    @Test fun shippedAssetIsTheDocumentedOfficialDefinition() {
        val asset = java.io.File("src/main/assets/skatordnung.json").readBytes()
        assertTrue("app/src/main/assets/skatordnung.json differs from docs/tischdefinition/examples/skatordnung.json",
            asset.contentEquals(Examples.bytes("skatordnung.json")))
    }

    @Test fun genericEngineMatchesReferenceOnRandomGames() {
        val rnd = Random(20261219)
        var games = 0
        for (table in 1..60) {
            val n = 3 + rnd.nextInt(3)
            val engine = TableEngine(official, List(n) { "P$it" })
            for (g in 0 until 12 * n) {
                val active = (0 until n).filter { (engine.activeOf(g + 1) shr it) and 1 == 1 }
                val soloist = active[rnd.nextInt(active.size)]
                val kind = rnd.nextInt(3)
                val hand = rnd.nextBoolean()
                val schneider = rnd.nextBoolean()
                val schneiderAn = rnd.nextBoolean()
                val schwarz = rnd.nextInt(4) == 0
                val schwarzAn = rnd.nextInt(4) == 0
                val ouvert = rnd.nextBoolean()
                val faktor = 2 + rnd.nextInt(11)
                val reiz = if (rnd.nextInt(5) == 0) rnd.nextInt(1024) else 18 + rnd.nextInt(60)
                val won = rnd.nextBoolean()
                val suit = Suit.entries[rnd.nextInt(4)]
                val nullKind = GameType.entries[2 + rnd.nextInt(4)]

                val fields = mutableMapOf<String, Any>("soloist" to soloist, "reizwert" to reiz, "result" to if (won) "won" else "lost")
                val round: Round
                val typeId: String
                if (kind == 2) {
                    typeId = "null"
                    fields["nullVariant"] = when (nullKind) {
                        GameType.NULL -> "null"; GameType.NULL_HAND -> "hand"; GameType.NULL_OUVERT -> "ouvert"; else -> "ouvertHand"
                    }
                    round = Round(g + 1, soloist, nullKind, won = won, reizwert = reiz)
                } else {
                    typeId = if (kind == 0) "farbspiel" else "grand"
                    if (kind == 0) fields["suit"] = suit.name.lowercase()
                    fields["faktor"] = faktor
                    fields["hand"] = hand; fields["schneider"] = schneider; fields["schneiderAngesagt"] = schneiderAn
                    fields["schwarz"] = schwarz; fields["schwarzAngesagt"] = schwarzAn; fields["ouvert"] = ouvert
                    round = Round(
                        g + 1, soloist, if (kind == 0) GameType.FARBSPIEL else GameType.GRAND, if (kind == 0) suit else null,
                        sppielen = faktor, hand = hand, schneider = schneider, schneiderAngesagt = schneiderAn,
                        schwarz = schwarz, schwarzAngesagt = schwarzAn, ouvert = ouvert, won = won, reizwert = reiz,
                    )
                }
                val ref = GameValueCalculator.calculate(round)
                val expected = SeegerScoring.scoreDeltas(ref, n)
                val r = engine.enter(GameInput(typeId, fields))
                assertTrue("rejected: $fields -> ${(r as? EnterResult.Rejected)?.message}", r is EnterResult.Ok)
                r as EnterResult.Ok
                assertEquals("value of $fields", ref.gameValue, r.result.value)
                val combined = r.result.deltas.indices.map { r.result.deltas[it] + r.result.settlement[it] }
                assertEquals("sheet + settlement of $fields", expected, combined)
                assertTrue("settlement only carries the bonuses of $fields", r.result.settlement.all { it == 0 || it == 50 || it == -50 || it == 40 || it == 30 })
                games++
            }
        }
        assertEquals(60 * 0 + games, games)
        assertTrue(games > 2000)
    }
}
