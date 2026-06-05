package com.mtt.app.data.remote

import com.mtt.app.core.error.getOrThrow
import com.mtt.app.data.model.ChannelConfig
import com.mtt.app.data.model.ChannelType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit tests for [ModelFetcher].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModelFetcherTest {

    private lateinit var server: MockWebServer
    private lateinit var modelFetcher: ModelFetcher

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        modelFetcher = ModelFetcher(OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `fetchModels with LM Studio channel calls OpenAI-compatible models endpoint`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "data": [
                        { "id": "local-model-a" },
                        { "id": "local-model-b" }
                      ]
                    }
                    """.trimIndent()
                )
        )
        val channel = ChannelConfig(
            id = "lm-studio",
            name = "LM Studio",
            type = ChannelType.LM_STUDIO,
            baseUrl = server.url("/").toString().trimEnd('/'),
            apiKey = "test-api-key"
        )

        val result = modelFetcher.fetchModels(channel)

        val models = result.getOrThrow()
        assertEquals(listOf("local-model-a", "local-model-b"), models.map { it.modelId })
        val recordedRequest = server.takeRequest()
        assertEquals("/v1/models", recordedRequest.path)
        assertEquals("Bearer test-api-key", recordedRequest.getHeader("Authorization"))
    }
}
