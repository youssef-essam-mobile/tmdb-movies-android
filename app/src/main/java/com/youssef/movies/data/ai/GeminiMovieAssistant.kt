package com.youssef.movies.data.ai

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.youssef.movies.ai.AssistantResponseParser
import com.youssef.movies.ai.AssistantSchema
import com.youssef.movies.ai.AssistantTools
import com.youssef.movies.ai.GeminiErrors
import com.youssef.movies.ai.GeminiStreamParser
import com.youssef.movies.ai.PartialJsonSummary
import com.youssef.movies.ai.TmdbToolExecutor
import com.youssef.movies.ai.asJsonObjectOrNull
import com.youssef.movies.ai.stringOrNull
import com.youssef.movies.config.GeminiConfig
import com.youssef.movies.domain.models.AssistantAnswer
import com.youssef.movies.domain.models.Movie
import com.youssef.movies.domain.models.Recommendation
import com.youssef.movies.domain.repository.MovieAssistant
import com.youssef.movies.network.GeminiEndPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The assistant: the model decides which TMDB tools to call, this class runs them, and the answer
 * comes back as structured JSON that is streamed to the screen.
 *
 * One round is one Gemini request. A round that asks for tools is answered with the tool output and
 * the conversation continues; when the model stops asking, a final streamed request with
 * `responseMimeType: application/json` and the answer schema produces the summary and the cards.
 * Splitting it that way keeps the tool loop simple and means the JSON request never has to compete
 * with function calling in the same call.
 *
 * The streamed request is the same JSON answer as before, read as it is generated: the summary
 * field is pulled out of the partial JSON on every event and emitted so the screen can write it,
 * and the finished text is parsed into cards at the end. One request, one answer, nothing extra.
 */
@Singleton
class GeminiMovieAssistant @Inject constructor(
    private val gemini: GeminiEndPoint,
    private val tools: TmdbToolExecutor,
    private val config: GeminiConfig,
    private val ioDispatcher: CoroutineDispatcher,
) : MovieAssistant {

    override fun ask(question: String): Flow<AssistantAnswer> = flow {
        if (!config.hasApiKey) throw IllegalStateException(GeminiConfig.MISSING_KEY_MESSAGE)
        val prompt = question.trim()
        if (prompt.isEmpty()) throw IllegalStateException(EMPTY_QUESTION)

        val contents = JsonArray().apply { add(textContent(ROLE_USER, prompt)) }
        val moviesById = LinkedHashMap<Int, Movie>()
        val usedTools = mutableListOf<String>()

        var round = 0
        while (round < MAX_TOOL_ROUNDS) {
            val content = firstContent(callGemini(contents, withTools = true))
            val calls = functionCalls(content)
            if (calls.isEmpty()) break

            // Echo the model's own turn back unchanged: Gemini 3 attaches a thought signature to a
            // function call, and a part rebuilt from the fields we happen to know would drop it.
            contents.add(content)

            val responses = JsonArray()
            for (call in calls) {
                val functionCall = call.getAsJsonObject("functionCall")
                val name = functionCall.stringOrNull("name").orEmpty()
                val arguments = functionCall.getAsJsonObject("args") ?: JsonObject()
                val execution = tools.execute(name, arguments)
                execution.movies.forEach { movie -> movie.id?.let { moviesById[it] = movie } }
                usedTools.add(name)
                responses.add(functionResponsePart(functionCall, execution.payload))
            }
            contents.add(JsonObject().apply {
                addProperty("role", ROLE_USER)
                add("parts", responses)
            })
            round++
        }

        val streamed = openAnswerStream(contents)
        val partial = PartialJsonSummary()
        var written = ""
        try {
            val source = streamed.source()
            while (true) {
                val line = withContext(ioDispatcher) { source.readUtf8Line() } ?: break
                val delta = GeminiStreamParser.textDelta(line) ?: continue
                if (delta.isEmpty()) continue
                partial.append(delta)
                val soFar = partial.summary
                if (soFar.length > written.length) {
                    written = soFar
                    emit(AssistantAnswer(summary = soFar, streaming = true))
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (io: IOException) {
            throw IllegalStateException(NETWORK_MESSAGE, io)
        } finally {
            runCatching { streamed.close() }
        }

        val answer = AssistantResponseParser.parse(partial.rawText)
        emit(
            answer.copy(
                recommendations = enrich(answer.recommendations, moviesById),
                toolsUsed = usedTools.distinct(),
                streaming = false,
            ),
        )
    }

    /**
     * Poster, overview and rating come from the TMDB rows the tools returned, never from the model,
     * so a card cannot show a poster for a movie that does not exist.
     */
    private fun enrich(
        recommendations: List<Recommendation>,
        moviesById: Map<Int, Movie>,
    ): List<Recommendation> = recommendations.map { recommendation ->
        val movie = recommendation.tmdbId?.let { moviesById[it] }
        recommendation.copy(
            posterPath = movie?.poster_path,
            overview = movie?.overview,
            voteAverage = movie?.vote_average,
        )
    }

    private suspend fun openAnswerStream(contents: JsonArray) = try {
        withContext(ioDispatcher) {
            gemini.streamGenerateContent(config.model, config.apiKey, STREAM_ALT, answerRequest(contents))
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (http: HttpException) {
        throw IllegalStateException(GeminiErrors.describe(http.code(), errorBodyOf(http)), http)
    } catch (io: IOException) {
        throw IllegalStateException(NETWORK_MESSAGE, io)
    }

    private suspend fun callGemini(contents: JsonArray, withTools: Boolean): JsonObject = try {
        withContext(ioDispatcher) {
            gemini.generateContent(config.model, config.apiKey, request(contents, withTools))
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (http: HttpException) {
        throw IllegalStateException(GeminiErrors.describe(http.code(), errorBodyOf(http)), http)
    } catch (io: IOException) {
        throw IllegalStateException(NETWORK_MESSAGE, io)
    }

    private fun errorBodyOf(http: HttpException): String? =
        runCatching { http.response()?.errorBody()?.string() }.getOrNull()

    private fun request(contents: JsonArray, withTools: Boolean): JsonObject {
        val requestContents = JsonArray().apply { contents.forEach { add(it) } }
        if (!withTools) requestContents.add(textContent(ROLE_USER, STRUCTURED_ANSWER_INSTRUCTION))
        return JsonObject().apply {
            add("contents", requestContents)
            add("systemInstruction", JsonObject().apply {
                add("parts", JsonArray().apply { add(textPart(SYSTEM_INSTRUCTION)) })
            })
            if (withTools) {
                add("tools", JsonArray().apply {
                    add(JsonObject().apply { add("functionDeclarations", AssistantTools.declarations()) })
                })
            } else {
                add("generationConfig", JsonObject().apply {
                    addProperty("responseMimeType", "application/json")
                    add("responseSchema", AssistantSchema.answerSchema())
                    addProperty("temperature", 0.4)
                })
            }
        }
    }

    /** The answer request: the same conversation, no tools, JSON out, plus the JSON instruction. */
    private fun answerRequest(contents: JsonArray): JsonObject = request(contents, withTools = false)

    /** The content of the first candidate, or a readable reason why Gemini did not answer. */
    private fun firstContent(response: JsonObject): JsonObject {
        val candidate = response.getAsJsonArray("candidates")?.firstOrNull()?.asJsonObject
        candidate?.getAsJsonObject("content")?.let { return it }

        val blocked = response.getAsJsonObject("promptFeedback")?.get("blockReason")?.asString
        val finished = candidate?.get("finishReason")?.asString
        throw IllegalStateException(
            when {
                !blocked.isNullOrEmpty() -> "Gemini blocked this request ($blocked). Try wording it differently."
                !finished.isNullOrEmpty() -> "Gemini stopped before answering ($finished). Try again."
                else -> EMPTY_RESPONSE
            },
        )
    }

    private fun functionCalls(content: JsonObject): List<JsonObject> =
        content.getAsJsonArray("parts")
            ?.mapNotNull { it.asJsonObjectOrNull() }
            ?.filter { it.get("functionCall")?.isJsonObject == true }
            .orEmpty()

    private fun functionResponsePart(functionCall: JsonObject, payload: JsonObject) = JsonObject().apply {
        add("functionResponse", JsonObject().apply {
            functionCall.stringOrNull("name")?.let { addProperty("name", it) }
            functionCall.stringOrNull("id")?.let { addProperty("id", it) }
            add("response", payload)
        })
    }

    private fun textContent(role: String, text: String) = JsonObject().apply {
        addProperty("role", role)
        add("parts", JsonArray().apply { add(textPart(text)) })
    }

    private fun textPart(text: String) = JsonObject().apply { addProperty("text", text) }

    companion object {
        /** Enough rounds for search, then details, then a similar lookup, with one to spare. */
        const val MAX_TOOL_ROUNDS = 4
        private const val ROLE_USER = "user"
        private const val STREAM_ALT = "sse"

        const val EMPTY_QUESTION = "Type what you want to watch first."
        const val NETWORK_MESSAGE = "Could not reach Gemini. Check your connection and try again."
        const val EMPTY_RESPONSE = "Gemini returned an empty answer. Try again."

        const val SYSTEM_INSTRUCTION =
            "You are the movie assistant inside a TMDB app. Answer the user's request by calling the " +
                "TMDB tools: every movie you recommend must come from a tool result, and you must never " +
                "invent a title or an id. Call search_movies to find the exact title, movie_details when " +
                "you need the genre, runtime or rating, and similar_movies when the user asks for " +
                "something in the mood of another movie. Then pick at most three movies and say why each " +
                "one fits. Answer in the language the user wrote in."

        const val STRUCTURED_ANSWER_INSTRUCTION =
            "Return the final answer as JSON that matches the response schema: a short summary and up to " +
                "three recommendations. Use only movies that appear in the tool results above, copy each " +
                "title and tmdb_id exactly from those results, and write the reason in the user's language."
    }
}
