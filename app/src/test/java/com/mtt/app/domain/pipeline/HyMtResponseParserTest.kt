package com.mtt.app.domain.pipeline

import org.junit.Assert.assertEquals
import org.junit.Test

class HyMtResponseParserTest {

    @Test
    fun parse_removesThinkBlock() {
        val raw = "<think>\nreasoning\n</think>\nTranslated text"

        assertEquals("Translated text", HyMtResponseParser.parse(raw))
    }

    @Test
    fun parse_extractsFirstTargetContent() {
        val raw = "prefix\n<TARGET>\n第一段译文\n</TARGET>\n<target>第二段</target>"

        assertEquals("第一段译文", HyMtResponseParser.parse(raw))
    }

    @Test
    fun parse_removesFullCodeFence() {
        val raw = "```text\nTranslated text\n```"

        assertEquals("Translated text", HyMtResponseParser.parse(raw))
    }
}
