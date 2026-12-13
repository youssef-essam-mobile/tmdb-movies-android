package com.youssef.movies.presentation.fragments.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youssef.movies.config.GeminiConfig
import com.youssef.movies.domain.models.AssistantAnswer
import com.youssef.movies.domain.repository.MovieAssistant
import com.youssef.movies.utils.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Same shape as [com.youssef.movies.presentation.fragments.main.MainViewModel]: a
 * `StateFlow<Resource<T>>` the fragment collects, and every failure turned into a readable message
 * instead of an exception reaching the screen.
 */
@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val assistant: MovieAssistant,
    private val config: GeminiConfig,
) : ViewModel() {

    // Idle is a success with no data: nothing is loading, nothing failed, no answer yet.
    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<Resource<AssistantAnswer>> = _state.asStateFlow()

    private fun initialState(): Resource<AssistantAnswer> =
        if (config.hasApiKey) Resource.success(null) else Resource.error(null, GeminiConfig.MISSING_KEY_MESSAGE)

    fun ask(question: String) {
        if (!config.hasApiKey) {
            _state.value = Resource.error(null, GeminiConfig.MISSING_KEY_MESSAGE)
            return
        }
        val prompt = question.trim()
        if (prompt.isEmpty()) {
            _state.value = Resource.error(null, EMPTY_QUESTION_MESSAGE)
            return
        }
        viewModelScope.launch {
            _state.value = Resource.loading(null)
            try {
                assistant.ask(prompt).collect { answer ->
                    // A streamed summary arrives before the cards do, so only the finished answer
                    // can be judged empty.
                    _state.value = if (!answer.streaming && answer.recommendations.isEmpty() &&
                        answer.summary.isNullOrBlank()
                    ) {
                        Resource.error(null, EMPTY_ANSWER_MESSAGE)
                    } else {
                        Resource.success(answer)
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                _state.value = Resource.error(null, failure.message ?: GENERIC_ERROR)
            }
        }
    }

    companion object {
        const val EMPTY_QUESTION_MESSAGE = "Type what you want to watch first."
        const val EMPTY_ANSWER_MESSAGE = "The assistant did not find a movie for that. Try rewording it."
        const val GENERIC_ERROR = "The assistant could not answer. Check your connection and try again."
    }
}
