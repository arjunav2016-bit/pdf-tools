package com.example.pdftools.ui.viewmodels

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.pdftools.MainDispatcherRule
import com.example.pdftools.data.DiffLine
import com.example.pdftools.data.DiffType
import com.example.pdftools.data.FavoritesRepository
import com.example.pdftools.data.PdfPreviewRepository
import com.example.pdftools.data.PdfProcessor
import com.example.pdftools.data.RecentFilesRepository
import com.example.pdftools.data.UserPreferencesRepository
import com.example.pdftools.data.UserPreferences
import com.example.pdftools.data.OcrModelManager
import com.example.pdftools.data.OcrModuleStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ToolViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private lateinit var context: Context
    private lateinit var pdfProcessor: PdfProcessor
    private lateinit var previewRepository: PdfPreviewRepository
    private lateinit var preferencesRepository: UserPreferencesRepository
    private lateinit var favoritesRepository: FavoritesRepository
    private lateinit var recentFilesRepository: RecentFilesRepository
    private lateinit var ocrModelManager: OcrModelManager
    private lateinit var viewModel: ToolViewModel

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        pdfProcessor = mock()
        previewRepository = mock()
        preferencesRepository = mock()
        favoritesRepository = mock()
        recentFilesRepository = mock()
        ocrModelManager = mock()

        // Stub the flows required by ToolViewModel init block
        whenever(preferencesRepository.preferences).thenReturn(flowOf(UserPreferences()))
        whenever(ocrModelManager.statuses).thenReturn(MutableStateFlow(emptyMap()))

        viewModel = ToolViewModel(
            pdfProcessor,
            previewRepository,
            preferencesRepository,
            favoritesRepository,
            recentFilesRepository,
            ocrModelManager
        )
    }

    @Test
    fun addRemoveAndResetFilesUpdateState() {
        val first = Uri.parse("file:///tmp/first.pdf")
        val second = Uri.parse("file:///tmp/second.pdf")

        viewModel.addFiles(listOf(first, second))
        assertEquals(listOf(first, second), viewModel.selectedFiles.value)

        viewModel.removeFile(0)
        assertEquals(listOf(second), viewModel.selectedFiles.value)

        viewModel.watermarkConfig.value = WatermarkConfig(text = "Draft")
        viewModel.reset()

        assertEquals(emptyList<Uri>(), viewModel.selectedFiles.value)
        assertEquals(ToolUiState.Idle, viewModel.uiState.value)
        assertEquals(WatermarkConfig(), viewModel.watermarkConfig.value)
    }

    @Test
    fun processDispatchesAndReportsSuccess() = runTest {
        val input = Uri.parse("file:///tmp/input.pdf")
        val output = Uri.parse("file:///tmp/output.pdf")
        viewModel.addFiles(listOf(input))
        whenever(pdfProcessor.repairPdf(context, input)).thenReturn(output)

        viewModel.process("repair_pdf", context)
        assertTrue(viewModel.uiState.value is ToolUiState.Processing)

        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(ToolUiState.Success(listOf(output)), viewModel.uiState.value)
        assertEquals(listOf(output), viewModel.outputUris.value)
        verify(pdfProcessor).repairPdf(context, input)
        verify(recentFilesRepository).addRecent("output.pdf", "repair_pdf", output.toString())
    }

    @Test
    fun processWithoutFilesReportsError() {
        viewModel.process("repair_pdf", context)

        assertEquals(ToolUiState.Error("No files selected"), viewModel.uiState.value)
    }

    @Test
    fun cancelProcessingReturnsToIdleBeforeWorkRuns() {
        viewModel.addFiles(listOf(Uri.parse("file:///tmp/input.pdf")))

        viewModel.process("repair_pdf", context)
        assertTrue(viewModel.uiState.value is ToolUiState.Processing)

        viewModel.cancelProcessing()
        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(ToolUiState.Idle, viewModel.uiState.value)
    }

    @Test
    fun favoritesDelegateToRepository() {
        whenever(favoritesRepository.isFavorite("repair_pdf")).thenReturn(true)

        assertTrue(viewModel.isFavorite("repair_pdf"))
        viewModel.toggleFavorite("repair_pdf")

        verify(favoritesRepository).toggleFavorite("repair_pdf")
    }

    @Test
    fun favoritesStateFlowExposesRepositoryFavorites() {
        val mockFavoritesList = listOf("merge_pdf", "split_pdf")
        val favoritesFlow = MutableStateFlow(mockFavoritesList)
        whenever(favoritesRepository.favorites).thenReturn(favoritesFlow)

        val testViewModel = ToolViewModel(
            pdfProcessor,
            previewRepository,
            preferencesRepository,
            favoritesRepository,
            recentFilesRepository,
            ocrModelManager
        )

        assertEquals(mockFavoritesList, testViewModel.favorites.value)
    }

    @Test
    fun compressConfigResetsToDefault() {
        viewModel.compressConfig.value = CompressConfig(tier = CompressTier.EXTREME)
        viewModel.reset()
        assertEquals(CompressConfig(), viewModel.compressConfig.value)
    }

    @Test
    fun processCompressPdfMapsQualityCorrectly() = runTest {
        val input = Uri.parse("file:///tmp/input.pdf")
        val output = Uri.parse("file:///tmp/output.pdf")

        whenever(preferencesRepository.preferences).thenReturn(flowOf(UserPreferences(compressionQuality = 40)))

        whenever(pdfProcessor.compressPdf(
            context = org.mockito.kotlin.eq(context),
            uri = org.mockito.kotlin.eq(input),
            quality = org.mockito.kotlin.any(),
            onProgress = org.mockito.kotlin.anyOrNull()
        )).thenReturn(output)

        val expectedQuality = mapOf(
            CompressTier.BASIC to 60,
            CompressTier.RECOMMENDED to 40,
            CompressTier.EXTREME to 30
        )
        for ((tier, quality) in expectedQuality) {
            viewModel.resetCurrentRun()
            viewModel.addFiles(listOf(input))
            viewModel.compressConfig.value = CompressConfig(tier = tier)
            viewModel.process("compress_pdf", context)

            mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

            assertEquals(ToolUiState.Success(listOf(output)), viewModel.uiState.value)
            verify(pdfProcessor).compressPdf(
                context = org.mockito.kotlin.eq(context),
                uri = org.mockito.kotlin.eq(input),
                quality = org.mockito.kotlin.eq(quality),
                onProgress = org.mockito.kotlin.anyOrNull()
            )
        }
    }

    @Test
    fun updateSelectedFilesModifiesList() {
        val first = Uri.parse("file:///tmp/first.pdf")
        val second = Uri.parse("file:///tmp/second.pdf")
        viewModel.addFiles(listOf(first, second))

        viewModel.updateSelectedFiles(listOf(second, first))

        assertEquals(listOf(second, first), viewModel.selectedFiles.value)
    }

    @Test
    fun updateSelectedFilesClearsStalePageCount() = runTest {
        val first = Uri.parse("file:///tmp/first.pdf")
        val second = Uri.parse("file:///tmp/second.pdf")
        whenever(previewRepository.getPageCount(context, first)).thenReturn(12)

        viewModel.updateSelectedFiles(listOf(first))
        viewModel.loadPageCount(context, first)
        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()
        assertEquals(12, viewModel.pageCount.value)

        viewModel.updateSelectedFiles(listOf(second))

        assertNull(viewModel.pageCount.value)
    }

    @Test
    fun loadPageCountIgnoresStaleRequestsAfterPrimaryFileChanges() = runTest {
        val first = Uri.parse("file:///tmp/first.pdf")
        val second = Uri.parse("file:///tmp/second.pdf")
        whenever(previewRepository.getPageCount(context, first)).thenReturn(12)
        whenever(previewRepository.getPageCount(context, second)).thenReturn(4)

        viewModel.updateSelectedFiles(listOf(first))
        viewModel.loadPageCount(context, first)

        viewModel.updateSelectedFiles(listOf(second))
        viewModel.loadPageCount(context, second)
        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(4, viewModel.pageCount.value)
    }

    @Test
    fun getPageCountSuspendReturnsResolvedCount() = runTest {
        val input = Uri.parse("file:///tmp/input.pdf")
        whenever(previewRepository.getPageCount(context, input)).thenReturn(12)

        val count = viewModel.getPageCountSuspend(context, input)

        assertEquals(12, count)
        verify(previewRepository).getPageCount(context, input)
    }

    @Test
    fun pdfToImageConfigResetsToDefault() {
        viewModel.pdfToImageConfig.value = PdfToImageConfig(
            format = "png",
            quality = 90,
            dpi = 300,
            pageSelection = "custom",
            customPageRange = "1-2"
        )
        viewModel.reset()
        assertEquals(PdfToImageConfig(), viewModel.pdfToImageConfig.value)
    }

    @Test
    fun processPdfToJpgMapsParametersCorrectly() = runTest {
        val input = Uri.parse("file:///tmp/input.pdf")
        val outputs = listOf(Uri.parse("file:///tmp/output_1.jpg"), Uri.parse("file:///tmp/output_2.jpg"))
        viewModel.addFiles(listOf(input))

        whenever(pdfProcessor.convertPdfToImages(
            context = org.mockito.kotlin.eq(context),
            uri = org.mockito.kotlin.eq(input),
            dpi = org.mockito.kotlin.eq(300),
            format = org.mockito.kotlin.eq("png"),
            quality = org.mockito.kotlin.eq(95),
            pageSelection = org.mockito.kotlin.eq("custom"),
            customPageRange = org.mockito.kotlin.eq("1-3"),
            onProgress = org.mockito.kotlin.anyOrNull()
        )).thenReturn(outputs)

        viewModel.pdfToImageConfig.value = PdfToImageConfig(
            format = "png",
            quality = 95,
            dpi = 300,
            pageSelection = "custom",
            customPageRange = "1-3"
        )
        viewModel.process("pdf_to_jpg", context)

        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(ToolUiState.Success(outputs), viewModel.uiState.value)
        verify(pdfProcessor).convertPdfToImages(
            context = org.mockito.kotlin.eq(context),
            uri = org.mockito.kotlin.eq(input),
            dpi = org.mockito.kotlin.eq(300),
            format = org.mockito.kotlin.eq("png"),
            quality = org.mockito.kotlin.eq(95),
            pageSelection = org.mockito.kotlin.eq("custom"),
            customPageRange = org.mockito.kotlin.eq("1-3"),
            onProgress = org.mockito.kotlin.anyOrNull()
        )
    }

    @Test
    fun pdfToPptConfigResetsToDefault() {
        viewModel.pdfToPptConfig.value = PdfToPptConfig(
            slidesPerPage = 4,
            includeNotes = true,
            runOcr = false,
            exportFormat = "otp"
        )
        viewModel.reset()
        assertEquals(PdfToPptConfig(), viewModel.pdfToPptConfig.value)
    }

    @Test
    fun processPdfToPptMapsParametersCorrectly() = runTest {
        val input = Uri.parse("file:///tmp/input.pdf")
        val output = Uri.parse("file:///tmp/output.pptx")
        viewModel.addFiles(listOf(input))

        whenever(pdfProcessor.convertPdfToPpt(
            context = org.mockito.kotlin.eq(context),
            uri = org.mockito.kotlin.eq(input),
            slidesPerPage = org.mockito.kotlin.eq(4),
            includeNotes = org.mockito.kotlin.eq(true),
            runOcr = org.mockito.kotlin.eq(false),
            exportFormat = org.mockito.kotlin.eq("otp")
        )).thenReturn(output)

        viewModel.pdfToPptConfig.value = PdfToPptConfig(
            slidesPerPage = 4,
            includeNotes = true,
            runOcr = false,
            exportFormat = "otp"
        )
        viewModel.process("pdf_to_ppt", context)

        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(ToolUiState.Success(listOf(output)), viewModel.uiState.value)
        verify(pdfProcessor).convertPdfToPpt(
            context = org.mockito.kotlin.eq(context),
            uri = org.mockito.kotlin.eq(input),
            slidesPerPage = org.mockito.kotlin.eq(4),
            includeNotes = org.mockito.kotlin.eq(true),
            runOcr = org.mockito.kotlin.eq(false),
            exportFormat = org.mockito.kotlin.eq("otp")
        )
    }

    @Test
    fun testDownloadOcrLanguageDelegates() {
        viewModel.downloadOcrLanguage("chinese")
        verify(ocrModelManager).downloadLanguage("chinese")
    }

    @Test
    fun testCheckOcrStatusesDelegates() {
        viewModel.checkOcrStatuses()
        verify(ocrModelManager).checkAllStatuses()
    }

    @Test
    fun testUpdateOcrLanguageDelegates() = runTest {
        viewModel.updateOcrLanguage("devanagari")
        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()
        verify(preferencesRepository).updateOcrLanguage("devanagari")
    }

    @Test
    fun cancelAndRetryIgnoresLateFailureAndDuplicateTaps() = runTest {
        val input = listOf(Uri.parse("file:///tmp/one.pdf"), Uri.parse("file:///tmp/two.pdf"))
        val output = Uri.parse("file:///tmp/merged.pdf")
        val finishCancelledRun = CompletableDeferred<Unit>()
        val finishRetry = CompletableDeferred<Unit>()
        var runs = 0
        whenever(pdfProcessor.mergePdfs(eq(context), eq(input), anyOrNull())).doSuspendableAnswer {
            val onProgress = it.getArgument<((Float) -> Unit)?>(2)
            if (++runs == 1) {
                withContext(NonCancellable) {
                    finishCancelledRun.await()
                    onProgress?.invoke(1f)
                    error("Cancelled run finished late")
                }
            } else {
                finishRetry.await()
                output
            }
        }
        viewModel.addFiles(input)
        viewModel.process("merge_pdf", context)
        mainDispatcherRule.dispatcher.scheduler.runCurrent()
        viewModel.process("merge_pdf", context)
        assertEquals(1, runs)
        viewModel.cancelProcessing()
        viewModel.process("merge_pdf", context)
        mainDispatcherRule.dispatcher.scheduler.runCurrent()
        finishCancelledRun.complete(Unit)
        mainDispatcherRule.dispatcher.scheduler.runCurrent()
        assertEquals(2, runs)
        assertTrue(viewModel.uiState.value is ToolUiState.Processing)
        assertNull(viewModel.progress.value)
        finishRetry.complete(Unit)
        mainDispatcherRule.dispatcher.scheduler.runCurrent()
        assertEquals(ToolUiState.Success(listOf(output)), viewModel.uiState.value)
    }

    @Test
    fun preparePptPreviewUpdatesProgressAndUri() = runTest {
        val input = Uri.parse("file:///tmp/input.pptx")
        val output = Uri.parse("file:///tmp/output.pdf")
        
        whenever(pdfProcessor.convertPptToPdf(
            context = org.mockito.kotlin.any(),
            uri = org.mockito.kotlin.any(),
            slideRange = org.mockito.kotlin.eq("custom"),
            customRange = org.mockito.kotlin.any(),
            selectedSlides = org.mockito.kotlin.eq(setOf(4, 5, 6)),
            slidesPerPage = org.mockito.kotlin.any(),
            includeNotes = org.mockito.kotlin.any(),
            quality = org.mockito.kotlin.any(),
            onProgress = org.mockito.kotlin.anyOrNull()
        )).thenAnswer { invocation ->
            val callback = invocation.getArgument<((Float) -> Unit)?>(8)
            callback?.invoke(0.5f)
            output
        }

        val progressValues = mutableListOf<Float?>()
        val job = launch(kotlinx.coroutines.Dispatchers.Unconfined) {
            viewModel.pptPreviewProgress.collect {
                progressValues.add(it)
            }
        }

        viewModel.preparePptPreview(context, input, 4..6)
        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(output, viewModel.pptPreviewPdfUri.value)
        assertEquals(0.0f, progressValues.first { it != null })
        assertNull(progressValues.last())

        job.cancel()
    }

    @Test
    fun resetCurrentRunClearsRunStatePreservesConfigs() {
        val first = Uri.parse("file:///tmp/first.pdf")
        viewModel.addFiles(listOf(first))

        // Set custom tool configs
        viewModel.watermarkConfig.value = WatermarkConfig(text = "Draft")
        viewModel.rotateConfig.value = RotateConfig(previewRotation = 180)
        viewModel.compressConfig.value = CompressConfig(tier = CompressTier.EXTREME)
        viewModel.ocrConfig.value = OcrConfig(
            ocrResultText = "Recognized text",
            ocrLanguage = "devanagari"
        )
        viewModel.compareConfig.value = CompareConfig(
            fileBUri = Uri.parse("file:///tmp/compare.pdf"),
            comparisonMode = "highlight_differences",
            compareText = false,
            compareVisual = false,
            diffLines = listOf(DiffLine("Changed line", DiffType.ADDED))
        )

        // Soft reset
        viewModel.resetCurrentRun()

        // Run state should be cleared
        assertEquals(emptyList<Uri>(), viewModel.selectedFiles.value)
        assertEquals(ToolUiState.Idle, viewModel.uiState.value)
        assertEquals(emptyList<Uri>(), viewModel.outputUris.value)

        // Persistent tool configs should be preserved; transient run data should be cleared
        assertEquals(WatermarkConfig(text = "Draft"), viewModel.watermarkConfig.value)
        assertEquals(180, viewModel.rotateConfig.value.previewRotation)
        assertEquals(CompressTier.EXTREME, viewModel.compressConfig.value.tier)
        assertEquals("devanagari", viewModel.ocrConfig.value.ocrLanguage)
        assertEquals("", viewModel.ocrConfig.value.ocrResultText)
        assertNull(viewModel.compareConfig.value.fileBUri)
        assertEquals("highlight_differences", viewModel.compareConfig.value.comparisonMode)
        assertFalse(viewModel.compareConfig.value.compareText)
        assertFalse(viewModel.compareConfig.value.compareVisual)
        assertTrue(viewModel.compareConfig.value.diffLines.isEmpty())
    }

    @Test
    fun resetClearsEverythingIncludingConfigs() {
        viewModel.addFiles(listOf(Uri.parse("file:///tmp/first.pdf")))
        viewModel.watermarkConfig.value = WatermarkConfig(text = "Draft")
        viewModel.rotateConfig.value = RotateConfig(previewRotation = 180)

        // Hard reset
        viewModel.reset()

        // Everything should be cleared
        assertEquals(emptyList<Uri>(), viewModel.selectedFiles.value)
        assertEquals(WatermarkConfig(), viewModel.watermarkConfig.value)
        assertEquals(RotateConfig(), viewModel.rotateConfig.value)
    }

    @Test
    fun processOcrPdfPreservesLanguageAndModuleStatuses() = runTest {
        val input = Uri.parse("file:///tmp/input.pdf")
        viewModel.addFiles(listOf(input))

        // Pre-set OCR config with language and module statuses
        val customStatuses = mapOf("latin" to OcrModuleStatus.Ready, "chinese" to OcrModuleStatus.NotDownloaded)
        viewModel.ocrConfig.value = OcrConfig(
            ocrLanguage = "chinese",
            moduleStatuses = customStatuses
        )

        whenever(pdfProcessor.ocrPdf(context, input)).thenReturn("Extracted OCR text here")

        viewModel.process("ocr_pdf", context)
        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

        // Language and module statuses should be preserved
        assertEquals("chinese", viewModel.ocrConfig.value.ocrLanguage)
        assertEquals(customStatuses, viewModel.ocrConfig.value.moduleStatuses)
        // Result text should be set
        assertEquals("Extracted OCR text here", viewModel.ocrConfig.value.ocrResultText)
    }

    @Test
    fun setActiveToolUpdatesCurrentToolId() {
        assertNull(viewModel.currentToolId)
        viewModel.setActiveTool("crop_pdf")
        assertEquals("crop_pdf", viewModel.currentToolId)
    }

    @Test
    fun pptPreviewCancellationResetsStateFlows() = runTest {
        val input = Uri.parse("file:///tmp/input.pptx")
        val output = Uri.parse("file:///tmp/output.pdf")
        whenever(pdfProcessor.convertPptToPdf(
            context = org.mockito.kotlin.any(),
            uri = org.mockito.kotlin.any(),
            slideRange = org.mockito.kotlin.eq("custom"),
            customRange = org.mockito.kotlin.any(),
            selectedSlides = org.mockito.kotlin.eq(setOf(4, 5, 6)),
            slidesPerPage = org.mockito.kotlin.any(),
            includeNotes = org.mockito.kotlin.any(),
            quality = org.mockito.kotlin.any(),
            onProgress = org.mockito.kotlin.anyOrNull()
        )).thenAnswer {
            val progressCallback = it.getArgument<((Float) -> Unit)?>(8)
            progressCallback?.invoke(0.5f)
            output
        }

        viewModel.preparePptPreview(context, input, 4..6)

        // Cancel it immediately
        viewModel.cancelPptPreview()
        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

        // State flows should be cleared
        assertNull(viewModel.pptPreviewProgress.value)
        assertNull(viewModel.pptPreviewPdfUri.value)
    }

    @Test
    fun pptPreviewGenerationUpdatesProgressAndUri() = runTest {
        val input = Uri.parse("file:///tmp/input.pptx")
        val output = Uri.parse("file:///tmp/output.pdf")
        whenever(pdfProcessor.convertPptToPdf(
            context = org.mockito.kotlin.any(),
            uri = org.mockito.kotlin.any(),
            slideRange = org.mockito.kotlin.eq("custom"),
            customRange = org.mockito.kotlin.any(),
            selectedSlides = org.mockito.kotlin.eq(setOf(4, 5, 6)),
            slidesPerPage = org.mockito.kotlin.any(),
            includeNotes = org.mockito.kotlin.any(),
            quality = org.mockito.kotlin.any(),
            onProgress = org.mockito.kotlin.anyOrNull()
        )).thenAnswer {
            val progressCallback = it.getArgument<((Float) -> Unit)?>(8)
            progressCallback?.invoke(0.5f)
            output
        }

        viewModel.preparePptPreview(context, input, 4..6)
        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

        // State flows should be updated to successful values
        assertNull(viewModel.pptPreviewProgress.value) // reset to null in finally
        assertEquals(output, viewModel.pptPreviewPdfUri.value)
    }

    @Test
    fun processHtmlToPdfMapsParametersCorrectly() = runTest {
        val output = Uri.parse("file:///tmp/output.pdf")
        whenever(pdfProcessor.convertHtmlToPdf(
            context = org.mockito.kotlin.eq(context),
            htmlContent = org.mockito.kotlin.eq("<html>test</html>"),
            inputType = org.mockito.kotlin.eq("url"),
            url = org.mockito.kotlin.eq("https://example.com/custom"),
            loadJs = org.mockito.kotlin.eq(false),
            loadBackgroundGraphics = org.mockito.kotlin.eq(false),
            pageScale = org.mockito.kotlin.eq(1.5f),
            captureArea = org.mockito.kotlin.eq("selected_area"),
            selectedAreaSelector = org.mockito.kotlin.eq("#main")
        )).thenReturn(output)

        viewModel.htmlConfig.value = HtmlConfig(
            htmlContent = "<html>test</html>",
            inputType = "url",
            url = "https://example.com/custom",
            loadJs = false,
            loadBackgroundGraphics = false,
            pageScale = 1.5f,
            captureArea = "selected_area",
            selectedAreaSelector = "#main"
        )
        viewModel.process("html_to_pdf", context)

        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(ToolUiState.Success(listOf(output)), viewModel.uiState.value)
        verify(pdfProcessor).convertHtmlToPdf(
            context = org.mockito.kotlin.eq(context),
            htmlContent = org.mockito.kotlin.eq("<html>test</html>"),
            inputType = org.mockito.kotlin.eq("url"),
            url = org.mockito.kotlin.eq("https://example.com/custom"),
            loadJs = org.mockito.kotlin.eq(false),
            loadBackgroundGraphics = org.mockito.kotlin.eq(false),
            pageScale = org.mockito.kotlin.eq(1.5f),
            captureArea = org.mockito.kotlin.eq("selected_area"),
            selectedAreaSelector = org.mockito.kotlin.eq("#main")
        )
    }

    @Test
    fun removeScanFileKeepsRotationsAlignedWithRemainingImages() {
        val first = Uri.parse("file:///tmp/first.jpg")
        val second = Uri.parse("file:///tmp/second.jpg")
        val third = Uri.parse("file:///tmp/third.jpg")
        viewModel.addFiles(listOf(first, second, third))
        viewModel.scanConfig.value = ScanConfig(
            rotations = listOf(0, 90, 180),
            filter = "color"
        )

        viewModel.removeScanFile(1)

        assertEquals(listOf(first, third), viewModel.selectedFiles.value)
        assertEquals(listOf(0, 180), viewModel.scanConfig.value.rotations)
    }
}
