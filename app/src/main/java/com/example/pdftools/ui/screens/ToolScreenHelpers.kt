package com.example.pdftools.ui.screens

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.example.pdftools.R
import com.example.pdftools.data.PdfTool
import com.example.pdftools.data.RecentFile
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Helper functions for ToolScreen file output handling.
 */

internal data class RecentFileDetails(val available: Boolean, val size: String? = null)

@Composable
internal fun rememberRecentFileDetails(path: String): State<RecentFileDetails?> {
    val context = LocalContext.current
    return produceState<RecentFileDetails?>(null, path, context) {
        value = null
        value = withContext(Dispatchers.IO) {
            val uri = Uri.parse(path)
            if (uri.scheme == "content") {
                val length = runCatching {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
                }.getOrNull()
                if (length != null) {
                    val size = if (length >= 0) formatFileSizeLabel(length) else getFileSizeFromUri(context, uri)
                    RecentFileDetails(available = true, size = size)
                } else {
                    RecentFileDetails(available = false)
                }
            } else {
                val file = uri.path?.let(::File)
                if (file != null && file.isFile) {
                    RecentFileDetails(available = true, size = formatFileSizeLabel(file.length()))
                } else {
                    RecentFileDetails(available = false)
                }
            }
        }
    }
}

internal fun openRecentFile(context: Context, recent: RecentFile) {
    launchRecentFileAction(context, recent, share = false)
}

internal fun shareRecentFile(context: Context, recent: RecentFile) {
    launchRecentFileAction(context, recent, share = true)
}

private fun launchRecentFileAction(context: Context, recent: RecentFile, share: Boolean) {
    try {
        val uri = Uri.parse(recent.filePath)
        val contentUri = if (uri.scheme == "content") {
            uri
        } else {
            val file = uri.path?.let(::File)
            if (file?.isFile != true) {
                Toast.makeText(context, R.string.file_no_longer_exists, Toast.LENGTH_SHORT).show()
                return
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        val extension = recent.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mimeType = outputMimeType(extension)
            ?: context.contentResolver.getType(contentUri)
            ?: "application/octet-stream"
        val intent = if (share) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                clipData = ClipData.newRawUri(recent.fileName, contentUri)
            }
        } else {
            Intent(Intent.ACTION_VIEW).setDataAndType(contentUri, mimeType)
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val title = context.getString(if (share) R.string.share_file else R.string.open_file)
        context.startActivity(Intent.createChooser(intent, title))
    } catch (error: Exception) {
        val message = if (share) R.string.error_sharing_file else R.string.error_opening_file
        Toast.makeText(context, context.getString(message, error.localizedMessage), Toast.LENGTH_SHORT).show()
    }
}

internal fun openOutputUris(context: Context, tool: PdfTool, uris: List<Uri>) {
    try {
        val targetUri = uris.firstOrNull() ?: return
        val file = File(targetUri.path ?: "")
        if (!file.exists()) {
            Toast.makeText(context, "File does not exist", Toast.LENGTH_SHORT).show()
            return
        }
        val contentUri = FileProvider.getUriForFile(context, "com.example.pdftools.fileprovider", file)
        val mimeType = getOutputMimeType(tool, targetUri)
        
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Open File"))
    } catch (e: Exception) {
        Toast.makeText(context, "Open failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
    }
}

internal fun shareOutputUris(context: Context, tool: PdfTool, uris: List<Uri>) {
    try {
        if (uris.isEmpty()) return
        
        if (uris.size == 1) {
            val uri = uris.first()
            val file = File(uri.path ?: "")
            val contentUri = FileProvider.getUriForFile(context, "com.example.pdftools.fileprovider", file)
            val mimeType = getOutputMimeType(tool, uri)
            
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share File"))
        } else {
            // Share multiple files
            val arrayList = ArrayList<Uri>()
            uris.forEach { uri ->
                val file = File(uri.path ?: "")
                arrayList.add(FileProvider.getUriForFile(context, "com.example.pdftools.fileprovider", file))
            }
            
            val mimeType = if (uris.all { getOutputMimeType(tool, it).startsWith("image/") }) {
                getOutputMimeType(tool, uris.first())
            } else {
                "application/octet-stream"
            }

            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayList)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Files"))
        }
    } catch (e: Exception) {
        Toast.makeText(context, "Share failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
    }
}

internal data class ExportResult(val saved: Int, val error: String? = null)

internal suspend fun saveOutputUris(
    context: Context,
    tool: PdfTool,
    uris: List<Uri>,
    directory: Uri?
): ExportResult = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val parent = directory?.let {
        DocumentsContract.buildDocumentUriUsingTree(it, DocumentsContract.getTreeDocumentId(it))
    }
    val timestamp = System.currentTimeMillis()
    var saved = 0
    try {
        for ((index, uri) in uris.withIndex()) {
            ensureActive()
            val extension = getOutputExtension(tool, uri)
            val mimeType = getOutputMimeType(tool, uri)
            val prefix = when (tool.id) {
                "pdf_to_jpg" -> "Page_${index + 1}"
                else -> tool.name.replace(Regex("[^A-Za-z0-9_-]+"), "_")
            }
            val name = if (uris.size > 1 && tool.id != "pdf_to_jpg") {
                "${prefix}_${index + 1}_$timestamp.$extension"
            } else {
                "${prefix}_$timestamp.$extension"
            }

            val input = checkNotNull(resolver.openInputStream(uri)) { "The result file is unavailable." }
            input.use {
                val destination = (if (parent != null) {
                    DocumentsContract.createDocument(resolver, parent, mimeType, name)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PDFTools")
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                } else {
                    null
                }) ?: error("Could not create the destination file.")
                var complete = false
                try {
                    val output = checkNotNull(resolver.openOutputStream(destination)) {
                        "Could not write the destination file."
                    }
                    output.use {
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            ensureActive()
                            val size = input.read(buffer)
                            if (size < 0) break
                            output.write(buffer, 0, size)
                        }
                    }
                    ensureActive()
                    if (parent == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                        check(resolver.update(destination, values, null, null) > 0) {
                            "Could not publish the downloaded file."
                        }
                    }
                    complete = true
                    saved++
                } finally {
                    if (!complete) {
                        runCatching {
                            if (parent == null) resolver.delete(destination, null, null)
                            else DocumentsContract.deleteDocument(resolver, destination)
                        }
                    }
                }
            }
        }
        ExportResult(saved)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        ExportResult(saved, error.localizedMessage ?: "Could not save the result.")
    }
}

internal fun getOutputExtension(tool: PdfTool, uri: Uri): String {
    val pathExt = uri.path?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase(Locale.getDefault())
    if (!pathExt.isNullOrEmpty()) return pathExt

    return when (tool.id) {
        "pdf_to_jpg" -> "jpg"
        "pdf_to_word" -> "docx"
        "pdf_to_ppt" -> "pptx"
        "pdf_to_excel" -> "xlsx"
        "pdf_to_markdown" -> "md"
        "ocr_pdf", "compare_pdf" -> "txt"
        else -> "pdf"
    }
}

internal fun getOutputMimeType(tool: PdfTool, uri: Uri): String =
    outputMimeType(getOutputExtension(tool, uri)) ?: "application/octet-stream"

private fun outputMimeType(extension: String): String? =
    when (extension) {
        "txt" -> "text/plain"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "otp" -> "application/vnd.oasis.opendocument.presentation-template"

        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "md" -> "text/markdown"
        "pdf" -> "application/pdf"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    }

internal fun getActionButtonText(toolId: String): String {
    return when (toolId) {
        "merge_pdf" -> "Merge PDFs"
        "compress_pdf" -> "Compress PDF"
        "reduce_image_size" -> "Reduce Image Size"
        "jpg_to_pdf" -> "Convert to PDF"
        "pdf_to_jpg" -> "Convert to Images"
        "split_pdf" -> "Process PDF"
        "remove_pages" -> "Remove Pages"
        "protect_pdf" -> "Protect PDF"
        "unlock_pdf" -> "Unlock PDF"
        "extract_pages" -> "Extract Pages"
        "rotate_pdf" -> "Rotate PDF"
        "add_watermark" -> "Add Watermark"
        "add_page_numbers" -> "Add Page Numbers"
        "crop_pdf" -> "Crop PDF"
        "organize_pdf" -> "Organize PDF"
        "repair_pdf" -> "Repair PDF"
        "pdf_to_pdfa" -> "Export PDF/A Candidate"
        "sign_pdf" -> "Sign PDF"
        "redact_pdf" -> "Redact PDF"
        "pdf_forms" -> "Fill PDF Forms"
        "scan_to_pdf" -> "Assemble Scan"
        "ocr_pdf" -> "Extract Text"
        "compare_pdf" -> "Compare Documents"
        "edit_pdf" -> "Save Annotations"
        "html_to_pdf" -> "Convert to PDF"
        "word_to_pdf" -> "Convert to PDF"
        "ppt_to_pdf" -> "Convert to PDF"
        "excel_to_pdf" -> "Convert to PDF"
        "pdf_to_word" -> "Convert to Word"
        "pdf_to_ppt" -> "Convert to PowerPoint"
        "pdf_to_excel" -> "Convert to Excel"
        "pdf_to_markdown" -> "Convert to Markdown"
        else -> "Process"
    }
}

internal fun getFileNameFromUri(context: Context, uri: Uri): String {
    var result: String? = null
    if (uri.scheme == "content") {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        try {
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    result = cursor.getString(index)
                }
            }
        } catch (e: Exception) {
            // Fallback
        } finally {
            cursor?.close()
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/') ?: -1
        if (cut != -1) {
            result = result?.substring(cut + 1)
        }
    }
    return result ?: uri.lastPathSegment ?: "File"
}

internal fun getFileSizeFromUri(context: Context, uri: Uri): String {
    val size = if (uri.scheme == "content") {
        runCatching {
            val columns = arrayOf(OpenableColumns.SIZE)
            context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && cursor.moveToFirst()) cursor.getLong(index) else 0L
            }
        }.getOrNull() ?: 0L
    } else {
        0L
    }
    return formatFileSizeLabel(if (size > 0) size else uri.path?.let { File(it).length() } ?: 0L)
}

private fun formatFileSizeLabel(size: Long): String {
    if (size <= 0) return "Unknown size"
    val kb = size / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.1f KB", kb)
    }
}


