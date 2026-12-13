package com.youssef.movies.di

import com.youssef.movies.BuildConfig
import com.youssef.movies.config.GeminiConfig
import com.youssef.movies.network.GeminiEndPoint
import com.youssef.movies.utils.GEMINI_BASE_URL
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/** Keeps the Gemini client apart from the TMDB one, which adds the TMDB key to every request. */
@Retention(AnnotationRetention.RUNTIME)
@Qualifier
annotation class GeminiClient

@Module
@InstallIn(SingletonComponent::class)
object GeminiModule {

    @Provides
    @Singleton
    @GeminiClient
    fun provideGeminiHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        // A tool round can take a while, and the answer request waits on the model's reasoning.
        .readTimeout(90, TimeUnit.SECONDS)
        // BASIC, not BODY: the request headers carry the API key and the bodies carry the prompt.
        .addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC))
        .build()

    @Provides
    @Singleton
    @GeminiClient
    fun provideGeminiRetrofit(@GeminiClient client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(GEMINI_BASE_URL)
        .addConverterFactory(GsonConverterFactory.create())
        .client(client)
        .build()

    @Provides
    @Singleton
    fun provideGeminiEndPoint(@GeminiClient retrofit: Retrofit): GeminiEndPoint =
        retrofit.create(GeminiEndPoint::class.java)

    @Provides
    @Singleton
    fun provideGeminiConfig(): GeminiConfig = GeminiConfig(
        apiKey = BuildConfig.GEMINI_API_KEY,
        model = BuildConfig.GEMINI_MODEL,
    )
}
