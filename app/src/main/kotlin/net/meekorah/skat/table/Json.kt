package net.meekorah.skat.table

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** Minimal strict JSON model: integers only (32 bit), no duplicate keys. */
sealed interface JsonValue

class JObject(val members: LinkedHashMap<String, JsonValue>) : JsonValue
class JArray(val items: List<JsonValue>) : JsonValue
data class JString(val value: String) : JsonValue
data class JInt(val value: Int) : JsonValue
data class JBool(val value: Boolean) : JsonValue
data object JNull : JsonValue

class JsonException(message: String) : Exception(message)

/**
 * Strict RFC 8259 parser for table definitions (spec section 12): rejects duplicate keys,
 * fractions/exponents, numbers outside 32 bit, BOM, invalid UTF-8 and trailing content.
 */
object Json {
    private const val MAX_DEPTH = 64

    fun parse(bytes: ByteArray): JsonValue {
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            throw JsonException("Ungültiges UTF-8")
        }
        return parse(text)
    }

    fun parse(text: String): JsonValue {
        if (text.startsWith("﻿")) throw JsonException("Byte-Order-Mark nicht erlaubt")
        val p = Parser(text)
        p.skipWs()
        val v = p.value(0)
        p.skipWs()
        if (p.pos != text.length) p.fail("Unerwarteter Inhalt nach dem Wert")
        return v
    }

    private class Parser(val s: String) {
        var pos = 0

        fun fail(msg: String): Nothing = throw JsonException("$msg (Position $pos)")

        fun skipWs() {
            while (pos < s.length && (s[pos] == ' ' || s[pos] == '\t' || s[pos] == '\n' || s[pos] == '\r')) pos++
        }

        fun value(depth: Int): JsonValue {
            if (depth > MAX_DEPTH) fail("Zu tief verschachtelt")
            if (pos >= s.length) fail("Unerwartetes Ende")
            return when (val c = s[pos]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> JString(str())
                't' -> lit("true", JBool(true))
                'f' -> lit("false", JBool(false))
                'n' -> lit("null", JNull)
                else -> if (c == '-' || c in '0'..'9') num() else fail("Unerwartetes Zeichen '$c'")
            }
        }

        fun lit(word: String, v: JsonValue): JsonValue {
            if (!s.startsWith(word, pos)) fail("Ungültiges Literal")
            pos += word.length
            return v
        }

        fun num(): JsonValue {
            val start = pos
            if (s[pos] == '-') pos++
            val digitsStart = pos
            while (pos < s.length && s[pos] in '0'..'9') pos++
            val digits = s.substring(digitsStart, pos)
            if (digits.isEmpty()) fail("Ziffer erwartet")
            if (digits.length > 1 && digits[0] == '0') fail("Führende Null")
            if (pos < s.length && (s[pos] == '.' || s[pos] == 'e' || s[pos] == 'E')) fail("Nur Ganzzahlen sind erlaubt")
            val n = s.substring(start, pos).toLongOrNull() ?: fail("Zahl zu groß")
            if (n < Int.MIN_VALUE || n > Int.MAX_VALUE) fail("Zahl außerhalb von 32 Bit")
            return JInt(n.toInt())
        }

        fun str(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (pos >= s.length) fail("Text nicht beendet")
                val c = s[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c < ' ' -> fail("Steuerzeichen im Text")
                    c == '\\' -> {
                        if (pos >= s.length) fail("Text nicht beendet")
                        when (val e = s[pos++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) fail("Ungültiges \\u")
                                val code = s.substring(pos, pos + 4).toIntOrNull(16) ?: fail("Ungültiges \\u")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> fail("Ungültige Escape-Folge")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        fun arr(depth: Int): JsonValue {
            pos++
            val items = ArrayList<JsonValue>()
            skipWs()
            if (pos < s.length && s[pos] == ']') { pos++; return JArray(items) }
            while (true) {
                skipWs()
                items.add(value(depth + 1))
                skipWs()
                if (pos >= s.length) fail("Array nicht beendet")
                when (s[pos++]) {
                    ',' -> continue
                    ']' -> return JArray(items)
                    else -> fail("',' oder ']' erwartet")
                }
            }
        }

        fun obj(depth: Int): JsonValue {
            pos++
            val m = LinkedHashMap<String, JsonValue>()
            skipWs()
            if (pos < s.length && s[pos] == '}') { pos++; return JObject(m) }
            while (true) {
                skipWs()
                if (pos >= s.length || s[pos] != '"') fail("Schlüssel erwartet")
                val k = str()
                if (m.containsKey(k)) fail("Doppelter Schlüssel '$k'")
                skipWs()
                if (pos >= s.length || s[pos] != ':') fail("':' erwartet")
                pos++
                skipWs()
                m[k] = value(depth + 1)
                skipWs()
                if (pos >= s.length) fail("Objekt nicht beendet")
                when (s[pos++]) {
                    ',' -> continue
                    '}' -> return JObject(m)
                    else -> fail("',' oder '}' erwartet")
                }
            }
        }
    }
}
