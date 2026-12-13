package com.youssef.movies.di

import com.youssef.movies.data.ai.GeminiMovieAssistant
import com.youssef.movies.data.repository.MainRepoImp
import com.youssef.movies.domain.repository.MovieAssistant
import com.youssef.movies.domain.repository.MainRepo
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @ApplicationScope
    @Provides
    @Singleton
    fun provideApplicationScope(): CoroutineScope {
        return CoroutineScope(SupervisorJob())
    }


}
@InstallIn(SingletonComponent::class)
@Module
abstract class RepositoriesModule {

    @Singleton
    @Binds
    abstract fun insertUserRepo(impl: MainRepoImp): MainRepo

    @Singleton
    @Binds
    abstract fun bindMovieAssistant(impl: GeminiMovieAssistant): MovieAssistant


}





@Retention(AnnotationRetention.RUNTIME)
@Qualifier
annotation class ApplicationScope

