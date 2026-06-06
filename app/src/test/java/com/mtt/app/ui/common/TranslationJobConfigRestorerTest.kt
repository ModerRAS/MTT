package com.mtt.app.ui.common

import com.mtt.app.data.model.ChannelConfig
import com.mtt.app.data.model.ChannelType
import com.mtt.app.data.model.LlmProvider
import com.mtt.app.data.model.ModelInfo
import com.mtt.app.data.model.TranslationConfig
import com.mtt.app.data.model.TranslationJobEntity
import com.mtt.app.data.model.TranslationMode
import com.mtt.app.data.security.SecureStorage
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TranslationJobConfigRestorerTest {

    private val secureStorage: SecureStorage = mockk {
        every { loadChannels() } returns emptyList()
        every { getApiKey(any()) } returns null
        every { getValue(any()) } returns null
    }

    @Test
    fun `restore uses legacy OpenAI key only when persisted endpoint matches legacy endpoint`() {
        val baseUrl = "https://api.openai.com/v1"
        every { secureStorage.getApiKey(SecureStorage.PROVIDER_OPENAI) } returns "legacy-openai-key"
        every { secureStorage.getValue(SecureStorage.KEY_OPENAI_BASE_URL) } returns "$baseUrl/"

        val restored = TranslationJobConfigRestorer.restore(
            configJson = serializeOpenAiConfig(baseUrl),
            secureStorage = secureStorage,
            glossaryEntries = emptyList()
        )

        assertTrue(restored.model.provider is LlmProvider.OpenAI)
        val provider = restored.model.provider as LlmProvider.OpenAI
        assertEquals("legacy-openai-key", provider.apiKey)
        assertEquals(baseUrl, provider.baseUrl)
    }

    @Test
    fun `restore rejects unmatched custom OpenAI endpoint instead of routing legacy key`() {
        every { secureStorage.getApiKey(SecureStorage.PROVIDER_OPENAI) } returns "legacy-openai-key"
        every { secureStorage.getValue(SecureStorage.KEY_OPENAI_BASE_URL) } returns "https://api.openai.com/v1"

        val error = runCatching {
            TranslationJobConfigRestorer.restore(
                configJson = serializeOpenAiConfig("https://custom.example.test/v1"),
                secureStorage = secureStorage,
                glossaryEntries = emptyList()
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
    }

    @Test
    fun `restore rejects duplicate matching channels with different keys`() {
        val baseUrl = "https://openai-compatible.example.test/v1"
        every { secureStorage.loadChannels() } returns listOf(
            ChannelConfig(
                id = "channel-a",
                name = "Channel A",
                type = ChannelType.OPENAI,
                baseUrl = baseUrl,
                apiKey = "key-a"
            ),
            ChannelConfig(
                id = "channel-b",
                name = "Channel B",
                type = ChannelType.OPENAI,
                baseUrl = "$baseUrl/",
                apiKey = "key-b"
            )
        )

        val error = runCatching {
            TranslationJobConfigRestorer.restore(
                configJson = serializeOpenAiConfig(baseUrl),
                secureStorage = secureStorage,
                glossaryEntries = emptyList()
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
    }

    private fun serializeOpenAiConfig(baseUrl: String): String =
        TranslationJobEntity.serializeConfig(
            TranslationConfig(
                mode = TranslationMode.TRANSLATE,
                model = ModelInfo(
                    modelId = "openai-model",
                    displayName = "OpenAI Model",
                    contextWindow = 128000,
                    provider = LlmProvider.OpenAI(apiKey = "not-persisted", baseUrl = baseUrl)
                ),
                sourceLang = "日语",
                targetLang = "中文"
            )
        )
}
