package com.youssef.movies.ai

import com.google.gson.JsonParser

/**
 * Reads one line of Gemini's server-sent-event stream.
 *
 * Every event is a `data: {...}` line carrying the usual generateContent payload, so the only new
 * work is pulling the text fragment out of it and skipping the lines that carry nothing: blank
 * separators, the `[DONE]` marker, and chunks that hold only a finish reason.
 */
object GeminiStreamParser {

    private const val DATA_PREFIX = "data:"
    private const val DONE = "[DONE]"

    /** The text fragment in one event line, or null when the line carries none. */
    fun textDelta(line: String): String? {
        val trimmed = line.trim()
        if (!trimmed.startsWith(DATA_PREFIX)) return null
        val payload = trimmed.removePrefix(DATA_PREFIX).trim()
        if (payload.isEmpty() || payload == DONE) return null

        val response = runCatching { JsonParser.parseString(payload) }.getOrNull() ?: return null
        if (!response.isJsonObject) return null

        return response.asJsonObject.getAsJsonArray("candidates")
            ?.firstOrNull()
            ?.asJsonObject
            ?.getAsJsonObject("content")
            ?.getAsJsonArray("parts")
            ?.mapNotNull { it.asJsonObjectOrNull() }
            ?.filter { part ->
                part.get("thought")?.let { !it.isJsonNull && it.isJsonPrimitive && it.asBoolean } != true
            }
            ?.mapNotNull { part -> part.get("text")?.takeIf { it.isJsonPrimitive }?.asString }
            ?.joinToString("")
    }
}
