package com.youssef.movies

import com.youssef.movies.config.TmdbConfig
import com.youssef.movies.domain.models.BaseGenre
import com.youssef.movies.domain.models.BaseMovies
import com.youssef.movies.domain.repository.MainRepo
import com.youssef.movies.presentation.fragments.main.MainViewModel
import com.youssef.movies.utils.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private class FakeRepo(
        var genreFlow: () -> Flow<BaseGenre> = { flowOf(BaseGenre(genres = emptyList())) },
        var moviesFlow: () -> Flow<BaseMovies> = { flowOf(moviesPage(movie(1, "Dune"))) },
    ) : MainRepo {
        override fun getGenre(): Flow<BaseGenre> = genreFlow()
        override fun getGenreList(listId: String): Flow<BaseMovies> = moviesFlow()
        override fun getSearchQuery(listId: String): Flow<BaseMovies> = moviesFlow()
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `without an api key the screen gets a clear message instead of a request`() = runTest(dispatcher) {
        val viewModel = MainViewModel(FakeRepo(), TmdbConfig(apiKey = ""))

        viewModel.getGenreList("28")
        advanceUntilIdle()

        val state = viewModel.getGenreList.value
        assertEquals(Status.ERROR, state.status)
        assertEquals(MainViewModel.MISSING_KEY_MESSAGE, state.message)
    }

    @Test
    fun `a successful load ends in success with the movies`() = runTest(dispatcher) {
        val viewModel = MainViewModel(FakeRepo(), TmdbConfig(apiKey = "test-key"))

        viewModel.getGenreList("28")
        advanceUntilIdle()

        val state = viewModel.getGenreList.value
        assertEquals(Status.SUCCESS, state.status)
        assertEquals("Dune", state.data?.results?.single()?.title)
    }

    @Test
    fun `a failing load ends in error with the reason`() = runTest(dispatcher) {
        val repo = FakeRepo(moviesFlow = { flow { throw IOException("no connection") } })
        val viewModel = MainViewModel(repo, TmdbConfig(apiKey = "test-key"))

        viewModel.getGenreList("28")
        advanceUntilIdle()

        val state = viewModel.getGenreList.value
        assertEquals(Status.ERROR, state.status)
        assertEquals("no connection", state.message)
    }

    @Test
    fun `genres load into the genre state`() = runTest(dispatcher) {
        val repo = FakeRepo(
            genreFlow = { flowOf(BaseGenre(genres = listOf(com.youssef.movies.domain.models.Genre(28, "Action")))) },
        )
        val viewModel = MainViewModel(repo, TmdbConfig(apiKey = "test-key"))

        viewModel.getGenre()
        advanceUntilIdle()

        assertEquals(Status.SUCCESS, viewModel.getGenres.value.status)
        assertTrue(viewModel.getGenres.value.data?.genres?.isNotEmpty() == true)
    }
}
