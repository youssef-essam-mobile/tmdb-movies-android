package com.youssef.movies.ai

import com.google.gson.JsonArray
import com.google.gson.JsonObject

/**
 * The JSON schema of the model's final answer, sent as `generationConfig.responseSchema` so the
 * answer comes back as data the screen can draw as cards instead of prose it would have to parse.
 *
 * Types are the uppercase names the API's Schema enum uses.
 */
object AssistantSchema {

    const val TYPE_STRING = "STRING"
    const val TYPE_INTEGER = "INTEGER"
    const val TYPE_OBJECT = "OBJECT"
    const val TYPE_ARRAY = "ARRAY"

    fun answerSchema(): JsonObject = objectSchema(
        properties = listOf(
            "summary" to property(
                TYPE_STRING,
                "One or two sentences answering the request, in the language the user wrote in.",
            ),
            "recommendations" to JsonObject().apply {
                addProperty("type", TYPE_ARRAY)
                addProperty("description", "Up to three movies, best first. Empty only when nothing fits.")
                add("items", objectSchema(
                    properties = listOf(
                        "title" to property(TYPE_STRING, "The movie title exactly as the TMDB tool returned it."),
                        "year" to property(TYPE_INTEGER, "Release year as a number, or 0 when TMDB has no date."),
                        "reason" to property(TYPE_STRING, "Why this movie fits the request, in the user's language."),
                        "tmdb_id" to property(TYPE_INTEGER, "The TMDB id copied from a tool result. Never invented."),
                    ),
                    required = listOf("title", "year", "reason", "tmdb_id"),
                ))
            },
        ),
        required = listOf("summary", "recommendations"),
    )

    private fun objectSchema(properties: List<Pair<String, JsonObject>>, required: List<String>) =
        JsonObject().apply {
            addProperty("type", TYPE_OBJECT)
            add("properties", JsonObject().apply { properties.forEach { (name, schema) -> add(name, schema) } })
            add("required", JsonArray().apply { required.forEach { add(it) } })
            add("propertyOrdering", JsonArray().apply { properties.forEach { (name, _) -> add(name) } })
        }

    private fun property(type: String, description: String) = JsonObject().apply {
        addProperty("type", type)
        addProperty("description", description)
    }
}
