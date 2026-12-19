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
import net.meekorah.skat.table.Definition
import net.meekorah.skat.table.FieldType
import net.meekorah.skat.table.GameResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything the scoresheet shows; derived from the table definition and the played games. */
class SheetData(
    val definition: Definition,
    val results: List<GameResult>,
    /** Sheet totals (without settlement points). */
    val totals: List<Int>,
    /** Settlement points per player (spec section 7, `into: settlement`); all zero if the definition has none. */
    val settlement: List<Int>,
    val playerCount: Int,
    val sheetGames: Int,
    val lang: String,
    /** QR payload (see SpielprotokollQr); null to omit the code. */
    val qrPayload: ByteArray?,
)

/**
 * Renders the table as a single A4 portrait page in the style of the official Skat Spielliste.
 * The columns follow from the definition (spec section 10): number, game type name, listed fields
 * ("details"), abbreviations, value and outcome, then one score column per player. Player columns are
 * labelled "Spieler 1" ... "Spieler N" / "Player 1" ... (names entered in the app are not used).
 */
object SpiellistePdf {

    private const val PAGE_W = 595 // A4 in pt (72 dpi)
    private const val PAGE_H = 842
    private const val MARGIN = 28f
    private const val HEADER_H = 22f
    private const val FOOTER_ROW_H = 16f
    private const val LEGEND_LINES = 5
    private const val LEGEND_LINE_H = 9f
    private const val QR_SIZE = 76f
    private const val TOP = 112f

    private val fixedColWidths = listOf(20f, 78f, 90f, 54f, 32f, 26f)

    fun create(context: Context, data: SheetData): PdfDocument {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
        draw(context, page.canvas, data)
        doc.finishPage(page)
        return doc
    }

    private fun draw(ctx: Context, c: Canvas, d: SheetData) {
        val n = d.playerCount
        val def = d.definition
        val fixedCols = listOf(
            R.string.pdf_col_no, R.string.pdf_col_game, R.string.pdf_col_details,
            R.string.pdf_col_marks, R.string.pdf_col_value, R.string.pdf_col_result,
        ).map { ctx.getString(it) }.zip(fixedColWidths)
        val labels = List(n) { ctx.getString(R.string.player_label, it + 1) }
        val rowCount = maxOf(d.sheetGames, d.results.size)

        val tableW = PAGE_W - 2 * MARGIN
        val fixedW = fixedCols.sumOf { it.second.toDouble() }.toFloat()
        val playerW = (tableW - fixedW) / n

        val edges = ArrayList<Float>()
        var x = MARGIN
        edges.add(x)
        for ((_, w) in fixedCols) { x += w; edges.add(x) }
        repeat(n) { x += playerW; edges.add(x) }
        val tableRight = edges.last()

        // Sheet totals; if there are settlement points, the settlement and the final result follow
        val footRows = if (d.settlement.any { it != 0 }) 3 else 1
        val footerH = footRows * FOOTER_ROW_H + LEGEND_LINES * LEGEND_LINE_H + 8f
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

        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF000000.toInt(); this.textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText(ctx.getString(R.string.pdf_title), MARGIN, MARGIN + 18f, title)
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt(); this.textSize = 9f }
        val date = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        c.drawText(ctx.getString(R.string.pdf_subtitle, def.name.get(d.lang), n, date), MARGIN, MARGIN + 34f, sub)

        drawQr(c, d.qrPayload)

        // Header
        c.drawRect(MARGIN, TOP, tableRight, TOP + HEADER_H, thick)
        fun cellCenter(i: Int) = (edges[i] + edges[i + 1]) / 2
        val headLabels = fixedCols.map { it.first } + labels
        for (i in headLabels.indices) {
            c.drawText(fit(headLabels[i], edges[i + 1] - edges[i] - 2f, head), cellCenter(i), TOP + HEADER_H / 2 + 3f, head)
            if (i > 0) c.drawLine(edges[i], TOP, edges[i], TOP + HEADER_H + rowH * rowCount + footRows * FOOTER_ROW_H, line)
        }

        // Rows
        val bodyTop = TOP + HEADER_H
        fun baseline(top: Float, h: Float, p: Paint) = top + h / 2 + p.textSize * 0.35f
        fun cell(i: Int, top: Float, s: String, p: Paint) {
            c.drawText(fit(s, edges[i + 1] - edges[i] - 3f, p), cellCenter(i), baseline(top, rowH, p), p)
        }
        for (r in 0 until rowCount) {
            val top = bodyTop + r * rowH
            c.drawLine(MARGIN, top + rowH, tableRight, top + rowH, line)
            cell(0, top, "${r + 1}", text)
            val g = d.results.getOrNull(r) ?: continue
            val marks = (g.markers + g.badges.map { it }).joinToString(" ")
            cell(1, top, g.gameType.name.get(d.lang), text)
            cell(2, top, g.details, text)
            cell(3, top, marks, text)
            cell(4, top, "${g.value}", text)
            cell(5, top, g.outcome, text)
            for (p in 0 until n) {
                val v = g.deltas[p]
                cell(fixedCols.size + p, top, if (v > 0) "+$v" else "$v", text)
            }
        }

        // Footer: totals
        val footTop = bodyTop + rowH * rowCount
        c.drawLine(MARGIN, footTop, tableRight, footTop, thick)
        val lp = Paint(bold).apply { textAlign = Paint.Align.LEFT; this.textSize = 9f }
        val vp = Paint(bold).apply { this.textSize = 9f }
        fun footRow(row: Int, label: String, values: List<Int>, signed: Boolean) {
            val top = footTop + row * FOOTER_ROW_H
            if (row > 0) c.drawLine(MARGIN, top, tableRight, top, line)
            c.drawText(label, MARGIN + 4f, top + FOOTER_ROW_H / 2 + 3f, lp)
            for (pi in 0 until n) {
                val v = values[pi]
                c.drawText(if (signed && v > 0) "+$v" else "$v", cellCenter(fixedCols.size + pi), top + FOOTER_ROW_H / 2 + 3f, vp)
            }
        }
        footRow(0, ctx.getString(R.string.pdf_total), d.totals, false)
        if (footRows == 3) {
            footRow(1, ctx.getString(R.string.pdf_settlement), d.settlement, true)
            footRow(2, ctx.getString(R.string.pdf_final), List(n) { d.totals[it] + d.settlement[it] }, false)
        }
        c.drawRect(MARGIN, TOP, tableRight, footTop + footRows * FOOTER_ROW_H, thick)

        // Legend: definition legend, abbreviations, notes
        val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt(); this.textSize = 7f }
        val lines = ArrayList<String>()
        def.legend?.let { lines.add(it.get(d.lang)) }
        val abbrs = ArrayList<String>()
        for (f in def.fields) if (f.type == FieldType.BOOL && f.abbr != null) abbrs.add("${f.abbr} = ${f.label.get(d.lang)}")
        for (m in def.modifiers) if (m.abbr != null) abbrs.add("${m.abbr} = ${m.name.get(d.lang)}")
        if (abbrs.isNotEmpty()) lines.add(abbrs.joinToString(", "))
        val notes = d.results.filter { it.notes.isNotEmpty() }.joinToString("; ") { "${it.gameNo}: ${it.notes.joinToString(", ")}" }
        if (notes.isNotEmpty()) lines.add(ctx.getString(R.string.pdf_notes, notes))
        var ly = footTop + footRows * FOOTER_ROW_H + 12f
        for (l in lines.flatMap { wrap(it, tableW, legendPaint) }.take(LEGEND_LINES)) {
            c.drawText(l, MARGIN, ly, legendPaint)
            ly += LEGEND_LINE_H
        }
    }

    /** Shrinks [s] with an ellipsis until it fits [maxW]. */
    private fun fit(s: String, maxW: Float, p: Paint): String {
        if (p.measureText(s) <= maxW) return s
        var cut = s
        while (cut.isNotEmpty() && p.measureText("$cut…") > maxW) cut = cut.dropLast(1)
        return "$cut…"
    }

    private fun wrap(s: String, maxW: Float, p: Paint): List<String> {
        val out = ArrayList<String>()
        var cur = ""
        for (word in s.split(' ')) {
            val next = if (cur.isEmpty()) word else "$cur $word"
            if (p.measureText(next) <= maxW || cur.isEmpty()) cur = next else { out.add(cur); cur = word }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }

    /** QR with the compact game data (see SpielprotokollQr), top right. */
    private fun drawQr(c: Canvas, payload: ByteArray?) {
        if (payload == null) return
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
}
