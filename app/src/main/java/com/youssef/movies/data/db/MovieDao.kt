package com.youssef.movies.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.youssef.movies.domain.models.Movie

@Dao
interface MovieDao {

    @Query("SELECT * FROM movies WHERE cachedGenreId = :genreId")
    suspend fun moviesForGenre(genreId: String): List<Movie>

    @Query("DELETE FROM movies WHERE cachedGenreId = :genreId")
    suspend fun clearGenre(genreId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMovies(movies: List<Movie>)

    @Query("SELECT * FROM movies WHERE title LIKE '%' || :query || '%'")
    suspend fun searchCached(query: String): List<Movie>

    @Query("SELECT COUNT(*) FROM movies")
    suspend fun count(): Int

    /**
     * One genre tab is refreshed at a time, so the cache never mixes two genres' pages and a
     * stale row from an earlier refresh cannot survive.
     */
    @Transaction
    suspend fun replaceGenre(genreId: String, movies: List<Movie>) {
        clearGenre(genreId)
        insertMovies(movies.map { it.copy(cachedGenreId = genreId) })
    }
}
