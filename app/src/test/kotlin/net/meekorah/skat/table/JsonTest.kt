package net.meekorah.skat.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class JsonTest {
    private fun rejects(text: String) {
        try { Json.parse(text); fail("accepted: $text") } catch (_: JsonException) { }
    }

    @Test fun parsesBasics() {
        val v = Json.parse("""{"a":[1,-2,0,true,null,"x\u00e4\n"],"b":{}}""") as JObject
        val a = (v.members["a"] as JArray).items
        assertEquals(JInt(-2), a[1])
        assertEquals(JString("xä\n"), a[5])
    }

    @Test fun rejectsDuplicateKeys() = rejects("""{"a":1,"a":2}""")
    @Test fun rejectsFractionsAndExponents() { rejects("1.5"); rejects("1e3"); rejects("[2.0]") }
    @Test fun rejectsOutOfRange() { rejects("2147483648"); rejects("-2147483649") }
    @Test fun acceptsInt32Limits() { assertEquals(JInt(Int.MIN_VALUE), Json.parse("-2147483648")); assertEquals(JInt(Int.MAX_VALUE), Json.parse("2147483647")) }
    @Test fun rejectsLeadingZeroAndTrailing() { rejects("01"); rejects("1 2"); rejects("{} x") }
    @Test fun rejectsBomAndInvalidUtf8() {
        rejects("\uFEFF{}")
        try { Json.parse(byteArrayOf(0x7B, 0xC3.toByte(), 0x28, 0x7D)); fail() } catch (_: JsonException) { }
    }
    @Test fun rejectsControlCharsAndBadEscapes() { rejects("\"a\tb\""); rejects("\"\\x\"") }
    @Test fun limitsDepth() { rejects("[".repeat(100) + "]".repeat(100)) }
    @Test fun parsesExamples() {
        for (n in listOf("skatordnung", "unser-tisch", "heil-satanas")) assertTrue(Json.parse(Examples.bytes("$n.json")) is JObject)
    }
}
