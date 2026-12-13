package com.youssef.movies.domain.models

import java.util.Locale

/**
 * One card on the assistant screen: a movie the model picked and the reason it picked it.
 *
 * The title, year, reason and id come from the model's structured answer. The poster, overview
 * and rating are filled from the TMDB rows the tools returned, so the screen never shows a
 * poster the model made up.
 */
data class Recommendation(
    val title: String,
    val year: Int? = null,
    val reason: String = "",
    val tmdbId: Int? = null,
    val posterPath: String? = null,
    val overview: String? = null,
    val voteAverage: Double? = null,
) {
    /** "2013 · 7.5" for the card's second line, skipping whatever TMDB did not give us. */
    val metaLabel: String
        get() = listOfNotNull(
            year?.toString(),
            voteAverage?.let { String.format(Locale.US, "%.1f", it) },
        ).joinToString(" · ")
}
