package com.youssef.movies.data.repository

import com.youssef.movies.data.db.MovieDao
import com.youssef.movies.domain.models.BaseGenre
import com.youssef.movies.domain.models.BaseMovies
import com.youssef.movies.domain.repository.MainRepo
import com.youssef.movies.network.EndPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Network first, cache second. A successful response is written to Room so the same genre still
 * opens when the phone is offline; a failed request falls back to the cached rows and only fails
 * when there is nothing cached either.
 */
@Singleton
class MainRepoImp @Inject constructor(
    private val endPoint: EndPoint,
    private val movieDao: MovieDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MainRepo {

    override fun getGenre(): Flow<BaseGenre> = flow {
        emit(withContext(ioDispatcher) { endPoint.getGenre() })
    }

    override fun getGenreList(listId: String): Flow<BaseMovies> = flow {
        var failure: Exception? = null
        val fromNetwork = runCatching { withContext(ioDispatcher) { endPoint.getGenreList(listId, FIRST_PAGE) } }
            .onSuccess { response ->
                if (response.results.isNotEmpty()) {
                    withContext(ioDispatcher) { movieDao.replaceGenre(listId, response.results) }
                }
            }
            .onFailure { failure = it as? Exception }
            .getOrNull()

        if (fromNetwork != null && fromNetwork.results.isNotEmpty()) {
            emit(fromNetwork)
            return@flow
        }

        val cached = withContext(ioDispatcher) { movieDao.moviesForGenre(listId) }
        when {
            cached.isNotEmpty() -> emit(cachedResponse(cached))
            fromNetwork != null -> emit(fromNetwork)
            // Nothing on the network and nothing in the cache: rethrow the real reason.
            failure != null -> throw failure!!
            else -> throw IllegalStateException("No movies available for this genre")
        }
    }

    override fun getSearchQuery(query: String): Flow<BaseMovies> = flow {
        val fromNetwork = runCatching { withContext(ioDispatcher) { endPoint.searchMovie(query) } }.getOrNull()
        if (fromNetwork != null) {
            emit(fromNetwork)
            return@flow
        }
        val cached = withContext(ioDispatcher) { movieDao.searchCached(query) }
        if (cached.isEmpty()) {
            throw IllegalStateException("No results for \"$query\"")
        }
        emit(cachedResponse(cached))
    }

    private fun cachedResponse(movies: List<com.youssef.movies.domain.models.Movie>) = BaseMovies(
        id = CACHE_PAGE_ID,
        page = FIRST_PAGE.toInt(),
        results = movies,
        total_pages = 1,
        total_results = movies.size,
    )

    private companion object {
        const val FIRST_PAGE = "1"
        const val CACHE_PAGE_ID = 0
    }
}
