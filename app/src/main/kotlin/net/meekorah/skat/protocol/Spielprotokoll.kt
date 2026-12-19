package net.meekorah.skat.protocol

import net.meekorah.skat.table.Definition
import net.meekorah.skat.table.EnterResult
import net.meekorah.skat.table.FieldType
import net.meekorah.skat.table.GameInput
import net.meekorah.skat.table.GameResult
import net.meekorah.skat.table.TableEngine
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** One game of a protocol: type, non-default field values and the claimed result. */
class ProtocolGame(val gameType: String, val fields: Map<String, Any>, val value: Int?, val deltas: List<Int>?, val settlement: List<Int>? = null)

class ParsedProtocol(
    val definitionHash: String,
    val playerCount: Int,
    val playerNames: List<String>,
    val games: List<ProtocolGame>,
)

/**
 * The Spielprotokoll (spec section 12): every table as a sequence of games with their field values.
 * XML form `spielliste.xml`, namespace `urn:meekorah:skat:spielprotokoll:2`.
 */
object Spielprotokoll {
    const val NAMESPACE = "urn:meekorah:skat:spielprotokoll:2"
    const val FILE_NAME = "spielliste.xml"

    /** Protocol games of a played table (values equal to the field default are omitted). */
    fun gamesOf(def: Definition, results: List<GameResult>): List<ProtocolGame> = results.map { r ->
        val fields = LinkedHashMap<String, Any>()
        for (f in def.fields) {
            val v = r.fields[f.id] ?: continue
            if (f.type == FieldType.PLAYER) { if ((v as Int) >= 0) fields[f.id] = v }
            else if (v != f.default) fields[f.id] = v
        }
        ProtocolGame(r.gameType.id, fields, r.value, r.deltas.toList(), r.settlement.toList())
    }

    fun toXml(def: Definition, hashHex: String, playerNames: List<String>, games: List<ProtocolGame>, created: String): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<spielprotokoll xmlns=\"$NAMESPACE\" definition=\"$hashHex\" playerCount=\"${playerNames.size}\" created=\"${esc(created)}\">\n")
        playerNames.forEachIndexed { i, n -> sb.append("  <player index=\"$i\">${esc(n)}</player>\n") }
        for (g in games) {
            sb.append("  <game gameType=\"${esc(g.gameType)}\">\n")
            for ((id, v) in g.fields) {
                val f = def.fields.first { it.id == id }
                val text = when (f.type) {
                    FieldType.BOOL, FieldType.INT, FieldType.ENUM, FieldType.PLAYER -> v.toString()
                    FieldType.PLAYER_SET -> (0 until 8).filter { ((v as Int) shr it) and 1 == 1 }.joinToString(" ")
                }
                sb.append("    <field id=\"${esc(id)}\">${esc(text)}</field>\n")
            }
            if (g.value != null && g.deltas != null) {
                sb.append("    <result value=\"${g.value}\">")
                g.deltas.forEachIndexed { p, d -> sb.append("<delta player=\"$p\">$d</delta>") }
                g.settlement?.forEachIndexed { p, d -> sb.append("<settlement player=\"$p\">$d</settlement>") }
                sb.append("</result>\n")
            }
            sb.append("  </game>\n")
        }
        sb.append("</spielprotokoll>\n")
        return sb.toString()
    }

    fun parseXml(def: Definition, xml: ByteArray): ParsedProtocol {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            for ((feature, on) in listOf("http://apache.org/xml/features/disallow-doctype-decl" to true)) {
                try { setFeature(feature, on) } catch (_: Exception) { /* parser without this feature */ }
            }
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml))
        val root = doc.documentElement
        require(root.namespaceURI == NAMESPACE && root.localName == "spielprotokoll") { "Kein Spielprotokoll (Schema 2)" }
        val count = root.getAttribute("playerCount").toInt()
        val names = MutableList(count) { "" }
        val games = ArrayList<ProtocolGame>()
        var node = root.firstChild
        while (node != null) {
            if (node is Element) when (node.localName) {
                "player" -> names[node.getAttribute("index").toInt()] = node.textContent
                "game" -> games.add(parseGame(def, node))
            }
            node = node.nextSibling
        }
        return ParsedProtocol(root.getAttribute("definition"), count, names, games)
    }

    private fun parseGame(def: Definition, g: Element): ProtocolGame {
        val fields = LinkedHashMap<String, Any>()
        var value: Int? = null
        var deltas: List<Int>? = null
        var settlement: List<Int>? = null
        var n = g.firstChild
        while (n != null) {
            if (n is Element) when (n.localName) {
                "field" -> {
                    val id = n.getAttribute("id")
                    val f = def.fields.firstOrNull { it.id == id } ?: throw IllegalArgumentException("Unbekanntes Feld '$id'")
                    val t = n.textContent
                    require(id !in fields) { "Feld '$id' doppelt" }
                    fields[id] = when (f.type) {
                        FieldType.BOOL -> when (t) { "true" -> true; "false" -> false; else -> throw IllegalArgumentException("bool erwartet: $t") }
                        FieldType.INT, FieldType.PLAYER -> t.toInt()
                        FieldType.ENUM -> t
                        FieldType.PLAYER_SET -> t.trim().split(' ').filter { it.isNotEmpty() }.map { it.toInt() }.also {
                            require(it == it.sorted().distinct()) { "playerSet muss aufsteigend und ohne Duplikate sein" }
                        }
                    }
                }
                "result" -> {
                    value = n.getAttribute("value").toInt()
                    val ds = ArrayList<Pair<Int, Int>>()
                    val ss = ArrayList<Pair<Int, Int>>()
                    var d = n.firstChild
                    while (d != null) {
                        if (d is Element && d.localName == "delta") ds.add(d.getAttribute("player").toInt() to d.textContent.toInt())
                        if (d is Element && d.localName == "settlement") ss.add(d.getAttribute("player").toInt() to d.textContent.toInt())
                        d = d.nextSibling
                    }
                    deltas = ds.sortedBy { it.first }.map { it.second }
                    if (ss.isNotEmpty()) settlement = ss.sortedBy { it.first }.map { it.second }
                }
            }
            n = n.nextSibling
        }
        return ProtocolGame(g.getAttribute("gameType"), fields, value, deltas, settlement)
    }

    fun inputsOf(p: ParsedProtocol): List<GameInput> = p.games.map { GameInput(it.gameType, it.fields) }

    /** Recomputes the table from the protocol and compares claimed results. Returns an empty list if all is well. */
    fun verify(def: Definition, p: ParsedProtocol, expectedHashHex: String? = null): List<String> {
        val problems = ArrayList<String>()
        if (expectedHashHex != null && p.definitionHash != expectedHashHex) problems.add("Definition passt nicht zum Protokoll")
        val names = List(p.playerCount) { p.playerNames.getOrNull(it)?.ifBlank { null } ?: "Spieler ${it + 1}" }
        val engine = try { TableEngine(def, names) } catch (e: Exception) { return problems + "Tisch ungültig: ${e.message}" }
        for ((i, g) in p.games.withIndex()) {
            when (val r = engine.enter(GameInput(g.gameType, g.fields))) {
                is EnterResult.Rejected -> { problems.add("Spiel ${i + 1} ungültig: ${r.message}"); return problems }
                is EnterResult.Ok -> {
                    if (g.value != null && g.value != r.result.value) problems.add("Spiel ${i + 1}: Spielwert ${g.value} statt ${r.result.value}")
                    if (g.deltas != null && g.deltas != r.result.deltas.toList()) problems.add("Spiel ${i + 1}: Wertung ${g.deltas} statt ${r.result.deltas.toList()}")
                    if (g.settlement != null && g.settlement != r.result.settlement.toList()) problems.add("Spiel ${i + 1}: Abrechnung ${g.settlement} statt ${r.result.settlement.toList()}")
                }
            }
        }
        return problems
    }

    private fun esc(s: String): String {
        val sb = StringBuilder()
        for (c in s) when {
            c == '&' -> sb.append("&amp;")
            c == '<' -> sb.append("&lt;")
            c == '>' -> sb.append("&gt;")
            c == '"' -> sb.append("&quot;")
            c < ' ' && c != '\n' && c != '\t' && c != '\r' -> sb.append(' ')
            else -> sb.append(c)
        }
        return sb.toString()
    }
}
