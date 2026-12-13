package com.youssef.movies

import com.youssef.movies.config.GeminiConfig
import com.youssef.movies.domain.models.AssistantAnswer
import com.youssef.movies.domain.models.Recommendation
import com.youssef.movies.domain.repository.MovieAssistant
import com.youssef.movies.presentation.fragments.assistant.AssistantViewModel
import com.youssef.movies.utils.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
class AssistantViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private class FakeAssistant(
        var emissions: List<AssistantAnswer> = listOf(
            AssistantAnswer(
                summary = "One pick",
                recommendations = listOf(
                    Recommendation(title = "Dune", year = 2021, reason = "Big screen sci-fi.", tmdbId = 438631),
                ),
            ),
        ),
        var failure: Exception? = null,
    ) : MovieAssistant {

        val questions = mutableListOf<String>()

        override fun ask(question: String): Flow<AssistantAnswer> = flow {
            questions.add(question)
            failure?.let { throw it }
            emissions.forEach { emit(it) }
        }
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
    fun `without a key the screen shows the message before any question`() = runTest(dispatcher) {
        val viewModel = AssistantViewModel(FakeAssistant(), GeminiConfig(apiKey = ""))

        val state = viewModel.state.value

        assertEquals(Status.ERROR, state.status)
        assertEquals(GeminiConfig.MISSING_KEY_MESSAGE, state.message)
    }

    @Test
    fun `a blank question asks nothing`() = runTest(dispatcher) {
        val assistant = FakeAssistant()
        val viewModel = AssistantViewModel(assistant, GeminiConfig(apiKey = "test-key"))

        viewModel.ask("   ")
        advanceUntilIdle()

        assertEquals(AssistantViewModel.EMPTY_QUESTION_MESSAGE, viewModel.state.value.message)
        assertTrue(assistant.questions.isEmpty())
    }

    @Test
    fun `an answer ends in success with the cards`() = runTest(dispatcher) {
        val viewModel = AssistantViewModel(FakeAssistant(), GeminiConfig(apiKey = "test-key"))

        viewModel.ask("something light")
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(Status.SUCCESS, state.status)
        assertEquals("Dune", state.data?.recommendations?.single()?.title)
    }

    @Test
    fun `a streamed summary shows on the screen before the cards`() = runTest(dispatcher) {
        val assistant = FakeAssistant(
            emissions = listOf(
                AssistantAnswer(summary = "Three light", streaming = true),
                AssistantAnswer(
                    summary = "Three light films",
                    recommendations = listOf(
                        Recommendation(title = "Dune", year = 2021, reason = "Big screen sci-fi.", tmdbId = 438631),
                    ),
                ),
            ),
        )
        val viewModel = AssistantViewModel(assistant, GeminiConfig(apiKey = "test-key"))

        viewModel.ask("something light")
        advanceUntilIdle()

        val state = viewModel.state.value
        // the partial answer is shown, not thrown away as empty
        assertEquals(Status.SUCCESS, state.status)
        assertEquals("Three light films", state.data?.summary)
        assertEquals("Dune", state.data?.recommendations?.single()?.title)
    }

    @Test
    fun `an empty answer is an error, not an empty screen`() = runTest(dispatcher) {
        val viewModel = AssistantViewModel(
            FakeAssistant(emissions = listOf(AssistantAnswer())),
            GeminiConfig(apiKey = "test-key"),
        )

        viewModel.ask("something light")
        advanceUntilIdle()

        assertEquals(AssistantViewModel.EMPTY_ANSWER_MESSAGE, viewModel.state.value.message)
    }

    @Test
    fun `a failure ends in error with the reason`() = runTest(dispatcher) {
        val viewModel = AssistantViewModel(
            FakeAssistant(failure = IOException("no connection")),
            GeminiConfig(apiKey = "test-key"),
        )

        viewModel.ask("something light")
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(Status.ERROR, state.status)
        assertEquals("no connection", state.message)
    }
}
