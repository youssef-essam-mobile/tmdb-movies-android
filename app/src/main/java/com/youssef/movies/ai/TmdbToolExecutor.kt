package com.youssef.movies.ai

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.youssef.movies.domain.models.Movie
import com.youssef.movies.network.EndPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs one tool call against the real TMDB API and returns compact JSON for the model.
 *
 * The payload is trimmed on purpose: the model needs ids, titles, years, genres and a short
 * overview, not twenty full TMDB records, and every extra token is paid for on every round of the
 * conversation.
 */
@Singleton
class TmdbToolExecutor @Inject constructor(
    private val endPoint: EndPoint,
    private val ioDispatcher: CoroutineDispatcher,
) {

    /** What one tool call produced: the JSON that goes back to the model, and the movies it saw. */
    data class Execution(val payload: JsonObject, val movies: List<Movie>)

    suspend fun execute(name: String, arguments: JsonObject): Execution = withContext(ioDispatcher) {
        try {
            when (name) {
                AssistantTools.SEARCH_MOVIES -> search(arguments)
                AssistantTools.MOVIE_DETAILS -> details(arguments)
                AssistantTools.SIMILAR_MOVIES -> similar(arguments)
                else -> failure("Unknown tool \"$name\"")
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            // The model reads the failure as tool data and can try another route; the app does not crash.
            failure(error.message ?: "TMDB request failed")
        }
    }

    private suspend fun search(arguments: JsonObject): Execution {
        val query = arguments.stringOrNull("query")?.trim()
        if (query.isNullOrEmpty()) return failure("search_movies needs a query")
        val year = arguments.intOrNull("year")
        val results = endPoint.searchMovie(query, FIRST_PAGE).results
            .filter { year == null || it.releaseYear() == year }
            .take(MAX_RESULTS)
        return Execution(payload = resultsPayload(results), movies = results)
    }

    private suspend fun details(arguments: JsonObject): Execution {
        val movieId = arguments.intOrNull("movie_id")
            ?: return failure("movie_details needs a movie_id")
        val details = endPoint.getMovieDetails(movieId)
        val movie = Movie(
            id = details.id ?: movieId,
            title = details.title,
            overview = details.overview,
            release_date = details.release_date,
            poster_path = details.poster_path,
            vote_average = details.vote_average,
        )
        return Execution(
            payload = JsonObject().apply {
                addProperty("id", movie.id)
                addProperty("title", movie.title)
                addProperty("year", movie.releaseYear())
                addProperty("genres", details.genres?.mapNotNull { it.name }?.joinToString(", ").orEmpty())
                addProperty("runtime_minutes", details.runtime)
                addProperty("vote_average", movie.vote_average)
                addProperty("overview", movie.overview?.take(MAX_OVERVIEW_CHARS))
            },
            movies = listOf(movie),
        )
    }

    private suspend fun similar(arguments: JsonObject): Execution {
        val movieId = arguments.intOrNull("movie_id")
            ?: return failure("similar_movies needs a movie_id")
        val results = endPoint.getSimilarMovies(movieId, FIRST_PAGE).results.take(MAX_RESULTS)
        return Execution(payload = resultsPayload(results), movies = results)
    }

    private fun resultsPayload(movies: List<Movie>) = JsonObject().apply {
        add("results", JsonArray().apply {
            movies.forEach { movie ->
                add(JsonObject().apply {
                    addProperty("id", movie.id)
                    addProperty("title", movie.title)
                    addProperty("year", movie.releaseYear())
                    addProperty("vote_average", movie.vote_average)
                    addProperty("poster_path", movie.poster_path)
                    addProperty("overview", movie.overview?.take(MAX_OVERVIEW_CHARS))
                })
            }
        })
        addProperty("count", movies.size)
    }

    private fun failure(message: String) = Execution(
        payload = JsonObject().apply { addProperty("error", message) },
        movies = emptyList(),
    )

    companion object {
        const val MAX_RESULTS = 5
        const val MAX_OVERVIEW_CHARS = 280
        private const val FIRST_PAGE = "1"
    }
}

/** TMDB sends "2013-07-18"; the model works better with a plain year. */
internal fun Movie.releaseYear(): Int? =
    release_date?.take(4)?.toIntOrNull()

internal fun JsonObject.stringOrNull(key: String): String? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asString

internal fun JsonObject.intOrNull(key: String): Int? {
    val value = get(key) ?: return null
    if (!value.isJsonPrimitive) return null
    val primitive = value.asJsonPrimitive
    return when {
        primitive.isNumber -> primitive.asInt
        primitive.isString -> primitive.asString.trim().toIntOrNull()
        else -> null
    }
}
