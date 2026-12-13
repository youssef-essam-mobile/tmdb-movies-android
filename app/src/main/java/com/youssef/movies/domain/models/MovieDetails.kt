package com.youssef.movies.domain.models

/** One movie from `GET /movie/{id}`, which carries the genre and runtime that the list endpoints drop. */
data class MovieDetails(
    val id: Int? = null,
    val title: String? = null,
    val overview: String? = null,
    val release_date: String? = null,
    val runtime: Int? = null,
    val vote_average: Double? = null,
    val poster_path: String? = null,
    val tagline: String? = null,
    val genres: List<Genre>? = null,
)
