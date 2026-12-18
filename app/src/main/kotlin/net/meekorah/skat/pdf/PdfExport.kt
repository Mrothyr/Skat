package net.meekorah.skat.pdf

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.util.Log
import android.provider.MediaStore
import android.widget.Toast
import net.meekorah.skat.R
import net.meekorah.skat.export.SpiellisteXml
import net.meekorah.skat.model.Player
import net.meekorah.skat.model.Round
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

/** Writes the Spielliste PDF to the public Downloads folder and tries to open it. */
object PdfExport {

    fun exportAndOpen(context: Context, players: List<Player>, rounds: List<Round>, maxRounds: Int) {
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
        val doc = SpiellistePdf.create(context, players, rounds, maxRounds)
        try {
            val plain = ByteArrayOutputStream().also { doc.writeTo(it) }.toByteArray()
            val bytes = try {
                PdfAttachment.init(context)
                PdfAttachment.embed(
                    pdf = plain,
                    fileName = SpiellisteXml.FILE_NAME,
                    mimeType = "application/xml",
                    content = SpiellisteXml.toXml(players, rounds, Instant.now()).toByteArray(Charsets.UTF_8),
                    description = "Skat Spielliste (machine-readable)"
                )
            } catch (e: Exception) {
                // Attachment is a bonus; the printable PDF must still be delivered.
                Log.w("PdfExport", "Embedding spielliste.xml failed, exporting plain PDF", e)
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
