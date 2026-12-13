package com.youssef.movies

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.youssef.movies.network.GeminiEndPoint

/**
 * Gemini endpoint that answers from a canned list and keeps every request it was sent, so a test
 * can check what the assistant actually asked for without a key and without a network.
 */
class FakeGeminiEndPoint : GeminiEndPoint {

    private val answers = mutableListOf<() -> JsonObject>()
    val requests = mutableListOf<JsonObject>()

    fun answerWith(answer: () -> JsonObject) {
        answers.add(answer)
    }

    override suspend fun generateContent(model: String, apiKey: String, body: JsonObject): JsonObject {
        requests.add(body)
        val next = answers.removeFirstOrNull()
            ?: throw IllegalStateException("the assistant asked Gemini more times than this test allowed")
        return next()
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
