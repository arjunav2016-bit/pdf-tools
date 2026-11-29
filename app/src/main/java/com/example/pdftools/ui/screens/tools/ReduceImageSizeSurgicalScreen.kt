package com.example.pdftools.ui.screens.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pdftools.R
import com.example.pdftools.data.PdfTool
import com.example.pdftools.theme.LocalDarkTheme
import com.example.pdftools.ui.screens.SuccessCard
import com.example.pdftools.ui.screens.getFileNameFromUri
import com.example.pdftools.ui.screens.rememberThumbnailBitmap
import com.example.pdftools.ui.viewmodels.ImageCompressPreset
import com.example.pdftools.ui.viewmodels.ReduceImageSizeConfig
import com.example.pdftools.ui.viewmodels.ToolViewModel
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ReduceImageSizeSurgicalScreen(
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
    val isDark = LocalDarkTheme.current
    val config by viewModel.reduceImageSizeConfig.collectAsState()

    // Calculate total original size
    val totalOriginalBytes = remember(selectedFiles) {
        selectedFiles.sumOf { getRawFileSizeBytes(context, it) }
    }

    // Dynamic savings factor based on preset or custom options
    val savingsFactor = remember(config) {
        if (!config.isCustomMode) {
            when (config.preset) {
                ImageCompressPreset.LOW -> 0.25f
                ImageCompressPreset.RECOMMENDED -> 0.55f
                ImageCompressPreset.EXTREME -> 0.80f
            }
        } else {
            val qualityFactor = (100 - config.quality) / 100f * 0.6f
            val scaleFactor = (1f - (config.resizeScale * config.resizeScale)) * 0.7f
            (qualityFactor + scaleFactor).coerceIn(0.10f, 0.90f)
        }
    }

    val estimatedBytes = (totalOriginalBytes * (1f - savingsFactor)).toLong().coerceAtLeast(1024L)
    val savedBytes = (totalOriginalBytes - estimatedBytes).coerceAtLeast(0L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
    ) {
        if (isComplete) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                SuccessCard(
                    tool = tool,
                    outputUris = outputUris,
                    onClear = { viewModel.resetCurrentRun() },
                    accentColor = accentColor,
                    containerColor = containerColor
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
                ) {
                    // 1. Selected Images Overview Card
                    item {
                        SelectedImagesCard(
                            context = context,
                            selectedFiles = selectedFiles,
                            totalOriginalBytes = totalOriginalBytes,
                            accentColor = accentColor
                        )
                    }

                    // 2. Savings Preview Banner
                    item {
                        SavingsEstimationBanner(
                            totalOriginalBytes = totalOriginalBytes,
                            estimatedBytes = estimatedBytes,
                            savedBytes = savedBytes,
                            savingsFactor = savingsFactor,
                            accentColor = accentColor
                        )
                    }

                    // 3. Compression Mode Switcher (Presets vs Custom)
                    item {
                        ModeToggleSection(
                            isCustomMode = config.isCustomMode,
                            onModeChanged = { custom ->
                                viewModel.reduceImageSizeConfig.value = config.copy(isCustomMode = custom)
                            },
                            accentColor = accentColor
                        )
                    }

                    if (!config.isCustomMode) {
                        // 4A. Smart Presets Options
                        item {
                            PresetSelectionSection(
                                currentPreset = config.preset,
                                onPresetSelected = { preset ->
                                    viewModel.reduceImageSizeConfig.value = config.copy(preset = preset)
                                },
                                accentColor = accentColor
                            )
                        }
                    } else {
                        // 4B. Custom Quality & Dimension Controls
                        item {
                            CustomControlsSection(
                                config = config,
                                onConfigChanged = { newConfig ->
                                    viewModel.reduceImageSizeConfig.value = newConfig
                                },
                                accentColor = accentColor
                            )
                        }
                    }
                }

                // Sticky Bottom Action Bar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Transparent,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        if (isProcessing) {
                            Button(
                                onClick = { },
                                enabled = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                shape = RoundedCornerShape(28.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentColor.copy(alpha = 0.4f),
                                    contentColor = Color.White.copy(alpha = 0.6f)
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Text(
                                        text = progress?.let { "Compressing ${(it * 100).toInt()}%..." }
                                            ?: "Reducing Image Size...",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = { viewModel.process(tool.id, context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                shape = RoundedCornerShape(28.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Compress,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Text(
                                        text = if (selectedFiles.size > 1) {
                                            "Reduce ${selectedFiles.size} Images"
                                        } else {
                                            "Reduce Image Size"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Fallback config composable for ToolConfigSection
 */
@Composable
fun ReduceImageSizeToolConfig(
    viewModel: ToolViewModel,
    accentColor: Color
) {
    val config by viewModel.reduceImageSizeConfig.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ModeToggleSection(
            isCustomMode = config.isCustomMode,
            onModeChanged = { custom ->
                viewModel.reduceImageSizeConfig.value = config.copy(isCustomMode = custom)
            },
            accentColor = accentColor
        )

        if (!config.isCustomMode) {
            PresetSelectionSection(
                currentPreset = config.preset,
                onPresetSelected = { preset ->
                    viewModel.reduceImageSizeConfig.value = config.copy(preset = preset)
                },
                accentColor = accentColor
            )
        } else {
            CustomControlsSection(
                config = config,
                onConfigChanged = { newConfig ->
                    viewModel.reduceImageSizeConfig.value = newConfig
                },
                accentColor = accentColor
            )
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Sub-components
// ------------------------------------------------------------------------------------------------

@Composable
private fun SelectedImagesCard(
    context: Context,
    selectedFiles: List<Uri>,
    totalOriginalBytes: Long,
    accentColor: Color
) {
    val firstUri = selectedFiles.firstOrNull()
    val firstFileName = remember(firstUri) {
        firstUri?.let { getFileNameFromUri(context, it) } ?: "Image"
    }
    val thumbnailBitmap = firstUri?.let { rememberThumbnailBitmap(context, it) }
    val dimensions = remember(firstUri) {
        firstUri?.let { getImageDimensions(context, it) }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Image Preview Thumbnail
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnailBitmap != null) {
                    Image(
                        bitmap = thumbnailBitmap.asImageBitmap(),
                        contentDescription = "Thumbnail",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            // File Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = if (selectedFiles.size > 1) {
                        "$firstFileName (+${selectedFiles.size - 1} more)"
                    } else {
                        firstFileName
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatBytes(totalOriginalBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )

                    if (dimensions != null) {
                        Text(
                            text = "•  ${dimensions.first} × ${dimensions.second} px",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Badges
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = accentColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = if (selectedFiles.size > 1) "${selectedFiles.size} IMAGES" else "1 IMAGE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavingsEstimationBanner(
    totalOriginalBytes: Long,
    estimatedBytes: Long,
    savedBytes: Long,
    savingsFactor: Float,
    accentColor: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = accentColor.copy(alpha = 0.10f)
        ),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "ESTIMATED RESULT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    letterSpacing = 0.5.sp
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "~${formatBytes(estimatedBytes)}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "from ${formatBytes(totalOriginalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accentColor
            ) {
                Text(
                    text = "-${(savingsFactor * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun ModeToggleSection(
    isCustomMode: Boolean,
    onModeChanged: (Boolean) -> Unit,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp)
    ) {
        val presetsBg by animateColorAsState(
            targetValue = if (!isCustomMode) accentColor.copy(alpha = 0.15f) else Color.Transparent,
            label = "presetsBg"
        )
        val customBg by animateColorAsState(
            targetValue = if (isCustomMode) accentColor.copy(alpha = 0.15f) else Color.Transparent,
            label = "customBg"
        )

        // Presets Tab
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(presetsBg)
                .clickable { onModeChanged(false) }
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = if (!isCustomMode) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Smart Presets",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (!isCustomMode) FontWeight.Bold else FontWeight.Medium,
                    color = if (!isCustomMode) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Custom Tab
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(customBg)
                .clickable { onModeChanged(true) }
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = if (isCustomMode) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Custom Precision",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isCustomMode) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCustomMode) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PresetSelectionSection(
    currentPreset: ImageCompressPreset,
    onPresetSelected: (ImageCompressPreset) -> Unit,
    accentColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "SELECT COMPRESSION TIER",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.5.sp
        )

        PresetCard(
            title = "Recommended (Balanced)",
            subtitle = "Good quality, ~55% size reduction",
            description = "Ideal for sharing photos on messaging apps or storing in gallery while preserving crisp details.",
            isSelected = currentPreset == ImageCompressPreset.RECOMMENDED,
            badge = "RECOMMENDED",
            accentColor = accentColor,
            onClick = { onPresetSelected(ImageCompressPreset.RECOMMENDED) }
        )

        PresetCard(
            title = "Light Compression",
            subtitle = "High quality, ~25% size reduction",
            description = "Maximum visual fidelity. Retains original pixel dimensions with subtle compression for printing or editing.",
            isSelected = currentPreset == ImageCompressPreset.LOW,
            badge = null,
            accentColor = accentColor,
            onClick = { onPresetSelected(ImageCompressPreset.LOW) }
        )

        PresetCard(
            title = "Extreme Reduction",
            subtitle = "Smallest file, ~80% size reduction",
            description = "Compact size optimized for strict upload limits (forms, job portals, email attachments).",
            isSelected = currentPreset == ImageCompressPreset.EXTREME,
            badge = "MAX SAVINGS",
            accentColor = accentColor,
            onClick = { onPresetSelected(ImageCompressPreset.EXTREME) }
        )
    }
}

@Composable
private fun PresetCard(
    title: String,
    subtitle: String,
    description: String,
    isSelected: Boolean,
    badge: String?,
    accentColor: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                accentColor.copy(alpha = 0.15f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
        ),
        border = BorderStroke(
            if (isSelected) 2.dp else 1.dp,
            if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface
                )

                if (badge != null) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (isSelected) accentColor else MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CustomControlsSection(
    config: ReduceImageSizeConfig,
    onConfigChanged: (ReduceImageSizeConfig) -> Unit,
    accentColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // --- A. Quality Slider ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Image Quality",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${config.quality}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor
                    )
                }

                Slider(
                    value = config.quality.toFloat(),
                    onValueChange = { onConfigChanged(config.copy(quality = it.roundToInt())) },
                    valueRange = 10f..100f,
                    steps = 17,
                    colors = SliderDefaults.colors(
                        thumbColor = accentColor,
                        activeTrackColor = accentColor,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("10% (Smallest)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("100% (Lossless-like)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // --- B. Resolution Scaling Chips ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Resolution Scaling",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val scaleOptions = listOf(
                        1.0f to "100%",
                        0.75f to "75%",
                        0.50f to "50%",
                        0.25f to "25%"
                    )

                    scaleOptions.forEach { (scale, label) ->
                        val isSelected = config.resizeScale == scale
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onConfigChanged(config.copy(resizeScale = scale)) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) accentColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }

        // --- C. Target File Size (Optional target in KB) ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Target Max File Size (Optional)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                val targetOptions = listOf(
                    null to "None",
                    100 to "100 KB",
                    250 to "250 KB",
                    500 to "500 KB",
                    1024 to "1 MB"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    targetOptions.forEach { (kb, label) ->
                        val isSelected = config.targetSizeKb == kb
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onConfigChanged(config.copy(targetSizeKb = kb)) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) accentColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                if (isSelected) 1.5.dp else 1.dp,
                                if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // --- D. Output Format ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Output Format",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                val formatOptions = listOf(
                    "original" to "Original",
                    "jpg" to "JPG",
                    "webp" to "WEBP",
                    "png" to "PNG"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    formatOptions.forEach { (fmt, label) ->
                        val isSelected = config.outputFormat == fmt
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onConfigChanged(config.copy(outputFormat = fmt)) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) accentColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Helper functions
// ------------------------------------------------------------------------------------------------

private fun getRawFileSizeBytes(context: Context, uri: Uri): Long {
    var size: Long = 0
    if (uri.scheme == "content") {
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (index >= 0) size = cursor.getLong(index)
                }
            }
        } catch (_: Exception) {}
    }
    if (size == 0L) {
        val path = uri.path
        if (path != null) {
            val file = File(path)
            if (file.exists()) size = file.length()
        }
    }
    return size
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

private fun getImageDimensions(context: Context, uri: Uri): Pair<Int, Int>? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(stream, null, options)
            if (options.outWidth > 0 && options.outHeight > 0) {
                Pair(options.outWidth, options.outHeight)
            } else null
        }
    } catch (_: Exception) {
        null
    }
}
