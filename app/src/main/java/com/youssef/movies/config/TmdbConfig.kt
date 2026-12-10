package com.youssef.movies.config

/** Wraps the build-time TMDB key so the ViewModel can be unit tested with or without one. */
data class TmdbConfig(val apiKey: String) {
    val hasApiKey: Boolean get() = apiKey.isNotBlank()
}
