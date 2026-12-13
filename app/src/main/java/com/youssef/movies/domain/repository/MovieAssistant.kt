package com.youssef.movies.domain.repository

import com.youssef.movies.domain.models.AssistantAnswer
import kotlinx.coroutines.flow.Flow

interface MovieAssistant {

    /** Answers one free-text request. The flow throws with a readable message when it cannot. */
    fun ask(question: String): Flow<AssistantAnswer>
}
