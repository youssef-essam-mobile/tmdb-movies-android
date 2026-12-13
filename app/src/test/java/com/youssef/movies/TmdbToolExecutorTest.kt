package com.youssef.movies

import com.youssef.movies.ai.AssistantTools
import com.youssef.movies.ai.TmdbToolExecutor
import com.youssef.movies.domain.models.Genre
import com.youssef.movies.domain.models.MovieDetails
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** The tools really read TMDB, and a failure there comes back as data the model can react to. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TmdbToolExecutorTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private fun executor(api: FakeEndPoint) = TmdbToolExecutor(api, dispatcher)

    @Test
    fun `search returns the movies TMDB found`() = runTest {
        val api = FakeEndPoint(
            moviesResponse = moviesPage(
                movie(138843, "The Conjuring").copy(release_date = "2013-07-18", poster_path = "/c.jpg"),
                movie(259693, "The Conjuring 2").copy(release_date = "2016-06-10", poster_path = "/c2.jpg"),
            ),
        )

        val execution = executor(api).execute(AssistantTools.SEARCH_MOVIES, jsonObject("""{"query":"The Conjuring"}"""))

        val results = execution.payload.getAsJsonArray("results")
        assertEquals(2, results.size())
        assertEquals("The Conjuring", results[0].asJsonObject.get("title").asString)
        assertEquals(2013, results[0].asJsonObject.get("year").asInt)
        assertEquals(2, execution.movies.size)
    }

    @Test
    fun `search keeps only the year the model asked for`() = runTest {
        val api = FakeEndPoint(
            moviesResponse = moviesPage(
                movie(841, "Dune").copy(release_date = "1984-12-14"),
                movie(438631, "Dune").copy(release_date = "2021-09-15"),
            ),
        )

        val execution = executor(api)
            .execute(AssistantTools.SEARCH_MOVIES, jsonObject("""{"query":"Dune","year":1984}"""))

        val results = execution.payload.getAsJsonArray("results")
        assertEquals(1, results.size())
        assertEquals(1984, results[0].asJsonObject.get("year").asInt)
    }

    @Test
    fun `search without a query comes back as tool data, not an exception`() = runTest {
        val execution = executor(FakeEndPoint()).execute(AssistantTools.SEARCH_MOVIES, jsonObject("{}"))

        assertTrue(execution.payload.get("error").asString.contains("query"))
        assertTrue(execution.movies.isEmpty())
    }

    @Test
    fun `details carries the genres and the runtime`() = runTest {
        val api = FakeEndPoint().apply {
            detailsResponse = MovieDetails(
                id = 138843,
                title = "The Conjuring",
                overview = "Paranormal investigators Ed and Lorraine Warren work to help a family.",
                release_date = "2013-07-18",
                runtime = 112,
                vote_average = 7.5,
                poster_path = "/wVYREutTvI2tmxr6ujrHT704wGF.jpg",
                genres = listOf(Genre(27, "Horror"), Genre(53, "Thriller")),
            )
        }

        val execution = executor(api).execute(AssistantTools.MOVIE_DETAILS, jsonObject("""{"movie_id":138843}"""))

        assertEquals("The Conjuring", execution.payload.get("title").asString)
        assertEquals("Horror, Thriller", execution.payload.get("genres").asString)
        assertEquals(112, execution.payload.get("runtime_minutes").asInt)
        assertEquals("/wVYREutTvI2tmxr6ujrHT704wGF.jpg", execution.movies.single().poster_path)
    }

    @Test
    fun `similar movies are trimmed to five`() = runTest {
        val many = (1..8).map { movie(it, "Movie $it") }.toTypedArray()
        val api = FakeEndPoint().apply { similarResponse = moviesPage(*many) }

        val execution = executor(api).execute(AssistantTools.SIMILAR_MOVIES, jsonObject("""{"movie_id":1}"""))

        assertEquals(TmdbToolExecutor.MAX_RESULTS, execution.payload.getAsJsonArray("results").size())
        assertEquals(TmdbToolExecutor.MAX_RESULTS, execution.movies.size)
    }

    @Test
    fun `an unknown tool is reported as tool data`() = runTest {
        val execution = executor(FakeEndPoint()).execute("delete_everything", jsonObject("{}"))

        assertTrue(execution.payload.get("error").asString.contains("Unknown tool"))
        assertTrue(execution.movies.isEmpty())
    }

    @Test
    fun `a failing TMDB call is reported as tool data`() = runTest {
        val api = FakeEndPoint(failWith = IOException("no connection"))

        val execution = executor(api).execute(AssistantTools.SEARCH_MOVIES, jsonObject("""{"query":"Dune"}"""))

        assertEquals("no connection", execution.payload.get("error").asString)
        assertTrue(execution.movies.isEmpty())
    }
}
