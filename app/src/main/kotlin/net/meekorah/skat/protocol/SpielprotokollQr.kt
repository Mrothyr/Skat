package net.meekorah.skat.protocol

import net.meekorah.skat.table.Definition
import net.meekorah.skat.table.Env
import net.meekorah.skat.table.Field
import net.meekorah.skat.table.FieldType
import net.meekorah.skat.table.GameInput
import net.meekorah.skat.table.GameResult
import net.meekorah.skat.table.GameTypeDef

/**
 * QR payload, version 2 (spec section 12): `S`, 2, 4 bytes of the definition hash, player count,
 * game count and a bit stream whose layout derives from the definition. Readable only with that definition.
 */
object SpielprotokollQr {
    private const val MAGIC = 0x53
    private const val VERSION = 2

    private fun bits(n: Long): Int = if (n <= 1) 0 else 64 - java.lang.Long.numberOfLeadingZeros(n - 1)

    private fun applicable(def: Definition, gt: GameTypeDef, playerCount: Int): List<Field> {
        val env = Env(playerCount)
        env.vars["playerCount"] = playerCount
        env.vars["gameType.id"] = gt.id
        env.vars["gameType.group"] = gt.group
        env.ancestors = gt.ancestors
        return def.fields.filter { f -> f.appliesTo?.let { it.ev(env) as Boolean } ?: true }
    }

    fun encode(def: Definition, hash4: ByteArray, playerCount: Int, results: List<GameResult>): ByteArray {
        require(hash4.size == 4)
        val w = BitWriter()
        for (r in results) {
            w.write(def.gameTypes.indexOf(r.gameType).toLong(), bits(def.gameTypes.size.toLong()))
            for (f in applicable(def, r.gameType, playerCount)) {
                val v = r.fields[f.id] ?: f.default
                when (f.type) {
                    FieldType.BOOL -> w.write(if (v as Boolean) 1 else 0, 1)
                    FieldType.INT -> w.write((v as Int).toLong() - f.min, bits(f.max.toLong() - f.min + 1))
                    FieldType.ENUM -> w.write(f.options.indexOfFirst { it.id == v }.toLong(), bits(f.options.size.toLong()))
                    FieldType.PLAYER -> {
                        val p = v as Int
                        if (f.optional) w.write(if (p >= 0) 1 else 0, 1)
                        if (!f.optional || p >= 0) w.write(maxOf(p, 0).toLong(), bits(playerCount.toLong()))
                    }
                    FieldType.PLAYER_SET -> w.write((v as Int).toLong(), playerCount)
                }
            }
        }
        val head = byteArrayOf(MAGIC.toByte(), VERSION.toByte()) + hash4 + byteArrayOf(playerCount.toByte(), results.size.toByte())
        return head + w.toBytes()
    }

    class Decoded(val hash4: ByteArray, val playerCount: Int, val games: List<GameInput>)

    fun decode(def: Definition, data: ByteArray): Decoded {
        require(data.size >= 8 && data[0].toInt() == MAGIC && data[1].toInt() == VERSION) { "Kein Skat-QR (Version 2)" }
        val hash4 = data.copyOfRange(2, 6)
        val playerCount = data[6].toInt() and 0xFF
        val count = data[7].toInt() and 0xFF
        val r = BitReader(data, 8)
        val games = ArrayList<GameInput>()
        repeat(count) {
            val gt = def.gameTypes.getOrNull(r.read(bits(def.gameTypes.size.toLong())).toInt()) ?: throw IllegalArgumentException("Spielart ungültig")
            val fields = LinkedHashMap<String, Any>()
            for (f in applicable(def, gt, playerCount)) {
                when (f.type) {
                    FieldType.BOOL -> fields[f.id] = r.read(1) == 1L
                    FieldType.INT -> fields[f.id] = (r.read(bits(f.max.toLong() - f.min + 1)) + f.min).toInt()
                    FieldType.ENUM -> fields[f.id] = f.options.getOrNull(r.read(bits(f.options.size.toLong())).toInt())?.id
                        ?: throw IllegalArgumentException("Option ungültig")
                    FieldType.PLAYER -> {
                        val present = if (f.optional) r.read(1) == 1L else true
                        if (present) fields[f.id] = r.read(bits(playerCount.toLong())).toInt()
                    }
                    FieldType.PLAYER_SET -> {
                        val m = r.read(playerCount).toInt()
                        fields[f.id] = (0 until playerCount).filter { (m shr it) and 1 == 1 }
                    }
                }
            }
            games.add(GameInput(gt.id, fields))
        }
        return Decoded(hash4, playerCount, games)
    }

    private class BitWriter {
        private val out = java.io.ByteArrayOutputStream()
        private var cur = 0
        private var n = 0
        fun write(value: Long, count: Int) {
            for (i in count - 1 downTo 0) {
                cur = (cur shl 1) or ((value shr i) and 1).toInt()
                if (++n == 8) { out.write(cur); cur = 0; n = 0 }
            }
        }
        fun toBytes(): ByteArray {
            if (n > 0) { out.write(cur shl (8 - n)); cur = 0; n = 0 }
            return out.toByteArray()
        }
    }

    private class BitReader(val data: ByteArray, val start: Int) {
        var pos = 0
        fun read(count: Int): Long {
            var v = 0L
            repeat(count) {
                val byte = start + pos / 8
                require(byte < data.size) { "Daten zu kurz" }
                v = (v shl 1) or ((data[byte].toInt() shr (7 - pos % 8)) and 1).toLong()
                pos++
            }
            return v
        }
    }
}
