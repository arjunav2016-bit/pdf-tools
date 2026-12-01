package com.example.pdftools.ui.viewmodels

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pdftools.data.PdfProcessor
import com.example.pdftools.data.PdfPreviewRepository
import com.example.pdftools.data.FavoritesRepository
import com.example.pdftools.data.RecentFilesRepository
import com.example.pdftools.data.FormFieldInfo
import com.example.pdftools.data.UserPreferencesRepository
import com.example.pdftools.data.OcrModelManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@Stable
sealed interface ToolUiState {
    data object Idle : ToolUiState
    data class Processing(
        val progress: Float? = null,
        val statusMessage: String = "Processing locally..."
    ) : ToolUiState
    data class Success(val outputUris: List<Uri>) : ToolUiState
    data class Error(val message: String) : ToolUiState
}

@HiltViewModel
class ToolViewModel @Inject constructor(
    private val pdfProcessor: PdfProcessor,
    private val pdfPreviewRepository: PdfPreviewRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val favoritesRepository: FavoritesRepository,
    private val recentFilesRepository: RecentFilesRepository,
    private val ocrModelManager: OcrModelManager
) : ViewModel() {

    // Core state
    private val _uiState = MutableStateFlow<ToolUiState>(ToolUiState.Idle)
    val uiState: StateFlow<ToolUiState> = _uiState.asStateFlow()

    private val _selectedFiles = MutableStateFlow<List<Uri>>(emptyList())
    val selectedFiles: StateFlow<List<Uri>> = _selectedFiles.asStateFlow()

    private val _outputUris = MutableStateFlow<List<Uri>>(emptyList())
    val outputUris: StateFlow<List<Uri>> = _outputUris.asStateFlow()

    private val _pageCount = MutableStateFlow<Int?>(null)
    val pageCount: StateFlow<Int?> = _pageCount.asStateFlow()

    private val _progress = MutableStateFlow<Float?>(null)
    val progress: StateFlow<Float?> = _progress.asStateFlow()

    private var processingJob: Job? = null
    private var pageCountJob: Job? = null

    // Per-tool config state
    val pageRangeConfig = MutableStateFlow(PageRangeConfig())
    val passwordConfig = MutableStateFlow(PasswordConfig())
    val watermarkConfig = MutableStateFlow(WatermarkConfig())
    val pageNumberConfig = MutableStateFlow(PageNumberConfig())
    val rotateConfig = MutableStateFlow(RotateConfig())
    val cropConfig = MutableStateFlow(CropConfig())
    val organizeConfig = MutableStateFlow(OrganizeConfig())
    val signConfig = MutableStateFlow(SignConfig())
    val redactConfig = MutableStateFlow(RedactConfig())
    val formConfig = MutableStateFlow(FormConfig())
    val scanConfig = MutableStateFlow(ScanConfig())
    val editConfig = MutableStateFlow(EditConfig())
    val htmlConfig = MutableStateFlow(HtmlConfig())
    val ocrConfig = MutableStateFlow(OcrConfig())
    val compareConfig = MutableStateFlow(CompareConfig())
    val pdfaConfig = MutableStateFlow(PdfaConfig())
    val pdfToImageConfig = MutableStateFlow(PdfToImageConfig())
    val pdfToPptConfig = MutableStateFlow(PdfToPptConfig())
    val compressConfig = MutableStateFlow(CompressConfig())
    val jpgToPdfConfig = MutableStateFlow(JpgToPdfConfig())
    val wordToPdfConfig = MutableStateFlow(WordToPdfConfig())
    val pdfToWordConfig = MutableStateFlow(PdfToWordConfig())
    val excelToPdfConfig = MutableStateFlow(ExcelToPdfConfig())
    val pptToPdfConfig = MutableStateFlow(PptToPdfConfig())
    val pdfToMarkdownConfig = MutableStateFlow(PdfToMarkdownConfig())
    val reduceImageSizeConfig = MutableStateFlow(ReduceImageSizeConfig())

    var currentToolId: String? = null
        private set

    val favorites: StateFlow<List<String>> = favoritesRepository.favorites

    fun setActiveTool(toolId: String) {
        currentToolId = toolId
    }

    init {
        viewModelScope.launch {
            userPreferencesRepository.preferences.collect { prefs ->
                ocrConfig.value = ocrConfig.value.copy(
                    ocrLanguage = prefs.ocrLanguage
                )
            }
        }
        viewModelScope.launch {
            ocrModelManager.statuses.collect { statuses ->
                ocrConfig.value = ocrConfig.value.copy(
                    moduleStatuses = statuses
                )
            }
        }
    }

    fun downloadOcrLanguage(languageCode: String) {
        ocrModelManager.downloadLanguage(languageCode)
    }

    fun updateOcrLanguage(languageCode: String) {
        viewModelScope.launch {
            userPreferencesRepository.updateOcrLanguage(languageCode)
        }
    }

    fun checkOcrStatuses() {
        ocrModelManager.checkAllStatuses()
    }

    // PPT preview state
    private val _pptPreviewPdfUri = MutableStateFlow<Uri?>(null)
    val pptPreviewPdfUri: StateFlow<Uri?> = _pptPreviewPdfUri.asStateFlow()

    private val _pptPreviewProgress = MutableStateFlow<Float?>(null)
    val pptPreviewProgress: StateFlow<Float?> = _pptPreviewProgress.asStateFlow()

    private var pptPreviewJob: Job? = null

    // Actions
    fun addFiles(uris: List<Uri>) {
        val previousFiles = _selectedFiles.value
        val updatedFiles = previousFiles + uris
        _selectedFiles.value = updatedFiles
        invalidatePageCountIfPrimaryChanged(previousFiles, updatedFiles)
    }

    fun removeFile(index: Int) {
        val previousFiles = _selectedFiles.value
        val updatedFiles = previousFiles.toMutableList()
        if (index in updatedFiles.indices) {
            updatedFiles.removeAt(index)
            _selectedFiles.value = updatedFiles
            invalidatePageCountIfPrimaryChanged(previousFiles, updatedFiles)
        }
    }

    fun removeScanFile(index: Int) {
        val previousFiles = _selectedFiles.value
        val updatedFiles = previousFiles.toMutableList()
        if (index !in updatedFiles.indices) {
            return
        }

        updatedFiles.removeAt(index)
        _selectedFiles.value = updatedFiles

        val updatedRotations = scanConfig.value.rotations.toMutableList()
        if (index in updatedRotations.indices) {
            updatedRotations.removeAt(index)
        }
        while (updatedRotations.size > updatedFiles.size) {
            updatedRotations.removeAt(updatedRotations.lastIndex)
        }
        scanConfig.value = scanConfig.value.copy(rotations = updatedRotations)

        invalidatePageCountIfPrimaryChanged(previousFiles, updatedFiles)
    }

    /**
     * Soft reset: clears only the current run's inputs/outputs/progress.
     * Preserves all per-tool config state so users don't lose settings
     * when closing a surgical screen or dismissing a success card.
     */
    fun resetCurrentRun() {
        val job = processingJob
        processingJob = null
        job?.cancel()
        cancelPptPreview()
        _uiState.value = ToolUiState.Idle
        _selectedFiles.value = emptyList()
        _outputUris.value = emptyList()
        _pageCount.value = null
        _progress.value = null
        ocrConfig.value = ocrConfig.value.copy(ocrResultText = "")
        compareConfig.value = compareConfig.value.copy(
            fileBUri = null,
            diffLines = emptyList(),
            visualDifferences = emptyList()
        )
    }

    /**
     * Hard reset: clears everything including all 24 per-tool configs.
     * Used only when the user switches to a different tool.
     */
    fun reset() {
        resetCurrentRun()
        
        // Reset configs to defaults
        pageRangeConfig.value = PageRangeConfig()
        passwordConfig.value = PasswordConfig()
        watermarkConfig.value = WatermarkConfig()
        pageNumberConfig.value = PageNumberConfig()
        rotateConfig.value = RotateConfig()
        cropConfig.value = CropConfig()
        organizeConfig.value = OrganizeConfig()
        signConfig.value = SignConfig()
        redactConfig.value = RedactConfig()
        formConfig.value = FormConfig()
        scanConfig.value = ScanConfig()
        editConfig.value = EditConfig()
        htmlConfig.value = HtmlConfig()
        ocrConfig.value = OcrConfig()
        compareConfig.value = CompareConfig()
        pdfaConfig.value = PdfaConfig()
        pdfToImageConfig.value = PdfToImageConfig()
        pdfToPptConfig.value = PdfToPptConfig()
        compressConfig.value = CompressConfig()
        jpgToPdfConfig.value = JpgToPdfConfig()
        wordToPdfConfig.value = WordToPdfConfig()
        pdfToWordConfig.value = PdfToWordConfig()
        excelToPdfConfig.value = ExcelToPdfConfig()
        pptToPdfConfig.value = PptToPdfConfig()
        pdfToMarkdownConfig.value = PdfToMarkdownConfig()
        reduceImageSizeConfig.value = ReduceImageSizeConfig()
    }

    fun isFavorite(toolId: String): Boolean {
        return favoritesRepository.isFavorite(toolId)
    }

    fun toggleFavorite(toolId: String) {
        favoritesRepository.toggleFavorite(toolId)
    }

    suspend fun getFormFields(context: Context, uri: Uri): List<FormFieldInfo> {
        return pdfProcessor.getFormFields(context, uri)
    }

    fun loadPageCount(context: Context, uri: Uri) {
        pageCountJob?.cancel()
        _pageCount.value = null
        pageCountJob = viewModelScope.launch {
            val pageCount = runCatching {
                pdfPreviewRepository.getPageCount(context, uri)
            }.getOrNull()
            ensureActive()
            if (selectedFiles.value.firstOrNull() == uri) {
                _pageCount.value = pageCount
            }
        }
    }

    suspend fun renderPage(context: Context, uri: Uri, pageIndex: Int, width: Int): Bitmap {
        return pdfPreviewRepository.renderPage(context, uri, pageIndex, width)
    }

    suspend fun getPageSize(context: Context, uri: Uri, pageIndex: Int): Pair<Float, Float> {
        return pdfPreviewRepository.getPageSize(context, uri, pageIndex)
    }

    fun updateSelectedFiles(uris: List<Uri>) {
        val previousFiles = _selectedFiles.value
        _selectedFiles.value = uris
        invalidatePageCountIfPrimaryChanged(previousFiles, uris)
    }

    fun clearProcessingError() {
        if (_uiState.value is ToolUiState.Error) _uiState.value = ToolUiState.Idle
    }

    suspend fun getPageCountSuspend(context: Context, uri: Uri): Int {
        return pdfPreviewRepository.getPageCount(context, uri)
    }

    // PPT helper methods
    suspend fun getSlidePreviewTexts(context: Context, uri: Uri): List<String> {
        return pdfProcessor.getSlidePreviewTexts(context, uri)
    }

    fun preparePptPreview(context: Context, uri: Uri, slides: IntRange) {
        cancelPptPreview()
        _pptPreviewProgress.value = 0f
        pptPreviewJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext[Job]
            try {
                val previewUri = pdfProcessor.convertPptToPdf(
                    context = context,
                    uri = uri,
                    slideRange = "custom",
                    selectedSlides = slides.toSet(),
                    quality = "low",
                    onProgress = { progress ->
                        viewModelScope.launch {
                            if (pptPreviewJob === owner && owner?.isActive == true) {
                                _pptPreviewProgress.value = progress
                            }
                        }
                    }
                )
                ensureActive()
                _pptPreviewPdfUri.value = previewUri
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (pptPreviewJob === owner) _pptPreviewPdfUri.value = null
            } finally {
                if (pptPreviewJob === owner) _pptPreviewProgress.value = null
            }
        }.also { job ->
            pptPreviewJob = job
            job.start()
        }
    }

    fun cancelPptPreview() {
        val job = pptPreviewJob
        pptPreviewJob = null
        job?.cancel()
        _pptPreviewProgress.value = null
        _pptPreviewPdfUri.value = null
    }

    fun cancelProcessing() {
        val job = processingJob
        processingJob = null
        job?.cancel()
        cancelPptPreview()
        _progress.value = null
        _uiState.value = ToolUiState.Idle
    }

    fun process(toolId: String, context: Context) {
        if (processingJob?.isActive == true) return
        val files = selectedFiles.value
        if (files.isEmpty() && toolId != "html_to_pdf") {
            _uiState.value = ToolUiState.Error("No files selected")
            return
        }

        _progress.value = null
        _uiState.value = ToolUiState.Processing(statusMessage = "Preparing files...")
        cancelPptPreview()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext[Job]
            try {
                when (toolId) {
                    "merge_pdf" -> {
                        val result = pdfProcessor.mergePdfs(
                            context = context,
                            uris = files,
                            onProgress = progressReporter("Merging PDFs")
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "compress_pdf" -> {
                        val tier = compressConfig.value.tier
                        val defaultQuality = userPreferencesRepository.preferences.first().compressionQuality
                        val quality = when (tier) {
                            CompressTier.BASIC -> defaultQuality + 20
                            CompressTier.RECOMMENDED -> defaultQuality
                            CompressTier.EXTREME -> defaultQuality - 20
                        }.coerceIn(30, 100)
                        val result = pdfProcessor.compressPdf(
                            context = context,
                            uri = files.first(),
                            quality = quality,
                            onProgress = progressReporter("Compressing pages")
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "jpg_to_pdf" -> {
                        val config = jpgToPdfConfig.value
                        val result = pdfProcessor.convertImagesToPdf(
                            context = context,
                            uris = files,
                            pageSize = config.pageSize,
                            orientation = config.orientation,
                            margin = config.margin,
                            maxSizeMb = config.maxSizeMb,
                            onProgress = progressReporter("Converting images")
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "pdf_to_jpg" -> {
                        val c = pdfToImageConfig.value
                        val results = pdfProcessor.convertPdfToImages(
                            context = context,
                            uri = files.first(),
                            dpi = c.dpi,
                            format = c.format,
                            quality = c.quality,
                            pageSelection = c.pageSelection,
                            customPageRange = c.customPageRange,
                            onProgress = progressReporter("Rendering pages")
                        )
                        onProcessingSuccessMultiple(toolId, context, results)
                    }
                    "split_pdf" -> {
                        val results = pdfProcessor.splitPdf(context, files.first(), pageRangeConfig.value.pageRange)
                        onProcessingSuccessMultiple(toolId, context, results)
                    }
                    "remove_pages" -> {
                        val result = pdfProcessor.removePages(context, files.first(), pageRangeConfig.value.pageRange)
                        onProcessingSuccess(toolId, context, result)
                    }
                    "protect_pdf" -> {
                        val c = passwordConfig.value
                        val result = pdfProcessor.protectPdf(
                            context = context,
                            uri = files.first(),
                            password = c.password,
                            securityTier = c.securityTier,
                            openPasswordEnabled = c.openPasswordEnabled,
                            restrictPermissionsEnabled = c.restrictPermissionsEnabled
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "unlock_pdf" -> {
                        val result = pdfProcessor.unlockPdf(context, files.first(), passwordConfig.value.password)
                        onProcessingSuccess(toolId, context, result)
                    }
                    "extract_pages" -> {
                        val result = pdfProcessor.extractPages(context, files.first(), pageRangeConfig.value.pageRange)
                        onProcessingSuccess(toolId, context, result)
                    }
                    "rotate_pdf" -> {
                        val c = rotateConfig.value
                        val degrees = c.previewRotation
                        val pageRange = if (c.applyTo == "current") "${c.currentPageIndex + 1}" else ""
                        val result = pdfProcessor.rotatePdf(context, files.first(), degrees, pageRange)
                        onProcessingSuccess(toolId, context, result)
                    }
                    "add_watermark" -> {
                        val c = watermarkConfig.value
                        val result = pdfProcessor.addWatermark(
                            context, files.first(), c.text, c.colorHex,
                            c.fontSize, c.rotation, c.opacity, c.pageRange,
                            c.isImage, c.imageUri, c.position
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "add_page_numbers" -> {
                        val c = pageNumberConfig.value
                        val result = pdfProcessor.addPageNumbers(
                            context, files.first(), c.format, c.position,
                            c.fontSize, c.pageRange, c.colorHex, c.rangeType,
                            c.startFromPage.toIntOrNull() ?: 1,
                            c.startingNumber.toIntOrNull() ?: 1
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "crop_pdf" -> {
                        val c = cropConfig.value
                        val result = pdfProcessor.cropPdf(
                            context = context,
                            uri = files.first(),
                            marginPercentage = c.marginPercentage,
                            pageRange = c.pageRange,
                            useAbsoluteCrop = c.useAbsoluteCrop,
                            leftMm = c.leftMm,
                            topMm = c.topMm,
                            widthMm = c.widthMm,
                            heightMm = c.heightMm,
                            applyToAllPages = c.applyToAllPages,
                            currentPageIndex = c.currentPageIndex
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "organize_pdf" -> {
                        val c = organizeConfig.value
                        val result = pdfProcessor.organizePdf(context, files.first(), c.pageTransforms)
                        onProcessingSuccess(toolId, context, result)
                    }
                    "repair_pdf" -> {
                        val result = pdfProcessor.repairPdf(context, files.first())
                        onProcessingSuccess(toolId, context, result)
                    }
                    "pdf_to_pdfa" -> {
                        val c = pdfaConfig.value
                        val result = pdfProcessor.convertToPdfA(
                            context = context,
                            uri = files.first(),
                            conformanceLevel = c.conformanceLevel,
                            embedFonts = c.embedFonts,
                            removeTransparencies = c.removeTransparencies,
                            convertSrgb = c.convertSrgb,
                            title = c.title,
                            author = c.author,
                            subject = c.subject
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "sign_pdf" -> {
                        val c = signConfig.value
                        if (c.fields.isNotEmpty()) {
                            val textAnnotations = c.fields.filter { it.type == FieldType.DATE || it.type == FieldType.TEXT }.map { field ->
                                com.example.pdftools.data.TextAnnotation(
                                    text = field.value,
                                    x = field.x,
                                    y = field.y,
                                    colorHex = "#000000",
                                    fontSize = 16f,
                                    pageIndex = field.pageIndex
                                )
                            }
                            val imageAnnotations = c.fields.filter { (it.type == FieldType.SIGNATURE || it.type == FieldType.INITIAL) && it.signatureUri != null }.map { field ->
                                com.example.pdftools.data.ImageAnnotation(
                                    imageUri = field.signatureUri.toString(),
                                    x = field.x,
                                    y = field.y,
                                    width = field.width,
                                    height = field.height,
                                    pageIndex = field.pageIndex
                                )
                            }
                            val result = pdfProcessor.editPdf(context, files.first(), textAnnotations, imageAnnotations)
                            onProcessingSuccess(toolId, context, result)
                        } else {
                            val sigUri = c.signatureUri ?: throw IllegalArgumentException("No signature selected")
                            val result = pdfProcessor.signPdf(
                                context, files.first(), sigUri,
                                c.pageIndex, c.x, c.y, c.width, c.height
                            )
                            onProcessingSuccess(toolId, context, result)
                        }
                    }
                    "redact_pdf" -> {
                        val c = redactConfig.value
                        val findText = c.redactionMode == "text_search"
                        val textToRedact = if (findText) {
                            c.textToRedact.trim().also { require(it.isNotEmpty()) { "Enter the text to redact." } }
                        } else null
                        val result = pdfProcessor.redactPdf(
                            context = context,
                            uri = files.first(),
                            pageIndex = c.pageIndex,
                            x = c.x,
                            y = c.y,
                            width = if (findText) 0f else c.width,
                            height = if (findText) 0f else c.height,
                            textToRedact = textToRedact,
                            redactionStyle = c.redactionStyle,
                            sanitizeMetadata = c.sanitizeMetadata
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "pdf_forms", "fill_pdf_fields" -> {
                        val c = formConfig.value
                        val result = if (c.placements.isEmpty()) {
                            pdfProcessor.fillPdfFields(context, files.first(), c.fieldValues)
                        } else {
                            pdfProcessor.buildPdfForm(context, files.first(), c.placements)
                        }
                        onProcessingSuccess(toolId, context, result)
                    }
                    "scan_to_pdf" -> {
                        val c = scanConfig.value
                        val result = pdfProcessor.scanToPdf(context, files, c.rotations, c.filter)
                        onProcessingSuccess(toolId, context, result)
                    }
                    "ocr_pdf" -> {
                        val text = pdfProcessor.ocrPdf(context, files.first())
                        ensureActive()
                        ocrConfig.value = ocrConfig.value.copy(ocrResultText = text)
                        _outputUris.value = emptyList()
                        _uiState.value = ToolUiState.Success(emptyList())
                    }
                    "compare_pdf" -> {
                        val c = compareConfig.value
                        val fileB = c.fileBUri ?: throw IllegalArgumentException("No comparison file selected")
                        require(c.compareText || c.compareVisual) { "Select a comparison method." }
                        val diffs = if (c.compareText) {
                            pdfProcessor.comparePdf(context, files.first(), fileB, allowEmptyText = c.compareVisual)
                        } else emptyList()
                        val pages = if (c.compareVisual) {
                            pdfProcessor.findVisualDifferences(context, files.first(), fileB)
                        } else emptyList()
                        ensureActive()
                        compareConfig.value = c.copy(diffLines = diffs, visualDifferences = pages)
                        _outputUris.value = emptyList()
                        _uiState.value = ToolUiState.Success(emptyList())
                    }
                    "edit_pdf" -> {
                        val c = editConfig.value
                        val result = pdfProcessor.editPdf(context, files.first(), c.textAnnotations, c.imageAnnotations)
                        onProcessingSuccess(toolId, context, result)
                    }
                    "html_to_pdf" -> {
                        val c = htmlConfig.value
                        require(c.hasInput) { "Enter a web page URL or select an HTML file." }
                        val result = pdfProcessor.convertHtmlToPdf(
                            context = context,
                            htmlContent = c.htmlContent,
                            inputType = c.inputType,
                            url = c.url.trim(),
                            loadJs = c.loadJs,
                            loadBackgroundGraphics = c.loadBackgroundGraphics,
                            pageScale = c.pageScale,
                            captureArea = c.captureArea,
                            selectedAreaSelector = c.selectedAreaSelector
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "word_to_pdf" -> {
                        val config = wordToPdfConfig.value
                        val result = pdfProcessor.convertWordToPdf(
                            context, files.first(), config.maintainLayout, config.imageQuality
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "ppt_to_pdf" -> {
                        val c = pptToPdfConfig.value
                        val result = pdfProcessor.convertPptToPdf(
                            context = context,
                            uri = files.first(),
                            slideRange = c.slideRange,
                            customRange = c.customRange,
                            selectedSlides = c.selectedSlides,
                            slidesPerPage = c.slidesPerPage,
                            includeNotes = c.includeNotes,
                            quality = c.quality,
                            onProgress = progressReporter("Converting slides")
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "excel_to_pdf" -> {
                        val config = excelToPdfConfig.value
                        val result = pdfProcessor.convertExcelToPdf(
                            context, files.first(), config.convertMode, config.scalingMode, config.showGridlines
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "pdf_to_word" -> {
                        val config = pdfToWordConfig.value
                        val result = pdfProcessor.convertPdfToWord(
                            context, files.first(), config.conversionMode == "ocr", config.keepOriginalLayout
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "pdf_to_ppt" -> {
                        val c = pdfToPptConfig.value
                        val result = pdfProcessor.convertPdfToPpt(
                            context = context,
                            uri = files.first(),
                            slidesPerPage = c.slidesPerPage,
                            includeNotes = c.includeNotes,
                            runOcr = c.runOcr,
                            exportFormat = c.exportFormat
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "pdf_to_excel" -> {
                        val result = pdfProcessor.convertPdfToExcel(context, files.first())
                        onProcessingSuccess(toolId, context, result)
                    }
                    "pdf_to_markdown" -> {
                        val c = pdfToMarkdownConfig.value
                        val preferences = userPreferencesRepository.preferences.first()
                        val result = pdfProcessor.convertPdfToMarkdown(
                            context = context,
                            uri = files.first(),
                            runOcr = c.runOcr,
                            ocrLanguage = preferences.ocrLanguage,
                            includePageBorders = c.includePageBorders
                        )
                        onProcessingSuccess(toolId, context, result)
                    }
                    "reduce_image_size" -> {
                        val c = reduceImageSizeConfig.value
                        val effectiveQuality = if (!c.isCustomMode) {
                            when (c.preset) {
                                ImageCompressPreset.LOW -> 85
                                ImageCompressPreset.RECOMMENDED -> 70
                                ImageCompressPreset.EXTREME -> 45
                            }
                        } else {
                            c.quality
                        }
                        val effectiveScale = if (!c.isCustomMode) {
                            when (c.preset) {
                                ImageCompressPreset.LOW -> 1.0f
                                ImageCompressPreset.RECOMMENDED -> 0.85f
                                ImageCompressPreset.EXTREME -> 0.65f
                            }
                        } else {
                            c.resizeScale
                        }
                        val effectiveTargetKb = if (!c.isCustomMode) null else c.targetSizeKb
                        val results = pdfProcessor.reduceImageSize(
                            context = context,
                            uris = files,
                            quality = effectiveQuality,
                            targetSizeKb = effectiveTargetKb,
                            resizeScale = effectiveScale,
                            outputFormat = c.outputFormat,
                            onProgress = progressReporter("Compressing images")
                        )
                        if (results.size == 1) {
                            onProcessingSuccess(toolId, context, results.first())
                        } else {
                            onProcessingSuccessMultiple(toolId, context, results)
                        }
                    }
                    else -> {
                        _uiState.value = ToolUiState.Error("Unknown tool: $toolId")
                    }
                }
            } catch (e: CancellationException) {
                if (processingJob === owner) {
                    _progress.value = null
                    _uiState.value = ToolUiState.Idle
                }
                throw e
            } catch (e: OutOfMemoryError) {
                if (processingJob === owner) {
                    _uiState.value = ToolUiState.Error("This file is too large to process safely. Try a smaller file or fewer pages.")
                }
            } catch (e: Exception) {
                if (processingJob === owner) {
                    _uiState.value = ToolUiState.Error(e.message ?: "An error occurred during processing")
                }
            } finally {
                if (processingJob === owner) processingJob = null
            }
        }
        processingJob = job
        job.start()
    }

    private suspend fun onProcessingSuccess(toolId: String, context: Context, uri: Uri) {
        currentCoroutineContext().ensureActive()
        val fileName = getFileName(context, uri)
        recentFilesRepository.addRecent(fileName, toolId, uri.toString())
        _outputUris.value = listOf(uri)
        _progress.value = 1f
        _uiState.value = ToolUiState.Success(listOf(uri))
    }

    private suspend fun onProcessingSuccessMultiple(toolId: String, context: Context, uris: List<Uri>) {
        currentCoroutineContext().ensureActive()
        if (uris.isNotEmpty()) {
            val fileName = getFileName(context, uris.first())
            recentFilesRepository.addRecent(fileName, toolId, uris.first().toString())
        }
        _outputUris.value = uris
        _progress.value = 1f
        _uiState.value = ToolUiState.Success(uris)
    }

    private fun progressReporter(statusPrefix: String): (Float) -> Unit {
        val owner = processingJob
        return { value ->
            viewModelScope.launch {
                if (processingJob === owner && owner?.isActive == true) {
                    reportProgress(statusPrefix, value)
                }
            }
        }
    }

    private fun reportProgress(statusPrefix: String, value: Float) {
        val normalized = value.coerceIn(0f, 1f)
        _progress.value = normalized
        _uiState.value = ToolUiState.Processing(
            progress = normalized,
            statusMessage = "$statusPrefix ${(normalized * 100).toInt()}%"
        )
    }

    private fun invalidatePageCountIfPrimaryChanged(previousFiles: List<Uri>, currentFiles: List<Uri>) {
        if (previousFiles.firstOrNull() != currentFiles.firstOrNull()) {
            pageCountJob?.cancel()
            pageCountJob = null
            _pageCount.value = null
        }
    }

    private fun getFileName(context: Context, uri: Uri): String {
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
        return result ?: "processed.pdf"
    }
}
