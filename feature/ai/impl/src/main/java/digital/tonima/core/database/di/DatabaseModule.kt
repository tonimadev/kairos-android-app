package digital.tonima.core.database.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import digital.tonima.core.database.AppDatabase
import digital.tonima.core.database.dao.ChatHistoryDao
import digital.tonima.core.database.dao.EventCategoryDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideAppDatabase(
        @ApplicationContext context: Context,
    ): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "kairos_database",
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()
    }

    private val MIGRATION_1_2 =
        object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `conversations` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)",
                )
                db.execSQL("DROP TABLE IF EXISTS `chat_history`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chat_history` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`conversationId` INTEGER NOT NULL, " +
                        "`role` TEXT NOT NULL, `type` TEXT NOT NULL, `content` TEXT, " +
                        "`functionName` TEXT, `functionArgsOrResponse` TEXT, " +
                        "`timestamp` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`conversationId`) REFERENCES `conversations`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chat_history_conversationId` " +
                        "ON `chat_history` (`conversationId`)",
                )
            }
        }

    private val MIGRATION_2_3 =
        object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `event_categories` (" +
                        "`eventId` INTEGER PRIMARY KEY NOT NULL, " +
                        "`category` TEXT NOT NULL)",
                )
            }
        }

    @Provides
    fun provideEventCategoryDao(appDatabase: AppDatabase): EventCategoryDao {
        return appDatabase.eventCategoryDao()
    }

    @Provides
    fun provideChatHistoryDao(appDatabase: AppDatabase): ChatHistoryDao {
        return appDatabase.chatHistoryDao()
    }
}
