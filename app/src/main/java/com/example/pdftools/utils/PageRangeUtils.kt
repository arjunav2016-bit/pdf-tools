package com.example.pdftools.utils

object PageRangeUtils {
    /**
     * Parses a page range string (e.g., "1-3, 5") into a sorted, unique list of 0-based page indices.
     */
    fun parsePageRanges(rangeStr: String, totalPages: Int): List<Int> {
        val selectedPages = mutableSetOf<Int>()
        
        // Split by comma
        val parts = rangeStr.split(",")
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            
            if (trimmed.contains("-")) {
                val rangeParts = trimmed.split("-")
                if (rangeParts.size == 2) {
                    val startStr = rangeParts[0].trim()
                    val endStr = rangeParts[1].trim()
                    val start = startStr.toIntOrNull()
                    val end = endStr.toIntOrNull()
                    if (start != null && end != null) {
                        val actualStart = minOf(start, end).coerceAtLeast(1)
                        val actualEnd = maxOf(start, end).coerceAtMost(totalPages)
                        for (p in actualStart..actualEnd) {
                            val pageIdx = p - 1
                            if (pageIdx in 0 until totalPages) {
                                selectedPages.add(pageIdx)
                            }
                        }
                    }
                }
            } else {
                val page = trimmed.toIntOrNull()
                if (page != null) {
                    val pageIdx = page - 1
                    if (pageIdx in 0 until totalPages) {
                        selectedPages.add(pageIdx)
                    }
                }
            }
        }
        
        return selectedPages.sorted()
    }

    /** A comma starts another output document. Keep the order typed by the user. */
    fun parsePageRangeGroups(input: String, totalPages: Int): List<IntRange> =
        input.split(",").map { part ->
            val ends = part.split("-").map { it.trim().toIntOrNull() }
            val start = ends.firstOrNull()
            val end = ends.lastOrNull()
            require(ends.size <= 2 && start != null && end != null &&
                start in 1..totalPages && end in 1..totalPages
            ) {
                "Enter one page or range per output PDF (e.g., 1-3, 5). This PDF has $totalPages pages."
            }
            (minOf(start, end) - 1)..(maxOf(start, end) - 1)
        }

    /**
     * Formats 0-based page indices into compact 1-based page ranges for processor inputs.
     */
    fun formatPageRanges(pageIndices: Collection<Int>): String {
        val sortedPages = pageIndices
            .filter { it >= 0 }
            .distinct()
            .sorted()

        if (sortedPages.isEmpty()) {
            return ""
        }

        val ranges = mutableListOf<String>()
        var start = sortedPages.first()
        var end = start

        fun appendRange() {
            ranges += if (start == end) {
                "${start + 1}"
            } else {
                "${start + 1}-${end + 1}"
            }
        }

        sortedPages.drop(1).forEach { page ->
            if (page == end + 1) {
                end = page
            } else {
                appendRange()
                start = page
                end = page
            }
        }
        appendRange()

        return ranges.joinToString(", ")
    }
}
