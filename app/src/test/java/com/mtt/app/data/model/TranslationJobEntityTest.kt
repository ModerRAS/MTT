package com.mtt.app.data.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TranslationJobEntityTest {

    @Test
    fun `serializeConfig stores prompt profile HY_MT and lm_studio provider`() {
        val config = TranslationConfig(
            mode = TranslationMode.TRANSLATE,
            model = ModelInfo(
                modelId = "lm-studio-model",
                displayName = "LM Studio Model",
                contextWindow = 32768,
                provider = LlmProvider.LmStudio(
                    apiKey = "lm-key",
                    baseUrl = "http://127.0.0.1:1234/v1"
                )
            ),
            sourceLang = "English",
            targetLang = "Chinese",
            promptProfile = PromptProfile.HY_MT
        )

        val json = JSONObject(TranslationJobEntity.serializeConfig(config))

        assertEquals("HY_MT", json.getString("promptProfile"))
        assertEquals("lm_studio", json.getString("modelProvider"))
        assertEquals("http://127.0.0.1:1234/v1", json.getString("modelBaseUrl"))
    }

    @Test
    fun `deserializeConfig restores HY_MT and LmStudio from JSON`() {
        val config = TranslationConfig(
            mode = TranslationMode.POLISH,
            model = ModelInfo(
                modelId = "lm-studio-model",
                displayName = "LM Studio Model",
                contextWindow = 16384,
                provider = LlmProvider.LmStudio(
                    apiKey = "lm-key",
                    baseUrl = "http://10.0.2.2:1234/v1"
                )
            ),
            sourceLang = "Japanese",
            targetLang = "English",
            promptProfile = PromptProfile.HY_MT
        )

        val json = TranslationJobEntity.serializeConfig(config)
        val restored = TranslationJobEntity.deserializeConfig(
            json = json,
            apiKey = "restored-key",
            baseUrlOverride = null,
            glossaryEntries = emptyList()
        )

        assertEquals(PromptProfile.HY_MT, restored.promptProfile)
        assertTrue(restored.model.provider is LlmProvider.LmStudio)

        val provider = restored.model.provider as LlmProvider.LmStudio
        assertEquals("restored-key", provider.apiKey)
        assertEquals("http://10.0.2.2:1234/v1", provider.baseUrl)
    }

    @Test
    fun `deserializeConfig defaults missing prompt profile and unknown provider to OpenAI`() {
        val json = JSONObject().apply {
            put("mode", TranslationMode.PROOFREAD.name)
            put("modelId", "unknown-model")
            put("modelDisplayName", "Unknown Model")
            put("modelContextWindow", 8192)
            put("modelProvider", "something-else")
            put("modelBaseUrl", "https://example.invalid/v1")
            put("modelIsCustom", false)
            put("sourceLang", "German")
            put("targetLang", "English")
            put("temperature", 0.2)
            put("maxTokens", 4096)
            put("batchSize", 25)
            put("concurrency", 2)
        }.toString()

        val restored = TranslationJobEntity.deserializeConfig(
            json = json,
            apiKey = "fallback-key",
            baseUrlOverride = null,
            glossaryEntries = emptyList()
        )

        assertEquals(PromptProfile.AINIEE_TOOL, restored.promptProfile)
        assertTrue(restored.model.provider is LlmProvider.OpenAI)
        assertFalse(restored.model.provider is LlmProvider.LmStudio)

        val provider = restored.model.provider as LlmProvider.OpenAI
        assertEquals("fallback-key", provider.apiKey)
        assertEquals("https://example.invalid/v1", provider.baseUrl)
    }
}
