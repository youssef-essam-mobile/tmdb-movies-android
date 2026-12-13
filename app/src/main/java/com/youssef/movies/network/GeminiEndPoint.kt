package com.youssef.movies.network

import com.google.gson.JsonObject
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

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

    /**
     * The same call, streamed as server-sent events (`alt=sse`): every event carries a fragment of
     * the answer's text, which is what lets the screen write the summary as it is generated.
     * The body is returned unread so the caller can consume the events as they arrive.
     */
    @Streaming
    @POST("v1beta/models/{model}:streamGenerateContent")
    suspend fun streamGenerateContent(
        @Path("model") model: String,
        @Header("x-goog-api-key") apiKey: String,
        @Query("alt") alt: String,
        @Body body: JsonObject,
    ): ResponseBody
}
