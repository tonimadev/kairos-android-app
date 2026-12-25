package digital.tonima.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import digital.tonima.core.database.entity.EventCategoryEntity

@Dao
interface EventCategoryDao {
    @Upsert
    suspend fun upsert(entity: EventCategoryEntity)

    @Query("SELECT * FROM event_categories")
    suspend fun getAll(): List<EventCategoryEntity>
}
