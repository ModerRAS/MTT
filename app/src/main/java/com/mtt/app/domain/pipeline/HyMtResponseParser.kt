package com.mtt.app.domain.pipeline

object HyMtResponseParser {

    private val thinkBlockRegex = Regex("<think\\b[^>]*>.*?</think>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val codeFenceRegex = Regex("^```[\\w-]*\\s*\\r?\\n(.*?)\\r?\\n```\\s*$", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val targetRegex = Regex("<target\\b[^>]*>(.*?)</target>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    fun parse(raw: String): String {
        val withoutThink = raw.replace(thinkBlockRegex, "")
        val withoutFence = codeFenceRegex.matchEntire(withoutThink.trim())?.groupValues?.get(1) ?: withoutThink
        val target = targetRegex.find(withoutFence)?.groupValues?.get(1)

        return (target ?: withoutFence).trim()
    }
}
