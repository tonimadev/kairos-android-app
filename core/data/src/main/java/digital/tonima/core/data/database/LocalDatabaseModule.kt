package digital.tonima.core.data.database

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LocalDatabaseModule {
    @Provides
    @Singleton
    fun provideKairosLocalDatabase(
        @ApplicationContext context: Context,
    ): KairosLocalDatabase =
        Room.databaseBuilder(
            context,
            KairosLocalDatabase::class.java,
            "kairos_local_database",
        ).build()

    @Provides
    fun provideEventChecklistDao(db: KairosLocalDatabase): EventChecklistDao = db.eventChecklistDao()
}
