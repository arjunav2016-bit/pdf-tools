package com.example.pdftools.data.processors

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.pdftools.R
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.GregorianCalendar

import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.roundToInt
import com.example.pdftools.utils.PageRangeUtils
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Handles PDF optimization operations: compress, repair, crop, convertToPdfA.
 */
@Singleton
class OptimizeProcessor @Inject constructor() {

    /**
     * Recompresses suitable image resources while preserving the PDF pages and text.
     * Returns the Uri of the compressed file in cache.
     */
    suspend fun compressPdf(
        context: Context,
        uri: Uri,
        quality: Int = 70,
        onProgress: ((Float) -> Unit)? = null
    ): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("compress_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Compressed_${System.currentTimeMillis()}.pdf")
        val jpegQuality = quality.coerceIn(30, 100)
        
        try {
            requireNotNull(context.contentResolver.openInputStream(uri)) {
                "Could not open the PDF."
            }.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                require(!doc.isEncrypted) { "Unlock the PDF before compressing it." }
                val visited = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<COSDictionary, Boolean>())
                for ((index, page) in doc.pages.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    compressPageImages(doc, page.resources, jpegQuality / 100f, visited)
                    onProgress?.invoke((index + 1f) / doc.numberOfPages)
                }
                doc.save(outputFile)
            }
            if (outputFile.length() >= tempInputFile.length()) {
                tempInputFile.copyTo(outputFile, overwrite = true)
            }
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            outputFile.delete()
            throw e
        } finally {
            tempInputFile.delete()
        }
    }

    private suspend fun compressPageImages(
        document: PDDocument,
        resources: PDResources?,
        quality: Float,
        visited: MutableSet<COSDictionary>
    ) {
        if (resources == null || !visited.add(resources.cosObject)) return
        for (name in resources.xObjectNames.toList()) {
            currentCoroutineContext().ensureActive()
            when (val image = resources.getXObject(name)) {
                is PDFormXObject -> compressPageImages(document, image.resources, quality, visited)
                is PDImageXObject -> {
                    val data = image.cosObject
                    if (image.isStencil || image.bitsPerComponent != 8 ||
                        data.containsKey(COSName.MASK) || data.containsKey(COSName.SMASK) ||
                        image.width.toLong() * image.height > 16_000_000L ||
                        image.colorSpace !in listOf(PDDeviceRGB.INSTANCE, PDDeviceGray.INSTANCE)
                    ) continue

                    val bitmap = image.image ?: continue
                    try {
                        val replacement = JPEGFactory.createFromImage(document, bitmap, quality)
                        if (replacement.cosObject.length < data.length) {
                            resources.put(name, replacement)
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        }
    }

    /**
     * Self-heals damaged or corrupted PDF files by running PDFBox's recovery parser.
     */
    suspend fun repairPdf(context: Context, uri: Uri): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("repair_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Repaired_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            // PDFBox's PDDocument.load automatically attempts recovery parsing when encountering 
            // broken XREF lists, invalid trailers, or misplaced byte offsets.
            PDDocument.load(tempInputFile).use { doc ->
                // Saving the document completely rebuilds the structural tables, trailers,
                // and outputs a fully standards-compliant PDF file structure.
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
     * Crops targeted pages (or all pages if range is empty) by a given margin percentage or absolute mm coordinates.
     */
    suspend fun cropPdf(
        context: Context,
        uri: Uri,
        marginPercentage: Float, // e.g. 0.05f, 0.10f, 0.20f
        pageRange: String,
        useAbsoluteCrop: Boolean = false,
        leftMm: Float = 0f,
        topMm: Float = 0f,
        widthMm: Float = 0f,
        heightMm: Float = 0f,
        applyToAllPages: Boolean = true,
        currentPageIndex: Int = 0
    ): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("crop_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Cropped_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val totalPages = doc.numberOfPages
                val selectedPages = if (applyToAllPages) {
                    if (pageRange.trim().isEmpty()) {
                        (0 until totalPages).toList()
                    } else {
                        PageRangeUtils.parsePageRanges(pageRange, totalPages)
                    }
                } else {
                    listOf(currentPageIndex).filter { it in 0 until totalPages }
                }
                
                if (selectedPages.isEmpty() && applyToAllPages && pageRange.trim().isNotEmpty()) {
                    throw IllegalArgumentException("Please enter a valid page range (e.g., 1-3, 5) within the document's bounds (1-$totalPages).")
                }
                
                for (pageIdx in selectedPages) {
                    val page = doc.getPage(pageIdx)
                    val cropBox = page.cropBox ?: page.mediaBox
                    
                    if (useAbsoluteCrop) {
                        // 1 mm = 72 / 25.4 points
                        val pointsPerMm = 72f / 25.4f
                        val leftPoints = leftMm * pointsPerMm
                        val topPointsFromTop = topMm * pointsPerMm
                        val widthPoints = widthMm * pointsPerMm
                        val heightPoints = heightMm * pointsPerMm
                        
                        val pageHeight = cropBox.height
                        
                        val newLowerLeftX = cropBox.lowerLeftX + leftPoints
                        val newLowerLeftY = cropBox.lowerLeftY + (pageHeight - topPointsFromTop - heightPoints)
                        
                        val clampedX = newLowerLeftX.coerceIn(cropBox.lowerLeftX, cropBox.upperRightX)
                        val clampedY = newLowerLeftY.coerceIn(cropBox.lowerLeftY, cropBox.upperRightY)
                        val clampedWidth = widthPoints.coerceAtMost(cropBox.upperRightX - clampedX)
                        val clampedHeight = heightPoints.coerceAtMost(cropBox.upperRightY - clampedY)
                        
                        page.cropBox = PDRectangle(clampedX, clampedY, clampedWidth, clampedHeight)
                    } else {
                        val dx = cropBox.width * marginPercentage
                        val dy = cropBox.height * marginPercentage
                        
                        val newCropBox = PDRectangle(
                            cropBox.lowerLeftX + dx,
                            cropBox.lowerLeftY + dy,
                            cropBox.width - (2f * dx),
                            cropBox.height - (2f * dy)
                        )
                        page.cropBox = newCropBox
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
     * Prepares a PDF/A candidate with identification metadata and optional preflight checks.
     * and output intent schemas.
     */
    suspend fun convertToPdfA(
        context: Context,
        uri: Uri,
        conformanceLevel: String,
        embedFonts: Boolean = true,
        removeTransparencies: Boolean = false,
        convertSrgb: Boolean = true,
        title: String = "",
        author: String = "",
        subject: String = ""
    ): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("pdfa_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "PdfA_Candidate_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val catalog = doc.documentCatalog
                if (embedFonts) {
                    val visited = java.util.Collections.newSetFromMap(
                        java.util.IdentityHashMap<com.tom_roush.pdfbox.cos.COSDictionary, Boolean>()
                    )
                    for (page in doc.pages) {
                        checkEmbeddedFonts(page.resources, visited)
                    }
                }
                
                // 1. Inject sRGB Output Intent
                if (convertSrgb) {
                    val outputIntent = context.resources.openRawResource(R.raw.srgb).use { srgbProfile ->
                        com.tom_roush.pdfbox.pdmodel.graphics.color.PDOutputIntent(doc, srgbProfile)
                    }
                    outputIntent.info = "sRGB IEC61966-2.1"
                    outputIntent.outputCondition = "sRGB IEC61966-2.1"
                    outputIntent.outputConditionIdentifier = "sRGB IEC61966-2.1"
                    outputIntent.registryName = "http://www.color.org"
                    catalog.outputIntents = listOf(outputIntent)
                }

                // 2. Compliance check: Remove Transparent Objects
                if (removeTransparencies) {
                    for (page in doc.pages) {
                        val resources = page.resources
                        if (resources != null) {
                            val extGStateNames = resources.extGStateNames?.toList() ?: emptyList()
                            extGStateNames.forEach { name ->
                                val extGState = resources.getExtGState(name)
                                if (extGState != null) {
                                    extGState.cosObject.setFloat(com.tom_roush.pdfbox.cos.COSName.getPDFName("CA"), 1.0f)
                                    extGState.cosObject.setFloat(com.tom_roush.pdfbox.cos.COSName.getPDFName("ca"), 1.0f)
                                }
                            }
                        }
                    }
                }

                // 3. Document Info Metadata
                val documentInfo = doc.documentInformation
                if (title.isNotEmpty()) {
                    documentInfo.title = title
                } else if (documentInfo.title.isNullOrBlank()) {
                    documentInfo.title = "Archived PDF"
                }
                if (author.isNotEmpty()) {
                    documentInfo.author = author
                }
                if (subject.isNotEmpty()) {
                    documentInfo.subject = subject
                }
                if (documentInfo.creator.isNullOrBlank()) {
                    documentInfo.creator = context.getString(R.string.app_name)
                }
                if (documentInfo.creationDate == null) {
                    documentInfo.creationDate = GregorianCalendar()
                }
                
                // 4. Inject XMP Metadata
                val metadata = com.tom_roush.pdfbox.pdmodel.common.PDMetadata(doc)
                
                // PDF/A identification schema
                val part = when (conformanceLevel) {
                    "pdfa_1b" -> "1"
                    "pdfa_2b" -> "2"
                    "pdfa_3b" -> "3"
                    else -> "2"
                }
                val conformance = "B" // Basic conformance
                
                val xmpTitle = android.text.TextUtils.htmlEncode(documentInfo.title ?: "Archived PDF")
                val xmpAuthor = android.text.TextUtils.htmlEncode(documentInfo.author.orEmpty())
                val xmpSubject = android.text.TextUtils.htmlEncode(documentInfo.subject.orEmpty())
                val xmpCreator = android.text.TextUtils.htmlEncode(documentInfo.creator.orEmpty())
                val xmpProducer = android.text.TextUtils.htmlEncode(documentInfo.producer.orEmpty())
                val xmpKeywords = android.text.TextUtils.htmlEncode(documentInfo.keywords.orEmpty())
                val creationDate = documentInfo.creationDate.toInstant()
                val modificationDate = documentInfo.modificationDate?.toInstant()
                
                val xmp = """
                    <?xpacket begin="${'\uFEFF'}" id="W5M0MpCehiHzreSzNTczkc9d"?>
                    <x:xmpmeta xmlns:x="adobe:ns:meta/">
                      <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                        <rdf:Description rdf:about="" xmlns:pdfaid="http://www.aiim.org/pdfa/ns/id/">
                          <pdfaid:part>$part</pdfaid:part>
                          <pdfaid:conformance>$conformance</pdfaid:conformance>
                        </rdf:Description>
                        <rdf:Description rdf:about=""
                            xmlns:xmp="http://ns.adobe.com/xap/1.0/"
                            xmlns:pdf="http://ns.adobe.com/pdf/1.3/">
                          <xmp:CreatorTool>$xmpCreator</xmp:CreatorTool>
                          <xmp:CreateDate>$creationDate</xmp:CreateDate>
                          ${if (modificationDate != null) "<xmp:ModifyDate>$modificationDate</xmp:ModifyDate>" else ""}
                          ${if (xmpProducer.isNotEmpty()) "<pdf:Producer>$xmpProducer</pdf:Producer>" else ""}
                          ${if (xmpKeywords.isNotEmpty()) "<pdf:Keywords>$xmpKeywords</pdf:Keywords>" else ""}
                        </rdf:Description>
                        <rdf:Description rdf:about="" xmlns:dc="http://purl.org/dc/elements/1.1/">
                          <dc:title>
                            <rdf:Alt>
                              <rdf:li xml:lang="x-default">$xmpTitle</rdf:li>
                            </rdf:Alt>
                          </dc:title>
                          ${if (xmpAuthor.isNotEmpty()) """
                          <dc:creator>
                            <rdf:Seq>
                              <rdf:li>$xmpAuthor</rdf:li>
                            </rdf:Seq>
                          </dc:creator>
                          """ else ""}
                          ${if (xmpSubject.isNotEmpty()) """
                          <dc:description>
                            <rdf:Alt>
                              <rdf:li xml:lang="x-default">$xmpSubject</rdf:li>
                            </rdf:Alt>
                          </dc:description>
                          """ else ""}
                        </rdf:Description>
                      </rdf:RDF>
                    </x:xmpmeta>
                    <?xpacket end="w"?>
                """.trimIndent()
                
                metadata.importXMPMetadata(xmp.toByteArray(Charsets.UTF_8))
                catalog.metadata = metadata

                if (conformanceLevel == "pdfa_1b") {
                    // PDF/A-1 uses PDF 1.4 and a classic cross-reference table.
                    doc.document.version = 1.4f
                    doc.document.setIsXRefStream(false)
                    catalog.cosObject.removeItem(COSName.VERSION)

                    // Make visible links printable without exposing intentionally hidden links.
                    for (page in doc.pages) {
                        for (link in page.annotations.filterIsInstance<PDAnnotationLink>()) {
                            if (!link.isHidden && !link.isInvisible && !link.isNoView) {
                                link.isPrinted = true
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

    private fun checkEmbeddedFonts(
        resources: PDResources?,
        visited: MutableSet<com.tom_roush.pdfbox.cos.COSDictionary>
    ) {
        if (resources == null || !visited.add(resources.cosObject)) return
        for (name in resources.fontNames) {
            val font = resources.getFont(name)
            require(font?.isEmbedded == true) {
                "The PDF uses an unembedded font (${font?.name ?: name.name}). Export it with embedded fonts first."
            }
        }
        for (name in resources.xObjectNames) {
            val form = resources.getXObject(name) as? PDFormXObject
            if (form != null) checkEmbeddedFonts(form.resources, visited)
        }
    }

    /**
     * Compresses and resizes image files to reduce their file size while preserving visual quality.
     * Supports quality control, resolution downscaling, target file size (KB), and format selection.
     */
    suspend fun reduceImageSize(
        context: Context,
        uris: List<Uri>,
        quality: Int = 70,
        targetSizeKb: Int? = null,
        resizeScale: Float = 1.0f,
        outputFormat: String = "original",
        onProgress: ((Float) -> Unit)? = null
    ): List<Uri> = withContext(Dispatchers.IO) {
        val outputs = mutableListOf<File>()
        require(uris.isNotEmpty()) { "Select at least one image." }
        val total = uris.size

        var complete = false
        try {
            for ((index, uri) in uris.withIndex()) {
                currentCoroutineContext().ensureActive()

                // 1. Determine input format & EXIF orientation
                var mimeType = context.contentResolver.getType(uri)
                if (mimeType == null) {
                    val path = uri.path?.lowercase(Locale.ROOT) ?: ""
                    mimeType = when {
                        path.endsWith(".png") -> "image/png"
                        path.endsWith(".webp") -> "image/webp"
                        else -> "image/jpeg"
                    }
                }

                var rotationDegrees = 0
                try {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val exif = ExifInterface(stream)
                        rotationDegrees = when (exif.getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270
                            else -> 0
                        }
                    }
                } catch (_: Throwable) {
                    // Ignore EXIF errors for non-JPEG or streams without EXIF
                }

                // 2. Decode original bitmap bounds
                val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOptions)
                }

                val origWidth = boundsOptions.outWidth
                val origHeight = boundsOptions.outHeight
                if (origWidth <= 0 || origHeight <= 0) {
                    throw IllegalArgumentException("Image ${index + 1} is unreadable or unsupported.")
                }

                // Protect against out-of-memory for extreme resolution images
                val maxDimension = maxOf(origWidth, origHeight)
                var sampleSize = 1
                while (maxDimension / (sampleSize * 2) >= 4096) {
                    sampleSize *= 2
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }

                val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                } ?: throw IllegalArgumentException("Could not decode image ${index + 1}.")

                // 3. Apply EXIF orientation
                val orientedBitmap = if (rotationDegrees != 0) {
                    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                    val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                    if (rotated != rawBitmap) rawBitmap.recycle()
                    rotated
                } else {
                    rawBitmap
                }

                // 4. Apply resize scale
                val targetScale = resizeScale.coerceIn(0.1f, 1.0f)
                val targetW = (orientedBitmap.width * targetScale).roundToInt().coerceAtLeast(1)
                val targetH = (orientedBitmap.height * targetScale).roundToInt().coerceAtLeast(1)

                val scaledBitmap = if (targetW != orientedBitmap.width || targetH != orientedBitmap.height) {
                    Bitmap.createScaledBitmap(orientedBitmap, targetW, targetH, true).also {
                        if (it != orientedBitmap) orientedBitmap.recycle()
                    }
                } else {
                    orientedBitmap
                }

                // 5. Determine output format & extension
                val (compressFormat, ext) = when (outputFormat.lowercase(Locale.ROOT)) {
                    "jpg", "jpeg" -> Bitmap.CompressFormat.JPEG to "jpg"
                    "webp" -> {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                            Bitmap.CompressFormat.WEBP_LOSSY to "webp"
                        } else {
                            @Suppress("DEPRECATION")
                            Bitmap.CompressFormat.WEBP to "webp"
                        }
                    }
                    "png" -> Bitmap.CompressFormat.PNG to "png"
                    else -> {
                        // "original"
                        when {
                            mimeType.contains("png") -> Bitmap.CompressFormat.PNG to "png"
                            mimeType.contains("webp") -> {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                                    Bitmap.CompressFormat.WEBP_LOSSY to "webp"
                                } else {
                                    @Suppress("DEPRECATION")
                                    Bitmap.CompressFormat.WEBP to "webp"
                                }
                            }
                            else -> Bitmap.CompressFormat.JPEG to "jpg"
                        }
                    }
                }

                // 6. Compress with quality or target size
                val outputFile = File.createTempFile("Reduced_${index + 1}_", ".$ext", context.cacheDir)
                outputs.add(outputFile)
                val targetBytes = targetSizeKb?.let { it * 1024L }

                try {
                    if (targetBytes != null && compressFormat != Bitmap.CompressFormat.PNG) {
                        var currentQuality = 90
                        val currentWorkingBitmap = scaledBitmap
                        var bestBytes: ByteArray? = null

                        while (currentQuality >= 10) {
                            val baos = ByteArrayOutputStream()
                            check(currentWorkingBitmap.compress(compressFormat, currentQuality, baos)) { "Could not encode image ${index + 1}." }
                            val bytes = baos.toByteArray()
                            bestBytes = bytes
                            if (bytes.size <= targetBytes) {
                                break
                            }
                            currentQuality -= 15
                        }

                        // If still exceeding target size at quality 10, downscale resolution progressively
                        if (bestBytes != null && bestBytes.size > targetBytes) {
                            var downscaleFactor = 0.8f
                            while (downscaleFactor >= 0.25f) {
                                val nw = (currentWorkingBitmap.width * downscaleFactor).roundToInt().coerceAtLeast(1)
                                val nh = (currentWorkingBitmap.height * downscaleFactor).roundToInt().coerceAtLeast(1)
                                val downscaled = Bitmap.createScaledBitmap(currentWorkingBitmap, nw, nh, true)
                                val baos = ByteArrayOutputStream()
                                check(downscaled.compress(compressFormat, 25, baos)) { "Could not encode image ${index + 1}." }
                                val bytes = baos.toByteArray()
                                if (downscaled !== currentWorkingBitmap) downscaled.recycle()
                                bestBytes = bytes
                                if (bytes.size <= targetBytes) {
                                    break
                                }
                                downscaleFactor -= 0.2f
                            }
                        }

                        outputFile.outputStream().use { fos ->
                            fos.write(bestBytes ?: ByteArray(0))
                        }
                    } else {
                        val q = quality.coerceIn(10, 100)
                        outputFile.outputStream().use { fos ->
                            check(scaledBitmap.compress(compressFormat, q, fos)) { "Could not encode image ${index + 1}." }
                        }
                    }

                    check(outputFile.length() > 0L) { "Could not encode image ${index + 1}." }
                } finally {
                    scaledBitmap.recycle()
                }

                onProgress?.invoke((index + 1f) / total)
            }

            complete = true
            outputs.map(Uri::fromFile)
        } finally {
            if (!complete) outputs.forEach { it.delete() }
        }
    }
}
