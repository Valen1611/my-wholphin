package com.github.damontecres.wholphin.recommendations.di

import android.content.Context
import androidx.room.Room
import com.github.damontecres.wholphin.recommendations.cache.LibraryCacheDao
import com.github.damontecres.wholphin.recommendations.cache.RecommendationsDatabase
import com.github.damontecres.wholphin.recommendations.profile.ProfileDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RecommendationsModule {
    @Provides
    @Singleton
    fun recommendationsDatabase(
        @ApplicationContext context: Context,
    ): RecommendationsDatabase =
        Room
            .databaseBuilder(context, RecommendationsDatabase::class.java, "recommendations")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    @Singleton
    fun libraryCacheDao(db: RecommendationsDatabase): LibraryCacheDao = db.libraryCacheDao()

    @Provides
    @Singleton
    fun profileDao(db: RecommendationsDatabase): ProfileDao = db.profileDao()
}
