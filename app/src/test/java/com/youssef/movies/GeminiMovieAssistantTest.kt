package com.youssef.movies

import com.youssef.movies.ai.AssistantResponseParser
import com.youssef.movies.ai.AssistantTools
import com.youssef.movies.ai.TmdbToolExecutor
import com.youssef.movies.config.GeminiConfig
import com.youssef.movies.data.ai.GeminiMovieAssistant
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/**
 * The whole assistant loop, with both HTTP clients faked: what the model asks for is what TMDB is
 * asked for, the answer comes back as cards, and every failure is a readable message.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class GeminiMovieAssistantTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private fun assistant(
        gemini: FakeGeminiEndPoint,
        api: FakeEndPoint = FakeEndPoint(),
        config: GeminiConfig = GeminiConfig(apiKey = "test-key", model = "test-model"),
    ) = GeminiMovieAssistant(gemini, TmdbToolExecutor(api, dispatcher), config, dispatcher)

    @Test
    fun `a tool call is executed and its result goes back to the model`() = runTest {
        val api = FakeEndPoint(
            moviesResponse = moviesPage(
                movie(138843, "The Conjuring").copy(
                    release_date = "2013-07-18",
                    poster_path = "/conjuring.jpg",
                    overview = "Paranormal investigators Ed and Lorraine Warren work to help a family.",
                ),
            ),
        )
        val gemini = FakeGeminiEndPoint()
        gemini.answerWith {
            geminiResponse(functionCallPart(AssistantTools.SEARCH_MOVIES, """{"query":"The Conjuring"}"""))
        }
        gemini.answerWith { geminiResponse(textPart("I found it.")) }
        gemini.answerWith {
            geminiResponse(
                textPart(
                    """{"summary":"Light horror for the family.","recommendations":[
                        {"title":"The Conjuring","year":2013,"reason":"Scares without gore.","tmdb_id":138843}]}""",
                ),
            )
        }

        val answer = assistant(gemini, api).ask("اقترحلي فيلم رعب خفيف أشوفه مع العيلة").toList().single()

        // 1: the tool round, 2: the model's follow-up, 3: the structured answer
        assertEquals(3, gemini.requests.size)

        val declarations = gemini.requests[0].getAsJsonArray("tools")[0].asJsonObject
            .getAsJsonArray("functionDeclarations")
        assertEquals(3, declarations.size())

        val toolResponse = gemini.requests[1].partAt(content = 2, part = 0).getAsJsonObject("functionResponse")
        assertEquals(AssistantTools.SEARCH_MOVIES, toolResponse.get("name").asString)
        assertEquals("call-1", toolResponse.get("id").asString)
        val toolRows = toolResponse.getAsJsonObject("response").getAsJsonArray("results")
        assertEquals("The Conjuring", toolRows[0].asJsonObject.get("title").asString)

        val finalRequest = gemini.requests[2]
        assertEquals(
            "application/json",
            finalRequest.getAsJsonObject("generationConfig").get("responseMimeType").asString,
        )
        assertFalse(finalRequest.has("tools"))

        val card = answer.recommendations.single()
        assertEquals("The Conjuring", card.title)
        assertEquals(2013, card.year)
        assertEquals("Scares without gore.", card.reason)
        // Poster and rating are TMDB's, not the model's
        assertEquals("/conjuring.jpg", card.posterPath)
        assertEquals(7.5, card.voteAverage!!, 0.001)
        assertEquals(listOf(AssistantTools.SEARCH_MOVIES), answer.toolsUsed)
        assertEquals("Light horror for the family.", answer.summary)
    }

    @Test
    fun `the model's own turn is echoed back with its thought signature`() = runTest {
        val gemini = FakeGeminiEndPoint()
        gemini.answerWith {
            geminiResponse(
                functionCallPart(AssistantTools.SEARCH_MOVIES, """{"query":"Dune"}""", thoughtSignature = "sig-123"),
            )
        }
        gemini.answerWith { geminiResponse(textPart("ok")) }
        gemini.answerWith { geminiResponse(textPart("""{"summary":"s","recommendations":[]}""")) }

        assistant(gemini).ask("something like Dune").toList()

        assertEquals("sig-123", gemini.requests[1].partAt(content = 1, part = 0).get("thoughtSignature").asString)
    }

    @Test
    fun `without a key nothing is sent to Gemini`() = runTest {
        val gemini = FakeGeminiEndPoint()

        val failure = runCatching {
            assistant(gemini, config = GeminiConfig(apiKey = "")).ask("anything").toList()
        }.exceptionOrNull()

        assertEquals(GeminiConfig.MISSING_KEY_MESSAGE, failure?.message)
        assertTrue(gemini.requests.isEmpty())
    }

    @Test
    fun `an HTTP error is reported with Gemini's own message`() = runTest {
        val gemini = FakeGeminiEndPoint()
        gemini.answerWith {
            throw HttpException(
                Response.error<com.google.gson.JsonObject>(
                    400,
                    """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}"""
                        .toResponseBody("application/json".toMediaType()),
                ),
            )
        }

        val failure = runCatching { assistant(gemini).ask("anything").toList() }.exceptionOrNull()

        assertTrue(failure?.message.orEmpty().contains("API key not valid"))
        assertTrue(failure?.message.orEmpty().contains("400"))
    }

    @Test
    fun `an answer the app cannot read becomes a clear message`() = runTest {
        val gemini = FakeGeminiEndPoint()
        gemini.answerWith { geminiResponse(textPart("I have no idea.")) }
        gemini.answerWith { geminiResponse(textPart("I have no idea.")) }

        val failure = runCatching { assistant(gemini).ask("anything").toList() }.exceptionOrNull()

        assertEquals(AssistantResponseParser.UNREADABLE_ANSWER, failure?.message)
    }

    @Test
    fun `the tool loop stops after the round limit`() = runTest {
        val gemini = FakeGeminiEndPoint()
        repeat(GeminiMovieAssistant.MAX_TOOL_ROUNDS) {
            gemini.answerWith {
                geminiResponse(functionCallPart(AssistantTools.SEARCH_MOVIES, """{"query":"Dune"}"""))
            }
        }
        gemini.answerWith { geminiResponse(textPart("""{"summary":"s","recommendations":[]}""")) }

        val answer = assistant(gemini).ask("anything").toList().single()

        assertEquals(GeminiMovieAssistant.MAX_TOOL_ROUNDS + 1, gemini.requests.size)
        assertEquals(0, answer.recommendations.size)
    }
}
