package com.mtt.app.ui.common

import com.mtt.app.data.model.ChannelConfig
import com.mtt.app.data.model.ChannelType
import com.mtt.app.data.model.GlossaryEntryEntity
import com.mtt.app.data.model.LlmProvider
import com.mtt.app.data.model.TranslationConfig
import com.mtt.app.data.model.TranslationJobEntity
import com.mtt.app.data.security.SecureStorage
import org.json.JSONObject

internal object TranslationJobConfigRestorer {

    fun restore(
        configJson: String,
        secureStorage: SecureStorage,
        glossaryEntries: List<GlossaryEntryEntity>
    ): TranslationConfig {
        val obj = JSONObject(configJson)
        val providerType = obj.optString("modelProvider", "openai")
        val modelBaseUrl = obj.optString("modelBaseUrl", "")
        val apiKey = resolveApiKey(providerType, modelBaseUrl, secureStorage)

        return TranslationJobEntity.deserializeConfig(
            json = configJson,
            apiKey = apiKey,
            baseUrlOverride = null,
            glossaryEntries = glossaryEntries
        )
    }

    private fun resolveApiKey(
        providerType: String,
        modelBaseUrl: String,
        secureStorage: SecureStorage
    ): String {
        val channelType = providerType.toChannelType()
        val channels = runCatching { secureStorage.loadChannels() }.getOrDefault(emptyList())
        val channelKey = channels.firstMatching(channelType, modelBaseUrl)?.apiKey
        if (channelKey != null) return channelKey

        return when (providerType.lowercase()) {
            "anthropic" -> secureStorage.legacyApiKeyIfBaseUrlMatches(
                provider = SecureStorage.PROVIDER_ANTHROPIC,
                modelBaseUrl = modelBaseUrl,
                legacyBaseUrl = secureStorage.getValue(SecureStorage.KEY_ANTHROPIC_BASE_URL)
                    ?: LlmProvider.Anthropic("", "").baseUrl
            )
            "lm_studio" -> ""
            else -> secureStorage.legacyApiKeyIfBaseUrlMatches(
                provider = SecureStorage.PROVIDER_OPENAI,
                modelBaseUrl = modelBaseUrl,
                legacyBaseUrl = secureStorage.getValue(SecureStorage.KEY_OPENAI_BASE_URL)
                    ?: LlmProvider.OpenAI("", "").baseUrl
            )
        }
    }

    private fun SecureStorage.legacyApiKeyIfBaseUrlMatches(
        provider: String,
        modelBaseUrl: String,
        legacyBaseUrl: String
    ): String {
        val normalizedModelBaseUrl = modelBaseUrl.normalizedBaseUrl()
        val normalizedLegacyBaseUrl = legacyBaseUrl.normalizedBaseUrl()
        if (
            normalizedModelBaseUrl.isBlank() ||
            normalizedLegacyBaseUrl.isBlank() ||
            normalizedModelBaseUrl != normalizedLegacyBaseUrl
        ) {
            throw IllegalStateException("Cannot restore job credentials for unmatched provider endpoint")
        }

        return getApiKey(provider) ?: ""
    }

    private fun String.toChannelType(): ChannelType =
        when (lowercase()) {
            "anthropic" -> ChannelType.ANTHROPIC
            "lm_studio" -> ChannelType.LM_STUDIO
            else -> ChannelType.OPENAI
        }

    private fun List<ChannelConfig>.firstMatching(
        type: ChannelType,
        baseUrl: String
    ): ChannelConfig? {
        val normalizedBaseUrl = baseUrl.normalizedBaseUrl()
        if (normalizedBaseUrl.isBlank()) return null

        val matches = filter { channel ->
            channel.type == type && channel.baseUrl.normalizedBaseUrl() == normalizedBaseUrl
        }
        if (matches.map { it.apiKey }.distinct().size > 1) {
            throw IllegalStateException("Cannot restore job credentials from ambiguous matching channels")
        }

        return matches.firstOrNull()
    }

    private fun String.normalizedBaseUrl(): String =
        trim().trimEnd('/')
}
