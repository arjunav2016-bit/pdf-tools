package com.example.pdftools.ui.screens.tools

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pdftools.R
import com.example.pdftools.theme.LocalDarkTheme
import com.example.pdftools.ui.screens.getFileNameFromUri
import com.example.pdftools.ui.viewmodels.ToolViewModel
import androidx.compose.material.icons.filled.Edit
import com.example.pdftools.ui.components.PdfPagePreview


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HtmlToolConfig(
    viewModel: ToolViewModel,
    accentColor: Color
) {
    val config by viewModel.htmlConfig.collectAsState()
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val elevatedSurface = MaterialTheme.colorScheme.surfaceContainerHigh
    val outline = MaterialTheme.colorScheme.outlineVariant
    val primaryText = MaterialTheme.colorScheme.onSurface
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedTextField(
            value = config.url,
            onValueChange = {
                viewModel.htmlConfig.value = config.copy(
                    inputType = "url",
                    url = it
                )
            },
            label = { Text("Web page URL") },
            placeholder = { Text("https://example.com/report") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Language,
                    contentDescription = null,
                    tint = accentColor
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accentColor,
                focusedLabelColor = accentColor,
                cursorColor = accentColor,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            )
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = surface),
            border = BorderStroke(1.dp, outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Web Page Options",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Load JavaScript",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = primaryText
                        )
                        Text(
                            text = "Render dynamic content before capture.",
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryText
                        )
                    }
                    Switch(
                        checked = config.loadJs,
                        onCheckedChange = {
                            viewModel.htmlConfig.value = config.copy(loadJs = it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = accentColor,
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }

                HorizontalDivider(color = outline)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Background Graphics",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = primaryText
                        )
                        Text(
                            text = "Keep colors, images, and print backgrounds.",
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryText
                        )
                    }
                    Switch(
                        checked = config.loadBackgroundGraphics,
                        onCheckedChange = {
                            viewModel.htmlConfig.value = config.copy(loadBackgroundGraphics = it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = accentColor,
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = surface),
            border = BorderStroke(1.dp, outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CropFree,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "PDF Layout",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Page Scale",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = primaryText
                        )
                        Text(
                            text = "${(config.pageScale * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }
                    Slider(
                        value = config.pageScale,
                        onValueChange = {
                            viewModel.htmlConfig.value = config.copy(pageScale = it)
                        },
                        valueRange = 0.6f..1.4f,
                        steps = 7,
                        colors = SliderDefaults.colors(
                            thumbColor = accentColor,
                            activeTrackColor = accentColor,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    )
                    Text(
                        text = "Adjust web zoom to fit the page width without clipping.",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryText
                    )
                }

                HorizontalDivider(color = outline)

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Capture Mode",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = primaryText
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(elevatedSurface, RoundedCornerShape(8.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val modes = listOf(
                            "whole_page" to "Whole Page",
                            "selected_area" to "Selected Area"
                        )
                        modes.forEach { (mode, label) ->
                            val selected = config.captureArea == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (selected) accentColor.copy(alpha = 0.15f) else Color.Transparent
                                    )
                                    .clickable {
                                        viewModel.htmlConfig.value = config.copy(captureArea = mode)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) accentColor else secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (config.captureArea == "selected_area") {
                    OutlinedTextField(
                        value = config.selectedAreaSelector,
                        onValueChange = {
                            viewModel.htmlConfig.value = config.copy(selectedAreaSelector = it)
                        },
                        label = { Text("CSS selector") },
                        placeholder = { Text("#invoice, main, .article-body") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.SelectAll,
                                contentDescription = null,
                                tint = accentColor
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            focusedLabelColor = accentColor,
                            cursorColor = accentColor,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = accentColor.copy(alpha = 0.10f)),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Best for dashboards, invoices, reports, and responsive pages that need to become portable documents.",
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryText
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToImageToolConfig(
    viewModel: ToolViewModel,
    accentColor: Color
) {
    val config by viewModel.pdfToImageConfig.collectAsState()
    val selectedFiles by viewModel.selectedFiles.collectAsState()
    val pageCount by viewModel.pageCount.collectAsState()
    val context = LocalContext.current

    // Theme-aware palette (adapts to dark / light mode)
    val primaryBlue = accentColor
    val selectedAccentBg = accentColor.copy(alpha = 0.15f)
    val cardBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val fileCardBg = MaterialTheme.colorScheme.surfaceContainer
    val borderCol = MaterialTheme.colorScheme.outlineVariant
    val inactiveTrackCol = MaterialTheme.colorScheme.surfaceContainerHighest
    val onSurfaceCol = MaterialTheme.colorScheme.onSurface
    val onSurfaceMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val textFieldBg = MaterialTheme.colorScheme.surfaceContainerHigh

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // File details card (at the top, if file is selected)
        val selectedFile = selectedFiles.firstOrNull()
        if (selectedFile != null) {
            val fileName = getFileNameFromUri(context, selectedFile)
            val fileSizeFormatted = getFileSizeFormatted(context, selectedFile)

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = fileCardBg
                ),
                border = BorderStroke(1.dp, borderCol)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // PDF Icon Box (blue square)
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(primaryBlue),
                            contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = "PDF",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "PDF",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 9.sp
                            )
                        }
                    }

                    // Text Details
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = onSurfaceCol
                        )
                        val pageCountText = pageCount?.let { " · $it Pages" } ?: ""
                        Text(
                            text = "$fileSizeFormatted$pageCountText",
                            style = MaterialTheme.typography.bodySmall,
                            color = onSurfaceMuted
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            BadgeChip("SECURE")
                            BadgeChip("A4 FORMAT")
                        }
                    }
                }
            }
        }

        // Conversion Settings Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Tune,
                contentDescription = "Settings",
                tint = primaryBlue,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Conversion Settings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // ─── 1. Output Format Selection ──────────────────────
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(1.dp, borderCol)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Output Format",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurfaceMuted
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val formats = listOf("JPG", "PNG", "WebP")
                    formats.forEach { fmt ->
                        val isSelected = config.format.equals(fmt, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) primaryBlue else Color.Transparent)
                                .clickable {
                                    viewModel.pdfToImageConfig.value = config.copy(format = fmt.lowercase())
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = fmt,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else onSurfaceMuted
                            )
                        }
                    }
                }
            }
        }

        // ─── 2. Image Quality Slider ─────────────────────────
        if (config.format != "png") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, borderCol)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Image Quality",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onSurfaceMuted
                        )
                        Text(
                            text = "${config.quality}%",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = primaryBlue
                        )
                    }
                    Slider(
                        value = config.quality.toFloat(),
                        onValueChange = { viewModel.pdfToImageConfig.value = config.copy(quality = it.toInt()) },
                        valueRange = 10f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = primaryBlue,
                            activeTrackColor = primaryBlue,
                            inactiveTrackColor = inactiveTrackCol
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Standard", style = MaterialTheme.typography.bodySmall, color = onSurfaceMuted)
                        Text("High", style = MaterialTheme.typography.bodySmall, color = onSurfaceMuted)
                        Text("Maximum", style = MaterialTheme.typography.bodySmall, color = onSurfaceMuted)
                    }
                }
            }
        }

        // ─── 3. DPI / Resolution Selector ────────────────────
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(1.dp, borderCol)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Resolution (DPI)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurfaceMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val dpiOptions = listOf(
                        150 to "Standard",
                        300 to "Print",
                        600 to "Ultra"
                    )
                    dpiOptions.forEach { (dpi, label) ->
                        val isSelected = config.dpi == dpi
                        val optionBg = if (isSelected) selectedAccentBg else MaterialTheme.colorScheme.surface
                        val optionBorder = if (isSelected) primaryBlue else borderCol
                        val textColor = if (isSelected) primaryBlue else onSurfaceCol
                        val subColor = if (isSelected) primaryBlue else onSurfaceMuted

                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .height(68.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.pdfToImageConfig.value = config.copy(dpi = dpi)
                                },
                            border = BorderStroke(if (isSelected) 2.dp else 1.dp, optionBorder),
                            colors = CardDefaults.cardColors(containerColor = optionBg)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = dpi.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = subColor
                                )
                            }
                        }
                    }
                }
            }
        }

        // ─── 4. Page Selection ────────────────────────────────
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(1.dp, borderCol)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MenuBook,
                        contentDescription = "Pages",
                        tint = primaryBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Page Selection",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurfaceMuted
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Option 1: All Pages
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.pdfToImageConfig.value = config.copy(pageSelection = "all")
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(
                            selected = config.pageSelection == "all",
                            onClick = { viewModel.pdfToImageConfig.value = config.copy(pageSelection = "all") },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = primaryBlue,
                                unselectedColor = onSurfaceMuted
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "All Pages (${pageCount ?: 1})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = onSurfaceCol
                        )
                    }

                    // Option 2: Custom Range
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.pdfToImageConfig.value = config.copy(pageSelection = "custom")
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(
                            selected = config.pageSelection == "custom",
                            onClick = { viewModel.pdfToImageConfig.value = config.copy(pageSelection = "custom") },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = primaryBlue,
                                unselectedColor = onSurfaceMuted
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Custom Range",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = onSurfaceCol
                        )
                    }

                    // Text Field underneath (visible in both, always active but auto-focus selects custom range)
                    OutlinedTextField(
                        value = config.customPageRange,
                        onValueChange = {
                            viewModel.pdfToImageConfig.value = config.copy(
                                customPageRange = it,
                                pageSelection = "custom"
                            )
                        },
                        placeholder = {
                            Text(
                                text = "e.g. 1, 5-10",
                                style = MaterialTheme.typography.bodyMedium,
                                color = onSurfaceMuted
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = onSurfaceCol,
                            unfocusedTextColor = onSurfaceCol,
                            focusedBorderColor = primaryBlue,
                            unfocusedBorderColor = borderCol,
                            focusedContainerColor = textFieldBg,
                            unfocusedContainerColor = textFieldBg
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun BadgeChip(text: String) {
    Box(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(100.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

fun getFileSizeFormatted(context: Context, uri: Uri): String {
    return try {
        var bytes = 0L
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (sizeIndex != -1 && cursor.moveToFirst()) {
                    bytes = cursor.getLong(sizeIndex)
                }
            }
        }
        if (bytes == 0L) {
            val path = uri.path
            if (path != null) {
                val file = java.io.File(path)
                if (file.exists()) {
                    bytes = file.length()
                }
            }
        }
        
        if (bytes < 1024) {
            "${bytes} B"
        } else if (bytes < 1024 * 1024) {
            String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
        } else {
            String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    } catch (e: Exception) {
        "0 B"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToPptToolConfig(
    viewModel: ToolViewModel,
    accentColor: Color,
    onPickFile: () -> Unit = {}
) {
    val config by viewModel.pdfToPptConfig.collectAsState()
    val selectedFiles by viewModel.selectedFiles.collectAsState()
    val pageCount by viewModel.pageCount.collectAsState()
    val context = LocalContext.current

    val isDark = LocalDarkTheme.current
    val primaryBlue = accentColor

    // Card background & borders – use Material theme tokens for proper dark/light adaptation
    val fileCardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val settingsCardBg = MaterialTheme.colorScheme.surfaceContainer
    val innerSelectorBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val selectorItemActiveBg = accentColor.copy(alpha = 0.15f)

    // Text colors – driven by Material theme tokens
    val textPrimary = MaterialTheme.colorScheme.onSurface
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val badgeBg = accentColor.copy(alpha = 0.15f)
    val badgeText = accentColor
    val dividerCol = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // File details preview card
        val selectedFile = selectedFiles.firstOrNull()
        if (selectedFile != null) {
            val fileName = getFileNameFromUri(context, selectedFile)
            val fileSizeFormatted = getFileSizeFormatted(context, selectedFile)

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = fileCardBg
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // PDF Real Thumbnail Preview
                    Box(
                        modifier = Modifier
                            .size(width = 54.dp, height = 72.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        PdfPagePreview(
                            uri = selectedFile,
                            pageIndex = 0,
                            loadThumbnail = { uri, idx, width ->
                                viewModel.renderPage(context, uri, idx, width)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Metadata texts
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = fileName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onPickFile,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit File",
                                    tint = textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // PDF Badge
                            Box(
                                modifier = Modifier
                                    .background(badgeBg, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "PDF",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeText,
                                    fontSize = 9.sp
                                )
                            }
                            val pageCountText = pageCount?.let { " · $it Pages" } ?: ""
                            Text(
                                text = "$fileSizeFormatted$pageCountText",
                                style = MaterialTheme.typography.bodySmall,
                                color = textSecondary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Conversion Settings Section Header
        Text(
            text = stringResource(R.string.tool_pdf_to_ppt_conversion_settings),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = primaryBlue,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(top = 8.dp)
        )

        // Main Conversion settings box
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = settingsCardBg),
            border = BorderStroke(1.dp, dividerCol)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Slide Layout option selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.tool_pdf_to_ppt_slide_layout),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = textPrimary
                    )
                    
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(innerSelectorBg, RoundedCornerShape(12.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val layoutOptions = listOf(
                            1 to stringResource(R.string.tool_pdf_to_ppt_layout_1),
                            2 to stringResource(R.string.tool_pdf_to_ppt_layout_2),
                            4 to stringResource(R.string.tool_pdf_to_ppt_layout_4)
                        )
                        layoutOptions.forEach { (option, label) ->
                            val isSelected = config.slidesPerPage == option
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) selectorItemActiveBg else Color.Transparent)
                                    .clickable {
                                        viewModel.pdfToPptConfig.value = config.copy(slidesPerPage = option)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) primaryBlue else textSecondary
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = dividerCol)

                // Include Notes Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.tool_pdf_to_ppt_include_notes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary
                        )
                        Text(
                            text = stringResource(R.string.tool_pdf_to_ppt_include_notes_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = textSecondary
                        )
                    }
                    Switch(
                        checked = config.includeNotes,
                        onCheckedChange = { value ->
                            viewModel.pdfToPptConfig.value = config.copy(includeNotes = value)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = primaryBlue,
                            uncheckedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                }

                HorizontalDivider(color = dividerCol)

                // OCR Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.tool_pdf_to_ppt_ocr),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary
                        )
                        Text(
                            text = stringResource(R.string.tool_pdf_to_ppt_ocr_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = textSecondary
                        )
                    }
                    Switch(
                        checked = config.runOcr,
                        onCheckedChange = { value ->
                            viewModel.pdfToPptConfig.value = config.copy(runOcr = value)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = primaryBlue,
                            uncheckedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                }
            }
        }

        // Export Format Section Header
        Text(
            text = stringResource(R.string.tool_pdf_to_ppt_export_format),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = primaryBlue,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(top = 8.dp)
        )

        // Export format card options row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // PPTX card option
            val isPptxSelected = config.exportFormat == "pptx"
            Card(
                modifier = Modifier
                    .weight(1f)
                    .height(100.dp)
                    .clickable {
                        viewModel.pdfToPptConfig.value = config.copy(exportFormat = "pptx")
                    },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isPptxSelected) accentColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(
                    if (isPptxSelected) 2.dp else 1.dp,
                    if (isPptxSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = ".pptx",
                        tint = if (isPptxSelected) primaryBlue else textSecondary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = ".pptx",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isPptxSelected) primaryBlue else textPrimary
                    )
                    Text(
                        text = stringResource(R.string.tool_pdf_to_ppt_format_pptx_desc),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isPptxSelected) primaryBlue else textSecondary,
                        fontSize = 9.sp
                    )
                }
            }

            // OTP card option
            val isOtpSelected = config.exportFormat == "otp"
            Card(
                modifier = Modifier
                    .weight(1f)
                    .height(100.dp)
                    .clickable {
                        viewModel.pdfToPptConfig.value = config.copy(exportFormat = "otp")
                    },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isOtpSelected) accentColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(
                    if (isOtpSelected) 2.dp else 1.dp,
                    if (isOtpSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = ".otp",
                        tint = if (isOtpSelected) primaryBlue else textSecondary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = ".otp",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isOtpSelected) primaryBlue else textPrimary
                    )
                    Text(
                        text = stringResource(R.string.tool_pdf_to_ppt_format_otp_desc),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isOtpSelected) primaryBlue else textSecondary,
                        fontSize = 9.sp
                    )
                }
            }
        }

        // Information Help Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = primaryBlue.copy(alpha = 0.08f)
            ),
            border = BorderStroke(1.dp, primaryBlue.copy(alpha = 0.2f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = "Info",
                    tint = primaryBlue,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.tool_pdf_to_ppt_help_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
            }
        }
    }
}


