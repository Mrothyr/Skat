package net.meekorah.skat.table

import java.util.Locale

/** Localized text: language code -> text (spec section 2). */
class LText(val map: Map<String, String>) {
    fun get(lang: String): String =
        map[lang] ?: map["en"] ?: map["de"] ?: map.values.first()

    fun get(locale: Locale = Locale.getDefault()): String = get(locale.language)
}

/** Text with `{expr}` placeholders (spec section 10), one template per language. */
class LTemplate(private val byLang: Map<String, List<Any>>) {
    fun render(env: Env, lang: String): String {
        val parts = byLang[lang] ?: byLang["en"] ?: byLang["de"] ?: byLang.values.first()
        val sb = StringBuilder()
        for (part in parts) {
            when (part) {
                is String -> sb.append(part)
                is Compiled -> try {
                    val v = part.ev(env)
                    if (part.type == T.PLAYER) {
                        sb.append(if ((v as Int) < 0) "" else env.names.getOrElse(v) { "" })
                    } else sb.append(v.toString())
                } catch (_: EvalError) {
                    // display only: leave the placeholder empty
                }
            }
        }
        return sb.toString()
    }
}

enum class FieldType { BOOL, INT, ENUM, PLAYER, PLAYER_SET }

class Option(val id: String, val label: LText, val props: Map<String, Any>)

class Field(
    val id: String,
    val type: FieldType,
    val min: Int,
    val max: Int,
    val options: List<Option>,
    val from: String,
    val optional: Boolean,
    val default: Any,
    val label: LText,
    val help: LText?,
    val abbr: String?,
    val showInSheet: Boolean,
    val appliesTo: Compiled?,
    val enabledWhen: Compiled?,
) {
    val valueType: T = when (type) {
        FieldType.BOOL -> T.BOOL
        FieldType.INT -> T.INT
        FieldType.ENUM -> T.TEXT
        FieldType.PLAYER -> T.PLAYER
        FieldType.PLAYER_SET -> T.SET
    }
}

/** [settle]: the points go to the end-of-sheet settlement (Abrechnung) instead of the running sheet. */
class ScoreEntry(val id: String, val who: Compiled, val whenC: Compiled?, val delta: Compiled, val settle: Boolean = false)

class GameTypeDef(
    val id: String,
    val name: LText,
    val group: String,
    val ancestors: Set<String>,
    val base: Compiled?,
    val derived: List<Pair<String, Compiled>>,
    val value: Compiled,
    val lost: Compiled?,
    val outcome: Compiled?,
    val scoring: List<ScoreEntry>,
    val availableWhen: Compiled?,
)

class ModifierDef(
    val id: String,
    val name: LText,
    val abbr: String?,
    val appliesTo: Compiled?,
    val whenC: Compiled?,
    val factor: Compiled,
)

enum class StateKind { COUNTER, QUEUE, WINDOWS }

class StateDecl(val id: String, val kind: StateKind, val initial: Int)

class ActionC(val kind: String, val state: String?, val args: List<Compiled>)

class TriggerDef(
    val id: String,
    val afterTotals: Boolean,
    val foreachVar: String?,
    val whenC: Compiled?,
    val actions: List<ActionC>,
)

class ObligationDef(val id: String, val queue: String, val allowed: Compiled, val message: LTemplate)
class ValidationDef(val id: String, val check: Compiled, val message: LTemplate)
class BadgeDef(val whenC: Compiled, val text: LTemplate)

class Definition(
    val id: String,
    val version: String,
    val name: LText,
    val description: LText?,
    val minPlayers: Int,
    val maxPlayers: Int,
    val dealerIndex: Compiled,
    val sitsOut: Compiled,
    val sheetGames: Compiled,
    val continueWhile: Compiled?,
    val maxGames: Compiled?,
    val fields: List<Field>,
    val globalDerived: List<Pair<String, Compiled>>,
    val gameTypes: List<GameTypeDef>,
    val modifiers: List<ModifierDef>,
    val state: List<StateDecl>,
    val triggers: List<TriggerDef>,
    val obligations: List<ObligationDef>,
    val validations: List<ValidationDef>,
    val badges: List<BadgeDef>,
    val legend: LText?,
) {
    fun gameType(id: String): GameTypeDef? = gameTypes.firstOrNull { it.id == id }
}

// ------------------------------------------------------------------ loader

object DefinitionLoader {
    const val MAX_BYTES = 256 * 1024
    private val IDENT = Regex("^[a-z][A-Za-z0-9]*$")
    private val DEF_ID = Regex("^[a-z0-9-]+$")
    private val SEMVER = Regex("^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$")
    private val LANG = Regex("^[a-z]{2,3}(-[A-Za-z0-9]+)*$")
    private val TYPE_KEYS = setOf(
        "id", "name", "description", "group", "abstract", "extends", "base", "derived", "value",
        "lost", "outcome", "scoring", "availableWhen",
    )
    private val RESERVED = setOf(
        "playerCount", "index", "gameNo", "sheetGames", "dealer", "all", "active", "gameType", "base",
        "value", "lost", "target", "total", "totalBefore", "true", "false", "in",
        "int", "abs", "min", "max", "ceilDiv", "digitsEqual", "isSet", "set", "except", "count", "has", "isA",
        "label", "any", "every", "countIf", "adjust",
    )

    fun load(bytes: ByteArray): Definition {
        if (bytes.size > MAX_BYTES) throw DefinitionError("Datei größer als 256 KiB")
        val json = try { Json.parse(bytes) } catch (e: JsonException) { throw DefinitionError("JSON: ${e.message}") }
        return load(json)
    }

    fun load(text: String): Definition = load(text.toByteArray(Charsets.UTF_8))

    fun load(json: JsonValue): Definition {
        val root = O(json as? JObject ?: throw DefinitionError("Wurzel muss ein Objekt sein"), "Definition")
        return Builder(root).build()
    }

    // ---- strict JSON reader

    private class O(val o: JObject, val path: String) {
        private val seen = HashSet<String>()
        fun fail(msg: String): Nothing = throw DefinitionError("$path: $msg")
        fun raw(k: String): JsonValue? { seen.add(k); return o.members[k] }
        fun has(k: String) = o.members.containsKey(k)
        fun str(k: String): String? = raw(k)?.let { (it as? JString)?.value ?: fail("'$k' muss ein Text sein") }
        fun reqStr(k: String) = str(k) ?: fail("'$k' fehlt")
        fun int(k: String): Int? = raw(k)?.let { (it as? JInt)?.value ?: fail("'$k' muss eine Ganzzahl sein") }
        fun bool(k: String): Boolean? = raw(k)?.let { (it as? JBool)?.value ?: fail("'$k' muss true/false sein") }
        fun obj(k: String): O? = raw(k)?.let { O(it as? JObject ?: fail("'$k' muss ein Objekt sein"), "$path.$k") }
        fun reqObj(k: String) = obj(k) ?: fail("'$k' fehlt")
        fun arr(k: String): List<JsonValue>? = raw(k)?.let { (it as? JArray)?.items ?: fail("'$k' muss eine Liste sein") }
        fun objs(k: String): List<O> = (arr(k) ?: emptyList()).mapIndexed { i, v ->
            val o = v as? JObject ?: fail("'$k[$i]' muss ein Objekt sein")
            O(o, "$path.$k[${(o.members["id"] as? JString)?.value ?: i}]")
        }
        fun strings(k: String): List<String> =
            (arr(k) ?: emptyList()).map { (it as? JString)?.value ?: fail("'$k' enthält Nicht-Text") }
        fun text(k: String): LText? = raw(k)?.let { parseText(it, "$path.$k") }
        fun reqText(k: String) = text(k) ?: fail("'$k' fehlt")
        fun ident(k: String): String {
            val v = reqStr(k)
            if (!IDENT.matches(v)) fail("'$k' = '$v' ist keine gültige Kennung")
            return v
        }
        fun done() {
            for (k in o.members.keys) if (k !in seen) fail("Unbekannter Schlüssel '$k'")
        }
    }

    private fun parseText(v: JsonValue, path: String): LText {
        val o = v as? JObject ?: throw DefinitionError("$path: lokalisierter Text erwartet")
        if (o.members.isEmpty()) throw DefinitionError("$path: lokalisierter Text ist leer")
        val m = LinkedHashMap<String, String>()
        for ((k, x) in o.members) {
            if (!LANG.matches(k)) throw DefinitionError("$path: ungültiges Sprachkürzel '$k'")
            m[k] = (x as? JString)?.value ?: throw DefinitionError("$path.$k: Text erwartet")
        }
        return LText(m)
    }

    private class Builder(val root: O) {
        val names = HashSet<String>() // global namespace: fields, derived, state

        fun claim(id: String, where_: String) {
            if (id in RESERVED) throw DefinitionError("$where_: Name '$id' ist reserviert")
            if (!names.add(id)) throw DefinitionError("$where_: Name '$id' ist doppelt vergeben")
        }

        fun build(): Definition {
            if (root.int("schema") != 2) root.fail("schema muss 2 sein")
            val id = root.reqStr("id")
            if (!DEF_ID.matches(id)) root.fail("ungültige id")
            val version = root.reqStr("version")
            if (!SEMVER.matches(version)) root.fail("version muss x.y.z sein")
            val name = root.reqText("name")
            val description = root.text("description")

            // table / sheet
            val table = root.reqObj("table")
            val pl = table.reqObj("players")
            val minP = pl.int("min") ?: pl.fail("min fehlt")
            val maxP = pl.int("max") ?: pl.fail("max fehlt")
            if (minP < 2 || maxP > 8 || minP > maxP) pl.fail("2 <= min <= max <= 8 erwartet")
            pl.done()
            val dl = table.reqObj("dealer")
            val tableScope = Scope(mapOf("playerCount" to T.INT, "index" to T.INT))
            val dealerIndex = Expr.compile(dl.reqStr("index"), tableScope, T.INT)
            val sitsOut = Expr.compile(dl.reqStr("sitsOut"), tableScope, T.BOOL)
            dl.done()
            table.done()

            val sheet = root.reqObj("sheet")
            val sheetGames = Expr.compile(sheet.reqStr("games"), Scope(mapOf("playerCount" to T.INT)), T.INT)
            val continueSrc = sheet.str("continueWhile")
            val maxGamesSrc = sheet.str("maxGames")
            sheet.done()

            // state
            val stateDecls = ArrayList<StateDecl>()
            val statePaths = LinkedHashMap<String, T>()
            for (s in root.objs("state")) {
                val sid = s.ident("id")
                claim(sid, s.path)
                val kind = when (val t = s.reqStr("type")) {
                    "counter" -> StateKind.COUNTER
                    "queue" -> StateKind.QUEUE
                    "windows" -> StateKind.WINDOWS
                    else -> s.fail("unbekannter Typ '$t'")
                }
                val initial = s.int("initial")
                val policy = s.str("policy")
                s.text("description")
                if (kind == StateKind.WINDOWS && policy != "queue") s.fail("windows braucht policy 'queue'")
                if (kind != StateKind.WINDOWS && policy != null) s.fail("policy nur bei windows")
                if (kind != StateKind.COUNTER && initial != null) s.fail("initial nur bei counter")
                s.done()
                stateDecls.add(StateDecl(sid, kind, initial ?: 0))
                when (kind) {
                    StateKind.COUNTER -> statePaths["$sid.value"] = T.INT
                    StateKind.QUEUE -> {
                        statePaths["$sid.length"] = T.INT
                        statePaths["$sid.head.text"] = T.TEXT
                        statePaths["$sid.head.player"] = T.PLAYER
                    }
                    StateKind.WINDOWS -> {
                        statePaths["$sid.active"] = T.BOOL
                        statePaths["$sid.factor"] = T.INT
                    }
                }
            }

            // game type ids (needed by isA before anything else is compiled)
            val typeRaw = LinkedHashMap<String, O>()
            for (g in root.objs("gameTypes")) {
                val gid = g.ident("id")
                for (k in g.o.members.keys) if (k !in TYPE_KEYS) g.fail("Unbekannter Schlüssel '$k'")
                if (typeRaw.put(gid, g) != null) g.fail("Spielart '$gid' doppelt")
            }
            if (typeRaw.isEmpty()) root.fail("mindestens eine Spielart nötig")
            val typeIds = typeRaw.keys.toSet()

            val general = LinkedHashMap<String, T>().apply {
                put("playerCount", T.INT); put("gameNo", T.INT); put("sheetGames", T.INT)
                put("dealer", T.PLAYER); put("all", T.SET); put("active", T.SET)
                putAll(statePaths)
            }
            val gameTypeVars = mapOf("gameType.id" to T.TEXT, "gameType.group" to T.TEXT)
            val sApplies = Scope(mapOf("playerCount" to T.INT) + gameTypeVars, emptySet(), typeIds, true)

            // fields
            val fields = ArrayList<Field>()
            val fieldTypes = LinkedHashMap<String, T>()
            for (f in root.objs("fields")) {
                val fid = f.ident("id")
                claim(fid, f.path)
                val type = when (val t = f.reqStr("type")) {
                    "bool" -> FieldType.BOOL
                    "int" -> FieldType.INT
                    "enum" -> FieldType.ENUM
                    "player" -> FieldType.PLAYER
                    "playerSet" -> FieldType.PLAYER_SET
                    else -> f.fail("unbekannter Feldtyp '$t'")
                }
                val label = f.reqText("label")
                val help = f.text("help")
                f.text("description")
                val abbr = f.str("abbr")
                if (abbr != null && (abbr.isEmpty() || abbr.length > 4)) f.fail("abbr hat 1 bis 4 Zeichen")
                val showInSheet = f.bool("showInSheet") ?: false
                if (showInSheet && type == FieldType.BOOL) f.fail("showInSheet nicht bei bool (abbr nutzen)")
                val min = f.int("min")
                val max = f.int("max")
                if (type == FieldType.INT) {
                    if (min == null || max == null || min > max) f.fail("int braucht min <= max")
                } else if (min != null || max != null) f.fail("min/max nur bei int")
                val options = ArrayList<Option>()
                val optionsRaw = f.raw("options")
                if (type == FieldType.ENUM) {
                    val list = (optionsRaw as? JArray)?.items ?: f.fail("enum braucht options")
                    if (list.isEmpty()) f.fail("options ist leer")
                    for ((i, ov) in list.withIndex()) {
                        val oo = O(ov as? JObject ?: f.fail("options[$i] muss ein Objekt sein"), "${f.path}.options[$i]")
                        val oid = oo.ident("id")
                        if (options.any { it.id == oid }) oo.fail("Option '$oid' doppelt")
                        val olabel = oo.reqText("label")
                        oo.text("description")
                        val props = LinkedHashMap<String, Any>()
                        oo.obj("props")?.let { po ->
                            for ((k, v) in po.o.members) {
                                if (!IDENT.matches(k)) po.fail("ungültiger Name '$k'")
                                props[k] = when (v) {
                                    is JInt -> v.value
                                    is JString -> v.value
                                    is JBool -> v.value
                                    else -> po.fail("props.$k muss Zahl, Text oder bool sein")
                                }
                            }
                            po.raw("")
                        }
                        oo.done()
                        options.add(Option(oid, olabel, props))
                    }
                    val first = options.first().props
                    for (opt in options) {
                        if (opt.props.keys != first.keys) f.fail("alle Optionen brauchen dieselben props")
                        for (k in first.keys) if (opt.props[k]!!::class != first[k]!!::class) f.fail("props.$k hat verschiedene Typen")
                    }
                } else if (optionsRaw != null) f.fail("options nur bei enum")
                val from = f.str("from")
                if (type == FieldType.PLAYER && from == null) f.fail("player braucht from")
                if (from != null && from != "active" && from != "all") f.fail("from muss active oder all sein")
                if (from != null && type != FieldType.PLAYER && type != FieldType.PLAYER_SET) f.fail("from nur bei player/playerSet")
                val optional = f.bool("optional") ?: false
                if (optional && type != FieldType.PLAYER) f.fail("optional nur bei player")
                val defRaw = f.raw("default")
                val default: Any = when (type) {
                    FieldType.BOOL -> if (defRaw == null) false else (defRaw as? JBool)?.value ?: f.fail("default muss bool sein")
                    FieldType.INT -> if (defRaw == null) min!! else {
                        val d = (defRaw as? JInt)?.value ?: f.fail("default muss int sein")
                        if (d < min!! || d > max!!) f.fail("default außerhalb von min/max")
                        d
                    }
                    FieldType.ENUM -> if (defRaw == null) options.first().id else {
                        val d = (defRaw as? JString)?.value ?: f.fail("default muss eine Options-Id sein")
                        if (options.none { it.id == d }) f.fail("default '$d' ist keine Option")
                        d
                    }
                    FieldType.PLAYER -> { if (defRaw != null) f.fail("player hat keinen default"); -1 }
                    FieldType.PLAYER_SET -> { if (defRaw != null) f.fail("playerSet hat keinen default"); 0 }
                }
                val applies = f.str("appliesTo")?.let { Expr.compile(it, sApplies, T.BOOL) }
                val enabledScope = Scope(
                    mapOf("playerCount" to T.INT) + gameTypeVars + statePaths + fieldTypes,
                    emptySet(), typeIds, true,
                )
                val enabled = f.str("enabledWhen")?.let { Expr.compile(it, enabledScope, T.BOOL) }
                f.done()
                val field = Field(fid, type, min ?: 0, max ?: 0, options, from ?: "all", optional, default, label, help, abbr, showInSheet, applies, enabled)
                fields.add(field)
                fieldTypes[fid] = field.valueType
                for (opt in options) for ((k, v) in opt.props) {
                    fieldTypes["$fid.$k"] = when (v) { is Int -> T.INT; is Boolean -> T.BOOL; else -> T.TEXT }
                }
            }

            // scopes for game level expressions
            val availScope = Scope(general, setOf("total"), typeIds, false)
            val checkTypes = LinkedHashMap(general).apply { putAll(gameTypeVars); putAll(fieldTypes) }
            val checkScope = Scope(checkTypes, setOf("total"), typeIds, true)

            // global derived
            val globalDerived = ArrayList<Pair<String, Compiled>>()
            var gScope = checkScope
            for (d in root.objs("derived")) {
                val did = d.ident("id")
                claim(did, d.path)
                val c = Expr.compile(d.reqStr("expr"), gScope)
                d.done()
                globalDerived.add(did to c)
                gScope = gScope.withVar(did, c.type)
            }
            val globalScope = gScope
            val withResult = globalScope.withVar("value", T.INT).withVar("lost", T.BOOL)

            // modifiers
            val modifiers = ArrayList<ModifierDef>()
            for (m in root.objs("modifiers")) {
                val mid = m.ident("id")
                val mname = m.reqText("name")
                m.text("description")
                val abbr = m.str("abbr")
                val applies = m.str("appliesTo")?.let { Expr.compile(it, sApplies, T.BOOL) }
                val whenC = m.str("when")?.let { Expr.compile(it, globalScope, T.BOOL) }
                val factor = Expr.compile(m.reqStr("factor"), globalScope, T.INT)
                m.done()
                modifiers.add(ModifierDef(mid, mname, abbr, applies, whenC, factor))
            }

            fun scoring(list: List<O>, scope: Scope): List<ScoreEntry> {
                val deltaScope = scope.withVar("target", T.PLAYER)
                return list.map { e ->
                    val eid = e.ident("id")
                    e.text("description")
                    val who = Expr.compile(e.reqStr("who"), scope, T.SET)
                    val whenC = e.str("when")?.let { Expr.compile(it, scope, T.BOOL) }
                    val delta = Expr.compile(e.reqStr("delta"), deltaScope, T.INT)
                    val settle = when (val into = e.str("into") ?: "sheet") {
                        "sheet" -> false
                        "settlement" -> true
                        else -> e.fail("into muss sheet oder settlement sein, nicht '$into'")
                    }
                    e.done()
                    ScoreEntry(eid, who, whenC, delta, settle)
                }
            }

            val globalScoringRaw = if (root.has("scoring")) root.objs("scoring") else null
            if (globalScoringRaw != null && globalScoringRaw.isEmpty()) root.fail("scoring ist leer")
            val globalScoring = globalScoringRaw?.let { scoring(it, withResult) }

            // game types: resolve inheritance, then compile
            val resolved = HashMap<String, Map<String, JsonValue>>()
            val chains = HashMap<String, Set<String>>()
            fun resolve(gid: String, stack: List<String>): Map<String, JsonValue> {
                resolved[gid]?.let { return it }
                if (gid in stack) throw DefinitionError("Vererbungszyklus: ${(stack + gid).joinToString(" -> ")}")
                val g = typeRaw[gid]!!
                val parentId = g.str("extends")
                val own = LinkedHashMap(g.o.members)
                own.remove("id")
                own.remove("extends")
                val merged = LinkedHashMap<String, JsonValue>()
                var chain = setOf(gid)
                if (parentId != null) {
                    if (parentId !in typeRaw) g.fail("extends: unbekannte Spielart '$parentId'")
                    merged.putAll(resolve(parentId, stack + gid))
                    merged.remove("abstract")
                    chain = chain + chains[parentId]!!
                }
                merged.putAll(own)
                chains[gid] = chain
                resolved[gid] = merged
                return merged
            }
            for (gid in typeRaw.keys) resolve(gid, emptyList())

            val gameTypes = ArrayList<GameTypeDef>()
            for ((gid, g) in typeRaw) {
                val m = O(JObject(LinkedHashMap(resolved[gid]!!)), g.path)
                val isAbstract = m.bool("abstract") ?: false
                if (isAbstract) continue
                val gname = m.text("name") ?: m.fail("name fehlt")
                m.text("description")
                val group = m.reqStr("group")
                if (!IDENT.matches(group)) m.fail("group '$group' ist keine gültige Kennung")
                val avail = m.str("availableWhen")?.let { Expr.compile(it, availScope, T.BOOL) }
                var tScope = globalScope
                val baseC = m.str("base")?.let { Expr.compile(it, globalScope, T.INT) }
                if (baseC != null) tScope = tScope.withVar("base", T.INT)
                val tDerived = ArrayList<Pair<String, Compiled>>()
                for (dv in m.arr("derived") ?: emptyList()) {
                    val d = O(dv as? JObject ?: m.fail("derived muss Objekte enthalten"), "${m.path}.derived")
                    val did = d.ident("id")
                    if (did in tScope.types || did in RESERVED) d.fail("Name '$did' ist schon vergeben")
                    val c = Expr.compile(d.reqStr("expr"), tScope)
                    d.done()
                    tDerived.add(did to c)
                    tScope = tScope.withVar(did, c.type)
                }
                val valueC = Expr.compile(m.str("value") ?: m.fail("value fehlt"), tScope, T.INT)
                val lostScope = tScope.withVar("value", T.INT)
                val lostC = m.str("lost")?.let { Expr.compile(it, lostScope, T.BOOL) }
                val outcomeC = m.str("outcome")?.let { Expr.compile(it, lostScope.withVar("lost", T.BOOL), T.TEXT) }
                val ownScoring = if (m.has("scoring")) {
                    val items = (m.raw("scoring") as? JArray)?.items ?: m.fail("scoring muss eine Liste sein")
                    if (items.isEmpty()) m.fail("scoring ist leer")
                    scoring(
                        items.mapIndexed { i, v -> O(v as? JObject ?: m.fail("scoring[$i] ungültig"), "${m.path}.scoring[$i]") },
                        tScope.withVar("value", T.INT).withVar("lost", T.BOOL),
                    )
                } else null
                val sc = ownScoring ?: globalScoring ?: m.fail("weder eigene noch globale Wertung")
                m.done()
                gameTypes.add(GameTypeDef(gid, gname, group, chains[gid]!!, baseC, tDerived, valueC, lostC, outcomeC, sc, avail))
            }
            if (gameTypes.isEmpty()) root.fail("mindestens eine nicht abstrakte Spielart nötig")

            // triggers
            val triggerBase = Scope(withResult.types, setOf("total", "totalBefore"), typeIds, true)
            val triggers = ArrayList<TriggerDef>()
            for (t in root.objs("triggers")) {
                val tid = t.ident("id")
                t.text("description")
                val afterTotals = when (t.reqStr("on")) {
                    "afterScore" -> false
                    "afterTotals" -> true
                    else -> t.fail("on muss afterScore oder afterTotals sein")
                }
                val fe = t.str("foreach")
                if (fe != null && (!IDENT.matches(fe) || fe in triggerBase.types || fe in RESERVED)) t.fail("ungültige Laufvariable '$fe'")
                val sc = if (fe != null) triggerBase.withVar(fe, T.PLAYER) else triggerBase
                val whenC = t.str("when")?.let { Expr.compile(it, sc, T.BOOL) }
                val acts = t.strings("do")
                if (acts.isEmpty()) t.fail("do ist leer")
                val actions = acts.map { compileAction(it, sc, stateDecls) }
                t.done()
                triggers.add(TriggerDef(tid, afterTotals, fe, whenC, actions))
            }

            // obligations / validations / display
            val obligations = root.objs("obligations").map { o ->
                val oid = o.ident("id")
                o.text("description")
                val q = o.reqStr("queue")
                if (stateDecls.none { it.id == q && it.kind == StateKind.QUEUE }) o.fail("queue '$q' ist keine Warteschlange")
                val allowed = Expr.compile(o.reqStr("allowed"), checkScope, T.BOOL)
                val msg = template(o.reqText("message"), availScope, o)
                o.done()
                ObligationDef(oid, q, allowed, msg)
            }
            val validations = root.objs("validations").map { v ->
                val vid = v.ident("id")
                v.text("description")
                val check = Expr.compile(v.reqStr("check"), checkScope, T.BOOL)
                val msg = template(v.reqText("message"), checkScope, v)
                v.done()
                ValidationDef(vid, check, msg)
            }
            val badges = ArrayList<BadgeDef>()
            root.obj("display")?.let { d ->
                for (b in d.objs("badges")) {
                    val w = Expr.compile(b.reqStr("when"), withResult, T.BOOL)
                    val tx = template(b.reqText("text"), withResult, b)
                    b.done()
                    badges.add(BadgeDef(w, tx))
                }
                d.done()
            }
            val legend = root.text("legend")

            val sheetScope = Scope(general, setOf("total"), typeIds, false)
            val cont = continueSrc?.let { Expr.compile(it, sheetScope, T.BOOL) }
            val maxG = maxGamesSrc?.let { Expr.compile(it, sheetScope, T.INT) }

            // consume the sections read through objs()/raw() above so that done() sees them
            for (k in listOf("signature", "table", "sheet", "fields", "gameTypes", "derived", "modifiers", "scoring",
                "state", "triggers", "obligations", "validations", "display", "legend")) root.raw(k)
            root.done()

            return Definition(
                root.reqStr("id"), version, name, description, minP, maxP, dealerIndex, sitsOut, sheetGames, cont, maxG,
                fields, globalDerived, gameTypes, modifiers, stateDecls, triggers, obligations, validations,
                badges, legend,
            )
        }

        fun template(lt: LText, scope: Scope, o: O): LTemplate {
            val byLang = LinkedHashMap<String, List<Any>>()
            for ((lang, src) in lt.map) byLang[lang] = parseTemplate(src, scope, o)
            return LTemplate(byLang)
        }

        fun parseTemplate(src: String, scope: Scope, o: O): List<Any> {
            val parts = ArrayList<Any>()
            val sb = StringBuilder()
            var i = 0
            while (i < src.length) {
                val c = src[i]
                if (c == '{' && i + 1 < src.length && src[i + 1] == '{') {
                    sb.append('{'); i += 2
                } else if (c == '}' && i + 1 < src.length && src[i + 1] == '}') {
                    sb.append('}'); i += 2
                } else if (c == '{') {
                    var j = i + 1
                    var inStr = false
                    while (j < src.length) {
                        val d = src[j]
                        if (inStr) {
                            if (d == '\\') j++ else if (d == '\'') inStr = false
                        } else if (d == '\'') inStr = true
                        else if (d == '}') break
                        j++
                    }
                    if (j >= src.length) o.fail("Platzhalter nicht beendet in '$src'")
                    if (sb.isNotEmpty()) { parts.add(sb.toString()); sb.setLength(0) }
                    val c2 = Expr.compile(src.substring(i + 1, j), scope)
                    if (c2.type != T.INT && c2.type != T.TEXT && c2.type != T.PLAYER) {
                        o.fail("Platzhalter muss int, text oder player sein")
                    }
                    parts.add(c2)
                    i = j + 1
                } else if (c == '}') {
                    o.fail("Einzelne '}' in '$src'")
                } else { sb.append(c); i++ }
            }
            if (sb.isNotEmpty()) parts.add(sb.toString())
            return parts
        }

        fun compileAction(src: String, scope: Scope, state: List<StateDecl>): ActionC {
            val n = try { Expr.parse(src) } catch (e: DefinitionError) { throw DefinitionError("${e.message} [Aktion: $src]") }
            val call = n as? N.Call ?: throw DefinitionError("Aktion muss ein Aufruf sein: $src")
            val path = (call.callee as N.Ref).path
            val args = call.args.map { Expr.compile(it, scope) }
            fun sig(vararg t: T) {
                if (args.size != t.size) throw DefinitionError("Aktion '$src': ${t.size} Argumente erwartet")
                t.forEachIndexed { i, x -> if (args[i].type != x) throw DefinitionError("Aktion '$src': Argument ${i + 1} muss $x sein") }
            }
            if (path == "adjust") {
                sig(T.PLAYER, T.INT, T.TEXT)
                return ActionC("adjust", null, args)
            }
            val dot = path.indexOf('.')
            if (dot < 0 || path.indexOf('.', dot + 1) >= 0) throw DefinitionError("Unbekannte Aktion: $src")
            val sid = path.substring(0, dot)
            val method = path.substring(dot + 1)
            val decl = state.firstOrNull { it.id == sid } ?: throw DefinitionError("Aktion '$src': unbekannter Zustand '$sid'")
            return when (decl.kind) {
                StateKind.COUNTER -> when (method) {
                    "set" -> { sig(T.INT); ActionC("counterSet", sid, args) }
                    "add" -> { sig(T.INT); ActionC("counterAdd", sid, args) }
                    else -> throw DefinitionError("Aktion '$src': counter kennt set/add")
                }
                StateKind.QUEUE -> when (method) {
                    "push" -> {
                        if (args.size == 1) sig(T.TEXT) else sig(T.TEXT, T.PLAYER)
                        ActionC("queuePush", sid, args)
                    }
                    "clear" -> { sig(); ActionC("queueClear", sid, args) }
                    else -> throw DefinitionError("Aktion '$src': queue kennt push/clear")
                }
                StateKind.WINDOWS -> when (method) {
                    "add" -> { sig(T.INT, T.INT); ActionC("windowsAdd", sid, args) }
                    else -> throw DefinitionError("Aktion '$src': windows kennt add")
                }
            }
        }
    }
}
