package digital.tonima.core.data.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [EventChecklistItemEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class KairosLocalDatabase : RoomDatabase() {
    abstract fun eventChecklistDao(): EventChecklistDao
}
