package com.example.pdftools.ui.viewmodels

import android.net.Uri
import com.example.pdftools.data.DiffLine
import com.example.pdftools.data.FormFieldInfo
import com.example.pdftools.data.ImageAnnotation
import com.example.pdftools.data.PdfProcessor
import com.example.pdftools.data.TextAnnotation
import com.example.pdftools.data.OcrModuleStatus

data class PageRangeConfig(
    val pageRange: String = "",
    val selectedPages: Set<Int> = emptySet()
)

data class PasswordConfig(
    val password: String = "",
    val securityTier: String = "standard", // "standard", "strong"
    val openPasswordEnabled: Boolean = true,
    val restrictPermissionsEnabled: Boolean = false
)

data class WatermarkConfig(
    val text: String = "CONFIDENTIAL",
    val colorHex: String = "#7F8C8D",
    val fontSize: Float = 40f,
    val rotation: Float = 45f,
    val opacity: Float = 0.3f,
    val pageRange: String = "",
    val isImage: Boolean = false,
    val imageUri: Uri? = null,
    val position: String = "center"
)

data class PageNumberConfig(
    val format: String = "simple", // "simple", "prefixed", "detailed"
    val position: String = "bottom_right", // "top_left", etc.
    val fontSize: Float = 14f,
    val colorHex: String = "#80488D",
    val rangeType: String = "all", // "all", "exclude_first", "start_from"
    val startFromPage: String = "1",
    val startingNumber: String = "1",
    val pageRange: String = "",
    val currentPageIndex: Int = 0
)

data class RotateConfig(
    val degrees: Int = 90,
    val pageRange: String = "",
    val selectedPages: Set<Int> = emptySet(),
    val applyTo: String = "current", // "current", "all"
    val currentPageIndex: Int = 0,
    val previewRotation: Int = 0
)

data class CropConfig(
    val marginPercentage: Float = 0.10f,
    val pageRange: String = "",
    val selectedPages: Set<Int> = emptySet(),
    val useAbsoluteCrop: Boolean = false,
    val leftMm: Float = 0f,
    val topMm: Float = 0f,
    val widthMm: Float = 0f,
    val heightMm: Float = 0f,
    val applyToAllPages: Boolean = true,
    val currentPageIndex: Int = 0
)

data class OrganizeConfig(
    val pageTransforms: List<PdfProcessor.PageTransform> = emptyList()
)

enum class FieldType {
    SIGNATURE, INITIAL, DATE, TEXT
}

data class PlacedField(
    val id: String,
    val type: FieldType,
    val pageIndex: Int,
    val x: Float, // Relative (0f..1f)
    val y: Float, // Relative (0f..1f)
    val width: Float, // Relative (0f..1f)
    val height: Float, // Relative (0f..1f)
    val value: String = "",
    val signatureUri: Uri? = null
)

data class SignConfig(
    val signatureUri: Uri? = null,
    val pageIndex: Int = 0,
    val x: Float = 100f,
    val y: Float = 100f,
    val width: Float = 150f,
    val height: Float = 60f,
    val signers: List<String> = listOf("Me (Self)"),
    val currentSignerIndex: Int = 0,
    val otpEnabled: Boolean = false,
    val otpRecipient: String = "",
    val digitalCertificateEnabled: Boolean = false,
    val selectedCertificate: String = "ProForma Default CA",
    val fields: List<PlacedField> = emptyList()
)

data class RedactConfig(
    val pageIndex: Int = 0,
    val x: Float = 50f,
    val y: Float = 50f,
    val width: Float = 200f,
    val height: Float = 100f,
    val textToRedact: String = "",
    val redactionMode: String = "text_search", // "text_search", "area_selection"
    val redactionStyle: String = "black", // "black", "white", "patterned"
    val sanitizeMetadata: Boolean = true
)

data class FormConfig(
    val fields: List<FormFieldInfo> = emptyList(),
    val fieldValues: Map<String, String> = emptyMap(),
    val placements: List<com.example.pdftools.data.FormFieldPlacement> = emptyList()
)

data class ScanConfig(
    val imageUris: List<Uri> = emptyList(),
    val rotations: List<Int> = emptyList(),
    val filter: String = "color"
)

data class EditConfig(
    val textAnnotations: List<TextAnnotation> = emptyList(),
    val imageAnnotations: List<ImageAnnotation> = emptyList()
)


data class HtmlConfig(
    val htmlContent: String = "",
    val inputType: String = "url", // "url", "html"
    val url: String = "",
    val loadJs: Boolean = true,
    val loadBackgroundGraphics: Boolean = true,
    val pageScale: Float = 1.0f,
    val captureArea: String = "whole_page", // "whole_page", "selected_area"
    val selectedAreaSelector: String = ""
) {
    val hasInput: Boolean
        get() = when (inputType) {
            "url" -> url.isNotBlank()
            else -> htmlContent.isNotBlank()
        }
}

data class OcrConfig(
    val ocrResultText: String = "",
    val ocrLanguage: String = "latin",
    val moduleStatuses: Map<String, OcrModuleStatus> = emptyMap()
)

data class CompareConfig(
    val fileBUri: Uri? = null,
    val comparisonMode: String = "side_by_side", // "side_by_side", "highlight_differences"
    val compareText: Boolean = true,
    val compareVisual: Boolean = true,
    val diffLines: List<DiffLine> = emptyList(),
    val visualDifferences: List<Int> = emptyList()
)

data class PdfaConfig(
    val conformanceLevel: String = "pdfa_2b",
    val embedFonts: Boolean = true,
    val removeTransparencies: Boolean = false,
    val convertSrgb: Boolean = true,
    val title: String = "",
    val author: String = "",
    val subject: String = ""
)

enum class CompressTier {
    BASIC,
    RECOMMENDED,
    EXTREME
}

data class CompressConfig(
    val tier: CompressTier = CompressTier.RECOMMENDED
)

data class JpgToPdfConfig(
    val pageSize: String = "auto",       // "auto", "a4", "letter"
    val orientation: String = "portrait", // "portrait", "landscape"
    val margin: Float = 0f,              // 0f (none), 12f (small), 24f (medium), 36f (large)
    val maxSizeMb: Int? = null           // null (unlimited), 1, 2, 5
)

data class WordToPdfConfig(
    val maintainLayout: Boolean = true,
    val imageQuality: String = "medium", // "low", "medium", "high"
    val runOcr: Boolean = false
)

data class PdfToWordConfig(
    val conversionMode: String = "standard", // "standard", "ocr"
    val keepOriginalLayout: Boolean = true
)

data class PptToPdfConfig(
    val slideRange: String = "all",          // "all" or "custom"
    val customRange: String = "",            // e.g. "1-5, 8"
    val selectedSlides: Set<Int> = emptySet(), // visual selection state (1-indexed)
    val slidesPerPage: Int = 1,              // 1, 2, or 4
    val includeNotes: Boolean = false,
    val quality: String = "medium"           // "low", "medium", "high"
)

data class ExcelToPdfConfig(
    val convertMode: String = "all_sheets", // "active_sheet", "all_sheets"
    val scalingMode: String = "fit_columns", // "no_scaling", "fit_columns", "fit_rows", "fit_all"
    val showGridlines: Boolean = true
)

data class PdfToImageConfig(
    val format: String = "jpg",        // "jpg", "png", "webp"
    val quality: Int = 85,             // 1-100 (only for jpg/webp, png is lossless)
    val dpi: Int = 150,                // 72, 150, 200, 300
    val pageSelection: String = "all", // "all", "custom"
    val customPageRange: String = ""   // e.g. "1-5, 8"
)

data class PdfToPptConfig(
    val slidesPerPage: Int = 1,
    val includeNotes: Boolean = false,
    val runOcr: Boolean = true,
    val exportFormat: String = "pptx"
)

data class PdfToMarkdownConfig(
    val runOcr: Boolean = true,
    val includePageBorders: Boolean = true,
    val exportFormat: String = "md"
)

enum class ImageCompressPreset {
    LOW,        // ~85% quality, 1.0x scale (High Quality, Light Compression)
    RECOMMENDED,// ~70% quality, 0.85x scale (Balanced, ~50% savings)
    EXTREME     // ~45% quality, 0.65x scale (Maximum Compression, ~75% savings)
}

data class ReduceImageSizeConfig(
    val preset: ImageCompressPreset = ImageCompressPreset.RECOMMENDED,
    val isCustomMode: Boolean = false,
    val quality: Int = 70, // 10..100
    val resizeScale: Float = 1.0f, // 1.0f, 0.75f, 0.50f, 0.25f
    val targetSizeKb: Int? = null, // null for quality mode, or 100, 200, 500, 1024, 2048
    val outputFormat: String = "original" // "original", "jpg", "webp", "png"
)
