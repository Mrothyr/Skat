package net.meekorah.skat.protocol

import net.meekorah.skat.pdf.PdfAttachment
import net.meekorah.skat.table.EnterResult
import net.meekorah.skat.table.Examples
import net.meekorah.skat.table.GameInput
import net.meekorah.skat.table.TableEngine
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream

class TableResumeTest {
    private val defBytes = Examples.bytes("unser-tisch.json")
    private val names = listOf("Anna", "Bert", "Cleo")

    private fun kontra() = GameInput("farbspiel", mapOf("soloist" to 0, "suit" to "kreuz", "result" to "lost", "kontra" to true))
    private fun plain(s: Int = 1) = GameInput("farbspiel", mapOf("soloist" to s, "suit" to "kreuz"))

    /** An unfinished table (3 games of 36) saved as the attachments of a PDF. */
    private fun savedTable(): Pair<TableEngine, Map<String, ByteArray>> {
        val def = Examples.definition("unser-tisch")
        val e = TableEngine(def, names)
        for (g in listOf(kontra(), plain(), GameInput("ramsch", mapOf("verlierer" to listOf(2), "augen" to 45)))) assertTrue(e.enter(g) is EnterResult.Ok)
        val xml = Spielprotokoll.toXml(def, Canonical.definitionHashHex(defBytes), names, Spielprotokoll.gamesOf(def, e.results), "2026-01-01T00:00:00Z")
        return e to mapOf(TableResume.DEFINITION_FILE to defBytes, Spielprotokoll.FILE_NAME to xml.toByteArray())
    }

    @Test fun unfinishedTableIsRestoredAndCanBePlayedOn() {
        val (orig, files) = savedTable()
        val t = TableResume.fromAttachments(files, "de")
        assertEquals(names, t.playerNames)
        assertEquals(orig.totals, t.engine.totals)
        assertEquals(orig.settlement, t.engine.settlement)
        assertEquals(4, t.engine.nextGameNo)
        assertFalse(t.engine.isSheetComplete)
        // the Bock block of the first game (games 2-4) is still known: game 4 counts double
        val r = t.engine.enter(plain(0)) as EnterResult.Ok
        assertEquals(48, r.result.value)
        assertEquals(5, t.engine.nextGameNo)
    }

    @Test fun obligationsSurviveTheRoundTrip() {
        val def = Examples.definition("unser-tisch")
        val e = TableEngine(def, names)
        e.enter(GameInput("farbspiel", mapOf("soloist" to 0, "suit" to "kreuz", "result" to "geteilt")))
        val xml = Spielprotokoll.toXml(def, Canonical.definitionHashHex(defBytes), names, Spielprotokoll.gamesOf(def, e.results), "t")
        val t = TableResume.fromAttachments(mapOf(TableResume.DEFINITION_FILE to defBytes, Spielprotokoll.FILE_NAME to xml.toByteArray()), "de")
        assertEquals(1, t.engine.obligationMessages().size)
        assertTrue(t.engine.enter(plain()) is EnterResult.Rejected)
    }

    private fun rejected(files: Map<String, ByteArray>): String =
        try { TableResume.fromAttachments(files, "de"); fail("accepted"); "" } catch (e: ResumeError) { e.message!! }

    @Test fun missingAttachmentsAreRejected() {
        val (_, files) = savedTable()
        assertTrue(rejected(files - TableResume.DEFINITION_FILE).contains("Tischdefinition"))
        assertTrue(rejected(files - Spielprotokoll.FILE_NAME).contains("Spielprotokoll"))
    }

    @Test fun tamperedProtocolOrDefinitionIsRejected() {
        val (_, files) = savedTable()
        val xml = String(files.getValue(Spielprotokoll.FILE_NAME))
        val wrongScore = xml.replaceFirst(Regex("<delta player=.0.>-?[0-9]+"), "<delta player=\"0\">1")
        assertTrue(rejected(files + (Spielprotokoll.FILE_NAME to wrongScore.toByteArray())).contains("Wertung"))
        // a different definition than the one the protocol was written for
        val other = Examples.bytes("skatordnung.json")
        assertTrue(rejected(files + (TableResume.DEFINITION_FILE to other)).contains("Definition"))
        assertTrue(rejected(files + (TableResume.DEFINITION_FILE to "{}".toByteArray())).contains("ungültig"))
    }

    @Test fun roundTripThroughARealPdf() {
        val (orig, files) = savedTable()
        val blank = ByteArrayOutputStream().also { out -> PDDocument().use { d -> d.addPage(PDPage(PDRectangle.A4)); d.save(out) } }.toByteArray()
        val pdf = PdfAttachment.embed(blank, files.map { (n, b) -> PdfAttachment.Attachment(n, "application/octet-stream", b, n) })
        val t = TableResume.fromAttachments(PdfAttachment.extract(pdf), "de")
        assertEquals(orig.totals, t.engine.totals)
        assertTrue(PdfAttachment.extract(blank).isEmpty())
    }
}
