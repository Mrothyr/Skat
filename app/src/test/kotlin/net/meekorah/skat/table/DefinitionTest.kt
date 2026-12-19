package net.meekorah.skat.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DefinitionTest {
    private val examples = listOf("skatordnung", "unser-tisch", "heil-satanas")

    @Test fun examplesLoad() {
        for (n in examples) {
            val d = Examples.definition(n)
            assertEquals(n, d.id)
            assertTrue(d.gameTypes.isNotEmpty())
        }
    }

    @Test fun inheritanceResolves() {
        val d = Examples.definition("unser-tisch")
        val sp = d.gameType("saechsischeSpitze")!!
        assertTrue("grand" in sp.ancestors && "trump" in sp.ancestors)
        assertEquals(setOf("farbspiel", "grand", "null", "saechsischeSpitze", "ramsch"), d.gameTypes.map { it.id }.toSet())
        assertEquals("standard", sp.group)
    }

    private val base = String(Examples.bytes("skatordnung.json"), Charsets.UTF_8)

    private fun rejects(text: String, part: String) {
        try {
            DefinitionLoader.load(text)
            fail("accepted, expected error containing '$part'")
        } catch (e: DefinitionError) {
            assertTrue("message '${e.message}' lacks '$part'", e.message!!.contains(part))
        }
    }

    @Test fun rejectsUnknownKeys() {
        rejects(base.replaceFirst("\"schema\": 2,", "\"schema\": 2, \"extra\": 1,"), "extra")
        rejects(base.replaceFirst("\"id\": \"suit\",", "\"id\": \"suit\", \"typo\": 1,"), "typo")
        rejects(base.replaceFirst("\"base\": \"24\"", "\"base\": \"24\", \"bogus\": \"1\""), "bogus")
    }

    @Test fun rejectsDuplicateKeysAndFractions() {
        rejects(base.replaceFirst("\"schema\": 2,", "\"schema\": 2, \"schema\": 2,"), "Doppelter")
        rejects(base.replaceFirst("\"min\": 2, \"max\": 12", "\"min\": 2.0, \"max\": 12"), "Ganzzahlen")
    }

    @Test fun rejectsWrongSchemaAndNames() {
        rejects(base.replaceFirst("\"schema\": 2", "\"schema\": 3"), "schema")
        rejects(base.replaceFirst("\"id\": \"skatordnung\"", "\"id\": \"Skat Ordnung\""), "id")
        rejects(base.replace("\"id\": \"hand\"", "\"id\": \"value\""), "reserviert")
        rejects(base.replace("\"id\": \"schwarz\"", "\"id\": \"hand\""), "doppelt")
    }

    @Test fun rejectsBadExpressions() {
        rejects(base.replaceFirst("\"delta\": \"lost ? -2 * value : value\"", "\"delta\": \"lost ? -2 * value : '50'\""), "Zweige")
        rejects(base.replaceFirst("\"into\": \"settlement\"", "\"into\": \"later\""), "into")
        rejects(base.replaceFirst("\"base\": \"24\"", "\"base\": \"unknownName\""), "unknownName")
        rejects(base.replaceFirst("\"value\": \"base\",", "\"value\": \"base > 0\","), "BOOL")
        rejects(base.replaceFirst("\"appliesTo\": \"isA('trump')\"", "\"appliesTo\": \"isA('nope')\""), "nope")
    }

    @Test fun rejectsInheritanceErrors() {
        rejects(base.replaceFirst("\"id\": \"trump\", \"abstract\": true,", "\"id\": \"trump\", \"extends\": \"grand\", \"abstract\": true,"), "zyklus")
        rejects(base.replaceFirst("\"extends\": \"trump\",\n      \"name\": { \"de\": \"Grand\" }", "\"extends\": \"missing\",\n      \"name\": { \"de\": \"Grand\" }"), "missing")
    }

    @Test fun rejectsFieldVisibilityViolation() {
        // enabledWhen may only read fields declared before it
        rejects(base.replaceFirst("\"enabledWhen\": \"hand\" },\n\n    { \"id\": \"schwarz\"", "\"enabledWhen\": \"schwarz\" },\n\n    { \"id\": \"schwarz\""), "schwarz")
    }

    @Test fun rejectsTooLargeFile() {
        try { DefinitionLoader.load(ByteArray(300 * 1024) { ' '.code.toByte() }); fail() } catch (_: DefinitionError) { }
    }
}
