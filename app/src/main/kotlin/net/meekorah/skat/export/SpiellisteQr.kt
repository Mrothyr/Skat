package net.meekorah.skat.export

import net.meekorah.skat.logic.GameValueCalculator
import net.meekorah.skat.model.GameType
import net.meekorah.skat.model.Round
import net.meekorah.skat.model.Suit

/**
 * Compact binary payload for the QR code on the printed Spielliste.
 * It carries only the inputs of each round; game values and scores are
 * recomputed by the reader with the same rules (format: docs/spielliste-xml.md).
 *
 * Header: 'S', version, playerCount, roundCount (4 bytes).
 * Per round, 28 bits MSB-first: soloist 3 | game 3 | suit 2 | factor-2 3 |
 * flags 6 | won 1 | bid 10.
 */
object SpiellisteQr {

    const val VERSION = 1
    private const val MAGIC = 'S'.code
    private const val BITS_PER_ROUND = 28

    fun encode(playerCount: Int, rounds: List<Round>): ByteArray {
        val bits = BitWriter()
        for (r in rounds) {
            bits.write(r.soloistIndex, 3)
            bits.write(r.gameType.ordinal, 3)
            bits.write(r.suit?.ordinal ?: 0, 2)
            bits.write(if (r.gameType.isNull) 0 else (r.sppielen - 2).coerceIn(0, 7), 3)
            var flags = 0
            if (r.hand) flags = flags or 1
            if (r.schneider) flags = flags or 2
            if (r.schneiderAngesagt) flags = flags or 4
            if (r.schwarz) flags = flags or 8
            if (r.schwarzAngesagt) flags = flags or 16
            if (r.ouvert) flags = flags or 32
            bits.write(flags, 6)
            bits.write(if (r.won) 1 else 0, 1)
            bits.write(r.reizwert.coerceIn(0, 1023), 10)
        }
        return byteArrayOf(MAGIC.toByte(), VERSION.toByte(), playerCount.toByte(), rounds.size.toByte()) +
            bits.toByteArray()
    }

    /** Returns the player count and the recalculated rounds, or null if the payload is invalid. */
    fun decode(data: ByteArray): Pair<Int, List<Round>>? {
        if (data.size < 4 || data[0].toInt() != MAGIC || data[1].toInt() != VERSION) return null
        val playerCount = data[2].toInt()
        val count = data[3].toInt() and 0xFF
        if (data.size < 4 + (count * BITS_PER_ROUND + 7) / 8) return null
        val bits = BitReader(data, 4)
        val rounds = List(count) { i ->
            val soloist = bits.read(3)
            val game = GameType.entries.getOrNull(bits.read(3)) ?: return null
            val suitIdx = bits.read(2)
            val factor = bits.read(3) + 2
            val flags = bits.read(6)
            val won = bits.read(1) == 1
            val bid = bits.read(10)
            GameValueCalculator.calculate(
                Round(
                    number = i + 1,
                    soloistIndex = soloist,
                    gameType = game,
                    suit = if (game == GameType.FARBSPIEL) Suit.entries[suitIdx] else null,
                    sppielen = if (game.isNull) 2 else factor,
                    hand = flags and 1 != 0,
                    schneider = flags and 2 != 0,
                    schneiderAngesagt = flags and 4 != 0,
                    schwarz = flags and 8 != 0,
                    schwarzAngesagt = flags and 16 != 0,
                    ouvert = flags and 32 != 0,
                    won = won,
                    reizwert = bid
                )
            )
        }
        return playerCount to rounds
    }

    private class BitWriter {
        private val out = ArrayList<Byte>()
        private var cur = 0
        private var n = 0
        fun write(value: Int, bits: Int) {
            for (b in bits - 1 downTo 0) {
                cur = (cur shl 1) or ((value shr b) and 1)
                if (++n == 8) { out.add(cur.toByte()); cur = 0; n = 0 }
            }
        }
        fun toByteArray(): ByteArray {
            if (n > 0) { out.add((cur shl (8 - n)).toByte()); cur = 0; n = 0 }
            return out.toByteArray()
        }
    }

    private class BitReader(private val data: ByteArray, private var byteIndex: Int) {
        private var bitIndex = 0
        fun read(bits: Int): Int {
            var v = 0
            repeat(bits) {
                val b = (data[byteIndex].toInt() shr (7 - bitIndex)) and 1
                v = (v shl 1) or b
                if (++bitIndex == 8) { bitIndex = 0; byteIndex++ }
            }
            return v
        }
    }
}
