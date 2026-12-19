package net.meekorah.skat.table

/** One game as entered: game type id and field values (Boolean, Int, String, or a collection of Int for sets). */
class GameInput(val gameType: String, val fields: Map<String, Any> = emptyMap())

/** Outcome of a successfully entered game (spec section 9). */
class GameResult(
    val gameNo: Int,
    val gameType: GameTypeDef,
    val dealer: Int,
    /** Effective value of every applicable field (see spec section 5). */
    val fields: Map<String, Any>,
    val value: Int,
    val lost: Boolean,
    val outcome: String,
    /** Sheet points of this game (running sheet, without settlement points). */
    val deltas: IntArray,
    /** Settlement points of this game (`into: settlement`); only added to the totals at the end of the sheet. */
    val settlement: IntArray,
    val totalsAfter: IntArray,
    /** Abbreviations of active bool fields and applied modifiers. */
    val markers: List<String>,
    val badges: List<String>,
    val notes: List<String>,
    /** Values of fields marked showInSheet, in field order, separated by spaces. */
    val details: String,
)

enum class Reason { UNKNOWN_TYPE, NOT_AVAILABLE, INVALID_FIELD, OBLIGATION, VALIDATION, EVAL_ERROR, SHEET_FULL }

sealed class EnterResult {
    class Ok(val result: GameResult) : EnterResult()
    class Rejected(val reason: Reason, val message: String) : EnterResult()
}

private data class QItem(val text: String, val player: Int)
private data class Win(val start: Int, val length: Int, val factor: Int)

/** Table state of a definition (spec section 8). */
private class StateStore(
    val counters: MutableMap<String, Int>,
    val queues: MutableMap<String, MutableList<QItem>>,
    val windows: MutableMap<String, MutableList<Win>>,
) {
    fun copy() = StateStore(
        HashMap(counters),
        queues.mapValuesTo(HashMap()) { ArrayList(it.value) },
        windows.mapValuesTo(HashMap()) { ArrayList(it.value) },
    )

    companion object {
        fun initial(def: Definition): StateStore {
            val s = StateStore(HashMap(), HashMap(), HashMap())
            for (d in def.state) when (d.kind) {
                StateKind.COUNTER -> s.counters[d.id] = d.initial
                StateKind.QUEUE -> s.queues[d.id] = ArrayList()
                StateKind.WINDOWS -> s.windows[d.id] = ArrayList()
            }
            return s
        }
    }
}

/**
 * Generic table engine: evaluates games against a [Definition] exactly in the order of spec section 9.
 * Pure Kotlin; no Android dependencies.
 */
class TableEngine(
    val def: Definition,
    val playerNames: List<String>,
    private val lang: String = "en",
) {
    val playerCount = playerNames.size
    val sheetGames: Int
    private var state = StateStore.initial(def)
    private val totalsArr = IntArray(playerCount)
    private val settlementArr = IntArray(playerCount)
    private val resultList = ArrayList<GameResult>()
    private var complete = false

    /** Running sheet totals, without settlement points. Rules and triggers only ever see these. */
    val totals: List<Int> get() = totalsArr.toList()
    /** Sum of all settlement points so far. */
    val settlement: List<Int> get() = settlementArr.toList()
    /** Totals of the settlement (Abrechnung): sheet totals plus settlement points. */
    val finalTotals: List<Int> get() = List(playerCount) { totalsArr[it] + settlementArr[it] }
    val results: List<GameResult> get() = resultList
    val nextGameNo: Int get() = resultList.size + 1
    val isSheetComplete: Boolean get() = complete

    init {
        if (playerCount < def.minPlayers || playerCount > def.maxPlayers) {
            throw DefinitionError("Spielerzahl $playerCount außerhalb von ${def.minPlayers}..${def.maxPlayers}")
        }
        val env = Env(playerCount)
        env.vars["playerCount"] = playerCount
        sheetGames = try { def.sheetGames.ev(env) as Int } catch (e: EvalError) { throw DefinitionError(e.message ?: "sheet.games") }
        if (sheetGames < 1 || sheetGames > MAX_GAMES) throw DefinitionError("sheet.games muss 1..$MAX_GAMES sein")
    }

    // ------------------------------------------------------------ environments

    private fun newEnv(gameNo: Int, st: StateStore, totals: IntArray): Env {
        val env = Env(playerCount)
        env.names = playerNames
        val vars = env.vars
        vars["playerCount"] = playerCount
        vars["gameNo"] = gameNo
        vars["sheetGames"] = sheetGames
        val dealer = dealerOf(gameNo)
        vars["dealer"] = dealer
        val all = (1 shl playerCount) - 1
        vars["all"] = all
        vars["active"] = activeOf(gameNo)
        vars["total"] = totals.copyOf()
        putState(env, st, gameNo)
        return env
    }

    private fun putState(env: Env, st: StateStore, gameNo: Int) {
        for (d in def.state) {
            val id = d.id
            when (d.kind) {
                StateKind.COUNTER -> env.vars["$id.value"] = st.counters[id] ?: 0
                StateKind.QUEUE -> {
                    val q = st.queues[id]!!
                    env.vars["$id.length"] = q.size
                    env.vars["$id.head.text"] = q.firstOrNull()?.text ?: ""
                    env.vars["$id.head.player"] = q.firstOrNull()?.player ?: -1
                }
                StateKind.WINDOWS -> {
                    val w = st.windows[id]!!.firstOrNull { gameNo >= it.start && gameNo < it.start + it.length }
                    env.vars["$id.active"] = w != null
                    env.vars["$id.factor"] = w?.factor ?: 1
                }
            }
        }
    }

    private fun tableEnv(gameNo: Int): Env {
        val env = Env(playerCount)
        env.vars["playerCount"] = playerCount
        env.vars["index"] = gameNo - 1
        return env
    }

    fun dealerOf(gameNo: Int): Int {
        val d = def.dealerIndex.ev(tableEnv(gameNo)) as Int
        if (d < 0 || d >= playerCount) throw EvalError("Geberindex $d außerhalb des Tischs")
        return d
    }

    /** Bit mask of the players that take part in the given game. */
    fun activeOf(gameNo: Int): Int {
        val all = (1 shl playerCount) - 1
        val sits = def.sitsOut.ev(tableEnv(gameNo)) as Boolean
        return if (sits) all and (1 shl dealerOf(gameNo)).inv() else all
    }

    /** Hint texts of open obligations for the next game (empty if none). */
    fun obligationMessages(): List<String> {
        if (complete) return emptyList()
        val env = newEnv(nextGameNo, state, totalsArr)
        return def.obligations.filter { state.queues[it.queue]!!.isNotEmpty() }.map { it.message.render(env, lang) }
    }

    /** Game types that may currently be chosen, in file order. */
    fun availableGameTypes(): List<GameTypeDef> {
        val env = newEnv(nextGameNo, state, totalsArr)
        return def.gameTypes.filter { gt -> gt.availableWhen?.let { it.ev(env) as Boolean } ?: true }
    }

    // ------------------------------------------------------------ entering a game

    fun enter(input: GameInput): EnterResult {
        if (complete) return EnterResult.Rejected(Reason.SHEET_FULL, "The sheet is complete")
        return try {
            evaluate(input, commit = true)
        } catch (e: EvalError) {
            EnterResult.Rejected(Reason.EVAL_ERROR, e.message ?: "Evaluation error")
        } catch (e: ArithmeticException) {
            EnterResult.Rejected(Reason.EVAL_ERROR, "Arithmetic error")
        }
    }

    private fun reject(reason: Reason, msg: String) = EnterResult.Rejected(reason, msg)

    private fun evaluate(input: GameInput, commit: Boolean): EnterResult {
        val gameNo = nextGameNo
        val gt = def.gameType(input.gameType) ?: return reject(Reason.UNKNOWN_TYPE, "Unknown game type '${input.gameType}'")
        val st = state.copy()
        val totals = totalsArr.copyOf()
        val env = newEnv(gameNo, st, totals)
        val vars = env.vars

        // availability
        if (gt.availableWhen?.let { !(it.ev(env) as Boolean) } == true) {
            return reject(Reason.NOT_AVAILABLE, "Game type '${gt.id}' is not available now")
        }

        // step 1: fields
        vars["gameType.id"] = gt.id
        vars["gameType.group"] = gt.group
        env.ancestors = gt.ancestors
        val res = resolveFields(gt, input.fields, env, lenient = false)
        res.error?.let { return it }
        val effective = res.effective

        // step 1 (cont.): obligations, validations
        for (o in def.obligations) {
            if (st.queues[o.queue]!!.isNotEmpty() && !(o.allowed.ev(env) as Boolean)) {
                return reject(Reason.OBLIGATION, o.message.render(env, lang))
            }
        }
        for (v in def.validations) {
            if (!(v.check.ev(env) as Boolean)) return reject(Reason.VALIDATION, v.message.render(env, lang))
        }

        // steps 2-3: derived, base, value, modifiers, lost, outcome
        for ((id, c) in def.globalDerived) vars[id] = c.ev(env)
        gt.base?.let { vars["base"] = it.ev(env) }
        for ((id, c) in gt.derived) vars[id] = c.ev(env)
        var value = gt.value.ev(env) as Int
        val markers = ArrayList<String>()
        for (f in def.fields) {
            if (f.abbr != null && f.id in effective && effective[f.id] == true) markers.add(f.abbr)
        }
        for (m in def.modifiers) {
            if (m.appliesTo?.let { !(it.ev(env) as Boolean) } == true) continue
            if (m.whenC?.let { !(it.ev(env) as Boolean) } == true) continue
            value = Math.multiplyExact(value, m.factor.ev(env) as Int)
            m.abbr?.let { markers.add(it) }
        }
        vars["value"] = value
        val lost = gt.lost?.let { it.ev(env) as Boolean } ?: false
        vars["lost"] = lost
        val outcome = gt.outcome?.let { it.ev(env) as String } ?: ""
        val badges = def.badges.filter { it.whenC.ev(env) as Boolean }.map { it.text.render(env, lang) }

        // step 4: scoring
        val deltas = IntArray(playerCount)
        val settle = IntArray(playerCount)
        for (e in gt.scoring) {
            if (e.whenC?.let { !(it.ev(env) as Boolean) } == true) continue
            val who = e.who.ev(env) as Int
            for (p in 0 until playerCount) {
                if ((who shr p) and 1 == 0) continue
                vars["target"] = p
                val target = if (e.settle) settle else deltas
                target[p] = Math.addExact(target[p], e.delta.ev(env) as Int)
            }
            vars.remove("target")
        }
        val before = totals.copyOf()
        for (p in 0 until playerCount) totals[p] = Math.addExact(totals[p], deltas[p])

        // step 5: consume obligations
        for (o in def.obligations) {
            val q = st.queues[o.queue]!!
            if (q.isNotEmpty()) q.removeAt(0)
        }

        // steps 6-7: triggers
        val notes = ArrayList<String>()
        for (phase in listOf(false, true)) {
            for (t in def.triggers) {
                if (t.afterTotals != phase) continue
                runTrigger(t, env, st, totals, before, deltas, notes, gameNo)
            }
        }

        // build the result
        val details = detailsOf(gt, effective)
        val result0 = GameResult(
            gameNo, gt, dealerOf(gameNo), effective, value, lost, outcome, deltas, settle, totals.copyOf(), markers, badges, notes, details,
        )
        if (!commit) return EnterResult.Ok(result0)

        // commit
        state = st
        for (p in 0 until playerCount) { totalsArr[p] = totals[p]; settlementArr[p] = Math.addExact(settlementArr[p], settle[p]) }
        val result = result0
        resultList.add(result)

        // step 8: end of sheet
        complete = false
        if (gameNo >= sheetGames) {
            val e2 = newEnv(gameNo, st, totals)
            val cont = def.continueWhile?.let { it.ev(e2) as Boolean } ?: false
            val max = minOf(MAX_GAMES, def.maxGames?.let { it.ev(e2) as Int } ?: (sheetGames + 60))
            complete = !(cont && gameNo < max)
        }
        return EnterResult.Ok(result)
    }

    private fun detailsOf(gt: GameTypeDef, effective: Map<String, Any>): String {
        val parts = ArrayList<String>()
        for (f in def.fields) {
            if (!f.showInSheet || f.id !in effective) continue
            val v = effective[f.id]!!
            val abbr = f.abbr ?: ""
            when (f.type) {
                FieldType.ENUM -> parts.add(f.options.first { it.id == v }.label.get(lang))
                FieldType.INT -> parts.add("$abbr$v")
                FieldType.PLAYER -> if ((v as Int) >= 0) parts.add("$abbr${v + 1}")
                FieldType.PLAYER_SET -> {
                    val mask = v as Int
                    if (mask != 0) parts.add(abbr + (0 until playerCount).filter { (mask shr it) and 1 == 1 }.joinToString(",") { "${it + 1}" })
                }
                FieldType.BOOL -> {}
            }
        }
        return parts.joinToString(" ")
    }

    /** Applicability, activity and effective value of one field for a game type. */
    class FieldStatus(val field: Field, val applies: Boolean, val enabled: Boolean, val value: Any)

    private class Resolution(val effective: LinkedHashMap<String, Any>, val status: List<FieldStatus>, val error: EnterResult.Rejected?)

    /**
     * Resolves the effective value of every field (spec section 5) and stores it in [env].
     * Strict mode rejects invalid input; lenient mode ignores it (used for the entry form).
     */
    private fun resolveFields(gt: GameTypeDef, given: Map<String, Any>, env: Env, lenient: Boolean): Resolution {
        val vars = env.vars
        val known = def.fields.map { it.id }.toSet()
        if (!lenient) for (k in given.keys) if (k !in known) return Resolution(LinkedHashMap(), emptyList(), reject(Reason.INVALID_FIELD, "Unknown field '$k'"))
        val effective = LinkedHashMap<String, Any>()
        val status = ArrayList<FieldStatus>()
        val activeMask = vars["active"] as Int
        val allMask = vars["all"] as Int
        fun bad(f: Field, msg: String = "Invalid value for field '${f.id}'") = Resolution(effective, status, reject(Reason.INVALID_FIELD, msg))
        for (f in def.fields) {
            val applies = f.appliesTo?.let { it.ev(env) as Boolean } ?: true
            var enabled = false
            var value: Any = f.default
            if (!applies) {
                if (!lenient && f.id in given) return bad(f, "Field '${f.id}' does not apply to '${gt.id}'")
            } else {
                enabled = f.enabledWhen?.let { it.ev(env) as Boolean } ?: true
                if (enabled) {
                    val g = given[f.id]
                    val pool = if (f.from == "active") activeMask else allMask
                    when (f.type) {
                        FieldType.BOOL -> if (g is Boolean) value = g else if (g != null && !lenient) return bad(f)
                        FieldType.INT -> if (g is Int && g >= f.min && g <= f.max) value = g else if (g != null && !lenient) return bad(f)
                        FieldType.ENUM -> if (g is String && f.options.any { it.id == g }) value = g else if (g != null && !lenient) return bad(f)
                        FieldType.PLAYER -> {
                            if (g is Int && g >= 0 && g < playerCount && (pool shr g) and 1 == 1) value = g
                            else if (g != null && !lenient) return bad(f)
                            else if (g == null && !f.optional && !lenient) {
                                return Resolution(effective, status, reject(Reason.INVALID_FIELD, "Field '${f.id}' is required"))
                            }
                        }
                        FieldType.PLAYER_SET -> if (g != null) {
                            var mask = 0
                            var ok = g is Collection<*>
                            if (g is Collection<*>) for (x in g) {
                                if (x is Int && x >= 0 && x < playerCount && (pool shr x) and 1 == 1) mask = mask or (1 shl x) else ok = false
                            }
                            if (ok) value = mask else if (!lenient) return bad(f)
                        }
                    }
                }
                effective[f.id] = value
            }
            status.add(FieldStatus(f, applies, enabled, value))
            vars[f.id] = value
            if (f.type == FieldType.ENUM) {
                val opt = f.options.first { it.id == value }
                for ((k, v) in opt.props) vars["${f.id}.$k"] = v
            }
        }
        return Resolution(effective, status, null)
    }

    /** Field states for the entry form of [gameTypeId] with the values chosen so far (lenient). */
    fun fieldStatus(gameTypeId: String, given: Map<String, Any>): List<FieldStatus> {
        val gt = def.gameType(gameTypeId) ?: return emptyList()
        val env = newEnv(nextGameNo, state, totalsArr)
        env.vars["gameType.id"] = gt.id
        env.vars["gameType.group"] = gt.group
        env.ancestors = gt.ancestors
        return try { resolveFields(gt, given, env, lenient = true).status } catch (_: EvalError) { emptyList() }
    }

    /** Evaluates a game exactly like [enter] but does not change the table. */
    fun preview(input: GameInput): EnterResult {
        if (complete) return EnterResult.Rejected(Reason.SHEET_FULL, "The sheet is complete")
        return try { evaluate(input, commit = false) } catch (e: EvalError) {
            EnterResult.Rejected(Reason.EVAL_ERROR, e.message ?: "Evaluation error")
        } catch (e: ArithmeticException) {
            EnterResult.Rejected(Reason.EVAL_ERROR, "Arithmetic error")
        }
    }

    private class Pending(val action: ActionC, val args: List<Any>)

    private fun runTrigger(
        t: TriggerDef,
        env: Env,
        st: StateStore,
        totals: IntArray,
        before: IntArray,
        deltas: IntArray,
        notes: MutableList<String>,
        gameNo: Int,
    ) {
        // snapshot: refresh totals and state in the environment
        env.vars["total"] = totals.copyOf()
        env.vars["totalBefore"] = before.copyOf()
        putState(env, st, gameNo)
        val pending = ArrayList<Pending>()
        val range = if (t.foreachVar != null) 0 until playerCount else 0..0
        for (p in range) {
            if (t.foreachVar != null) env.vars[t.foreachVar] = p
            if (t.whenC?.let { !(it.ev(env) as Boolean) } == true) continue
            for (a in t.actions) pending.add(Pending(a, a.args.map { it.ev(env) }))
        }
        if (t.foreachVar != null) env.vars.remove(t.foreachVar)
        for (pd in pending) apply(pd, st, totals, deltas, notes, gameNo)
    }

    private fun apply(pd: Pending, st: StateStore, totals: IntArray, deltas: IntArray, notes: MutableList<String>, gameNo: Int) {
        val a = pd.args
        when (pd.action.kind) {
            "adjust" -> {
                val p = a[0] as Int
                if (p < 0 || p >= playerCount) throw EvalError("adjust: Spieler außerhalb des Tischs")
                val d = a[1] as Int
                totals[p] = Math.addExact(totals[p], d)
                deltas[p] = Math.addExact(deltas[p], d)
                val text = a[2] as String
                if (text !in notes) notes.add(text)
            }
            "counterSet" -> st.counters[pd.action.state!!] = a[0] as Int
            "counterAdd" -> st.counters[pd.action.state!!] = Math.addExact(st.counters[pd.action.state!!] ?: 0, a[0] as Int)
            "queuePush" -> {
                val q = st.queues[pd.action.state!!]!!
                if (q.size >= MAX_QUEUE) throw EvalError("Warteschlange voll")
                val player = if (a.size > 1) a[1] as Int else -1
                q.add(QItem(a[0] as String, player))
            }
            "queueClear" -> st.queues[pd.action.state!!]!!.clear()
            "windowsAdd" -> {
                val len = a[0] as Int
                val factor = a[1] as Int
                if (len < 1 || factor < 1) throw EvalError("windows.add: Länge und Faktor müssen >= 1 sein")
                val list = st.windows[pd.action.state!!]!!
                if (list.size >= MAX_WINDOWS) throw EvalError("Zu viele Blöcke")
                val lastEnd = list.maxOfOrNull { it.start + it.length } ?: 0
                list.add(Win(maxOf(gameNo + 1, lastEnd), len, factor))
            }
            else -> throw EvalError("Unbekannte Aktion ${pd.action.kind}")
        }
    }

    companion object {
        const val MAX_GAMES = 240
        const val MAX_QUEUE = 50
        const val MAX_WINDOWS = 100

        /** Replays inputs; returns the engine and the first rejection (index, result) if any. */
        fun replay(def: Definition, names: List<String>, inputs: List<GameInput>, lang: String = "en"): Pair<TableEngine, Pair<Int, EnterResult.Rejected>?> {
            val engine = TableEngine(def, names, lang)
            for ((i, g) in inputs.withIndex()) {
                val r = engine.enter(g)
                if (r is EnterResult.Rejected) return engine to (i to r)
            }
            return engine to null
        }
    }
}
