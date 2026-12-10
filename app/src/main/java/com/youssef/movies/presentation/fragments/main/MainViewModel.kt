package com.youssef.movies.presentation.fragments.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youssef.movies.config.TmdbConfig
import com.youssef.movies.domain.models.BaseGenre
import com.youssef.movies.domain.models.BaseMovies
import com.youssef.movies.domain.repository.MainRepo
import com.youssef.movies.utils.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val mainRepo: MainRepo,
    private val config: TmdbConfig,
) : ViewModel() {

    private val _getGenres = MutableStateFlow<Resource<BaseGenre>>(Resource.loading(null))
    val getGenres: StateFlow<Resource<BaseGenre>> = _getGenres.asStateFlow()

    private val _getGenreList = MutableStateFlow<Resource<BaseMovies>>(Resource.loading(null))
    val getGenreList: StateFlow<Resource<BaseMovies>> = _getGenreList.asStateFlow()

    private val _getSearchQuery = MutableStateFlow<Resource<BaseMovies>>(Resource.loading(null))
    val getSearchQuery: StateFlow<Resource<BaseMovies>> = _getSearchQuery.asStateFlow()

    fun getGenre() = load(_getGenres) { mainRepo.getGenre() }

    fun getGenreList(listId: String) = load(_getGenreList) { mainRepo.getGenreList(listId) }

    fun getSearchQuery(query: String) = load(_getSearchQuery) { mainRepo.getSearchQuery(query) }

    /**
     * Every screen follows the same path: check the key, show loading, then either the data or a
     * readable message. Errors are caught here so a failed request never reaches the UI as a crash.
     */
    private fun <T> load(target: MutableStateFlow<Resource<T>>, source: () -> Flow<T>) {
        if (!config.hasApiKey) {
            target.value = Resource.error(null, MISSING_KEY_MESSAGE)
            return
        }
        viewModelScope.launch {
            target.value = Resource.loading(null)
            try {
                source().collect { target.value = Resource.success(it) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                target.value = Resource.error(null, failure.message ?: GENERIC_ERROR)
            }
        }
    }

    companion object {
        const val MISSING_KEY_MESSAGE =
            "No TMDB API key found. Add TMDB_API_KEY=your_key to local.properties and rebuild."
        const val GENERIC_ERROR = "Could not load movies. Check your connection and try again."
    }
}
