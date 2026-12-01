package com.example.pdftools.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.pdftools.data.PdfTool
import com.example.pdftools.data.ToolCategory
import com.example.pdftools.theme.LocalDarkTheme

@Composable
fun CategorySection(
    category: ToolCategory,
    tools: List<PdfTool>,
    onToolClick: (PdfTool) -> Unit,
    modifier: Modifier = Modifier
) {
    val categoryIcon = remember(category) {
        when (category) {
            ToolCategory.ORGANIZE_PDF -> Icons.Filled.SwapVert
            ToolCategory.OPTIMIZE_PDF -> Icons.Filled.Speed
            ToolCategory.CONVERT_TO_PDF -> Icons.Filled.SwapHoriz
            ToolCategory.CONVERT_FROM_PDF -> Icons.Filled.Apps
            ToolCategory.EDIT_PDF -> Icons.Filled.Edit
            ToolCategory.PDF_SECURITY -> Icons.Filled.Security
        }
    }

    val isDarkTheme = LocalDarkTheme.current
    val accentColor = remember(isDarkTheme, category) {
        if (isDarkTheme) category.darkAccentColor else category.accentColor
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            Icon(
                imageVector = categoryIcon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = stringResource(category.displayNameResId),
                style = MaterialTheme.typography.titleMedium
            )
        }

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = (maxWidth / 158.dp).toInt().coerceIn(1, 4)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tools.chunked(columns).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { tool ->
                            ToolCard(
                                tool = tool,
                                onClick = { onToolClick(tool) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}
