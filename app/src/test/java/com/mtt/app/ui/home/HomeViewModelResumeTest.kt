package com.mtt.app.ui.home

import android.content.ContentResolver
import android.content.Context
import com.mtt.app.data.cache.CacheManager
import com.mtt.app.data.io.SourceTextRepository
import com.mtt.app.data.local.dao.ExtractionJobDao
import com.mtt.app.data.local.dao.GlossaryDao
import com.mtt.app.data.local.dao.TranslationJobDao
import com.mtt.app.data.model.ChannelConfig
import com.mtt.app.data.model.ChannelType
import com.mtt.app.data.model.LlmProvider
import com.mtt.app.data.model.ModelInfo
import com.mtt.app.data.model.PromptProfile
import com.mtt.app.data.model.TranslationConfig
import com.mtt.app.data.model.TranslationJobEntity
import com.mtt.app.data.model.TranslationJobSummary
import com.mtt.app.data.model.TranslationMode
import com.mtt.app.data.security.SecureStorage
import com.mtt.app.domain.pipeline.BatchResult
import com.mtt.app.domain.usecase.ExtractTermsUseCase
import com.mtt.app.domain.usecase.TranslateTextsUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeViewModelResumeTest {

    private val useCase: TranslateTextsUseCase = mockk()
    private val contentResolver: ContentResolver = mockk(relaxed = true)
    private val context: Context = mockk {
        every { contentResolver } returns this@HomeViewModelResumeTest.contentResolver
    }
    private val secureStorage: SecureStorage = mockk {
        every { getCustomModels() } returns null
        every { loadActiveChannelId() } returns null
        every { loadChannels() } returns emptyList()
        every { loadActiveModelId() } returns null
        every { getApiKey(any()) } returns null
        every { getValue(any()) } returns null
    }
    private val glossaryDao: GlossaryDao = mockk(relaxed = true)
    private val sourceTextRepository: SourceTextRepository = mockk(relaxed = true)
    private val extractTermsUseCase: ExtractTermsUseCase = mockk(relaxed = true)
    private val translationJobDao: TranslationJobDao = mockk(relaxed = true)
    private val extractionJobDao: ExtractionJobDao = mockk(relaxed = true)
    private val cacheManager: CacheManager = mockk(relaxed = true)
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var viewModel: HomeViewModel
    private lateinit var cacheDir: File

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        HomeViewModel.pendingAutoLoad = null
        cacheDir = Files.createTempDirectory("mtt-home-viewmodel-test").toFile()
        every { context.cacheDir } returns cacheDir
        coEvery { glossaryDao.getByProjectId(any()) } returns emptyList()

        viewModel = HomeViewModel(
            useCase,
            secureStorage,
            glossaryDao,
            sourceTextRepository,
            extractTermsUseCase,
            translationJobDao,
            extractionJobDao,
            cacheManager,
            context
        )
        viewModel.ioDispatcher = testDispatcher
        viewModel.useService = false
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        cacheDir.deleteRecursively()
    }

    @Test
    fun `resumeFromJob restores persisted config into restarted home task`() = runTest {
        val jobId = "home-job-hy"
        val baseUrl = "http://localhost:1234/v1"
        val persistedConfig = TranslationConfig(
            mode = TranslationMode.PROOFREAD,
            model = ModelInfo(
                modelId = "hy-home-model",
                displayName = "HY Home Model",
                contextWindow = 8192,
                provider = LlmProvider.LmStudio(apiKey = "not-persisted", baseUrl = baseUrl)
            ),
            sourceLang = "日语",
            targetLang = "英语",
            glossaryEntries = emptyList(),
            promptProfile = PromptProfile.HY_MT,
            temperature = 0.6f,
            maxTokens = 4096,
            batchSize = 1,
            concurrency = 2
        )
        val summary = TranslationJobSummary(
            jobId = jobId,
            status = TranslationJobEntity.STATUS_IN_PROGRESS,
            totalItems = 1,
            completedItems = 0,
            sourceFileUri = "content://resume/home.json",
            sourceFileName = "home.json",
            configJson = TranslationJobEntity.serializeConfig(persistedConfig),
            createdAt = 1L,
            updatedAt = 2L
        )
        every { secureStorage.loadChannels() } returns listOf(
            ChannelConfig(
                id = "lm-channel",
                name = "LM Studio",
                type = ChannelType.LM_STUDIO,
                baseUrl = "$baseUrl/",
                apiKey = "lm-studio-key"
            )
        )
        coEvery { translationJobDao.getMetadataById(jobId) } returns summary
        coEvery { translationJobDao.getSourceTextsJson(jobId) } returns
            TranslationJobEntity.serializeTexts(listOf("原文"))
        coEvery { translationJobDao.getSourceTextMapJson(jobId) } returns
            TranslationJobEntity.serializeTextMap(mapOf("key" to "原文"))
        val capturedConfig = slot<TranslationConfig>()
        coEvery { useCase.invoke(any(), capture(capturedConfig)) } returns flowOf(
            BatchResult.Success(
                batchIndex = 0,
                items = listOf("translated"),
                tokensUsed = 0,
                inputTokens = 0,
                outputTokens = 0,
                cacheTokens = 0
            )
        )

        viewModel.resumeFromJob(jobId)
        advanceUntilIdle()

        assertEquals(TaskType.PROOFREAD, viewModel.uiState.value.taskType)
        assertEquals("日语", viewModel.uiState.value.sourceLang)
        assertEquals("英语", viewModel.uiState.value.targetLang)

        viewModel.onStartTask()
        advanceUntilIdle()

        val config = capturedConfig.captured
        assertEquals(PromptProfile.HY_MT, config.promptProfile)
        assertEquals(TranslationMode.PROOFREAD, config.mode)
        assertEquals("hy-home-model", config.model.modelId)
        assertTrue(config.model.provider is LlmProvider.LmStudio)
        val provider = config.model.provider as LlmProvider.LmStudio
        assertEquals("lm-studio-key", provider.apiKey)
        assertEquals(baseUrl, provider.baseUrl)
        assertEquals(1, config.batchSize)
        assertEquals(2, config.concurrency)
    }
}
