package com.example.pdftools.data.processors

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

import com.example.pdftools.utils.PageRangeUtils
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Handles PDF organization operations: merge, split, remove, extract, organize, rotate.
 */
@Singleton
class OrganizeProcessor @Inject constructor() {

    data class PageTransform(val originalIndex: Int, val rotation: Int)

    /**
     * Merges a list of PDF URIs into a single PDF file.
     * Returns the Uri of the merged file in cache.
     */
    suspend fun mergePdfs(
        context: Context,
        uris: List<Uri>,
        onProgress: ((Float) -> Unit)? = null
    ): Uri = withContext(Dispatchers.IO) {
        val merger = PDFMergerUtility()
        val tempFiles = mutableListOf<File>()
        val outputFile = File(context.cacheDir, "Merged_${System.currentTimeMillis()}.pdf")
        
        try {
            for ((index, uri) in uris.withIndex()) {
                currentCoroutineContext().ensureActive()
                val tempFile = File.createTempFile("merge_input_", ".pdf", context.cacheDir)
                tempFiles.add(tempFile)
                val input = requireNotNull(context.contentResolver.openInputStream(uri)) {
                    "PDF ${index + 1} could not be opened."
                }
                input.use {
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                merger.addSource(tempFile)
                onProgress?.invoke((index + 1f) / (uris.size + 1f))
            }
            
            outputFile.outputStream().use { outputStream ->
                merger.destinationStream = outputStream
                merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly().setTempDir(context.cacheDir))
            }
            onProgress?.invoke(1f)
            
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            outputFile.delete()
            throw e
        } finally {
            for (file in tempFiles) {
                file.delete()
            }
        }
    }

    /**
     * Produces a separate PDF for each comma-separated page range.
     */
    suspend fun splitPdf(context: Context, uri: Uri, pageRange: String): List<Uri> = withContext(Dispatchers.IO) {
        val outputs = mutableListOf<File>()
        val input = requireNotNull(context.contentResolver.openInputStream(uri)) { "Could not open the PDF." }
        try {
            val cache = MemoryUsageSetting.setupTempFileOnly().setTempDir(context.cacheDir)
            input.use {
                PDDocument.load(it, cache).use { original ->
                    val groups = PageRangeUtils.parsePageRangeGroups(pageRange, original.numberOfPages)
                    for ((index, group) in groups.withIndex()) {
                        currentCoroutineContext().ensureActive()
                        val file = File.createTempFile("Split_${index + 1}_", ".pdf", context.cacheDir)
                        outputs.add(file)
                        PDDocument(cache).use { piece ->
                            for (pageIndex in group) {
                                currentCoroutineContext().ensureActive()
                                val page = original.getPage(pageIndex)
                                piece.importPage(page).resources = page.resources
                            }
                            piece.save(file)
                        }
                    }
                }
            }
            outputs.map(Uri::fromFile)
        } catch (e: Exception) {
            outputs.forEach { it.delete() }
            throw e
        }
    }

    /**
     * Copies selected pages into a single new PDF.
     */
    suspend fun extractPages(context: Context, uri: Uri, pageRange: String): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("split_input_", ".pdf", context.cacheDir)
        val outputFile = File.createTempFile("Extracted_", ".pdf", context.cacheDir)
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val totalPages = doc.numberOfPages
                val selectedPages = PageRangeUtils.parsePageRanges(pageRange, totalPages).toHashSet()
                
                if (selectedPages.isEmpty()) {
                    throw IllegalArgumentException("Please enter a valid page range (e.g., 1-3, 5) within the document's bounds (1-$totalPages).")
                }
                
                for (index in totalPages - 1 downTo 0) {
                    currentCoroutineContext().ensureActive()
                    if (index !in selectedPages) doc.removePage(index)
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
     * Removes specified pages from a PDF document and returns the new PDF.
     */
    suspend fun removePages(context: Context, uri: Uri, pagesToRemoveStr: String): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("remove_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Removed_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { doc ->
                val totalPages = doc.numberOfPages
                val selectedPagesToRemove = PageRangeUtils.parsePageRanges(pagesToRemoveStr, totalPages)
                
                if (selectedPagesToRemove.isEmpty()) {
                    throw IllegalArgumentException("Please enter valid page numbers to remove (e.g., 2, 4) within the document's bounds (1-$totalPages).")
                }
                
                if (selectedPagesToRemove.size == totalPages) {
                    throw IllegalArgumentException("Cannot remove all pages from the PDF document.")
                }
                
                // Remove pages from back to front
                val sortedToRemove = selectedPagesToRemove.sortedDescending()
                for (index in sortedToRemove) {
                    doc.removePage(index)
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
     * Rotates specified pages (or all pages if range is empty) by the given degrees (90, 180, 270).
     */
    suspend fun rotatePdf(context: Context, uri: Uri, degrees: Int, pageRange: String): Uri = withContext(Dispatchers.IO) {
        val tempInputFile = File.createTempFile("rotate_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Rotated_${System.currentTimeMillis()}.pdf")
        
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
                
                for (pageIdx in selectedPages) {
                    val page = doc.getPage(pageIdx)
                    val currentRotation = page.rotation
                    // In PDFBox, rotation is stored as degrees (0, 90, 180, 270)
                    val newRotation = (currentRotation + degrees) % 360
                    page.rotation = newRotation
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
     * Reorders, rotates, and duplicates pages based on a transformation pipeline.
     */
    suspend fun organizePdf(
        context: Context,
        uri: Uri,
        pageTransforms: List<PageTransform>
    ): Uri = withContext(Dispatchers.IO) {
        if (pageTransforms.isEmpty()) {
            throw IllegalArgumentException("Page transforms cannot be empty.")
        }
        val tempInputFile = File.createTempFile("organize_input_", ".pdf", context.cacheDir)
        val outputFile = File(context.cacheDir, "Organized_${System.currentTimeMillis()}.pdf")
        
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            PDDocument.load(tempInputFile).use { originalDoc ->
                PDDocument().use { outDoc ->
                    for (transform in pageTransforms) {
                        currentCoroutineContext().ensureActive()
                        val originalIdx = transform.originalIndex
                        require(originalIdx in 0 until originalDoc.numberOfPages) {
                            "Page ${originalIdx + 1} is outside this PDF."
                        }
                        val originalPage = originalDoc.getPage(originalIdx)
                        val importedPage = outDoc.importPage(originalPage)
                        importedPage.resources = originalPage.resources
                        importedPage.rotation = Math.floorMod(importedPage.rotation + transform.rotation, 360)
                    }
                    outDoc.save(outputFile)
                }
            }
            Uri.fromFile(outputFile)
        } catch (e: Exception) {
            outputFile.delete()
            throw e
        } finally {
            tempInputFile.delete()
        }
    }
}
