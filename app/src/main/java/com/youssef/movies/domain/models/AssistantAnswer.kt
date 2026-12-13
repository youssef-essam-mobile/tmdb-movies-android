package com.youssef.movies.domain.models

/** The assistant's answer for one question: an optional short summary plus the movies it picked. */
data class AssistantAnswer(
    val summary: String? = null,
    val recommendations: List<Recommendation> = emptyList(),
    /** Which TMDB tools ran, in order, so the screen can say the answer is grounded. */
    val toolsUsed: List<String> = emptyList(),
)
