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

    fun embed(
        pdf: ByteArray,
        fileName: String,
        mimeType: String,
        content: ByteArray,
        description: String
    ): ByteArray {
        PDDocument.load(pdf).use { doc ->
            val file = PDEmbeddedFile(doc, ByteArrayInputStream(content))
            file.subtype = mimeType
            file.size = content.size
            file.creationDate = Calendar.getInstance()

            val spec = PDComplexFileSpecification()
            spec.file = fileName
            spec.fileUnicode = fileName
            spec.fileDescription = description
            spec.embeddedFile = file
            spec.embeddedFileUnicode = file
            spec.cosObject.setName(COSName.getPDFName("AFRelationship"), "Data")

            val tree = PDEmbeddedFilesNameTreeNode()
            tree.names = mapOf(fileName to spec)
            val catalog = doc.documentCatalog
            val names = catalog.names ?: PDDocumentNameDictionary(catalog).also { catalog.names = it }
            names.embeddedFiles = tree

            val af = COSArray()
            af.add(spec.cosObject)
            catalog.cosObject.setItem(COSName.getPDFName("AF"), af)

            val out = ByteArrayOutputStream()
            doc.save(out)
            return out.toByteArray()
        }
    }

    fun init(context: Context) = PDFBoxResourceLoader.init(context.applicationContext)
}
