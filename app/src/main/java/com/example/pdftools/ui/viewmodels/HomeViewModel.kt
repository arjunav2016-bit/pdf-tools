package com.example.pdftools.ui.viewmodels

import androidx.lifecycle.ViewModel
import com.example.pdftools.data.PdfTool
import com.example.pdftools.data.ToolCategory
import com.example.pdftools.data.ToolRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val toolRepository: ToolRepository
) : ViewModel() {
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val allTools: List<PdfTool> = toolRepository.allTools
    private val toolsByCategory: Map<ToolCategory, List<PdfTool>> = toolRepository.toolsByCategory

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun getFilteredTools(query: String): Map<ToolCategory, List<PdfTool>> {
        val search = normalizeToolSearch(query)
        return if (search.isBlank()) {
            toolsByCategory
        } else {
            allTools
                .filter { tool ->
                    normalizeToolSearch(tool.name).contains(search) ||
                        toolAliases[tool.id].orEmpty().any { it.contains(search) }
                }
                .groupBy { it.category }
        }
    }
}

private val searchPunctuation = Regex("[^\\p{L}\\p{N}]+")

private fun normalizeToolSearch(text: String): String =
    text.lowercase(java.util.Locale.ROOT).replace(searchPunctuation, " ").trim()

private val toolAliases = mapOf(
    "merge_pdf" to listOf("combine pdf files", "join pdf files"),
    "compress_pdf" to listOf("make pdf smaller", "reduce pdf file size", "shrink pdf"),
    "split_pdf" to listOf("split pdf pages", "separate pdf pages"),
    "scan_to_pdf" to listOf("scan document with camera", "scan paper to pdf"),
    "jpg_to_pdf" to listOf("photos to pdf", "images to pdf", "pictures to pdf"),
    "organize_pdf" to listOf("rearrange pdf pages", "reorder pdf pages"),
    "ocr_pdf" to listOf("extract text from scans", "recognize text"),
    "sign_pdf" to listOf("add signature image", "draw a signature")
)
