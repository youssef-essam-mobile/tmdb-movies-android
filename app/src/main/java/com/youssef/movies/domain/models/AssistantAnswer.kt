package com.youssef.movies.domain.models

/**
 * The assistant's answer for one question: an optional short summary plus the movies it picked.
 *
 * The screen receives this more than once per question while the answer streams: first with
 * [streaming] true, a growing [summary] and no cards, then once with the finished cards.
 */
data class AssistantAnswer(
    val summary: String? = null,
    val recommendations: List<Recommendation> = emptyList(),
    /** Which TMDB tools ran, in order, so the screen can say the answer is grounded. */
    val toolsUsed: List<String> = emptyList(),
    /** True while the summary is still being written and the cards are not there yet. */
    val streaming: Boolean = false,
)
