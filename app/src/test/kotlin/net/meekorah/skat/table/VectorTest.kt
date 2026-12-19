package net.meekorah.skat.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class VectorTest {
    private fun run(defId: String, vecId: String) {
        val def = Examples.definition(defId)
        val vectors = Examples.vectors(vecId)
        assertTrue(vectors.isNotEmpty())
        for (v in vectors) {
            val names = List(v.playerCount) { "Spieler ${it + 1}" }
            val engine = TableEngine(def, names, "de")
            for ((i, g) in v.games.withIndex()) {
                val r = engine.enter(g)
                if (v.reject == i) {
                    assertTrue("[$defId] ${v.name}: game $i should be rejected", r is EnterResult.Rejected)
                    continue
                }
                if (r is EnterResult.Rejected) fail("[$defId] ${v.name}: game $i rejected: ${r.message}")
                r as EnterResult.Ok
                val ex = v.expect[i]
                assertEquals("[$defId] ${v.name}: value of game $i", ex.value, r.result.value)
                assertEquals("[$defId] ${v.name}: deltas of game $i", ex.deltas, r.result.deltas.toList())
                assertEquals("[$defId] ${v.name}: settlement of game $i", ex.settlement, r.result.settlement.toList())
            }
        }
    }

    @Test fun skatordnungVectorsOnSkatordnung() = run("skatordnung", "skatordnung")
    @Test fun skatordnungVectorsOnUnserTisch() = run("unser-tisch", "skatordnung")
    @Test fun skatordnungVectorsOnHeilSatanas() = run("heil-satanas", "skatordnung")
    @Test fun unserTischVectors() = run("unser-tisch", "unser-tisch")
}
