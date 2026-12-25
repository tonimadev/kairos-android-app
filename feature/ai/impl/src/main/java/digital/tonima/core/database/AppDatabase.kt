package digital.tonima.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import digital.tonima.core.database.dao.ChatHistoryDao
import digital.tonima.core.database.dao.EventCategoryDao
import digital.tonima.core.database.entity.ChatHistoryEntity
import digital.tonima.core.database.entity.ConversationEntity
import digital.tonima.core.database.entity.EventCategoryEntity

@Database(
    entities = [ConversationEntity::class, ChatHistoryEntity::class, EventCategoryEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatHistoryDao(): ChatHistoryDao

    abstract fun eventCategoryDao(): EventCategoryDao
}
