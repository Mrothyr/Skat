package net.meekorah.skat.table

/** Raised while loading a definition (structure, types, names, limits). */
class DefinitionError(message: String) : Exception(message)

/** Raised while evaluating a game; the game is discarded (spec section 9). */
class EvalError(message: String) : Exception(message)

enum class T { INT, BOOL, TEXT, PLAYER, SET }

/** Runtime values: Int (int, player, playerSet bitmask), Boolean, String. */
class Env(val playerCount: Int) {
    val vars = HashMap<String, Any>()
    var steps = 0
    var ancestors: Set<String> = emptySet()
    var names: List<String> = emptyList()

    fun tick() {
        if (++steps > MAX_STEPS) throw EvalError("Zu viele Auswertungsschritte")
    }

    companion object {
        const val MAX_STEPS = 10_000
    }
}

/** What names an expression may use at its location (spec section 3.1). */
class Scope(
    val types: Map<String, T>,
    val arrays: Set<String> = emptySet(),
    val typeIds: Set<String> = emptySet(),
    val gameTypeVisible: Boolean = false,
    val quantDepth: Int = 0,
) {
    fun withVar(name: String, t: T, quant: Boolean = false) =
        Scope(types + (name to t), arrays, typeIds, gameTypeVisible, if (quant) quantDepth + 1 else quantDepth)
}

class Compiled(val type: T, val ev: (Env) -> Any)

// ---------------------------------------------------------------- parse tree

internal sealed class N {
    class Num(val v: Long) : N()
    class Str(val v: String) : N()
    class Bool(val v: Boolean) : N()
    class Ref(val path: String) : N()
    class Idx(val target: N, val index: N) : N()
    class Call(val callee: N, val args: List<N>) : N()
    class Un(val op: String, val a: N) : N()
    class Bin(val op: String, val a: N, val b: N) : N()
    class Cond(val c: N, val a: N, val b: N) : N()
    class In(val a: N, val list: List<Any>) : N()
}

private enum class K { NUM, STR, NAME, OP, EOF }
private class Tok(val k: K, val text: String, val num: Long = 0)

private fun lex(src: String): List<Tok> {
    val out = ArrayList<Tok>()
    var i = 0
    while (i < src.length) {
        val c = src[i]
        when {
            c == ' ' || c == '\t' || c == '\n' || c == '\r' -> i++
            c in '0'..'9' -> {
                val s = i
                while (i < src.length && src[i] in '0'..'9') i++
                val d = src.substring(s, i)
                if (d.length > 10) throw DefinitionError("Zahl zu lang: $d")
                if (d.length > 1 && d[0] == '0') throw DefinitionError("Führende Null: $d")
                val v = d.toLong()
                if (v > 2147483648L) throw DefinitionError("Zahl zu groß: $d")
                if (i < src.length && (src[i].isLetter() || src[i] == '_')) throw DefinitionError("Ungültige Zahl in '$src'")
                out.add(Tok(K.NUM, d, v))
            }
            c.isLetter() && c.code < 128 || c == '_' -> {
                val s = i
                while (i < src.length && (src[i] in 'A'..'Z' || src[i] in 'a'..'z' || src[i] in '0'..'9' || src[i] == '_')) i++
                out.add(Tok(K.NAME, src.substring(s, i)))
            }
            c == '\'' -> {
                i++
                val sb = StringBuilder()
                while (true) {
                    if (i >= src.length) throw DefinitionError("Text nicht beendet in '$src'")
                    val d = src[i++]
                    if (d == '\'') break
                    if (d == '\\') {
                        if (i >= src.length) throw DefinitionError("Text nicht beendet in '$src'")
                        val e = src[i++]
                        if (e != '\'' && e != '\\') throw DefinitionError("Ungültiges Escape \\$e")
                        sb.append(e)
                    } else if (d == '\n' || d == '\r') {
                        throw DefinitionError("Zeilenumbruch im Text")
                    } else sb.append(d)
                }
                out.add(Tok(K.STR, sb.toString()))
            }
            else -> {
                val two = if (i + 1 < src.length) src.substring(i, i + 2) else ""
                if (two in setOf("||", "&&", "==", "!=", "<=", ">=")) {
                    out.add(Tok(K.OP, two)); i += 2
                } else if (c in "?:<>+-*/%!.()[],") {
                    out.add(Tok(K.OP, c.toString())); i++
                } else throw DefinitionError("Unerwartetes Zeichen '$c' in '$src'")
            }
        }
    }
    out.add(Tok(K.EOF, ""))
    return out
}

private class Parser(val src: String) {
    val toks = lex(src)
    var p = 0
    var depth = 0

    fun peek() = toks[p]
    fun isOp(s: String) = peek().k == K.OP && peek().text == s
    fun eat(s: String): Boolean = if (isOp(s)) { p++; true } else false
    fun expect(s: String) { if (!eat(s)) throw DefinitionError("'$s' erwartet in '$src'") }

    fun parseAll(): N {
        val n = expr()
        if (peek().k != K.EOF) throw DefinitionError("Unerwartetes '${peek().text}' in '$src'")
        return n
    }

    fun enter() { if (++depth > MAX_DEPTH) throw DefinitionError("Ausdruck zu tief verschachtelt") }
    fun leave() { depth-- }

    fun expr(): N {
        enter()
        val c = or()
        val r = if (eat("?")) {
            val a = expr()
            expect(":")
            val b = expr()
            N.Cond(c, a, b)
        } else c
        leave()
        return r
    }

    fun or(): N {
        var a = and()
        while (eat("||")) a = N.Bin("||", a, and())
        return a
    }

    fun and(): N {
        var a = cmp()
        while (eat("&&")) a = N.Bin("&&", a, cmp())
        return a
    }

    fun cmp(): N {
        val a = add()
        val t = peek()
        if (t.k == K.OP && t.text in setOf("==", "!=", "<", "<=", ">", ">=")) {
            p++
            val b = add()
            val n = peek()
            if (n.k == K.OP && n.text in setOf("==", "!=", "<", "<=", ">", ">=")) {
                throw DefinitionError("Vergleiche sind nicht verkettbar in '$src'")
            }
            return N.Bin(t.text, a, b)
        }
        if (t.k == K.NAME && t.text == "in") {
            p++
            expect("[")
            val list = ArrayList<Any>()
            do {
                val neg = eat("-")
                val c = peek()
                when {
                    c.k == K.NUM -> {
                        p++
                        val v = if (neg) -c.num else c.num
                        if (v < Int.MIN_VALUE || v > Int.MAX_VALUE) throw DefinitionError("Zahl außerhalb von 32 Bit")
                        list.add(v.toInt())
                    }
                    c.k == K.STR && !neg -> { p++; list.add(c.text) }
                    else -> throw DefinitionError("Konstante erwartet in '$src'")
                }
            } while (eat(","))
            expect("]")
            return N.In(a, list)
        }
        return a
    }

    fun add(): N {
        var a = mul()
        while (isOp("+") || isOp("-")) {
            val op = peek().text; p++
            a = N.Bin(op, a, mul())
        }
        return a
    }

    fun mul(): N {
        var a = unary()
        while (isOp("*") || isOp("/") || isOp("%")) {
            val op = peek().text; p++
            a = N.Bin(op, a, unary())
        }
        return a
    }

    fun unary(): N {
        enter()
        val r = when {
            isOp("-") -> {
                p++
                val a = unary()
                if (a is N.Num && a.v == 2147483648L) N.Num(-2147483648L) else N.Un("-", a)
            }
            isOp("!") -> { p++; N.Un("!", unary()) }
            else -> postfix()
        }
        leave()
        return r
    }

    fun postfix(): N {
        var n = primary()
        while (true) {
            when {
                isOp(".") -> {
                    p++
                    val t = peek()
                    if (t.k != K.NAME) throw DefinitionError("Name nach '.' erwartet in '$src'")
                    p++
                    if (n !is N.Ref) throw DefinitionError("'.' nur nach einem Namen in '$src'")
                    n = N.Ref(n.path + "." + t.text)
                }
                isOp("[") -> {
                    p++
                    if (n !is N.Ref) throw DefinitionError("'[' nur nach einem Namen in '$src'")
                    val i = expr()
                    expect("]")
                    n = N.Idx(n, i)
                }
                isOp("(") -> {
                    p++
                    if (n !is N.Ref) throw DefinitionError("Aufruf nur eines Namens in '$src'")
                    val args = ArrayList<N>()
                    if (!isOp(")")) {
                        do { args.add(expr()) } while (eat(","))
                    }
                    expect(")")
                    n = N.Call(n, args)
                }
                else -> return n
            }
        }
    }

    fun primary(): N {
        val t = peek()
        return when {
            t.k == K.NUM -> { p++; N.Num(t.num) }
            t.k == K.STR -> { p++; N.Str(t.text) }
            t.k == K.NAME && t.text == "true" -> { p++; N.Bool(true) }
            t.k == K.NAME && t.text == "false" -> { p++; N.Bool(false) }
            t.k == K.NAME && t.text == "in" -> throw DefinitionError("'in' ist reserviert")
            t.k == K.NAME -> { p++; N.Ref(t.text) }
            isOp("(") -> { p++; val e = expr(); expect(")"); e }
            else -> throw DefinitionError("Unerwartet '${t.text}' in '$src'")
        }
    }

    companion object { const val MAX_DEPTH = 32 }
}

// ---------------------------------------------------------------- compiler

object Expr {
    private val RESERVED_FUNCS = setOf(
        "int", "abs", "min", "max", "ceilDiv", "digitsEqual", "isSet", "set", "except",
        "count", "has", "isA", "label", "any", "every", "countIf",
    )

    /** Parses and type-checks an expression; the result type must equal [expected] if given. */
    fun compile(src: String, scope: Scope, expected: T? = null): Compiled {
        val c = try {
            compile(Parser(src).parseAll(), scope)
        } catch (e: DefinitionError) {
            throw DefinitionError("${e.message} [Ausdruck: $src]")
        }
        if (expected != null && c.type != expected) {
            throw DefinitionError("Typ ${c.type} statt $expected [Ausdruck: $src]")
        }
        return c
    }

    internal fun parse(src: String): N = Parser(src).parseAll()

    private fun need(c: Compiled, t: T, what: String): Compiled {
        if (c.type != t) throw DefinitionError("$what: $t erwartet, ${c.type} gefunden")
        return c
    }

    private fun ovf(block: () -> Int): Int = try { block() } catch (e: ArithmeticException) {
        throw EvalError("Ganzzahl-Überlauf oder Division durch 0")
    }

    internal fun compile(n: N, s: Scope): Compiled = when (n) {
        is N.Num -> {
            if (n.v > Int.MAX_VALUE) throw DefinitionError("Zahl außerhalb von 32 Bit")
            val v = n.v.toInt()
            Compiled(T.INT) { it.tick(); v }
        }
        is N.Str -> Compiled(T.TEXT) { it.tick(); n.v }
        is N.Bool -> Compiled(T.BOOL) { it.tick(); n.v }
        is N.Ref -> {
            val t = s.types[n.path] ?: throw DefinitionError("Unbekannter Name '${n.path}'")
            val path = n.path
            Compiled(t) { env -> env.tick(); env.vars[path] ?: throw EvalError("Kein Wert für '$path'") }
        }
        is N.Idx -> {
            val name = (n.target as N.Ref).path
            if (name !in s.arrays) throw DefinitionError("'$name' ist kein Feld mit Index")
            val idx = need(compile(n.index, s), T.PLAYER, "Index")
            Compiled(T.INT) { env ->
                env.tick()
                val p = idx.ev(env) as Int
                if (p < 0 || p >= env.playerCount) throw EvalError("Spieler $p außerhalb des Tischs")
                (env.vars[name] as IntArray)[p]
            }
        }
        is N.Un -> {
            val a = compile(n.a, s)
            if (n.op == "-") {
                need(a, T.INT, "'-'")
                Compiled(T.INT) { env -> env.tick(); ovf { Math.negateExact(a.ev(env) as Int) } }
            } else {
                need(a, T.BOOL, "'!'")
                Compiled(T.BOOL) { env -> env.tick(); !(a.ev(env) as Boolean) }
            }
        }
        is N.Cond -> {
            val c = need(compile(n.c, s), T.BOOL, "'?'")
            val a = compile(n.a, s)
            val b = compile(n.b, s)
            if (a.type != b.type) throw DefinitionError("Zweige von '?:' haben verschiedene Typen")
            Compiled(a.type) { env -> env.tick(); if (c.ev(env) as Boolean) a.ev(env) else b.ev(env) }
        }
        is N.In -> {
            val a = compile(n.a, s)
            val t = when (a.type) {
                T.INT -> Int::class
                T.TEXT -> String::class
                else -> throw DefinitionError("'in' nur für int oder text")
            }
            if (n.list.any { !t.isInstance(it) }) throw DefinitionError("Liste von 'in' hat falschen Typ")
            val set = n.list.toSet()
            Compiled(T.BOOL) { env -> env.tick(); a.ev(env) in set }
        }
        is N.Bin -> compileBin(n, s)
        is N.Call -> compileCall(n, s)
    }

    private fun compileBin(n: N.Bin, s: Scope): Compiled {
        val a = compile(n.a, s)
        val b = compile(n.b, s)
        return when (n.op) {
            "||", "&&" -> {
                need(a, T.BOOL, n.op); need(b, T.BOOL, n.op)
                if (n.op == "||") Compiled(T.BOOL) { env -> env.tick(); (a.ev(env) as Boolean) || (b.ev(env) as Boolean) }
                else Compiled(T.BOOL) { env -> env.tick(); (a.ev(env) as Boolean) && (b.ev(env) as Boolean) }
            }
            "==", "!=" -> {
                if (a.type != b.type || a.type == T.SET) throw DefinitionError("'${n.op}' braucht gleiche Typen (kein playerSet)")
                val eq = n.op == "=="
                Compiled(T.BOOL) { env -> env.tick(); (a.ev(env) == b.ev(env)) == eq }
            }
            "<", "<=", ">", ">=" -> {
                need(a, T.INT, n.op); need(b, T.INT, n.op)
                Compiled(T.BOOL) { env ->
                    env.tick()
                    val x = a.ev(env) as Int
                    val y = b.ev(env) as Int
                    when (n.op) { "<" -> x < y; "<=" -> x <= y; ">" -> x > y; else -> x >= y }
                }
            }
            "+" -> when {
                a.type == T.INT && b.type == T.INT ->
                    Compiled(T.INT) { env -> env.tick(); ovf { Math.addExact(a.ev(env) as Int, b.ev(env) as Int) } }
                a.type == T.TEXT && b.type == T.TEXT ->
                    Compiled(T.TEXT) { env -> env.tick(); (a.ev(env) as String) + (b.ev(env) as String) }
                else -> throw DefinitionError("'+' nur für int/int oder text/text")
            }
            "-", "*", "/", "%" -> {
                need(a, T.INT, n.op); need(b, T.INT, n.op)
                Compiled(T.INT) { env ->
                    env.tick()
                    val x = a.ev(env) as Int
                    val y = b.ev(env) as Int
                    ovf {
                        when (n.op) {
                            "-" -> Math.subtractExact(x, y)
                            "*" -> Math.multiplyExact(x, y)
                            "/" -> if (y == 0 || (x == Int.MIN_VALUE && y == -1)) throw ArithmeticException() else x / y
                            else -> if (y == 0) throw ArithmeticException() else x % y
                        }
                    }
                }
            }
            else -> throw DefinitionError("Unbekannter Operator ${n.op}")
        }
    }

    private fun compileCall(n: N.Call, s: Scope): Compiled {
        val name = (n.callee as N.Ref).path
        if (name !in RESERVED_FUNCS) throw DefinitionError("Unbekannte Funktion '$name'")
        val args = n.args
        fun arity(k: Int) { if (args.size != k) throw DefinitionError("$name erwartet $k Argumente") }

        if (name == "any" || name == "every" || name == "countIf") {
            arity(2)
            val q = (args[0] as? N.Ref)?.path
            if (q == null || '.' in q) throw DefinitionError("$name: Laufvariable erwartet")
            if (q in s.types || q in s.arrays || q in RESERVED_FUNCS) throw DefinitionError("Laufvariable '$q' verdeckt einen Namen")
            if (s.quantDepth >= 2) throw DefinitionError("Quantoren sind höchstens 2 Ebenen tief")
            val body = need(compile(args[1], s.withVar(q, T.PLAYER, quant = true)), T.BOOL, name)
            return Compiled(if (name == "countIf") T.INT else T.BOOL) { env ->
                env.tick()
                var count = 0
                var any = false
                var every = true
                val saved = env.vars[q]
                try {
                    for (i in 0 until env.playerCount) {
                        env.vars[q] = i
                        val r = body.ev(env) as Boolean
                        if (r) { count++; any = true } else every = false
                    }
                } finally {
                    if (saved == null) env.vars.remove(q) else env.vars[q] = saved
                }
                when (name) { "any" -> any; "every" -> every; else -> count }
            }
        }
        if (name == "isA") {
            arity(1)
            val lit = (args[0] as? N.Str)?.v ?: throw DefinitionError("isA erwartet ein Textliteral")
            if (!s.gameTypeVisible) throw DefinitionError("isA ist hier nicht sichtbar")
            if (lit !in s.typeIds) throw DefinitionError("isA: unbekannte Spielart '$lit'")
            return Compiled(T.BOOL) { env -> env.tick(); lit in env.ancestors }
        }
        if (name == "digitsEqual") {
            arity(2)
            val a = need(compile(args[0], s), T.INT, name)
            val k = (args[1] as? N.Num)?.v ?: throw DefinitionError("digitsEqual: zweites Argument muss eine Konstante sein")
            if (k < 1 || k > 11) throw DefinitionError("digitsEqual: Mindestanzahl muss 1 bis 11 sein")
            return Compiled(T.BOOL) { env ->
                env.tick()
                val digits = Math.abs((a.ev(env) as Int).toLong()).toString()
                digits.length >= k && digits.all { it == digits[0] }
            }
        }
        val c = args.map { compile(it, s) }
        fun sig(vararg t: T) {
            if (c.size != t.size) throw DefinitionError("$name erwartet ${t.size} Argumente")
            t.forEachIndexed { i, x -> need(c[i], x, "$name, Argument ${i + 1}") }
        }
        return when (name) {
            "int" -> { sig(T.BOOL); Compiled(T.INT) { env -> env.tick(); if (c[0].ev(env) as Boolean) 1 else 0 } }
            "abs" -> { sig(T.INT); Compiled(T.INT) { env -> env.tick(); ovf { val x = c[0].ev(env) as Int; if (x == Int.MIN_VALUE) throw ArithmeticException() else Math.abs(x) } } }
            "min" -> { sig(T.INT, T.INT); Compiled(T.INT) { env -> env.tick(); minOf(c[0].ev(env) as Int, c[1].ev(env) as Int) } }
            "max" -> { sig(T.INT, T.INT); Compiled(T.INT) { env -> env.tick(); maxOf(c[0].ev(env) as Int, c[1].ev(env) as Int) } }
            "ceilDiv" -> {
                sig(T.INT, T.INT)
                Compiled(T.INT) { env ->
                    env.tick()
                    val a = c[0].ev(env) as Int
                    val b = c[1].ev(env) as Int
                    if (b <= 0) throw EvalError("ceilDiv nur für Teiler > 0")
                    Math.floorDiv(a.toLong() + b - 1, b.toLong()).toInt()
                }
            }
            "isSet" -> { sig(T.PLAYER); Compiled(T.BOOL) { env -> env.tick(); (c[0].ev(env) as Int) >= 0 } }
            "set" -> {
                sig(T.PLAYER)
                Compiled(T.SET) { env -> env.tick(); val p = c[0].ev(env) as Int; if (p < 0) 0 else 1 shl p }
            }
            "except" -> {
                sig(T.SET, T.PLAYER)
                Compiled(T.SET) { env ->
                    env.tick()
                    val set = c[0].ev(env) as Int
                    val p = c[1].ev(env) as Int
                    if (p < 0) set else set and (1 shl p).inv()
                }
            }
            "count" -> { sig(T.SET); Compiled(T.INT) { env -> env.tick(); Integer.bitCount(c[0].ev(env) as Int) } }
            "has" -> {
                sig(T.SET, T.PLAYER)
                Compiled(T.BOOL) { env ->
                    env.tick()
                    val set = c[0].ev(env) as Int
                    val p = c[1].ev(env) as Int
                    p >= 0 && (set shr p) and 1 == 1
                }
            }
            "label" -> {
                sig(T.PLAYER)
                Compiled(T.TEXT) { env ->
                    env.tick()
                    val p = c[0].ev(env) as Int
                    if (p < 0) "" else env.names.getOrElse(p) { "" }
                }
            }
            else -> throw DefinitionError("Unbekannte Funktion '$name'")
        }
    }
}
