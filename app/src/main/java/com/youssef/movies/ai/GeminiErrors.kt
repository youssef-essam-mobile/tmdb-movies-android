package com.youssef.movies.ai

import com.google.gson.JsonParser

/**
 * Turns Gemini's error response into a sentence the screen can show.
 *
 * A wrong key, a retired model name and a rate limit all come back as HTTP errors with a JSON body;
 * showing the body's own message is far more useful than "HTTP 400".
 */
object GeminiErrors {

    fun describe(code: Int, body: String?): String {
        val detail = messageIn(body)
        return when (code) {
            400 -> "Gemini rejected the request (400)${detail?.let { ": $it" }.orEmpty()}"
            401, 403 -> "Gemini refused the API key ($code)${detail?.let { ": $it" }.orEmpty()}. " +
                "Check GEMINI_API_KEY in local.properties."
            404 -> "Gemini does not know that model ($code)${detail?.let { ": $it" }.orEmpty()}. " +
                "Check GEMINI_MODEL in local.properties."
            429 -> "Gemini's rate limit is reached. Wait a minute and try again."
            in 500..599 -> "Gemini is having trouble ($code). Try again in a moment."
            else -> "Gemini request failed ($code)${detail?.let { ": $it" }.orEmpty()}"
        }
    }

    /** Reads `{"error":{"message":"..."}}` without trusting the shape: anything else gives null. */
    private fun messageIn(body: String?): String? {
        if (body.isNullOrBlank()) return null
        return runCatching {
            JsonParser.parseString(body)
                .takeIf { it.isJsonObject }
                ?.asJsonObject
                ?.getAsJsonObject("error")
                ?.get("message")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }
}
