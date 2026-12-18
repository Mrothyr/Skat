package net.meekorah.skat.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class PdfAttachmentTest {

    private fun blankPdf(): ByteArray {
        val out = ByteArrayOutputStream()
        PDDocument().use { d -> d.addPage(PDPage(PDRectangle.A4)); d.save(out) }
        return out.toByteArray()
    }

    @Test fun attachedXmlCanBeReadBack() {
        val xml = "<spielliste version=\"1\"/>".toByteArray()
        val result = PdfAttachment.embed(blankPdf(), "spielliste.xml", "application/xml", xml, "test")

        PDDocument.load(result).use { doc ->
            val files = doc.documentCatalog.names.embeddedFiles.names
            assertEquals(setOf("spielliste.xml"), files.keys)
            val spec = files.getValue("spielliste.xml")
            assertEquals("Data", spec.cosObject.getNameAsString("AFRelationship"))
            assertEquals("application/xml", spec.embeddedFile.subtype)
            assertArrayEquals(xml, spec.embeddedFile.toByteArray())
            assertEquals(1, doc.numberOfPages)
        }
    }
}
