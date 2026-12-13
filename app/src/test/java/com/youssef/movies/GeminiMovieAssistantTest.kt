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
 * asked for, the answer streams to the screen and ends as cards, and every failure is a readable
 * message.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class GeminiMovieAssistantTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private fun assistant(
        gemini: FakeGeminiEndPoint,
        api: FakeEndPoint = FakeEndPoint(),
        config: GeminiConfig = GeminiConfig(apiKey = "test-key", model = "test-model"),
    ) = GeminiMovieAssistant(gemini, TmdbToolExecutor(api, dispatcher), config, dispatcher)

    private fun conjuringEndPoint() = FakeEndPoint(
        moviesResponse = moviesPage(
            movie(138843, "The Conjuring").copy(
                release_date = "2013-07-18",
                poster_path = "/conjuring.jpg",
                overview = "Paranormal investigators Ed and Lorraine Warren work to help a family.",
            ),
        ),
    )

    @Test
    fun `a tool call is executed and its result goes back to the model`() = runTest {
        val gemini = FakeGeminiEndPoint()
        gemini.answerWith {
            geminiResponse(functionCallPart(AssistantTools.SEARCH_MOVIES, """{"query":"The Conjuring"}"""))
        }
        gemini.answerWith { geminiResponse(textPart("I found it.")) }
        gemini.streamWith {
            sse(
                """{"summary":"Light horror for the family.","recommendations":[
                    {"title":"The Conjuring","year":2013,"reason":"Scares without gore.","tmdb_id":138843}]}""",
            )
        }

        val answer = assistant(gemini, conjuringEndPoint())
            .ask("اقترحلي فيلم رعب خفيف أشوفه مع العيلة")
            .toList()
            .last()

        // two tool rounds, then one streamed answer
        assertEquals(2, gemini.requests.size)
        assertEquals(1, gemini.streamRequests.size)

        val declarations = gemini.requests[0].getAsJsonArray("tools")[0].asJsonObject
            .getAsJsonArray("functionDeclarations")
        assertEquals(3, declarations.size())

        val toolResponse = gemini.requests[1].partAt(content = 2, part = 0).getAsJsonObject("functionResponse")
        assertEquals(AssistantTools.SEARCH_MOVIES, toolResponse.get("name").asString)
        assertEquals("call-1", toolResponse.get("id").asString)
        val toolRows = toolResponse.getAsJsonObject("response").getAsJsonArray("results")
        assertEquals("The Conjuring", toolRows[0].asJsonObject.get("title").asString)

        // the streamed request is the JSON one, and it carries no tools
        val streamRequest = gemini.streamRequests[0]
        assertEquals(
            "application/json",
            streamRequest.getAsJsonObject("generationConfig").get("responseMimeType").asString,
        )
        assertFalse(streamRequest.has("tools"))

        val card = answer.recommendations.single()
        assertEquals("The Conjuring", card.title)
        assertEquals(2013, card.year)
        assertEquals("Scares without gore.", card.reason)
        // Poster and rating are TMDB's, not the model's
        assertEquals("/conjuring.jpg", card.posterPath)
        assertEquals(7.5, card.voteAverage!!, 0.001)
        assertEquals(listOf(AssistantTools.SEARCH_MOVIES), answer.toolsUsed)
        assertEquals("Light horror for the family.", answer.summary)
        assertFalse(answer.streaming)
    }

    @Test
    fun `the summary streams in pieces before the cards arrive`() = runTest {
        val gemini = FakeGeminiEndPoint()
        gemini.answerWith {
            geminiResponse(functionCallPart(AssistantTools.SEARCH_MOVIES, """{"query":"The Conjuring"}"""))
        }
        gemini.answerWith { geminiResponse(textPart("done")) }
        gemini.streamWith {
            sse("{\"summary\":\"Three ") +
                sse("light films") +
                sse("\",\"recommendations\":[{\"title\":\"The Conjuring\",\"year\":2013," +
                    "\"reason\":\"Scares without gore.\",\"tmdb_id\":138843}]}")
        }

        val emissions = assistant(gemini, conjuringEndPoint()).ask("something light").toList()

        assertTrue("expected the pieces and then the answer", emissions.size >= 3)

        val pieces = emissions.dropLast(1)
        assertTrue(pieces.all { it.streaming })
        assertTrue(pieces.all { it.recommendations.isEmpty() })
        assertEquals("Three ", pieces.first().summary)
        assertEquals("Three light films", pieces.last().summary)
        // the screen only ever gets longer text, never a rewrite of what it already showed
        assertEquals(
            pieces.map { it.summary.orEmpty().length }.sorted(),
            pieces.map { it.summary.orEmpty().length },
        )

        val final = emissions.last()
        assertFalse(final.streaming)
        assertEquals("Three light films", final.summary)
        assertEquals("/conjuring.jpg", final.recommendations.single().posterPath)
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
        gemini.streamWith { sse("""{"summary":"s","recommendations":[]}""") }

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
        assertTrue(gemini.streamRequests.isEmpty())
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
        gemini.streamWith { sse("I have no idea.") }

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
        gemini.streamWith { sse("""{"summary":"s","recommendations":[]}""") }

        val answer = assistant(gemini).ask("anything").toList().last()

        assertEquals(GeminiMovieAssistant.MAX_TOOL_ROUNDS, gemini.requests.size)
        assertEquals(1, gemini.streamRequests.size)
        assertEquals(0, answer.recommendations.size)
    }
}
