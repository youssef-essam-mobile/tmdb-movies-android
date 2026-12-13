package com.youssef.movies

import com.youssef.movies.data.db.MovieDao
import com.youssef.movies.domain.models.BaseGenre
import com.youssef.movies.domain.models.BaseMovies
import com.youssef.movies.domain.models.Genre
import com.youssef.movies.domain.models.Movie
import com.youssef.movies.domain.models.MovieDetails
import com.youssef.movies.network.EndPoint

fun movie(id: Int, title: String) = Movie(id = id, title = title, vote_average = 7.5)

fun moviesPage(vararg movies: Movie) = BaseMovies(
    id = 1,
    page = 1,
    results = movies.toList(),
    total_pages = 1,
    total_results = movies.size,
)

/** Endpoint that answers from memory, or fails on demand, so the repository can be tested offline. */
class FakeEndPoint(
    var genreResponse: BaseGenre = BaseGenre(genres = listOf(Genre(28, "Action"))),
    var moviesResponse: BaseMovies = moviesPage(movie(1, "Movie one")),
    var failWith: Exception? = null,
) : EndPoint {

    var detailsResponse: MovieDetails = MovieDetails(
        id = 1,
        title = "Movie one",
        overview = "A story",
        release_date = "2013-07-18",
        runtime = 112,
        vote_average = 7.5,
        poster_path = "/one.jpg",
        genres = listOf(Genre(27, "Horror")),
    )
    var similarResponse: BaseMovies = moviesPage(movie(2, "Movie two"))

    var movieCalls = 0
    var detailsCalls = 0

    override suspend fun getGenre(): BaseGenre {
        failWith?.let { throw it }
        return genreResponse
    }

    override suspend fun getGenreList(genreID: String?, currentPage: String?): BaseMovies {
        movieCalls++
        failWith?.let { throw it }
        return moviesResponse
    }

    override suspend fun searchMovie(searchQuery: String?, currentPage: String?, adult: Boolean): BaseMovies {
        failWith?.let { throw it }
        return moviesResponse
    }

    override suspend fun getMovieDetails(movieId: Int): MovieDetails {
        detailsCalls++
        failWith?.let { throw it }
        return detailsResponse
    }

    override suspend fun getSimilarMovies(movieId: Int, currentPage: String?): BaseMovies {
        failWith?.let { throw it }
        return similarResponse
    }
}

/** In-memory Room DAO. The Room annotations stay on the interface; this only stores rows. */
class FakeMovieDao : MovieDao {

    val rows = mutableListOf<Movie>()

    override suspend fun moviesForGenre(genreId: String): List<Movie> =
        rows.filter { it.cachedGenreId == genreId }

    override suspend fun clearGenre(genreId: String) {
        rows.removeAll { it.cachedGenreId == genreId }
    }

    override suspend fun insertMovies(movies: List<Movie>) {
        rows.addAll(movies)
    }

    override suspend fun searchCached(query: String): List<Movie> =
        rows.filter { it.title?.contains(query, ignoreCase = true) == true }

    override suspend fun count(): Int = rows.size
}
