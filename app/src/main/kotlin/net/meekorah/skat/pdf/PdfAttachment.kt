package net.meekorah.skat.pdf

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentNameDictionary
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile
import com.tom_roush.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar

/**
 * Embeds a file into an existing PDF (ISO 32000 embedded file, listed in the
 * catalog's /AF array with /AFRelationship /Data as used by PDF/A-3 and ZUGFeRD).
 * The result is NOT claimed to be PDF/A-3 conformant.
 */
object PdfAttachment {

    class Attachment(val fileName: String, val mimeType: String, val content: ByteArray, val description: String)

    fun embed(pdf: ByteArray, fileName: String, mimeType: String, content: ByteArray, description: String): ByteArray =
        embed(pdf, listOf(Attachment(fileName, mimeType, content, description)))

    /** Embeds all [attachments] (name tree keys must be sorted, so they are sorted by file name). */
    fun embed(pdf: ByteArray, attachments: List<Attachment>): ByteArray {
        PDDocument.load(pdf).use { doc ->
            val specs = java.util.TreeMap<String, PDComplexFileSpecification>()
            for (a in attachments) {
                val file = PDEmbeddedFile(doc, ByteArrayInputStream(a.content))
                file.subtype = a.mimeType
                file.size = a.content.size
                file.creationDate = Calendar.getInstance()

                val spec = PDComplexFileSpecification()
                spec.file = a.fileName
                spec.fileUnicode = a.fileName
                spec.fileDescription = a.description
                spec.embeddedFile = file
                spec.embeddedFileUnicode = file
                spec.cosObject.setName(COSName.getPDFName("AFRelationship"), "Data")
                specs[a.fileName] = spec
            }

            val tree = PDEmbeddedFilesNameTreeNode()
            tree.names = specs
            val catalog = doc.documentCatalog
            val names = catalog.names ?: PDDocumentNameDictionary(catalog).also { catalog.names = it }
            names.embeddedFiles = tree

            val af = COSArray()
            for (spec in specs.values) af.add(spec.cosObject)
            catalog.cosObject.setItem(COSName.getPDFName("AF"), af)

            val out = ByteArrayOutputStream()
            doc.save(out)
            return out.toByteArray()
        }
    }

    /** All embedded files of [pdf] by file name (empty if there are none). */
    fun extract(pdf: ByteArray): Map<String, ByteArray> {
        PDDocument.load(pdf).use { doc ->
            val names = doc.documentCatalog.names?.embeddedFiles?.names ?: return emptyMap()
            return names.mapValues { it.value.embeddedFile.toByteArray() }
        }
    }

    fun init(context: Context) = PDFBoxResourceLoader.init(context.applicationContext)
}
