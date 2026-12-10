package com.youssef.movies

import com.youssef.movies.data.repository.MainRepoImp
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class MainRepoImpTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Test
    fun `network success is returned and cached for the genre`() = runTest {
        val dao = FakeMovieDao()
        val api = FakeEndPoint(moviesResponse = moviesPage(movie(1, "Dune"), movie(2, "Heat")))
        val repository = MainRepoImp(api, dao, dispatcher)

        val result = repository.getGenreList("28").toList().single()

        assertEquals(listOf("Dune", "Heat"), result.results.map { it.title })
        assertEquals(2, dao.rows.size)
        assertTrue(dao.rows.all { it.cachedGenreId == "28" })
    }

    @Test
    fun `network failure falls back to the cached rows`() = runTest {
        val dao = FakeMovieDao()
        val api = FakeEndPoint()
        val repository = MainRepoImp(api, dao, dispatcher)

        // First call fills the cache.
        repository.getGenreList("28").toList()

        // Then the network goes away.
        api.failWith = IOException("no connection")
        val offline = repository.getGenreList("28").toList().single()

        assertEquals(1, offline.results.size)
        assertEquals("Movie one", offline.results.first().title)
    }

    @Test
    fun `network failure with an empty cache surfaces the error`() = runTest {
        val api = FakeEndPoint(failWith = IOException("no connection"))
        val repository = MainRepoImp(api, FakeMovieDao(), dispatcher)

        val failure = runCatching { repository.getGenreList("28").toList() }.exceptionOrNull()

        assertTrue(failure is IOException)
    }

    @Test
    fun `search falls back to titles cached from a genre`() = runTest {
        val dao = FakeMovieDao()
        val api = FakeEndPoint(moviesResponse = moviesPage(movie(1, "Blade Runner")))
        val repository = MainRepoImp(api, dao, dispatcher)
        repository.getGenreList("878").toList()

        api.failWith = IOException("no connection")
        val offline = repository.getSearchQuery("blade").toList().single()

        assertEquals("Blade Runner", offline.results.single().title)
    }

    @Test
    fun `an empty genre response does not wipe the cache`() = runTest {
        val dao = FakeMovieDao()
        val api = FakeEndPoint(moviesResponse = moviesPage(movie(1, "Dune")))
        val repository = MainRepoImp(api, dao, dispatcher)
        repository.getGenreList("28").toList()

        api.moviesResponse = moviesPage()
        val second = repository.getGenreList("28").toList().single()

        assertEquals("Dune", second.results.single().title)
        assertEquals(1, dao.rows.size)
    }
}
