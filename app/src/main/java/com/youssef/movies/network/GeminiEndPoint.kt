package com.youssef.movies.network

import com.google.gson.JsonObject
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * One call to Gemini's generateContent.
 *
 * The request and the response stay JSON objects on purpose: the assistant echoes the model's own
 * turns back to it (a function call carries a thought signature on Gemini 3, and a rebuilt turn
 * would drop it), so a typed model that only knows the fields this app uses would break the
 * conversation.
 */
interface GeminiEndPoint {

    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Header("x-goog-api-key") apiKey: String,
        @Body body: JsonObject,
    ): JsonObject
}
