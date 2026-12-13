package com.youssef.movies.network


import com.youssef.movies.domain.models.BaseGenre
import com.youssef.movies.domain.models.BaseMovies
import com.youssef.movies.domain.models.MovieDetails
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query


interface EndPoint {


    @GET("genre/movie/list")
   suspend fun getGenre( ): BaseGenre


    @GET("genre/{genre_id}/movies?")
    suspend fun getGenreList(@Path("genre_id") genreID: String?, @Query("page") currentPage: String?): BaseMovies

    @GET("search/movie?")
    suspend fun searchMovie(@Query("query") searchQuery: String?, @Query("page") currentPage: String?="1",@Query("include_adult") adult :Boolean=false): BaseMovies


    @GET("movie/{movie_id}")
    suspend fun getMovieDetails(@Path("movie_id") movieId: Int): MovieDetails

    @GET("movie/{movie_id}/similar")
    suspend fun getSimilarMovies(@Path("movie_id") movieId: Int, @Query("page") currentPage: String? = "1"): BaseMovies

}