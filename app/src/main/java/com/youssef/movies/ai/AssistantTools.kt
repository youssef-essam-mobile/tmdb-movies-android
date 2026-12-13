package com.youssef.movies.ai

import com.google.gson.JsonArray
import com.google.gson.JsonObject

/**
 * The TMDB tools the model is allowed to call.
 *
 * They are declared once and sent with every tool-enabled request: the model can only call what it
 * was told about, and it may ask for a second lookup after reading the first result.
 */
object AssistantTools {

    const val SEARCH_MOVIES = "search_movies"
    const val MOVIE_DETAILS = "movie_details"
    const val SIMILAR_MOVIES = "similar_movies"

    fun declarations(): JsonArray = JsonArray().apply {
        add(
            declaration(
                name = SEARCH_MOVIES,
                description = "Search TMDB for movies by title. Use it to find the exact movie a " +
                    "request is about, and to check which titles really exist.",
                properties = listOf(
                    stringProperty("query", "Words from the movie title, for example 'The Conjuring'."),
                    integerProperty("year", "Optional release year, used to narrow the search."),
                ),
                required = listOf("query"),
            ),
        )
        add(
            declaration(
                name = MOVIE_DETAILS,
                description = "Read one movie from TMDB: genres, runtime, rating, release year and " +
                    "overview. Use it before recommending a movie whose genre or tone you are unsure of.",
                properties = listOf(
                    integerProperty("movie_id", "The TMDB id that search_movies or similar_movies returned."),
                ),
                required = listOf("movie_id"),
            ),
        )
        add(
            declaration(
                name = SIMILAR_MOVIES,
                description = "List TMDB's similar movies for one movie id. Use it when the user asks " +
                    "for something in the mood of a movie they name.",
                properties = listOf(
                    integerProperty("movie_id", "The TMDB id of the movie to find similar movies for."),
                ),
                required = listOf("movie_id"),
            ),
        )
    }

    private fun declaration(
        name: String,
        description: String,
        properties: List<Pair<String, JsonObject>>,
        required: List<String>,
    ) = JsonObject().apply {
        addProperty("name", name)
        addProperty("description", description)
        add("parameters", JsonObject().apply {
            addProperty("type", AssistantSchema.TYPE_OBJECT)
            add("properties", JsonObject().apply { properties.forEach { (key, schema) -> add(key, schema) } })
            add("required", JsonArray().apply { required.forEach { add(it) } })
        })
    }

    private fun stringProperty(name: String, description: String) =
        name to property(AssistantSchema.TYPE_STRING, description)

    private fun integerProperty(name: String, description: String) =
        name to property(AssistantSchema.TYPE_INTEGER, description)

    private fun property(type: String, description: String) = JsonObject().apply {
        addProperty("type", type)
        addProperty("description", description)
    }
}
