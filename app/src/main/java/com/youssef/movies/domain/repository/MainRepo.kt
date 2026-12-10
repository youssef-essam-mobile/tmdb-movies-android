package com.youssef.movies.domain.repository

import com.youssef.movies.domain.models.BaseGenre
import com.youssef.movies.domain.models.BaseMovies
import kotlinx.coroutines.flow.Flow

interface MainRepo {

    fun getGenre() : Flow<BaseGenre>

    fun getGenreList(listId : String) : Flow<BaseMovies>

    fun getSearchQuery(listId : String) : Flow<BaseMovies>
}