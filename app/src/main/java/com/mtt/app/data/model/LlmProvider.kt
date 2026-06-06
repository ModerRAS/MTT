package com.mtt.app.data.model

/**
 * LLM provider interface and implementations:
 * - OpenAI: OpenAI GPT models
 * - Anthropic: Anthropic Claude models
 * - LmStudio: OpenAI-compatible local LM Studio endpoint
 */
sealed interface LlmProvider {
    data class OpenAI(val apiKey: String, val baseUrl: String = "https://api.openai.com/v1") : LlmProvider
    data class Anthropic(val apiKey: String, val baseUrl: String = "https://api.anthropic.com") : LlmProvider
    data class LmStudio(val apiKey: String, val baseUrl: String = "http://10.0.2.2:1234/v1") : LlmProvider
}
