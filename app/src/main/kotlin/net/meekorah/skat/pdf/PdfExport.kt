package net.meekorah.skat.pdf

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import net.meekorah.skat.R
import net.meekorah.skat.protocol.Canonical
import net.meekorah.skat.protocol.Spielprotokoll
import net.meekorah.skat.protocol.SpielprotokollQr
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

/** Writes the Spielliste PDF to the public Downloads folder and tries to open it. */
object PdfExport {

    /**
     * @param definitionBytes the unchanged bytes of the definition file used at this table; embedded as
     *   `tischdefinition.json` so that another conforming parser can recompute the table (spec section 12).
     */
    fun exportAndOpen(context: Context, data: SheetData, definitionBytes: ByteArray, playerNames: List<String>) {
        val name = "Skat-Spielliste-" +
            SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date()) + ".pdf"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            Toast.makeText(context, context.getString(R.string.pdf_save_failed), Toast.LENGTH_LONG).show()
            return
        }
        val hash = Canonical.definitionHash(definitionBytes)
        val withQr = SheetData(
            data.definition, data.results, data.totals, data.settlement, data.playerCount, data.sheetGames, data.lang,
            qrPayload = if (data.results.isEmpty()) null
            else SpielprotokollQr.encode(data.definition, hash.copyOf(4), data.playerCount, data.results),
        )
        val doc = SpiellistePdf.create(context, withQr)
        try {
            val plain = ByteArrayOutputStream().also { doc.writeTo(it) }.toByteArray()
            val bytes = try {
                PdfAttachment.init(context)
                val xml = Spielprotokoll.toXml(
                    data.definition, Canonical.hex(hash), playerNames,
                    Spielprotokoll.gamesOf(data.definition, data.results), Instant.now().toString(),
                )
                PdfAttachment.embed(
                    plain,
                    listOf(
                        PdfAttachment.Attachment(Spielprotokoll.FILE_NAME, "application/xml", xml.toByteArray(Charsets.UTF_8), "Skat Spielprotokoll (machine-readable)"),
                        PdfAttachment.Attachment("tischdefinition.json", "application/json", definitionBytes, "Skat table definition used for this scoresheet"),
                    ),
                )
            } catch (e: Exception) {
                // Attachments are a bonus; the printable PDF must still be delivered.
                Log.w("PdfExport", "Embedding attachments failed, exporting plain PDF", e)
                plain
            }
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            Toast.makeText(context, context.getString(R.string.pdf_save_failed), Toast.LENGTH_LONG).show()
            return
        } finally {
            doc.close()
        }

        Toast.makeText(context, context.getString(R.string.pdf_saved, name), Toast.LENGTH_LONG).show()
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(view)
        } catch (_: ActivityNotFoundException) {
            // No PDF viewer installed; file is in Downloads anyway.
        }
    }
}
