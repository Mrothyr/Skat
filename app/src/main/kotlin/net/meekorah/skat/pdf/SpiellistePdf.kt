package net.meekorah.skat.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import net.meekorah.skat.R
import net.meekorah.skat.export.SpiellisteQr
import net.meekorah.skat.model.GameType
import net.meekorah.skat.model.Player
import net.meekorah.skat.model.Round
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Renders the table as a single A4 portrait page in the style of the
 * official Skat Spielliste: one row per game, one score column per player,
 * footer with totals and won/lost counts. Player columns are labelled
 * "Spieler 1" ... "Spieler N" / "Player 1" ... (names entered in the app are not used).
 */
object SpiellistePdf {

    private const val PAGE_W = 595 // A4 in pt (72 dpi)
    private const val PAGE_H = 842
    private const val MARGIN = 28f
    private const val HEADER_H = 22f
    private const val FOOTER_ROW_H = 16f
    private const val LEGEND_H = 30f
    private const val QR_SIZE = 76f
    private const val TOP = 112f

    private val fixedColWidths = listOf(20f, 32f, 74f, 28f, 56f, 30f, 24f)

    fun create(context: Context, players: List<Player>, rounds: List<Round>, maxRounds: Int): PdfDocument {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
        draw(context, page.canvas, players, rounds, maxRounds)
        doc.finishPage(page)
        return doc
    }

    private fun draw(ctx: Context, c: Canvas, players: List<Player>, rounds: List<Round>, maxRounds: Int) {
        val n = players.size
        val fixedCols = listOf(
            R.string.pdf_col_no, R.string.pdf_col_soloist, R.string.pdf_col_game, R.string.pdf_col_factor,
            R.string.pdf_col_mods, R.string.pdf_col_value, R.string.pdf_col_result
        ).map { ctx.getString(it) }.zip(fixedColWidths)
        val labels = List(n) { ctx.getString(R.string.player_label, it + 1) }
        val rowCount = maxOf(maxRounds, rounds.size)

        val tableW = PAGE_W - 2 * MARGIN
        val fixedW = fixedCols.sumOf { it.second.toDouble() }.toFloat()
        val playerW = (tableW - fixedW) / n

        // x positions of column edges
        val edges = ArrayList<Float>()
        var x = MARGIN
        edges.add(x)
        for ((_, w) in fixedCols) { x += w; edges.add(x) }
        repeat(n) { x += playerW; edges.add(x) }
        val tableRight = edges.last()

        val footerH = FOOTER_ROW_H * 3 + LEGEND_H
        val avail = PAGE_H - MARGIN - TOP - HEADER_H - footerH
        val rowH = minOf(18f, avail / rowCount)
        val textSize = minOf(9f, rowH * 0.72f)

        val line = Paint().apply { color = 0xFF000000.toInt(); strokeWidth = 0.5f; style = Paint.Style.STROKE }
        val thick = Paint(line).apply { strokeWidth = 1.2f }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF000000.toInt(); this.textSize = textSize; textAlign = Paint.Align.CENTER
        }
        val bold = Paint(text).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val head = Paint(bold).apply { this.textSize = 8f }

        // Title
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF000000.toInt(); this.textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText(ctx.getString(R.string.pdf_title), MARGIN, MARGIN + 18f, title)
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt(); this.textSize = 9f }
        val date = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        val system = if (n <= 3) "Seeger" else "Seeger-Fabian"
        c.drawText(ctx.getString(R.string.pdf_subtitle, system, n, date), MARGIN, MARGIN + 34f, sub)

        drawQr(c, n, rounds)

        // Header
        c.drawRect(MARGIN, TOP, tableRight, TOP + HEADER_H, thick)
        fun cellCenter(i: Int) = (edges[i] + edges[i + 1]) / 2
        val headLabels = fixedCols.map { it.first } + labels
        for (i in headLabels.indices) {
            c.drawText(headLabels[i], cellCenter(i), TOP + HEADER_H / 2 + 3f, head)
            if (i > 0) c.drawLine(edges[i], TOP, edges[i], TOP + HEADER_H + rowH * rowCount + FOOTER_ROW_H * 3, line)
        }

        // Rows
        val bodyTop = TOP + HEADER_H
        fun baseline(top: Float, h: Float, p: Paint) = top + h / 2 + p.textSize * 0.35f
        for (r in 0 until rowCount) {
            val top = bodyTop + r * rowH
            c.drawLine(MARGIN, top + rowH, tableRight, top + rowH, line)
            val round = rounds.getOrNull(r)
            c.drawText("${r + 1}", cellCenter(0), baseline(top, rowH, text), text)
            if (round == null) continue

            c.drawText("S${round.soloistIndex + 1}", cellCenter(1), baseline(top, rowH, text), text)
            c.drawText(spielText(ctx, round), cellCenter(2), baseline(top, rowH, text), text)
            c.drawText(if (round.gameType.isNull) "–" else "${round.sppielen}", cellCenter(3), baseline(top, rowH, text), text)
            c.drawText(ansagen(round), cellCenter(4), baseline(top, rowH, text), text)
            c.drawText("${round.gameValue}", cellCenter(5), baseline(top, rowH, text), text)
            c.drawText(
                when {
                    round.ueberreizt -> "Ü"
                    round.won -> "G"
                    else -> "V"
                },
                cellCenter(6), baseline(top, rowH, text), text
            )
            for (p in 0 until n) {
                val d = players[p].scores.getOrNull(r) ?: continue
                val label = if (d > 0) "+$d" else "$d"
                val paint = if (round.soloistIndex == p) bold else text
                c.drawText(label, cellCenter(fixedCols.size + p), baseline(top, rowH, paint), paint)
            }
        }

        // Footer rows
        val footTop = bodyTop + rowH * rowCount
        c.drawLine(MARGIN, footTop, tableRight, footTop, thick)
        val footLabels = listOf(R.string.pdf_total, R.string.pdf_games_won, R.string.pdf_games_lost).map { ctx.getString(it) }
        for (f in 0 until 3) {
            val top = footTop + f * FOOTER_ROW_H
            val p = if (f == 0) bold else text
            c.drawLine(MARGIN, top + FOOTER_ROW_H, tableRight, top + FOOTER_ROW_H, if (f == 2) thick else line)
            val lp = Paint(p).apply { textAlign = Paint.Align.LEFT; this.textSize = 9f }
            c.drawText(footLabels[f], MARGIN + 4f, top + FOOTER_ROW_H / 2 + 3f, lp)
            for (pi in 0 until n) {
                val v = when (f) {
                    0 -> players[pi].total
                    1 -> rounds.count { it.soloistIndex == pi && it.won && !it.ueberreizt }
                    else -> rounds.count { it.soloistIndex == pi && (!it.won || it.ueberreizt) }
                }
                val vp = Paint(p).apply { this.textSize = 9f }
                c.drawText("$v", cellCenter(fixedCols.size + pi), top + FOOTER_ROW_H / 2 + 3f, vp)
            }
        }
        // outer frame
        c.drawRect(MARGIN, TOP, tableRight, footTop + FOOTER_ROW_H * 3, thick)

        // Legend
        val legend = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt(); this.textSize = 7f }
        val ly = footTop + FOOTER_ROW_H * 3 + 12f
        c.drawText(ctx.getString(R.string.pdf_legend_1, n), MARGIN, ly, legend)
        c.drawText(ctx.getString(R.string.pdf_legend_2), MARGIN, ly + 10f, legend)
    }

    /** QR with the compact round data (see [SpiellisteQr]), top right; omitted if nothing to encode. */
    private fun drawQr(c: Canvas, playerCount: Int, rounds: List<Round>) {
        if (rounds.isEmpty()) return
        val payload = SpiellisteQr.encode(playerCount, rounds)
        val matrix = try {
            QRCodeWriter().encode(
                String(payload, Charsets.ISO_8859_1), BarcodeFormat.QR_CODE, 0, 0,
                mapOf(
                    EncodeHintType.CHARACTER_SET to "ISO-8859-1",
                    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
                    EncodeHintType.MARGIN to 0
                )
            )
        } catch (_: WriterException) {
            return
        }
        val left = PAGE_W - MARGIN - QR_SIZE
        val top = MARGIN
        val module = QR_SIZE / matrix.width
        val black = Paint().apply { color = 0xFF000000.toInt(); style = Paint.Style.FILL }
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix[x, y]) {
                    c.drawRect(left + x * module, top + y * module, left + (x + 1) * module, top + (y + 1) * module, black)
                }
            }
        }
    }

    private fun spielText(ctx: Context, r: Round): String = when (r.gameType) {
        GameType.FARBSPIEL ->
            r.suit?.let { ctx.getString(it.labelRes).substringAfter(' ') } ?: ctx.getString(r.gameType.labelRes)
        GameType.GRAND -> ctx.getString(R.string.game_grand)
        GameType.NULL -> ctx.getString(R.string.null_plain)
        GameType.NULL_HAND -> "${ctx.getString(R.string.null_plain)} ${ctx.getString(R.string.null_hand)}"
        GameType.NULL_OUVERT -> "${ctx.getString(R.string.null_plain)} ${ctx.getString(R.string.null_ouvert)}"
        GameType.NULL_OUVERT_HAND ->
            "${ctx.getString(R.string.null_plain)} ${ctx.getString(R.string.null_ouvert)} ${ctx.getString(R.string.null_hand)}"
    }

    private fun ansagen(r: Round): String {
        if (r.gameType.isNull) return ""
        val parts = ArrayList<String>()
        if (r.hand) parts += "H"
        if (r.schneider || r.schwarz) parts += "S"
        if (r.hand && (r.schneiderAngesagt || r.schwarzAngesagt)) parts += "SA"
        if (r.schwarz) parts += "Sw"
        if (r.hand && r.schwarzAngesagt) parts += "SwA"
        if (r.hand && r.ouvert) parts += "O"
        return parts.joinToString(" ")
    }
}
