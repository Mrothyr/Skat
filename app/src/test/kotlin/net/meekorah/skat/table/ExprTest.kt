package net.meekorah.skat.table

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class ExprTest {
    private val scope = Scope(
        mapOf(
            "n" to T.INT, "b" to T.BOOL, "s" to T.TEXT, "p" to T.PLAYER, "ps" to T.SET,
            "playerCount" to T.INT, "gameType.id" to T.TEXT,
        ),
        setOf("total"), setOf("trump", "grand"), true,
    )

    private fun env(p: Int = 1): Env = Env(3).also {
        it.vars["n"] = 7; it.vars["b"] = true; it.vars["s"] = "abc"; it.vars["p"] = p; it.vars["ps"] = 0b101
        it.vars["playerCount"] = 3; it.vars["gameType.id"] = "grand"; it.vars["total"] = intArrayOf(10, -77, 5)
        it.ancestors = setOf("grand", "trump"); it.names = listOf("A", "B", "C")
    }

    private fun eval(src: String, e: Env = env()): Any = Expr.compile(src, scope).ev(e)
    private fun bad(src: String) { try { Expr.compile(src, scope); fail("accepted: $src") } catch (_: DefinitionError) { } }
    private fun fails(src: String) { try { eval(src); fail("no error: $src") } catch (_: EvalError) { } }

    @Test fun arithmeticAndPrecedence() {
        assertEquals(15, eval("1 + 2 * 7"))
        assertEquals(-3, eval("-7 / 2"))
        assertEquals(-1, eval("-7 % 3"))
        assertEquals(1, eval("7 % -3"))
        assertEquals(Int.MIN_VALUE, eval("-2147483648"))
        assertEquals(true, eval("1 + 1 == 2 && !(3 < 2) || false"))
    }

    @Test fun overflowAndDivisionErrors() {
        fails("2147483647 + 1"); fails("n / 0"); fails("n % 0"); fails("-2147483648 / -1")
        fails("abs(-2147483648)"); fails("2147483647 * 2"); fails("-(-2147483648)")
    }

    @Test fun shortCircuitSkipsErrors() {
        assertEquals(false, eval("false && n / 0 == 1"))
        assertEquals(true, eval("true || n / 0 == 1"))
        assertEquals(1, eval("true ? 1 : n / 0"))
    }

    @Test fun typesAreStrict() {
        bad("1 + true"); bad("n && b"); bad("s + n"); bad("b < b"); bad("1 < 2 < 3"); bad("n == s"); bad("ps == ps")
        bad("unknown"); bad("n(1)"); bad("foo(1)"); bad("n ? 1 : 2"); bad("b ? 1 : 's'"); bad("2147483649"); bad("01")
        bad("in"); bad("1 +"); bad("n.x"); bad("total"); bad("isA('nope')"); bad("digitsEqual(n, n)"); bad("digitsEqual(n, 0)")
    }

    @Test fun functions() {
        assertEquals(1, eval("int(b)"))
        assertEquals(3, eval("ceilDiv(20, 9)"))
        assertEquals(-1, eval("ceilDiv(-3, 2)"))
        assertEquals(7, eval("max(n, 3)"))
        assertEquals(3, eval("min(n, 3)"))
        assertEquals(true, eval("digitsEqual(77, 2)"))
        assertEquals(true, eval("digitsEqual(-333, 2)"))
        assertEquals(false, eval("digitsEqual(7, 2)"))
        assertEquals(true, eval("digitsEqual(7, 1)"))
        assertEquals(false, eval("digitsEqual(140, 2)"))
        assertEquals(true, eval("digitsEqual(1111111111, 10)"))
        assertEquals("B", eval("label(p)"))
        assertEquals(true, eval("isA('trump')"))
        assertEquals(true, eval("n in [1, 7]"))
        assertEquals(false, eval("s in ['x', 'y']"))
        assertEquals(true, eval("n in [-1, 7]"))
    }

    @Test fun ceilDivNeedsPositiveDivisor() { fails("ceilDiv(5, 0)"); fails("ceilDiv(5, -1)") }

    @Test fun sets() {
        assertEquals(0b101, eval("except(ps, p)"))
        assertEquals(0b001, eval("except(ps, p)", env(2)))
        assertEquals(2, eval("count(ps)"))
        assertEquals(false, eval("has(ps, p)"))
        assertEquals(true, eval("has(ps, p)", env(2)))
        assertEquals(0b010, eval("set(p)"))
        assertEquals(0b101, eval("except(ps, p)", env(-1)))
        assertEquals(0, eval("set(p)", env(-1)))
        assertEquals("", eval("label(p)", env(-1)))
        assertEquals(false, eval("isSet(p)", env(-1)))
    }

    @Test fun quantifiersAndArrays() {
        assertEquals(true, eval("any(q, total[q] == -77)"))
        assertEquals(false, eval("every(q, total[q] > 0)"))
        assertEquals(2, eval("countIf(q, total[q] > 0)"))
        assertEquals(true, eval("any(q, any(r, q != r && total[q] == total[r] + 5))"))
        bad("any(n, true)"); bad("any(q, any(r, any(t, true)))"); bad("any(q, total[q] > 0) && q == 1")
        fails("total[p] / (total[p] - total[p])")
        try { eval("total[p]", env(-1)); fail() } catch (_: EvalError) { }
    }

    @Test fun depthAndStepLimits() {
        bad("(".repeat(40) + "1" + ")".repeat(40))
        val big = (1..400).joinToString(" + ") { "1" }
        assertEquals(400, eval(big))
        val loopy = "any(qa, any(qb, " + (1..600).joinToString(" + ") { "1" } + " < 0))"
        fails(loopy)
    }

    @Test fun stringEscapes() {
        assertEquals("it's", eval("'it\\'s'"))
        assertEquals("ab", eval("'a' + 'b'"))
        bad("'abc")
    }
}
