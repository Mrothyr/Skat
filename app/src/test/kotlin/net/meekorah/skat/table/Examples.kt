package net.meekorah.skat.table

import java.io.File

/** Locates the shared example definitions and vectors in docs/ (single source of truth). */
object Examples {
    private val dir: File = listOf("../docs/tischdefinition/examples", "docs/tischdefinition/examples")
        .map { File(it) }.first { it.isDirectory }

    fun bytes(name: String): ByteArray = File(dir, name).readBytes()
    fun definition(id: String): Definition = DefinitionLoader.load(bytes("$id.json"))

    class Expected(val value: Int, val deltas: List<Int>, val settlement: List<Int>)
    class Vector(val name: String, val playerCount: Int, val games: List<GameInput>, val expect: List<Expected>, val reject: Int?)

    fun vectors(id: String): List<Vector> {
        val root = Json.parse(bytes("$id.vectors.json")) as JObject
        val list = (root.members["vectors"] as JArray).items
        return list.map { v ->
            val o = (v as JObject).members
            val games = (o["games"] as JArray).items.map { g ->
                val go = (g as JObject).members
                val fields = ((go["fields"] as? JObject)?.members ?: emptyMap()).mapValues { (_, fv) ->
                    when (fv) {
                        is JInt -> fv.value
                        is JBool -> fv.value
                        is JString -> fv.value
                        is JArray -> fv.items.map { (it as JInt).value }
                        else -> error("bad field value")
                    }
                }
                GameInput((go["gameType"] as JString).value, fields)
            }
            val expect = ((o["expect"] as? JArray)?.items ?: emptyList()).map { e ->
                val eo = (e as JObject).members
                val deltas = (eo["deltas"] as JArray).items.map { (it as JInt).value }
                val settle = (eo["settlement"] as? JArray)?.items?.map { (it as JInt).value } ?: List(deltas.size) { 0 }
                Expected((eo["value"] as JInt).value, deltas, settle)
            }
            Vector((o["name"] as JString).value, (o["playerCount"] as JInt).value, games, expect, (o["reject"] as? JInt)?.value)
        }
    }
}
