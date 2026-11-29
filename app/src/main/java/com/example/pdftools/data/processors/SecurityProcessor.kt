package com.example.pdftools.data.processors

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections
import java.util.IdentityHashMap

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Handles PDF security operations: protect, unlock, redact.
 */
@Singleton
class SecurityProcessor internal constructor(
    private val renderPage: (File, Int, PDRectangle) -> Bitmap
) {
    @Inject constructor() : this(::renderRedactionPage)

    private companion object {
        const val REDACTION_DPI = 300f
        const val REDACTION_PADDING_POINTS = 2f

        fun renderRedactionPage(file: File, index: Int, cropBox: PDRectangle): Bitmap {
            val width = cropBox.width
            val height = cropBox.height
            require(width.isFinite() && height.isFinite() && width > 0f && height > 0f) {
                "The selected page has invalid dimensions."
            }
            val scale = minOf(REDACTION_DPI / 72f, 4096f / maxOf(width, height))
            val bitmapWidth = ceil(width * scale).toInt().coerceIn(1, 4096)
            val bitmapHeight = ceil(height * scale).toInt().coerceIn(1, 4096)
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor.dup()).use { renderer ->
                    renderer.openPage(index).use { page ->
                        require(abs(page.width - width) <= 1f && abs(page.height - height) <= 1f) {
                            "The page renderer reported different dimensions. This page cannot be redacted safely."
                        }
                        val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
                        try {
                            bitmap.eraseColor(Color.WHITE)
                            val transform = Matrix().apply {
                                setScale(bitmapWidth / width, bitmapHeight / height)
                            }
                            page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            return bitmap
                        } catch (error: Throwable) {
                            bitmap.recycle()
                            throw error
                        }
                    }
                }
            }
        }
    }

    /**
     * Encrypts/Protects a PDF document using standard 128-bit or strong 256-bit AES security.
     */
    suspend fun protectPdf(
        context: Context,
        uri: Uri,
        password: String,
        securityTier: String = "standard",
        openPasswordEnabled: Boolean = true,
        restrictPermissionsEnabled: Boolean = false
    ): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("protect_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Protected_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val ap = AccessPermission()
                if (restrictPermissionsEnabled) {
                    ap.setCanPrint(false)
                    ap.setCanModify(false)
                    ap.setCanExtractContent(false)
                    ap.setCanModifyAnnotations(false)
                    ap.setCanFillInForm(false)
                }
                
                val userPassword = if (openPasswordEnabled) password else ""
                val ownerPassword = if (restrictPermissionsEnabled) {
                    if (userPassword.isEmpty()) password else password + "_owner"
                } else {
                    password
                }
                
                val spp = StandardProtectionPolicy(ownerPassword, userPassword, ap)
                spp.encryptionKeyLength = if (securityTier == "strong") 256 else 128
                doc.protect(spp)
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
     * Decrypts/Unlocks a password-protected PDF document.
     */
    suspend fun unlockPdf(context: Context, uri: Uri, password: String): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("unlock_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Unlocked_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            // Attempt to load the document with the password.
            // If the password is wrong, this will throw an InvalidPasswordException (IOException).
            PDDocument.load(tempInputFile, password).use { doc ->
                if (doc.isEncrypted) {
                    doc.setAllSecurityToBeRemoved(true)
                }
                doc.save(outputFile)
            }
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            outputFile.delete()
            // Throw a cleaner message on password error
            if (e.message?.contains("password", ignoreCase = true) == true || 
                e.javaClass.simpleName.contains("Password", ignoreCase = true)) {
                throw IllegalArgumentException("Invalid password. Please enter the correct password.")
            }
            throw e
        } finally {
            tempInputFile.delete()
        }
    }

    /**
     * Redacts a target page by replacing its content stream with a rasterized page image.
     * Manual coordinates are always applied and matching text runs add extra redaction areas.
     */
    suspend fun redactPdf(
        context: Context,
        uri: Uri,
        pageIndex: Int,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        textToRedact: String?,
        redactionStyle: String = "black",
        sanitizeMetadata: Boolean = true
    ): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("redact_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Redacted_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                require(pageIndex in 0 until doc.numberOfPages) { "Select a valid page to redact." }
                val targetPageIndex = pageIndex
                val page = doc.getPage(targetPageIndex)
                require(page.rotation == 0) { "Rotate this page upright before redacting it." }
                val textMatches = findTextRedactionAreas(doc, targetPageIndex, textToRedact)
                require(textToRedact.isNullOrBlank() || textMatches.isNotEmpty()) {
                    "The text was not found on page ${targetPageIndex + 1}."
                }

                val redactionAreas = buildList {
                    if (width > 0f && height > 0f) {
                        val crop = page.cropBox
                        val left = maxOf(x, crop.lowerLeftX)
                        val bottom = maxOf(y, crop.lowerLeftY)
                        val right = minOf(x + width, crop.upperRightX)
                        val top = minOf(y + height, crop.upperRightY)
                        require(right > left && top > bottom) { "The redaction box is outside the page." }
                        add(PDRectangle(left, bottom, right - left, top - bottom))
                    }
                    addAll(textMatches)
                }
                require(redactionAreas.isNotEmpty()) {
                    "Provide a redaction box or text to redact."
                }

                val originalPageData = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
                page.contentStreams.forEachRemaining { originalPageData.add(it.cosObject) }
                page.annotations.forEach { originalPageData.add(it.cosObject) }
                page.cosObject.getDictionaryObject(COSName.THUMB)?.let { originalPageData.add(it) }
                val originalImages = page.resources?.cosObject?.getDictionaryObject(COSName.XOBJECT)
                visitPdfObjects(originalImages) { if (it is COSStream) originalPageData.add(it) }

                val bitmap = renderPage(tempInputFile, targetPageIndex, page.cropBox)
                try {
                    paintRedactionAreas(bitmap, page.cropBox, redactionAreas, redactionStyle)
                    val redactedPageImage = JPEGFactory.createFromImage(doc, bitmap, 0.98f)

                    // Remove the page's old streams, including resources inherited from its ancestors.
                    detachInheritedResources(doc, page)
                    page.resources = PDResources()
                    page.cosObject.removeItem(COSName.CONTENTS)
                    page.cosObject.removeItem(COSName.ANNOTS)
                    page.cosObject.removeItem(COSName.THUMB)
                    PDPageContentStream(
                        doc,
                        page,
                        PDPageContentStream.AppendMode.OVERWRITE,
                        true,
                        true
                    ).use { contentStream ->
                        contentStream.drawImage(
                            redactedPageImage,
                            page.cropBox.lowerLeftX,
                            page.cropBox.lowerLeftY,
                            page.cropBox.width,
                            page.cropBox.height
                        )
                    }
                } finally {
                    bitmap.recycle()
                }

                if (sanitizeMetadata) {
                    doc.documentInformation = PDDocumentInformation()
                    doc.documentCatalog.metadata = null
                    doc.pages.forEach { it.cosObject.removeItem(COSName.METADATA) }
                }

                // A shared original image or annotation can still be reachable from another PDF object.
                visitPdfObjects(doc.document.trailer) {
                    require(it !in originalPageData) {
                        "The selected page shares source content with other PDF objects and cannot be redacted safely."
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

    private fun paintRedactionAreas(
        bitmap: Bitmap,
        cropBox: PDRectangle,
        areas: List<PDRectangle>,
        redactionStyle: String
    ) {
        val scaleX = bitmap.width / cropBox.width
        val scaleY = bitmap.height / cropBox.height
        val paint = Paint().apply {
            color = if (redactionStyle == "white") {
                android.graphics.Color.WHITE
            } else {
                android.graphics.Color.BLACK
            }
            style = Paint.Style.FILL
        }
        val patternPaint = Paint().apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        val canvas = Canvas(bitmap)

        areas.forEach { area ->
            val left = (area.lowerLeftX - cropBox.lowerLeftX) * scaleX
            val top = (cropBox.upperRightY - area.upperRightY) * scaleY
            val right = (area.upperRightX - cropBox.lowerLeftX) * scaleX
            val bottom = (cropBox.upperRightY - area.lowerLeftY) * scaleY
            val rect = RectF(floor(left), floor(top), ceil(right), ceil(bottom))
            canvas.drawRect(rect, paint)
            if (redactionStyle == "patterned") {
                canvas.save()
                canvas.clipRect(rect)
                var x = rect.left - rect.height()
                while (x < rect.right) {
                    canvas.drawLine(x, rect.bottom, x + rect.height(), rect.top, patternPaint)
                    x += 24f
                }
                canvas.restore()
            }
        }
    }

    private fun detachInheritedResources(doc: PDDocument, target: PDPage) {
        val ancestorsWithResources = mutableListOf<COSDictionary>()
        var parent = target.cosObject.getDictionaryObject(COSName.PARENT) as? COSDictionary
        while (parent != null) {
            if (parent.containsKey(COSName.RESOURCES)) ancestorsWithResources.add(parent)
            parent = parent.getDictionaryObject(COSName.PARENT) as? COSDictionary
        }
        if (ancestorsWithResources.isEmpty()) return
        for (page in doc.pages) {
            if (page.cosObject !== target.cosObject && !page.cosObject.containsKey(COSName.RESOURCES)) {
                page.resources?.let { page.resources = it }
            }
        }
        ancestorsWithResources.forEach { it.removeItem(COSName.RESOURCES) }
    }

    private fun visitPdfObjects(root: COSBase?, visit: (COSBase) -> Unit) {
        if (root == null) return
        val visited = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
        val pending = ArrayDeque<COSBase>().apply { add(root) }
        while (pending.isNotEmpty()) {
            val current = pending.removeLast()
            if (!visited.add(current)) continue
            visit(current)
            when (current) {
                is COSObject -> current.`object`?.let { pending.add(it) }
                is COSDictionary -> for (child in current.values) pending.add(child)
                is COSArray -> for (index in 0 until current.size()) current.get(index)?.let { pending.add(it) }
            }
        }
    }

    private fun findTextRedactionAreas(
        doc: PDDocument,
        pageIndex: Int,
        textToRedact: String?
    ): List<PDRectangle> {
        val needle = textToRedact?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
        if (needle.isEmpty()) return emptyList()

        val crop = doc.getPage(pageIndex).cropBox
        val matches = mutableListOf<PDRectangle>()
        val line = StringBuilder()
        val positions = mutableListOf<TextPosition?>()

        fun finishLine() {
            var start = line.indexOf(needle, ignoreCase = true)
            while (start >= 0) {
                val glyphs = positions.subList(start, start + needle.length).filterNotNull()
                if (glyphs.isNotEmpty()) {
                    require(glyphs.all { it.dir == 0f }) { "Use area selection for rotated text." }
                    val pad = REDACTION_PADDING_POINTS
                    val left = maxOf(crop.lowerLeftX + glyphs.minOf { it.xDirAdj } - pad, crop.lowerLeftX)
                    val right = minOf(
                        crop.lowerLeftX + glyphs.maxOf { it.xDirAdj + it.widthDirAdj } + pad,
                        crop.upperRightX
                    )
                    val bottom = maxOf(crop.upperRightY - glyphs.maxOf { it.yDirAdj } - pad, crop.lowerLeftY)
                    val top = minOf(
                        crop.upperRightY - glyphs.minOf { it.yDirAdj - it.heightDir } + pad,
                        crop.upperRightY
                    )
                    if (right > left && top > bottom) {
                        matches += PDRectangle(left, bottom, right - left, top - bottom)
                    }
                }
                start = line.indexOf(needle, start + 1, ignoreCase = true)
            }
            line.clear()
            positions.clear()
        }

        val stripper = object : PDFTextStripper() {
            override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                for (glyph in textPositions) {
                    for (char in glyph.unicode.orEmpty()) {
                        if (char.isWhitespace() && line.lastOrNull() == ' ') continue
                        line.append(if (char.isWhitespace()) ' ' else char)
                        positions.add(glyph)
                    }
                }
            }

            override fun writeWordSeparator() {
                if (line.isEmpty() || line.last() == ' ') return
                line.append(' ')
                positions.add(null)
            }

            override fun writeLineSeparator() = finishLine()
            override fun writeParagraphSeparator() = finishLine()
        }
        stripper.startPage = pageIndex + 1
        stripper.endPage = pageIndex + 1
        stripper.sortByPosition = true
        stripper.getText(doc)
        finishLine()
        return matches
    }
}
