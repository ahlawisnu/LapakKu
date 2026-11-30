package com.lapakku.app.di

import android.content.Context
import com.lapakku.app.data.local.LapakDao
import com.lapakku.app.data.local.LapakDatabase
import com.lapakku.app.data.local.SettingsDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LapakDatabase {
        return LapakDatabase.build(context)
    }

    @Provides
    fun provideLapakDao(database: LapakDatabase): LapakDao {
        return database.lapakDao()
    }

    @Provides
    @Singleton
    fun provideSettingsDataStore(@ApplicationContext context: Context): SettingsDataStore {
        return SettingsDataStore(context)
    }
}
