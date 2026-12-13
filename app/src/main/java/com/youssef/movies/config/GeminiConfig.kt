package com.youssef.movies.config

/**
 * Wraps the build-time Gemini key and model name so the assistant can be unit tested with or
 * without a key, exactly like [TmdbConfig] does for the movie screens.
 */
data class GeminiConfig(
    val apiKey: String,
    val model: String = DEFAULT_MODEL,
) {
    val hasApiKey: Boolean get() = apiKey.isNotBlank()

    companion object {
        /**
         * Gemini 2.5 is retired, so the app points at a model the current models page lists.
         * GEMINI_MODEL in local.properties overrides it when a newer one is available.
         */
        const val DEFAULT_MODEL = "gemini-3.8-flash"

        const val MISSING_KEY_MESSAGE =
            "No Gemini API key found. Add GEMINI_API_KEY=your_key to local.properties and rebuild."
    }
}
