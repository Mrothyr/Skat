package net.meekorah.skat.protocol

import net.meekorah.skat.table.EnterResult
import net.meekorah.skat.table.Examples
import net.meekorah.skat.table.TableEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {
    @Test fun canonicalFormIsIndependentOfOrderAndWhitespace() {
        val a = """{ "b": 1, "a": "x\u0001é", "c": [true, null, {"z":2, "y":1}] }""".toByteArray()
        val b = """{"c":[true,null,{"y":1,"z":2}],"a":"x\u0001é","b":1}""".toByteArray()
        assertEquals("""{"a":"x\u0001é","b":1,"c":[true,null,{"y":1,"z":2}]}""", Canonical.canonicalJson(a))
        assertEquals(Canonical.canonicalJson(a), Canonical.canonicalJson(b))
        assertEquals(Canonical.definitionHashHex(a), Canonical.definitionHashHex(b))
    }

    @Test fun signatureIsNotPartOfTheHash() {
        val plain = """{"a":1}""".toByteArray()
        val signed = """{"a":1,"signature":{"x":"y"}}""".toByteArray()
        assertEquals(Canonical.definitionHashHex(plain), Canonical.definitionHashHex(signed))
        assertEquals(64, Canonical.definitionHashHex(plain).length)
    }

    @Test fun examplesHaveStableDistinctHashes() {
        val hashes = listOf("skatordnung", "unser-tisch", "heil-satanas").map { Canonical.definitionHashHex(Examples.bytes("$it.json")) }
        assertEquals(3, hashes.toSet().size)
    }

    private fun play(defId: String, vecId: String) = Examples.vectors(vecId).filter { it.reject == null }.map { v ->
        val def = Examples.definition(defId)
        val names = List(v.playerCount) { "Spieler ${it + 1}" }
        val engine = TableEngine(def, names)
        for (g in v.games) assertTrue(engine.enter(g) is EnterResult.Ok)
        Triple(def, names, engine)
    }

    @Test fun xmlRoundTripAndVerify() {
        for ((defId, vec) in listOf("skatordnung" to "skatordnung", "unser-tisch" to "unser-tisch", "unser-tisch" to "skatordnung")) {
            val bytes = Examples.bytes("$defId.json")
            val hash = Canonical.definitionHashHex(bytes)
            for ((def, names, engine) in play(defId, vec)) {
                val xml = Spielprotokoll.toXml(def, hash, names, Spielprotokoll.gamesOf(def, engine.results), "2026-01-01T00:00:00Z")
                val parsed = Spielprotokoll.parseXml(def, xml.toByteArray())
                assertEquals(hash, parsed.definitionHash)
                assertEquals(engine.results.size, parsed.games.size)
                assertEquals(emptyList<String>(), Spielprotokoll.verify(def, parsed, hash))
            }
        }
    }

    @Test fun verifyDetectsTampering() {
        val def = Examples.definition("unser-tisch")
        val hash = Canonical.definitionHashHex(Examples.bytes("unser-tisch.json"))
        val (_, names, engine) = play("unser-tisch", "unser-tisch").first()
        val xml = Spielprotokoll.toXml(def, hash, names, Spielprotokoll.gamesOf(def, engine.results), "t")
        val wrongDelta = xml.replaceFirst(Regex("<delta player=.0.>-?[0-9]+"), "<delta player=\"0\">12345")
        val problems = Spielprotokoll.verify(def, Spielprotokoll.parseXml(def, wrongDelta.toByteArray()), hash)
        assertTrue(problems.isNotEmpty())
        assertTrue(Spielprotokoll.verify(def, Spielprotokoll.parseXml(def, xml.toByteArray()), "0".repeat(64)).isNotEmpty())
    }

    @Test fun settlementIsPartOfTheProtocolAndChecked() {
        val def = Examples.definition("unser-tisch")
        val hash = Canonical.definitionHashHex(Examples.bytes("unser-tisch.json"))
        val (_, names, engine) = play("unser-tisch", "unser-tisch").first()
        val xml = Spielprotokoll.toXml(def, hash, names, Spielprotokoll.gamesOf(def, engine.results), "t")
        assertTrue(xml.contains("<settlement player=\"0\">-50</settlement>"))
        assertEquals(emptyList<String>(), Spielprotokoll.verify(def, Spielprotokoll.parseXml(def, xml.toByteArray()), hash))
        val wrong = xml.replaceFirst("<settlement player=\"0\">-50<", "<settlement player=\"0\">-40<")
        assertTrue(Spielprotokoll.verify(def, Spielprotokoll.parseXml(def, wrong.toByteArray()), hash).any { it.contains("Abrechnung") })
    }

    @Test fun xmlEscapesNamesAndRejectsUnknownFields() {
        val def = Examples.definition("skatordnung")
        val xml = Spielprotokoll.toXml(def, "h", listOf("A&<\"B", "C", "D"), emptyList(), "t")
        assertEquals("A&<\"B", Spielprotokoll.parseXml(def, xml.toByteArray()).playerNames[0])
        val bad = xml.replace("</spielprotokoll>", "<game gameType=\"grand\"><field id=\"nope\">1</field></game></spielprotokoll>")
        try { Spielprotokoll.parseXml(def, bad.toByteArray()); org.junit.Assert.fail() } catch (_: IllegalArgumentException) { }
    }

    @Test fun qrRoundTripReproducesTheTable() {
        for ((defId, vec) in listOf("unser-tisch" to "unser-tisch", "unser-tisch" to "skatordnung", "skatordnung" to "skatordnung")) {
            val bytes = Examples.bytes("$defId.json")
            val hash4 = Canonical.definitionHash(bytes).copyOf(4)
            for ((def, names, engine) in play(defId, vec)) {
                val data = SpielprotokollQr.encode(def, hash4, names.size, engine.results)
                assertTrue(data.size < 2900)
                val d = SpielprotokollQr.decode(def, data)
                assertArrayEquals(hash4, d.hash4)
                assertEquals(names.size, d.playerCount)
                val replay = TableEngine(def, names)
                for (g in d.games) assertTrue(replay.enter(g) is EnterResult.Ok)
                assertEquals(engine.totals, replay.totals)
                assertEquals(engine.results.map { it.value }, replay.results.map { it.value })
            }
        }
    }

    @Test fun qrDecodeRejectsGarbage() {
        val def = Examples.definition("skatordnung")
        try { SpielprotokollQr.decode(def, byteArrayOf(1, 2, 3)); org.junit.Assert.fail() } catch (_: IllegalArgumentException) { }
    }
}
