package com.example.pdftools.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.pdftools.R
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Composable
internal fun PdfResultCard(
    output: Uri,
    onAnother: () -> Unit,
    loadPreview: (suspend (Uri, Int, Int) -> Bitmap)?,
    modifier: Modifier = Modifier,
    originalBytes: Long? = null,
    title: String = stringResource(R.string.pdf_result_ready)
) {
    val context = LocalContext.current
    var name by rememberSaveable(output) {
        mutableStateOf(output.lastPathSegment.orEmpty().removeSuffix(".pdf").ifBlank { "Document" })
    }
    var destination by remember(output) { mutableStateOf<Uri?>(null) }
    var savedName by rememberSaveable(output) { mutableStateOf<String?>(null) }
    var saveError by rememberSaveable(output) { mutableStateOf<String?>(null) }
    var actionError by rememberSaveable(output) { mutableStateOf<String?>(null) }
    val validName = name.trim().isNotEmpty() && name.none { it == '/' || it == '\\' || it.isISOControl() }
    val exportName = name.trim().let {
        if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf"
    }
    val saving = destination != null
    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        if (it != null) {
            saveError = null
            savedName = null
            destination = it
        }
    }
    LaunchedEffect(destination, output) {
        val target = destination ?: return@LaunchedEffect
        try {
            savedName = withContext(Dispatchers.IO) {
                copyPdfResult(context, output, target)
                runCatching { getFileNameFromUri(context, target) }.getOrDefault(exportName)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            saveError = "Couldn’t save the PDF. Choose a destination and try again."
        } finally {
            destination = null
        }
    }

    val outputBytes by produceState<Long?>(null, output) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openAssetFileDescriptor(output, "r")?.use { it.length } }
                .getOrNull()?.takeIf { it >= 0 }
        }
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val previewHeight = if (maxHeight < 360.dp) 104.dp else 190.dp
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    if (loadPreview != null) {
                        PdfResultThumbnail(output, loadPreview, Modifier.fillMaxWidth().height(previewHeight))
                    }
                    val resultBytes = outputBytes
                    if (resultBytes != null) {
                        val resultSize = Formatter.formatShortFileSize(context, resultBytes)
                        if (originalBytes != null && originalBytes > 0L) {
                            val inputSize = Formatter.formatShortFileSize(context, originalBytes)
                            Text("$inputSize → $resultSize", style = MaterialTheme.typography.titleMedium)
                            if (resultBytes >= originalBytes) {
                                Text("No size reduction. The original PDF was kept.")
                            } else {
                                val saved = Formatter.formatShortFileSize(context, originalBytes - resultBytes)
                                Text("Saved $saved")
                            }
                        } else {
                            Text(resultSize, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("File name") },
                        singleLine = true,
                        enabled = !saving,
                        isError = !validName,
                        supportingText = if (validName) null else {
                            { Text("Enter a name without slashes.") }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { createDocument.launch(exportName) },
                        enabled = validName && !saving,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text(if (saving) "Saving…" else "Save PDF") }
                    savedName?.let {
                        Text("Saved as $it", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    saveError?.let { PdfToolError(it) }
                    FilledTonalButton(
                        onClick = {
                            actionError = launchPdfResult(context, output, exportName, share = false)
                        },
                        enabled = validName && !saving,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text(stringResource(R.string.open_result)) }
                    FilledTonalButton(
                        onClick = {
                            actionError = launchPdfResult(context, output, exportName, share = true)
                        },
                        enabled = validName && !saving,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text(stringResource(R.string.share)) }
                    actionError?.let { PdfToolError(it) }
                }
            }
            TextButton(onClick = onAnother, enabled = !saving, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.process_another_file))
            }
        }
    }
}

@Composable
internal fun PdfResultThumbnail(
    uri: Uri,
    loadThumbnail: suspend (Uri, Int, Int) -> Bitmap,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    var failed by rememberSaveable(uri) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, uri, compact) {
        value = null
        failed = false
        try {
            value = loadThumbnail(uri, 0, if (compact) 100 else 420)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    Box(
        modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        val preview = bitmap
        when {
            preview != null -> Image(
                preview.asImageBitmap(),
                contentDescription = if (compact) null else stringResource(R.string.page_thumbnail, 1),
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Fit
            )
            failed -> Text(if (compact) "PDF" else "Preview unavailable", style = MaterialTheme.typography.labelSmall)
            !compact -> CircularProgressIndicator()
        }
    }
}

@Composable
internal fun PdfToolError(message: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Text(message, modifier = Modifier.padding(12.dp))
    }
}

@Composable
internal fun PdfToolAction(
    action: String,
    processingLabel: String,
    isProcessing: Boolean,
    progress: Float?,
    onRun: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isProcessing) {
            if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Text(processingLabel, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.cancel))
            }
        } else {
            PdfToolButton(action, accentColor, onRun)
        }
    }
}

@Composable
internal fun PdfToolButton(
    label: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = accentColor,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) { Text(label, style = MaterialTheme.typography.titleSmall) }
}

private suspend fun copyPdfResult(context: Context, source: Uri, target: Uri) {
    val resolver = context.contentResolver
    try {
        val input = checkNotNull(resolver.openInputStream(source))
        input.use { from ->
            checkNotNull(resolver.openOutputStream(target, "w")).use { to ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = from.read(buffer)
                    if (count < 0) break
                    to.write(buffer, 0, count)
                    total += count
                }
                check(total > 0)
            }
        }
    } catch (e: Exception) {
        withContext(NonCancellable + Dispatchers.IO) {
            runCatching { DocumentsContract.deleteDocument(resolver, target) }
        }
        throw e
    }
}

private fun launchPdfResult(context: Context, output: Uri, name: String, share: Boolean): String? {
    return try {
        val uri = if (output.scheme == "content") output else FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", File(requireNotNull(output.path)), name
        )
        val intent = if (share) {
            Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
            }
        } else {
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, if (share) "Share PDF" else "Open PDF"))
        null
    } catch (e: Exception) {
        if (share) "Couldn’t share this PDF." else "Couldn’t open this PDF."
    }
}
