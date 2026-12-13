package com.youssef.movies.ai

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.youssef.movies.domain.models.AssistantAnswer
import com.youssef.movies.domain.models.Recommendation

/**
 * Turns the model's structured answer into cards.
 *
 * The response schema makes JSON likely, but the answer still arrives as text: a stray code fence
 * or a sentence before the object must not take the screen down.
 */
object AssistantResponseParser {

    class FormatException(message: String) : Exception(message)

    fun parse(rawText: String): AssistantAnswer {
        val answer = jsonObjectIn(rawText)
            ?: throw FormatException(UNREADABLE_ANSWER)

        val recommendations = answer.get("recommendations")
            ?.takeIf { it.isJsonArray }
            ?.asJsonArray
            ?.mapNotNull { it.asJsonObjectOrNull() }
            ?.mapNotNull { recommendation(it) }
            .orEmpty()

        return AssistantAnswer(
            summary = answer.get("summary").asStringOrNull()?.trim()?.takeIf { it.isNotEmpty() },
            recommendations = recommendations,
        )
    }

    private fun recommendation(item: JsonObject): Recommendation? {
        val title = item.get("title").asStringOrNull()?.trim()
        if (title.isNullOrEmpty()) return null
        return Recommendation(
            title = title,
            year = item.get("year").asIntOrNull()?.takeIf { it > 0 },
            reason = item.get("reason").asStringOrNull()?.trim().orEmpty(),
            tmdbId = item.get("tmdb_id").asIntOrNull()?.takeIf { it > 0 },
        )
    }

    /** Finds the JSON object in the answer even when the model wrapped it in prose or a code fence. */
    private fun jsonObjectIn(rawText: String): JsonObject? {
        val text = rawText.trim().replace("```json", " ").replace("```", " ")
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { JsonParser.parseString(text.substring(start, end + 1)) }
            .getOrNull()
            .asJsonObjectOrNull()
    }

    const val UNREADABLE_ANSWER =
        "The assistant answered in a format the app could not read. Try asking again."
}

internal fun JsonElement?.asJsonObjectOrNull(): JsonObject? =
    if (this != null && isJsonObject) asJsonObject else null

internal fun JsonElement?.asStringOrNull(): String? =
    if (this != null && isJsonPrimitive && asJsonPrimitive.isString) asString else null

internal fun JsonElement?.asIntOrNull(): Int? {
    if (this == null || isJsonNull || !isJsonPrimitive) return null
    val primitive = asJsonPrimitive
    return when {
        primitive.isNumber -> primitive.asInt
        primitive.isString -> primitive.asString.trim().toIntOrNull()
        else -> null
    }
}
