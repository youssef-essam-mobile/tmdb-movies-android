package com.youssef.movies

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.youssef.movies.network.GeminiEndPoint
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Gemini endpoint that answers from canned lists and keeps every request it was sent, so a test
 * can check what the assistant actually asked for without a key and without a network.
 */
class FakeGeminiEndPoint : GeminiEndPoint {

    private val answers = mutableListOf<() -> JsonObject>()
    private val streams = mutableListOf<() -> String>()

    /** The requests that asked for a whole answer at once (the tool rounds). */
    val requests = mutableListOf<JsonObject>()

    /** The requests that asked for the streamed answer (the last round). */
    val streamRequests = mutableListOf<JsonObject>()

    fun answerWith(answer: () -> JsonObject) {
        answers.add(answer)
    }

    /** [sse] is the whole event stream the fake will serve for one streamed request. */
    fun streamWith(sse: () -> String) {
        streams.add(sse)
    }

    override suspend fun generateContent(model: String, apiKey: String, body: JsonObject): JsonObject {
        requests.add(body)
        val next = answers.removeFirstOrNull()
            ?: throw IllegalStateException("the assistant asked Gemini for a whole answer more times than this test allowed")
        return next()
    }

    override suspend fun streamGenerateContent(
        model: String,
        apiKey: String,
        alt: String,
        body: JsonObject,
    ): ResponseBody {
        streamRequests.add(body)
        val next = streams.removeFirstOrNull()
            ?: throw IllegalStateException("the assistant opened a stream more times than this test allowed")
        return next().toResponseBody("text/event-stream".toMediaType())
    }
}

/** A generateContent response with one candidate carrying the given parts. */
fun geminiResponse(vararg parts: JsonObject): JsonObject = JsonObject().apply {
    add("candidates", JsonArray().apply {
        add(JsonObject().apply {
            add("content", JsonObject().apply {
                addProperty("role", "model")
                add("parts", JsonArray().apply { parts.forEach { add(it) } })
            })
            addProperty("finishReason", "STOP")
        })
    })
}

/** One server-sent event carrying a text fragment, shaped the way Gemini sends it. */
fun sse(text: String): String = "data: " + geminiResponse(textPart(text)).toString() + "\n\n"

fun textPart(text: String): JsonObject = JsonObject().apply { addProperty("text", text) }

fun functionCallPart(
    name: String,
    argsJson: String,
    id: String = "call-1",
    thoughtSignature: String? = null,
): JsonObject = JsonObject().apply {
    add("functionCall", JsonObject().apply {
        addProperty("name", name)
        add("args", jsonObject(argsJson))
        addProperty("id", id)
    })
    thoughtSignature?.let { addProperty("thoughtSignature", it) }
}

fun jsonObject(json: String): JsonObject = JsonParser.parseString(json).asJsonObject

/** The part at [part] of the content at [content] in a recorded generateContent request. */
fun JsonObject.partAt(content: Int, part: Int): JsonObject =
    getAsJsonArray("contents")[content].asJsonObject
        .getAsJsonArray("parts")[part].asJsonObject
