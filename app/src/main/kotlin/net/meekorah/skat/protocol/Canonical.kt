package net.meekorah.skat.protocol

import net.meekorah.skat.table.JArray
import net.meekorah.skat.table.JBool
import net.meekorah.skat.table.JInt
import net.meekorah.skat.table.JNull
import net.meekorah.skat.table.JObject
import net.meekorah.skat.table.JString
import net.meekorah.skat.table.Json
import net.meekorah.skat.table.JsonValue
import java.security.MessageDigest

/**
 * Canonical form of a definition (RFC 8785 restricted to integers) and its SHA-256 identifier
 * (spec sections 2 and 12). The optional top-level `signature` is not part of the canonical form.
 */
object Canonical {
    fun canonicalJson(bytes: ByteArray): String {
        val root = Json.parse(bytes) as? JObject ?: throw IllegalArgumentException("Wurzel muss ein Objekt sein")
        val members = LinkedHashMap(root.members)
        members.remove("signature")
        val sb = StringBuilder()
        write(JObject(members), sb)
        return sb.toString()
    }

    fun definitionHash(bytes: ByteArray): ByteArray = sha256(canonicalJson(bytes).toByteArray(Charsets.UTF_8))

    fun definitionHashHex(bytes: ByteArray): String = hex(definitionHash(bytes))

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

    private fun write(v: JsonValue, sb: StringBuilder) {
        when (v) {
            is JObject -> {
                sb.append('{')
                var first = true
                for (k in v.members.keys.sorted()) { // UTF-16 code unit order, as required by RFC 8785
                    if (!first) sb.append(',')
                    first = false
                    string(k, sb)
                    sb.append(':')
                    write(v.members[k]!!, sb)
                }
                sb.append('}')
            }
            is JArray -> {
                sb.append('[')
                v.items.forEachIndexed { i, x -> if (i > 0) sb.append(','); write(x, sb) }
                sb.append(']')
            }
            is JString -> string(v.value, sb)
            is JInt -> sb.append(v.value)
            is JBool -> sb.append(v.value)
            JNull -> sb.append("null")
        }
    }

    private fun string(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\b' -> sb.append("\\b")
                c == '\u000C' -> sb.append("\\f")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' -> sb.append("\\u").append("%04x".format(c.code))
                else -> sb.append(c)
            }
        }
        sb.append('"')
    }
}
