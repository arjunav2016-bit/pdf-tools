package com.example.pdftools.data.processors

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceEntry
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.util.Matrix
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.example.pdftools.data.FormFieldInfo
import com.example.pdftools.data.FormFieldPlacement
import com.example.pdftools.data.TextAnnotation
import com.example.pdftools.data.ImageAnnotation
import com.example.pdftools.data.DiffLine
import com.example.pdftools.data.DiffType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.example.pdftools.data.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

import com.example.pdftools.utils.PageRangeUtils
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles PDF editing operations: watermark, page numbers, sign, edit annotations, forms, OCR, compare.
 */
@Singleton
class EditProcessor @Inject constructor() {

    /**
     * Overlays a custom text watermark on specified pages (or all pages if range is empty) with custom styling.
     */
    suspend fun addWatermark(
        context: Context,
        uri: Uri,
        text: String,
        colorHex: String,
        fontSize: Float,
        rotation: Float,
        opacity: Float,
        pageRange: String,
        isImage: Boolean = false,
        imageUri: Uri? = null,
        position: String = "center"
    ): Uri = withContext(Dispatchers.IO) {
        if (!isImage && text.trim().isEmpty()) {
            throw IllegalArgumentException("Watermark text cannot be empty.")
        }
        if (isImage && imageUri == null) {
            throw IllegalArgumentException("Watermark image cannot be empty.")
        }

        val tempInputFile = File.createTempFile("watermark_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Watermarked_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val totalPages = doc.numberOfPages
                val selectedPages = if (pageRange.trim().isEmpty()) {
                    (0 until totalPages).toList()
                } else {
                    PageRangeUtils.parsePageRanges(pageRange, totalPages)
                }
                
                if (selectedPages.isEmpty() && pageRange.trim().isNotEmpty()) {
                    throw IllegalArgumentException("Please enter a valid page range (e.g., 1-3, 5) within the document's bounds (1-$totalPages).")
                }
                
                // Pre-load image watermark once if applicable
                val imageXObject = if (isImage && imageUri != null) {
                    context.contentResolver.openInputStream(imageUri)?.use { input ->
                        val tempImgFile = File.createTempFile("watermark_img_", ".png", context.cacheDir)
                        tempImgFile.outputStream().use { out -> input.copyTo(out) }
                        val xobj = PDImageXObject.createFromFile(tempImgFile.absolutePath, doc)
                        tempImgFile.delete()
                        xobj
                    }
                } else {
                    null
                }

                val parsedColor = try {
                    android.graphics.Color.parseColor(colorHex)
                } catch (e: Exception) {
                    android.graphics.Color.GRAY
                }
                val r = android.graphics.Color.red(parsedColor) / 255f
                val g = android.graphics.Color.green(parsedColor) / 255f
                val b = android.graphics.Color.blue(parsedColor) / 255f
                
                val font = PDType1Font.HELVETICA_BOLD
                val margin = 36f

                for (pageIdx in selectedPages) {
                    val page = doc.getPage(pageIdx)
                    val width = page.mediaBox.width
                    val height = page.mediaBox.height
                    
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { contentStream ->
                        val extGS = PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = opacity
                        }
                        contentStream.setGraphicsStateParameters(extGS)

                        if (isImage && imageXObject != null) {
                            val targetWidth = fontSize * 2.5f
                            val targetHeight = targetWidth * (imageXObject.height.toFloat() / imageXObject.width.toFloat())

                            val cx = when {
                                position.endsWith("left") -> margin + targetWidth / 2f
                                position.endsWith("right") -> width - margin - targetWidth / 2f
                                else -> width / 2f
                            }
                            val cy = when {
                                position.startsWith("bottom") -> margin + targetHeight / 2f
                                position.startsWith("top") -> height - margin - targetHeight / 2f
                                else -> height / 2f
                            }

                            contentStream.saveGraphicsState()
                            val rad = Math.toRadians(rotation.toDouble())
                            val matrix = Matrix()
                            matrix.translate(cx, cy)
                            matrix.rotate(rad)
                            matrix.translate(-targetWidth / 2f, -targetHeight / 2f)
                            matrix.scale(targetWidth, targetHeight)
                            
                            contentStream.drawImage(imageXObject, matrix)
                            contentStream.restoreGraphicsState()
                        } else if (!isImage) {
                            contentStream.setNonStrokingColor(r, g, b)
                            
                            val safeText = text.filter { it.code in 32..126 }
                            contentStream.beginText()
                            contentStream.setFont(font, fontSize)
                            
                            val textWidth = font.getStringWidth(safeText) / 1000f * fontSize
                            val textHeight = fontSize

                            val cx = when {
                                position.endsWith("left") -> margin + textWidth / 2f
                                position.endsWith("right") -> width - margin - textWidth / 2f
                                else -> width / 2f
                            }
                            val cy = when {
                                position.startsWith("bottom") -> margin + textHeight / 2f
                                position.startsWith("top") -> height - margin - textHeight / 2f
                                else -> height / 2f
                            }

                            val rad = Math.toRadians(rotation.toDouble())
                            val cos = Math.cos(rad).toFloat()
                            val sin = Math.sin(rad).toFloat()
                            
                            contentStream.setTextMatrix(cos.toDouble(), sin.toDouble(), -sin.toDouble(), cos.toDouble(), cx.toDouble(), cy.toDouble())
                            contentStream.newLineAtOffset(-textWidth / 2f, -textHeight / 4f)
                            
                            contentStream.showText(safeText)
                            contentStream.endText()
                        }
                    }
                }
                doc.save(outputFile)
            }
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            outputFile.delete()
            throw e
        } finally {
            tempInputFile.delete()
        }
    }

    /**
     * Inserts page numbers at custom positions for specified pages (or all pages if range is empty).
     */
    suspend fun addPageNumbers(
        context: Context,
        uri: Uri,
        format: String, // "simple", "prefixed", "detailed"
        position: String, // "top_left", "top_center", "top_right", "bottom_left", "bottom_center", "bottom_right"
        fontSize: Float,
        pageRange: String = "",
        colorHex: String = "#80488D",
        rangeType: String = "all",
        startFromPage: Int = 1,
        startingNumber: Int = 1
    ): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("page_numbers_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "PageNumbered_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val totalPages = doc.numberOfPages
                
                val parsedColor = try {
                    android.graphics.Color.parseColor(colorHex)
                } catch (e: Exception) {
                    android.graphics.Color.GRAY
                }
                val r = android.graphics.Color.red(parsedColor) / 255f
                val g = android.graphics.Color.green(parsedColor) / 255f
                val b = android.graphics.Color.blue(parsedColor) / 255f
                
                for (pageIdx in 0 until totalPages) {
                    val shouldNumber = when (rangeType) {
                        "exclude_first" -> pageIdx > 0
                        "start_from" -> pageIdx >= (startFromPage - 1)
                        else -> {
                            if (pageRange.trim().isEmpty()) {
                                true
                            } else {
                                val parsedSelected = try { PageRangeUtils.parsePageRanges(pageRange, totalPages).toSet() } catch (_: Exception) { emptySet() }
                                pageIdx in parsedSelected
                            }
                        }
                    }
                    
                    if (!shouldNumber) continue
                    
                    val offset = when (rangeType) {
                        "exclude_first" -> pageIdx - 1
                        "start_from" -> pageIdx - (startFromPage - 1)
                        else -> pageIdx
                    }
                    val pageNum = startingNumber + offset
                    
                    val text = when (format) {
                        "simple" -> "$pageNum"
                        "prefixed" -> "Page $pageNum"
                        "detailed" -> "Page $pageNum of $totalPages"
                        else -> "$pageNum"
                    }
                    
                    val page = doc.getPage(pageIdx)
                    val width = page.mediaBox.width
                    val height = page.mediaBox.height
                    
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { contentStream ->
                        val extGS = PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = 1.0f
                        }
                        contentStream.setGraphicsStateParameters(extGS)
                        contentStream.setNonStrokingColor(r, g, b)
                        
                        val font = PDType1Font.HELVETICA
                        contentStream.beginText()
                        contentStream.setFont(font, fontSize)
                        
                        val textWidth = font.getStringWidth(text) / 1000f * fontSize
                        
                        val x = when {
                            position.endsWith("left") -> 36f
                            position.endsWith("right") -> width - textWidth - 36f
                            else -> (width - textWidth) / 2f
                        }
                        
                        val y = when {
                            position.startsWith("top") -> height - 36f - fontSize
                            else -> 36f
                        }
                        
                        contentStream.newLineAtOffset(x, y)
                        contentStream.showText(text)
                        contentStream.endText()
                    }
                }
                doc.save(outputFile)
            }
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            outputFile.delete()
            throw e
        } finally {
            tempInputFile.delete()
        }
    }

    /**
     * Overlays a handwritten signature or image onto a target page at specified coordinates offline.
     */
    suspend fun signPdf(
        context: Context,
        uri: Uri,
        signatureUri: Uri,
        pageIndex: Int,
        x: Float,
        y: Float,
        width: Float,
        height: Float
    ): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("sign_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Signed_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val totalPages = doc.numberOfPages
                val targetPageIndex = if (pageIndex in 0 until totalPages) pageIndex else 0
                val page = doc.getPage(targetPageIndex)
                
                context.contentResolver.openInputStream(signatureUri)?.use { sigStream ->
                    val bitmap = BitmapFactory.decodeStream(sigStream)
                    if (bitmap != null) {
                        val pdImage = com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory.createFromImage(doc, bitmap)
                        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { contentStream ->
                            contentStream.drawImage(pdImage, x, y, width, height)
                        }
                        bitmap.recycle()
                    } else {
                        throw IllegalArgumentException("Invalid signature image file.")
                    }
                }
                
                doc.save(outputFile)
            }
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            outputFile.delete()
            throw e
        } finally {
            tempInputFile.delete()
        }
    }

    /**
     * Stams text and image annotations onto specific coordinates of custom pages.
     */
    suspend fun editPdf(
        context: Context,
        uri: Uri,
        textAnnotations: List<TextAnnotation>,
        imageAnnotations: List<ImageAnnotation>
    ): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("edit_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Edited_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val textByPage = textAnnotations.groupBy { it.pageIndex }
                val imageByPage = imageAnnotations.groupBy { it.pageIndex }
                val activePages = (textByPage.keys + imageByPage.keys).toSet()
                
                for (pageIdx in activePages) {
                    if (pageIdx < 0 || pageIdx >= doc.numberOfPages) continue
                    val page = doc.getPage(pageIdx)
                    val width = page.mediaBox.width
                    val height = page.mediaBox.height
                    
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { contentStream ->
                        // 1. Draw Image Stamps
                        imageByPage[pageIdx]?.forEach { imgAnn ->
                            try {
                                val imgUri = Uri.parse(imgAnn.imageUri)
                                context.contentResolver.openInputStream(imgUri)?.use { input ->
                                    val bitmap = BitmapFactory.decodeStream(input)
                                    if (bitmap != null) {
                                        val pdImage = LosslessFactory.createFromImage(doc, bitmap)
                                        val pdfX = imgAnn.x * width
                                        val pdfY = (1f - imgAnn.y) * height
                                        val pdfW = imgAnn.width * width
                                        val pdfH = imgAnn.height * height
                                        
                                        // drawImage uses bottom-left origin. Since relative coordinates map top-left,
                                        // we translate bottom-left to (pdfX, pdfY - pdfH).
                                        contentStream.drawImage(pdImage, pdfX, pdfY - pdfH, pdfW, pdfH)
                                        bitmap.recycle()
                                    }
                                }
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                        
                        // 2. Draw Text Boxes
                        textByPage[pageIdx]?.forEach { textAnn ->
                            try {
                                if (textAnn.text.isNotEmpty()) {
                                    val parsedColor = try {
                                        android.graphics.Color.parseColor(textAnn.colorHex)
                                    } catch (e: Exception) {
                                        android.graphics.Color.BLACK
                                    }
                                    val r = android.graphics.Color.red(parsedColor) / 255f
                                    val g = android.graphics.Color.green(parsedColor) / 255f
                                    val b = android.graphics.Color.blue(parsedColor) / 255f
                                    
                                    contentStream.setNonStrokingColor(r, g, b)
                                    contentStream.beginText()
                                    contentStream.setFont(PDType1Font.HELVETICA_BOLD, textAnn.fontSize)
                                    
                                    val pdfX = textAnn.x * width
                                    val pdfY = (1f - textAnn.y) * height
                                    
                                    // Offset by font size to align correctly with top edge
                                    contentStream.newLineAtOffset(pdfX, pdfY - textAnn.fontSize)
                                    contentStream.showText(textAnn.text)
                                    contentStream.endText()
                                }
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }
                }
                
                doc.save(outputFile)
            }
            
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            outputFile.delete()
            throw e
        } finally {
            tempInputFile.delete()
        }
    }

    /**
     * Extracts dynamic form fields from standard PDF AcroForms.
     */
    suspend fun getFormFields(context: Context, uri: Uri): List<FormFieldInfo> = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("form_parse_", ".pdf", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val acroForm = doc.documentCatalog.acroForm
                if (acroForm == null) {
                    emptyList()
                } else {
                    acroForm.fieldTree.asSequence()
                        .filterIsInstance<com.tom_roush.pdfbox.pdmodel.interactive.form.PDTerminalField>()
                        .mapNotNull { field ->
                        val name = field.fullyQualifiedName ?: field.partialName ?: return@mapNotNull null
                        val type = when (field) {
                            is com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField -> "text"
                            is PDCheckBox -> "checkbox"
                            is PDRadioButton -> if (field.onValues.size == 1) "radio" else "other"
                            is com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice -> "choice"
                            is com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField -> "signature"
                            else -> "other"
                        }
                        
                        val value = field.valueAsString ?: ""
                        val options = if (field is com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice) {
                            field.optionsDisplayValues ?: field.optionsExportValues ?: emptyList()
                        } else {
                            emptyList()
                        }
                        
                        FormFieldInfo(name, type, value, options)
                    }.toList()
                }
            }
        } finally {
            tempInputFile.delete()
        }
    }

    /**
     * Fills dynamic fields inside interactive PDF AcroForms entirely offline.
     */
    suspend fun fillPdfFields(
        context: Context,
        uri: Uri,
        fieldValues: Map<String, String>
    ): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("form_fill_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Filled_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val acroForm = doc.documentCatalog.acroForm
                if (acroForm != null) {
                    acroForm.needAppearances = true
                    
                    for ((fieldName, value) in fieldValues) {
                        val field = requireNotNull(acroForm.getField(fieldName)) {
                            "Form field '$fieldName' no longer exists."
                        }
                        val isChecked = value in listOf("true", "Yes", "1")
                        when (field) {
                            is PDCheckBox -> if (isChecked) field.check() else field.unCheck()
                            is PDRadioButton -> field.setValue(
                                if (isChecked) field.onValues.single() else "Off"
                            )
                            is com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice -> {
                                val index = field.optionsDisplayValues.indexOf(value)
                                field.setValue(field.optionsExportValues.getOrNull(index) ?: value)
                            }
                            else -> field.setValue(value)
                        }
                    }
                } else {
                    throw IllegalArgumentException("This PDF does not contain an interactive AcroForm.")
                }
                doc.save(outputFile)
            }
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            outputFile.delete()
            throw e
        } finally {
            tempInputFile.delete()
        }
    }

    /**
     * Extracts text from a PDF, falling back to on-device OCR using Google ML Kit if needed.
     */
    suspend fun ocrPdf(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("ocr_input_", ".pdf", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val stripper = PDFTextStripper()
                val ocrText = StringBuilder()
                val renderer = PDFRenderer(doc)
                var recognizer: com.google.mlkit.vision.text.TextRecognizer? = null
                var recognizerRequested = false
                try {
                    for (i in 0 until doc.numberOfPages) {
                        currentCoroutineContext().ensureActive()
                        val pageNumber = i + 1
                        stripper.startPage = pageNumber
                        stripper.endPage = pageNumber
                        val embeddedText = stripper.getText(doc).orEmpty()
                        if (embeddedText.isNotBlank()) {
                            ocrText.appendLine(embeddedText.trimEnd())
                            continue
                        }
                        if (!recognizerRequested) {
                            recognizerRequested = true
                            val language = UserPreferencesRepository(context).preferences.first().ocrLanguage
                            val options = when (language) {
                                "chinese" -> ChineseTextRecognizerOptions.Builder().build()
                                "devanagari" -> DevanagariTextRecognizerOptions.Builder().build()
                                "japanese" -> JapaneseTextRecognizerOptions.Builder().build()
                                "korean" -> KoreanTextRecognizerOptions.Builder().build()
                                else -> TextRecognizerOptions.DEFAULT_OPTIONS
                            }
                            recognizer = runCatching { TextRecognition.getClient(options) }.getOrNull()
                        }
                        val pageRecognizer = recognizer
                        if (pageRecognizer == null) {
                            ocrText.appendLine("[Page $pageNumber: OCR unavailable]")
                            continue
                        }
                        val bitmap = renderer.renderImageWithDPI(i, 150f, ImageType.ARGB)
                        try {
                            val image = com.google.mlkit.vision.common.InputImage.fromBitmap(bitmap, 0)
                            val result = com.google.android.gms.tasks.Tasks.await(pageRecognizer.process(image))
                            ocrText.appendLine(result.text.ifBlank { "[Page $pageNumber: No text recognized]" })
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            android.util.Log.w("EditProcessor", "OCR failed on page $pageNumber", e)
                            ocrText.appendLine("[Page $pageNumber: OCR failed]")
                        } finally {
                            bitmap.recycle()
                        }
                    }
                } finally {
                    recognizer?.close()
                }
                
                if (ocrText.trim().isNotEmpty()) {
                    ocrText.toString()
                } else {
                    "No text could be recognized in this document."
                }
            }
        } finally {
            tempInputFile.delete()
        }
    }

    /**
     * Compares two PDF documents line-by-line using standard LCS diff.
     */
    suspend fun comparePdf(
        context: Context, uriA: Uri, uriB: Uri, allowEmptyText: Boolean = false
    ): List<DiffLine> = withContext(Dispatchers.IO) {
        val textA = extractAllText(context, uriA)
        val textB = extractAllText(context, uriB)
        
        val linesA = textA.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        val linesB = textB.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        
        require(allowEmptyText || linesA.isNotEmpty() || linesB.isNotEmpty()) {
            "Neither PDF has searchable text. Use visual comparison for scanned pages."
        }
        if (linesA == linesB) return@withContext linesA.map { DiffLine(it, DiffType.EQUAL) }
        val m = linesA.size
        val n = linesB.size
        
        require((m + 1L) * (n + 1L) <= 4_000_000L) {
            "These PDFs have too many lines to compare at once. Split them or use visual comparison."
        }
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 1..m) {
            currentCoroutineContext().ensureActive()
            for (j in 1..n) {
                if (linesA[i - 1] == linesB[j - 1]) {
                    dp[i][j] = dp[i - 1][j - 1] + 1
                } else {
                    dp[i][j] = maxOf(dp[i - 1][j], dp[i][j - 1])
                }
            }
        }
        
        var i = m
        var j = n
        val diff = mutableListOf<DiffLine>()
        while (i > 0 || j > 0) {
            if (i > 0 && j > 0 && linesA[i - 1] == linesB[j - 1]) {
                diff.add(DiffLine(linesA[i - 1], DiffType.EQUAL))
                i--
                j--
            } else if (j > 0 && (i == 0 || dp[i][j - 1] >= dp[i - 1][j])) {
                diff.add(DiffLine(linesB[j - 1], DiffType.ADDED))
                j--
            } else if (i > 0) {
                diff.add(DiffLine(linesA[i - 1], DiffType.DELETED))
                i--
            }
        }
        diff.reverse()
        diff
    }

    suspend fun findVisualDifferences(context: Context, uriA: Uri, uriB: Uri): List<Int> =
        withContext(Dispatchers.IO) {
            loadPdf(context, uriA).use { first ->
                loadPdf(context, uriB).use { second ->
                    val firstRenderer = PDFRenderer(first)
                    val secondRenderer = PDFRenderer(second)
                    val differences = mutableListOf<Int>()
                    for (index in 0 until maxOf(first.numberOfPages, second.numberOfPages)) {
                        currentCoroutineContext().ensureActive()
                        if (index >= first.numberOfPages || index >= second.numberOfPages) {
                            differences.add(index + 1)
                            continue
                        }
                        val firstBox = first.getPage(index).cropBox
                        val secondBox = second.getPage(index).cropBox
                        val scale = minOf(
                            1f,
                            1280f / maxOf(firstBox.width, firstBox.height, secondBox.width, secondBox.height)
                        )
                        val firstImage = firstRenderer.renderImage(index, scale, ImageType.RGB)
                        try {
                            val secondImage = secondRenderer.renderImage(index, scale, ImageType.RGB)
                            try {
                                if (!firstImage.sameAs(secondImage)) differences.add(index + 1)
                            } finally {
                                secondImage.recycle()
                            }
                        } finally {
                            firstImage.recycle()
                        }
                    }
                    differences
                }
            }
        }

    private fun loadPdf(context: Context, uri: Uri): PDDocument {
        val input = requireNotNull(context.contentResolver.openInputStream(uri)) {
            "Could not open the selected PDF."
        }
        val memory = com.tom_roush.pdfbox.io.MemoryUsageSetting.setupTempFileOnly()
            .setTempDir(context.cacheDir)
        return input.use { PDDocument.load(it, memory) }
    }

    private fun extractAllText(context: Context, uri: Uri): String {
        return loadPdf(context, uri).use { doc ->
            PDFTextStripper().getText(doc).orEmpty()
        }
    }

    suspend fun buildPdfForm(
        context: Context,
        uri: Uri,
        fields: List<FormFieldPlacement>
    ): Uri = withContext(Dispatchers.IO) {
        require(fields.isNotEmpty()) { "Add at least one form field." }
        val names = fields.map { it.field.name }
        require(names.all { it.isNotBlank() && '.' !in it } && names.distinct().size == names.size) {
            "Use unique, nonblank field names without periods."
        }
        val output = File.createTempFile("Form_", ".pdf", context.cacheDir)
        try {
            loadPdf(context, uri).use { document ->
                require(document.numberOfPages > 0) { "The PDF has no pages." }
                val page = document.getPage(0)
                require(page.rotation == 0) { "Rotate the first page upright before placing form fields." }
                val crop = page.cropBox
                val catalog = document.documentCatalog
                val form = catalog.acroForm ?: PDAcroForm(document).also { catalog.acroForm = it }
                require(!form.hasXFA()) { "Building fields in an XFA form is unsupported." }
                val resources = form.defaultResources ?: PDResources().also { form.defaultResources = it }
                val font = resources.add(PDType1Font.HELVETICA)
                for (placement in fields) {
                    currentCoroutineContext().ensureActive()
                    val spec = placement.field
                    require(form.getField(spec.name) == null) { "A form field named '${spec.name}' already exists." }
                    val field = when (spec.type) {
                        "checkbox" -> PDCheckBox(form)
                        "radio" -> PDRadioButton(form)
                        "choice" -> PDComboBox(form).apply {
                            require(spec.options.isNotEmpty()) { "Add choices for '${spec.name}'." }
                            setOptions(spec.options)
                            defaultAppearance = "/${font.name} 0 Tf 0 g"
                        }
                        else -> PDTextField(form).apply { defaultAppearance = "/${font.name} 0 Tf 0 g" }
                    }
                    field.partialName = spec.name
                    field.isRequired = placement.required
                    val widget = field.widgets.single()
                    val width = (placement.width * crop.width).coerceAtMost((1f - placement.x) * crop.width)
                    val height = (placement.height * crop.height).coerceAtMost((1f - placement.y) * crop.height)
                    require(width > 0f && height > 0f && placement.x >= 0f && placement.y >= 0f) {
                        "Field '${spec.name}' must be inside the page."
                    }
                    widget.rectangle = PDRectangle(
                        crop.lowerLeftX + placement.x * crop.width,
                        crop.upperRightY - placement.y * crop.height - height,
                        width,
                        height
                    )
                    widget.page = page
                    widget.isPrinted = true
                    widget.borderStyle = PDBorderStyleDictionary().apply {
                        this.width = if (placement.borderStyle == "filled") 0f else 1f
                        style = if (placement.borderStyle == "dashed") PDBorderStyleDictionary.STYLE_DASHED
                            else PDBorderStyleDictionary.STYLE_SOLID
                    }
                    form.fields.add(field)
                    page.annotations = page.annotations + widget
                    if (field is PDButton) {
                        widget.appearance = buttonAppearance(document, width, height)
                        field.setValue(if (spec.value in listOf("true", "Yes", "1")) "Yes" else "Off")
                    } else if (field !is PDComboBox || spec.value.isNotEmpty()) {
                        field.setValue(spec.value)
                    }
                }
                document.save(output)
            }
            Uri.fromFile(output)
        } catch (e: Exception) {
            output.delete()
            throw e
        }
    }

    private fun buttonAppearance(document: PDDocument, width: Float, height: Float): PDAppearanceDictionary {
        val appearances = COSDictionary()
        for (checked in listOf(false, true)) {
            val stream = PDAppearanceStream(document).apply {
                resources = PDResources()
                bBox = PDRectangle(width, height)
            }
            val edge = minOf(width, height)
            PDPageContentStream(document, stream).use { content ->
                content.addRect(edge * 0.08f, edge * 0.08f, edge * 0.84f, edge * 0.84f)
                content.stroke()
                if (checked) {
                    content.moveTo(edge * 0.22f, edge * 0.52f)
                    content.lineTo(edge * 0.43f, edge * 0.27f)
                    content.lineTo(edge * 0.78f, edge * 0.77f)
                    content.stroke()
                }
            }
            appearances.setItem(COSName.getPDFName(if (checked) "Yes" else "Off"), stream)
        }
        return PDAppearanceDictionary().apply { setNormalAppearance(PDAppearanceEntry(appearances)) }
    }
}
