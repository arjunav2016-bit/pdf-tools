package com.example.pdftools.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pdftools.R
import com.example.pdftools.data.DiffLine
import com.example.pdftools.data.DiffType
import com.example.pdftools.data.PdfTool
import com.example.pdftools.ui.components.PdfPagePreview
import com.example.pdftools.ui.viewmodels.CompareConfig
import com.example.pdftools.ui.viewmodels.ToolViewModel

@Composable
fun ComparePdfSurgicalScreen(
    tool: PdfTool,
    viewModel: ToolViewModel,
    selectedFiles: List<Uri>,
    isProcessing: Boolean,
    isComplete: Boolean,
    outputUris: List<Uri>,
    progress: Float?,
    innerPadding: PaddingValues,
    accentColor: Color,
    containerColor: Color
) {
    val context = LocalContext.current
    val compareConfig by viewModel.compareConfig.collectAsState()
    val documentA = selectedFiles.firstOrNull()
    val documentB = compareConfig.fileBUri
    val hasActiveMethod = compareConfig.compareText || compareConfig.compareVisual
    val isReady = documentA != null && documentB != null && hasActiveMethod

    val pickDocumentALauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.updateSelectedFiles(listOf(uri))
            viewModel.compareConfig.value = viewModel.compareConfig.value.copy(
                diffLines = emptyList(), visualDifferences = emptyList()
            )
        }
    }

    val pickDocumentBLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.compareConfig.value = viewModel.compareConfig.value.copy(
                fileBUri = uri,
                diffLines = emptyList(),
                visualDifferences = emptyList()
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                HeroSection(tool = tool, accentColor = accentColor, containerColor = containerColor)

                if (isComplete) {
                    CompareResultsContent(
                        viewModel = viewModel,
                        documentA = documentA,
                        documentB = documentB,
                        config = compareConfig,
                        accentColor = accentColor
                    )
                } else {
                    CompareConfigurationContent(
                        viewModel = viewModel,
                        documentA = documentA,
                        documentB = documentB,
                        config = compareConfig,
                        accentColor = accentColor,
                        isProcessing = isProcessing,
                        onPickDocumentA = { pickDocumentALauncher.launch(arrayOf("application/pdf")) },
                        onPickDocumentB = { pickDocumentBLauncher.launch(arrayOf("application/pdf")) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            CompareFooter(
                isProcessing = isProcessing,
                isComplete = isComplete,
                isReady = isReady,
                progress = progress,
                accentColor = accentColor,
                helperText = compareHelperText(compareConfig),
                onCancel = viewModel::cancelProcessing,
                onCompare = { viewModel.process(tool.id, context) },
                onReset = viewModel::resetCurrentRun
            )
        }
    }
}

@Composable
private fun CompareConfigurationContent(
    viewModel: ToolViewModel,
    documentA: Uri?,
    documentB: Uri?,
    config: CompareConfig,
    accentColor: Color,
    isProcessing: Boolean,
    onPickDocumentA: () -> Unit,
    onPickDocumentB: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        CompareDocumentPairSection(
            viewModel = viewModel,
            documentA = documentA,
            documentB = documentB,
            accentColor = accentColor,
            interactive = !isProcessing,
            onPickDocumentA = onPickDocumentA,
            onPickDocumentB = onPickDocumentB
        )

        CompareModeSection(
            selectedMode = config.comparisonMode,
            accentColor = accentColor,
            onSelectMode = { mode ->
                viewModel.compareConfig.value = viewModel.compareConfig.value.copy(
                    comparisonMode = mode,
                    diffLines = emptyList()
                )
            }
        )

        CompareSettingsSection(
            compareText = config.compareText,
            compareVisual = config.compareVisual,
            accentColor = accentColor,
            onToggleText = { enabled ->
                viewModel.compareConfig.value = viewModel.compareConfig.value.copy(
                    compareText = enabled,
                    diffLines = emptyList()
                )
            },
            onToggleVisual = { enabled ->
                viewModel.compareConfig.value = viewModel.compareConfig.value.copy(
                    compareVisual = enabled,
                    diffLines = emptyList()
                )
            }
        )

        CompareInsightCard(
            text = compareHelperText(config),
            accentColor = accentColor
        )
    }
}

@Composable
private fun CompareResultsContent(
    viewModel: ToolViewModel,
    documentA: Uri?,
    documentB: Uri?,
    config: CompareConfig,
    accentColor: Color
) {
    val diffLines = config.diffLines
    val addedCount = diffLines.count { it.type == DiffType.ADDED }
    val deletedCount = diffLines.count { it.type == DiffType.DELETED }
    val hasTextChanges = addedCount > 0 || deletedCount > 0

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = accentColor.copy(alpha = 0.12f)
            ),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.22f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Comparison complete",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (config.compareVisual) {
                            val changed = config.visualDifferences
                            if (changed.isEmpty()) {
                                "No visual differences detected in the rendered pages."
                            } else {
                                "Visual differences on pages ${changed.joinToString()}."
                            }
                        } else if (hasTextChanges) {
                            "$addedCount additions and $deletedCount deletions were found in the extracted text."
                        } else {
                            "The extracted text matched between Document A and Document B."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        CompareDocumentPairSection(
            viewModel = viewModel,
            documentA = documentA,
            documentB = documentB,
            accentColor = accentColor,
            interactive = false,
            onPickDocumentA = {},
            onPickDocumentB = {}
        )

        if (config.compareText) {
            CompareDiffResultsCard(
                diffLines = diffLines,
                accentColor = accentColor
            )
        }
    }
}

@Composable
private fun CompareDocumentPairSection(
    viewModel: ToolViewModel,
    documentA: Uri?,
    documentB: Uri?,
    accentColor: Color,
    interactive: Boolean,
    onPickDocumentA: () -> Unit,
    onPickDocumentB: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Documents to Compare",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (interactive) {
                        "Select the original and revised PDFs. Each slot keeps the first page visible for quick verification."
                    } else {
                        "The compared pair is shown below for quick reference."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val horizontalLayout = maxWidth >= 600.dp

                if (horizontalLayout) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompareDocumentSlot(
                            viewModel = viewModel,
                            uri = documentA,
                            label = "Document A",
                            helperText = "Original or baseline PDF",
                            badge = "A",
                            accentColor = accentColor,
                            interactive = interactive,
                            modifier = Modifier.weight(1f),
                            onPick = onPickDocumentA,
                            onClear = {
                                viewModel.updateSelectedFiles(emptyList())
                                viewModel.compareConfig.value = viewModel.compareConfig.value.copy(diffLines = emptyList())
                            }
                        )

                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = accentColor.copy(alpha = 0.15f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        CompareDocumentSlot(
                            viewModel = viewModel,
                            uri = documentB,
                            label = "Document B",
                            helperText = "Updated or revised PDF",
                            badge = "B",
                            accentColor = accentColor,
                            interactive = interactive,
                            modifier = Modifier.weight(1f),
                            onPick = onPickDocumentB,
                            onClear = {
                                viewModel.compareConfig.value = viewModel.compareConfig.value.copy(
                                    fileBUri = null,
                                    diffLines = emptyList()
                                )
                            }
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        CompareDocumentSlot(
                            viewModel = viewModel,
                            uri = documentA,
                            label = "Document A",
                            helperText = "Original or baseline PDF",
                            badge = "A",
                            accentColor = accentColor,
                            interactive = interactive,
                            modifier = Modifier.fillMaxWidth(),
                            onPick = onPickDocumentA,
                            onClear = {
                                viewModel.updateSelectedFiles(emptyList())
                                viewModel.compareConfig.value = viewModel.compareConfig.value.copy(diffLines = emptyList())
                            }
                        )

                        CompareDocumentSlot(
                            viewModel = viewModel,
                            uri = documentB,
                            label = "Document B",
                            helperText = "Updated or revised PDF",
                            badge = "B",
                            accentColor = accentColor,
                            interactive = interactive,
                            modifier = Modifier.fillMaxWidth(),
                            onPick = onPickDocumentB,
                            onClear = {
                                viewModel.compareConfig.value = viewModel.compareConfig.value.copy(
                                    fileBUri = null,
                                    diffLines = emptyList()
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareDocumentSlot(
    viewModel: ToolViewModel,
    uri: Uri?,
    label: String,
    helperText: String,
    badge: String,
    accentColor: Color,
    interactive: Boolean,
    modifier: Modifier,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    val context = LocalContext.current
    val fileName = remember(uri) { uri?.let { getFileNameFromUri(context, it) } }
    val fileSize = remember(uri) { uri?.let { getFileSizeFromUri(context, it) } }
    val pageCount by produceState<Int?>(initialValue = null, key1 = uri) {
        value = uri?.let {
            runCatching { viewModel.getPageCountSuspend(context, it) }.getOrNull()
        }
    }

    val containerColor = if (uri != null) {
        accentColor.copy(alpha = 0.15f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val borderColor = if (uri != null) accentColor else MaterialTheme.colorScheme.outlineVariant

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (uri != null) 2.dp else 1.dp, borderColor.copy(alpha = if (uri != null) 0.55f else 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable(enabled = interactive) { onPick() }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (uri != null) accentColor.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (uri != null) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (uri != null) "Ready to compare" else helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (interactive && uri != null) {
                    IconButton(onClick = onClear) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear $label",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.12f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                if (uri != null) {
                    PdfPagePreview(
                        uri = uri,
                        pageIndex = 0,
                        loadThumbnail = { previewUri: Uri, pageIndex: Int, width: Int ->
                            viewModel.renderPage(context, previewUri, pageIndex, width)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp)
                    )

                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        tonalElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.InsertDriveFile,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "PDF",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = "Tap to choose a PDF",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = helperText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = fileName ?: "No file selected",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        fileSize != null && pageCount != null -> {
                            val pageLabel = if (pageCount == 1) "1 page" else "$pageCount pages"
                            "$fileSize • $pageLabel"
                        }
                        fileSize != null -> fileSize
                        pageCount != null -> if (pageCount == 1) "1 page" else "$pageCount pages"
                        else -> helperText
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (interactive) {
                    Text(
                        text = if (uri != null) "Tap to replace document" else "Large touch target for quick selection",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun CompareModeSection(
    selectedMode: String,
    accentColor: Color,
    onSelectMode: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Comparison Mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Choose whether the review should emphasize manual inspection or detected differences first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            CompareModeOption(
                title = "Side-by-Side",
                description = "Keep both documents easy to inspect while the local engine checks the extracted text.",
                selected = selectedMode == "side_by_side",
                accentColor = accentColor,
                onClick = { onSelectMode("side_by_side") }
            )
            CompareModeOption(
                title = "Highlight Differences",
                description = "Prioritize additions and deletions so the results call attention to changed content first.",
                selected = selectedMode == "highlight_differences",
                accentColor = accentColor,
                onClick = { onSelectMode("highlight_differences") }
            )
        }
    }
}

@Composable
private fun CompareModeOption(
    title: String,
    description: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) accentColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = accentColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CompareSettingsSection(
    compareText: Boolean,
    compareVisual: Boolean,
    accentColor: Color,
    onToggleText: (Boolean) -> Unit,
    onToggleVisual: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tune the review so it focuses on wording shifts, layout cues, or both.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            CompareSettingRow(
                title = "Text comparison",
                description = "Detect phrasing shifts, inserted lines, and removed lines.",
                checked = compareText,
                accentColor = accentColor,
                onCheckedChange = onToggleText
            )
            CompareSettingRow(
                title = "Visual comparison",
                description = "Keep layout, typography, and spacing in the review checklist.",
                checked = compareVisual,
                accentColor = accentColor,
                onCheckedChange = onToggleVisual
            )
        }
    }
}

@Composable
private fun CompareSettingRow(
    title: String,
    description: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (checked) accentColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = BorderStroke(
            if (checked) 2.dp else 1.dp,
            if (checked) accentColor else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = accentColor,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            )
        }
    }
}

@Composable
private fun CompareInsightCard(
    text: String,
    accentColor: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = accentColor.copy(alpha = 0.1f)
        ),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.InsertDriveFile,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompareDiffResultsCard(
    diffLines: List<DiffLine>,
    accentColor: Color
) {
    val addedCount = diffLines.count { it.type == DiffType.ADDED }
    val deletedCount = diffLines.count { it.type == DiffType.DELETED }
    val addedContainer = MaterialTheme.colorScheme.tertiaryContainer
    val addedText = MaterialTheme.colorScheme.onTertiaryContainer
    val deletedContainer = MaterialTheme.colorScheme.errorContainer
    val deletedText = MaterialTheme.colorScheme.onErrorContainer

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Detected text changes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (diffLines.isEmpty()) {
                        "No additions or deletions were found in the extracted text."
                    } else {
                        "Added and removed lines are grouped below for fast review."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CompareMetricPill(
                    text = stringResource(R.string.tool_compare_additions, addedCount),
                    containerColor = addedContainer,
                    contentColor = addedText,
                    modifier = Modifier.weight(1f)
                )
                CompareMetricPill(
                    text = stringResource(R.string.tool_compare_deletions, deletedCount),
                    containerColor = deletedContainer,
                    contentColor = deletedText,
                    modifier = Modifier.weight(1f)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 420.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(8.dp)
            ) {
                if (diffLines.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No text changes detected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "The extracted text matched across both documents.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        diffLines.forEach { line ->
                            val prefix = when (line.type) {
                                DiffType.ADDED -> "+ "
                                DiffType.DELETED -> "- "
                                DiffType.EQUAL -> "  "
                            }
                            val rowContainer = when (line.type) {
                                DiffType.ADDED -> addedContainer
                                DiffType.DELETED -> deletedContainer
                                DiffType.EQUAL -> Color.Transparent
                            }
                            val rowTextColor = when (line.type) {
                                DiffType.ADDED -> addedText
                                DiffType.DELETED -> deletedText
                                DiffType.EQUAL -> MaterialTheme.colorScheme.onSurface
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowContainer, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = prefix + line.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = rowTextColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareMetricPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompareFooter(
    isProcessing: Boolean,
    isComplete: Boolean,
    isReady: Boolean,
    progress: Float?,
    accentColor: Color,
    helperText: String,
    onCancel: () -> Unit,
    onCompare: () -> Unit,
    onReset: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isProcessing) {
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.processing_locally),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    OutlinedButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            } else if (isComplete) {
                Button(
                    onClick = onReset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Text(
                        text = "Compare another pair",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Text(
                    text = helperText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onCompare,
                    enabled = isReady,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "Compare Documents",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun compareHelperText(config: CompareConfig): String {
    return when {
        !config.compareText && !config.compareVisual -> {
            "Enable Text comparison or Visual comparison to continue."
        }
        !config.compareText && config.compareVisual -> {
            "Compare rendered pages, including scans and images."
        }
        config.comparisonMode == "side_by_side" -> {
            "Side-by-side mode keeps the review oriented around both documents while the local engine checks extracted text."
        }
        else -> {
            "Highlight Differences mode prioritizes added and removed lines so the most important edits surface first."
        }
    }
}
