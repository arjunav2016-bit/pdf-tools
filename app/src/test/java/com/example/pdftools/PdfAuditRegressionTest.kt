package com.example.pdftools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.pdftools.data.PdfProcessor
import com.example.pdftools.data.processors.ConvertProcessor
import com.example.pdftools.data.processors.EditProcessor
import com.example.pdftools.data.processors.OptimizeProcessor
import com.example.pdftools.data.processors.OrganizeProcessor
import com.example.pdftools.data.processors.SecurityProcessor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDNonTerminalField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import kotlinx.coroutines.test.runTest
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfAuditRegressionTest {
    private lateinit var context: Context
    private val processor = PdfProcessor(
        OrganizeProcessor(), OptimizeProcessor(), ConvertProcessor(), EditProcessor(),
        SecurityProcessor { _, _, _ ->
            Bitmap.createBitmap(612, 792, Bitmap.Config.ARGB_8888)
        }
    )

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
    }

    private fun file(suffix: String) = File.createTempFile("edge_audit_", suffix, context.cacheDir)
    private fun uri(file: File) = Uri.fromFile(file)
    private fun output(uri: Uri) = File(checkNotNull(uri.path))
    private fun pdf(configure: (PDDocument) -> Unit): File = file(".pdf").also { file ->
        PDDocument().use { doc ->
            configure(doc)
            doc.save(file)
        }
    }
    private fun textPage(doc: PDDocument, text: String): PDPage {
        val page = PDPage(PDRectangle.LETTER)
        doc.addPage(page)
        PDPageContentStream(doc, page).use { contents ->
            contents.beginText()
            contents.setFont(PDType1Font.HELVETICA, 12f)
            contents.newLineAtOffset(54f, 710f)
            contents.showText(text)
            contents.endText()
        }
        return page
    }

    @Test
    fun wordToPdfPreservesLongLinesAndCarriesShapedText() = runTest {
        val input = file(".docx")
        XWPFDocument().use { document ->
            document.createParagraph().createRun().setText("First " + "x".repeat(150) + "ENDMARKER")
            document.createParagraph().createRun().setText("Script: \u0D2E\u0D32\u0D2F\u0D3E\u0D33\u0D02")
            input.outputStream().use(document::write)
        }
        PDDocument.load(output(processor.convertWordToPdf(context, uri(input)))).use { doc ->
            val text = PDFTextStripper().getText(doc)
            assertTrue(text.contains("First"))
            assertFalse(text.contains("..."))
            assertTrue(text.contains("ENDMARKER"))
            val resources = doc.getPage(0).resources
            assertTrue(resources.xObjectNames.any())
            val actualText = com.tom_roush.pdfbox.cos.COSName.getPDFName("ActualText")
            assertTrue(resources.propertiesNames.any {
                resources.getProperties(it).cosObject.getString(actualText).orEmpty()
                    .contains("\u0D2E\u0D32\u0D2F\u0D3E\u0D33\u0D02")
            })
        }
    }

    @Test
    fun compressionPreservesPaperSizeAndSearchableText() = runTest {
        val input = pdf { textPage(it, "Searchable original") }
        val result = output(processor.compressPdf(context, uri(input)))
        assertTrue(result.length() <= input.length())
        PDDocument.load(result).use { doc ->
            assertEquals(1, doc.numberOfPages)
            assertEquals(PDRectangle.LETTER.width, doc.getPage(0).mediaBox.width, 0f)
            assertEquals(PDRectangle.LETTER.height, doc.getPage(0).mediaBox.height, 0f)
            assertEquals("Searchable original", PDFTextStripper().getText(doc).trim())
        }
    }

    @Test
    fun mixedOcrProcessesTheScannedPageAfterTheTextLayer() = runTest {
        val input = pdf { doc ->
            textPage(doc, "Text from page one")
            val scannedPage = PDPage()
            doc.addPage(scannedPage)
            val bitmap = Bitmap.createBitmap(700, 200, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).apply {
                drawColor(android.graphics.Color.WHITE)
                drawText("SCANNED TEXT", 30f, 100f, Paint().apply { textSize = 50f })
            }
            try {
                PDPageContentStream(doc, scannedPage).use {
                    it.drawImage(LosslessFactory.createFromImage(doc, bitmap), 0f, 300f, 600f, 171f)
                }
            } finally {
                bitmap.recycle()
            }
        }
        val text = processor.ocrPdf(context, uri(input))
        assertTrue(text.startsWith("Text from page one"))
        assertTrue(text.contains("[Page 2:") || text.contains("SCANNED TEXT", ignoreCase = true))
    }

    @Test
    fun batchImageReductionReportsBadInputsAndRemovesPartialOutputs() = runTest {
        val valid = file(".png")
        val invalid = file(".png").apply { writeText("invalid image") }
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        try {
            valid.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        org.robolectric.shadows.ShadowBitmapFactory.setAllowInvalidImageData(false)
        val before = context.cacheDir.list().orEmpty().toSet()
        val error = runCatching {
            processor.reduceImageSize(context, listOf(uri(valid), uri(invalid)))
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("Image 2"))
        val created = context.cacheDir.list().orEmpty().toSet() - before
        assertFalse(created.any { it.startsWith("Reduced_") })
    }

    @Test
    fun nestedFormInputIsDiscoverableAndFillable() = runTest {
        val input = pdf { doc ->
            val page = PDPage()
            doc.addPage(page)
            val form = PDAcroForm(doc)
            doc.documentCatalog.acroForm = form
            val group = PDNonTerminalField(form).apply { partialName = "Section" }
            val child = PDTextField(form).apply { partialName = "Answer" }
            group.children = listOf(child)
            form.fields = listOf(group)
        }
        PDDocument.load(input).use { doc ->
            val form = doc.documentCatalog.acroForm
            assertNotNull(form.getField("Section.Answer"))
        }
        val listed = processor.getFormFields(context, uri(input))
        assertEquals(listOf("Section.Answer"), listed.map { it.name })
        assertEquals("text", listed.single().type)
        val filled = output(processor.fillPdfFields(context, uri(input), mapOf("Section.Answer" to "42")))
        PDDocument.load(filled).use { doc ->
            assertEquals("42", doc.documentCatalog.acroForm.getField("Section.Answer").valueAsString)
        }
    }

    @Test
    fun redactionSanitizationClearsMetadataAndKeepsUnrelatedComments() = runTest {
        val input = pdf { doc ->
            doc.documentInformation.author = "Sample author"
            textPage(doc, "REDACT ME")
            val other = textPage(doc, "Second page")
            other.annotations = listOf(PDAnnotationText().apply {
                contents = "A comment on page two"
                rectangle = PDRectangle(20f, 20f, 20f, 20f)
            })
        }
        val redacted = processor.redactPdf(context, uri(input), 0, 0f, 0f, 0f, 0f, "REDACT ME")
        PDDocument.load(output(redacted)).use { doc ->
            assertNull(doc.documentInformation.author)
            assertEquals("A comment on page two", doc.getPage(1).annotations.single().contents)
            assertTrue(PDFTextStripper().getText(doc).contains("Second page"))
        }
    }
    @Test
    fun redactionDropsOriginalImageFromInheritedPageResources() = runTest {
        val input = pdf { doc ->
            val page = PDPage()
            doc.addPage(page)
            val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(android.graphics.Color.RED)
                PDPageContentStream(doc, page).use { stream ->
                    stream.drawImage(LosslessFactory.createFromImage(doc, bitmap), 50f, 50f, 32f, 24f)
                }
                val resourcesKey = com.tom_roush.pdfbox.cos.COSName.RESOURCES
                doc.pages.cosObject.setItem(resourcesKey, page.resources)
                page.cosObject.removeItem(resourcesKey)
            } finally {
                bitmap.recycle()
            }
        }
        val redacted = processor.redactPdf(context, uri(input), 0, 48f, 48f, 36f, 28f, null)
        PDDocument.load(output(redacted)).use { doc ->
            val root = doc.pages.cosObject
            val key = com.tom_roush.pdfbox.cos.COSName.RESOURCES
            assertNull(root.getDictionaryObject(key))
            val resources = doc.getPage(0).resources
            val images = resources.xObjectNames.map { resources.getXObject(it) }
                .filterIsInstance<com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject>()
            assertEquals(1, images.size)
            assertFalse(images.any { it.width == 32 && it.height == 24 })
        }
    }
    @Test
    fun legacyExcelWorkbookExportsItsContent() = runTest {
        val input = file(".xls")
        org.apache.poi.hssf.usermodel.HSSFWorkbook().use { workbook ->
            workbook.createSheet("Data").createRow(0).createCell(0).setCellValue("Legacy text")
            input.outputStream().use(workbook::write)
        }
        val converted = output(processor.convertExcelToPdf(context, uri(input)))
        PDDocument.load(converted).use { doc ->
            assertTrue(PDFTextStripper().getText(doc).contains("Legacy text"))
        }
    }
}
