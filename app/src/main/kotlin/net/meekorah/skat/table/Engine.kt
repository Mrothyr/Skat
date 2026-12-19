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
    val deltas: IntArray,
    val totalsAfter: IntArray,
    /** Abbreviations of active bool fields and applied modifiers. */
    val markers: List<String>,
    val badges: List<String>,
    val notes: List<String>,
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
    private val resultList = ArrayList<GameResult>()
    private var complete = false

    val totals: List<Int> get() = totalsArr.toList()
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
            evaluate(input)
        } catch (e: EvalError) {
            EnterResult.Rejected(Reason.EVAL_ERROR, e.message ?: "Evaluation error")
        } catch (e: ArithmeticException) {
            EnterResult.Rejected(Reason.EVAL_ERROR, "Arithmetic error")
        }
    }

    private fun reject(reason: Reason, msg: String) = EnterResult.Rejected(reason, msg)

    private fun evaluate(input: GameInput): EnterResult {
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
        val known = def.fields.map { it.id }.toSet()
        for (k in input.fields.keys) if (k !in known) return reject(Reason.INVALID_FIELD, "Unknown field '$k'")
        val effective = LinkedHashMap<String, Any>()
        val activeMask = vars["active"] as Int
        val allMask = vars["all"] as Int
        for (f in def.fields) {
            val applies = f.appliesTo?.let { it.ev(env) as Boolean } ?: true
            var value: Any = f.default
            if (!applies) {
                if (f.id in input.fields) return reject(Reason.INVALID_FIELD, "Field '${f.id}' does not apply to '${gt.id}'")
            } else {
                val enabled = f.enabledWhen?.let { it.ev(env) as Boolean } ?: true
                if (enabled) {
                    val given = input.fields[f.id]
                    val pool = if (f.from == "active") activeMask else allMask
                    when (f.type) {
                        FieldType.BOOL -> if (given != null) value = given as? Boolean ?: return badField(f)
                        FieldType.INT -> if (given != null) {
                            val n = given as? Int ?: return badField(f)
                            if (n < f.min || n > f.max) return badField(f)
                            value = n
                        }
                        FieldType.ENUM -> if (given != null) {
                            val s = given as? String ?: return badField(f)
                            if (f.options.none { it.id == s }) return badField(f)
                            value = s
                        }
                        FieldType.PLAYER -> if (given == null) {
                            if (!f.optional) return reject(Reason.INVALID_FIELD, "Field '${f.id}' is required")
                        } else {
                            val p = given as? Int ?: return badField(f)
                            if (p < 0 || p >= playerCount || (pool shr p) and 1 == 0) return badField(f)
                            value = p
                        }
                        FieldType.PLAYER_SET -> if (given != null) {
                            val items = (given as? Collection<*>) ?: return badField(f)
                            var mask = 0
                            for (x in items) {
                                val p = x as? Int ?: return badField(f)
                                if (p < 0 || p >= playerCount || (pool shr p) and 1 == 0) return badField(f)
                                mask = mask or (1 shl p)
                            }
                            value = mask
                        }
                    }
                }
                effective[f.id] = value
            }
            vars[f.id] = value
            if (f.type == FieldType.ENUM) {
                val opt = f.options.first { it.id == value }
                for ((k, v) in opt.props) vars["${f.id}.$k"] = v
            }
        }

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
        for (e in gt.scoring) {
            if (e.whenC?.let { !(it.ev(env) as Boolean) } == true) continue
            val who = e.who.ev(env) as Int
            for (p in 0 until playerCount) {
                if ((who shr p) and 1 == 0) continue
                vars["target"] = p
                deltas[p] = Math.addExact(deltas[p], e.delta.ev(env) as Int)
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

        // commit
        state = st
        for (p in 0 until playerCount) totalsArr[p] = totals[p]
        val result = GameResult(
            gameNo, gt, dealerOf(gameNo), effective, value, lost, outcome, deltas, totals.copyOf(), markers, badges, notes,
        )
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

    private fun badField(f: Field) = reject(Reason.INVALID_FIELD, "Invalid value for field '${f.id}'")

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
