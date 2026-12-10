package com.youssef.movies.network

import com.youssef.movies.BuildConfig
import okhttp3.Interceptor
import okhttp3.Response

/**
 * TMDB takes the API key as a query parameter on every call. The key is injected once here so no
 * feature code has to remember it. When no key is configured the request goes out without one and
 * the app shows a clear message instead of a confusing 401.
 */
class QueryParameterAddInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val key = BuildConfig.TMDB_API_KEY
        val url = chain.request().url.newBuilder()
            .apply { if (key.isNotBlank()) addQueryParameter("api_key", key) }
            .addQueryParameter("language", "en-US")
            .build()

        return chain.proceed(chain.request().newBuilder().url(url).build())
    }
}
