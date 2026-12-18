package digital.tonima.core.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EventChecklistDao {
    @Query("SELECT * FROM event_checklist_items WHERE eventId = :eventId ORDER BY id ASC")
    fun observeItems(eventId: Long): Flow<List<EventChecklistItemEntity>>

    @Query("SELECT * FROM event_checklist_items WHERE eventId = :eventId ORDER BY id ASC")
    suspend fun getItems(eventId: Long): List<EventChecklistItemEntity>

    @Query("SELECT * FROM event_checklist_items ORDER BY eventId ASC, id ASC")
    suspend fun getAllItems(): List<EventChecklistItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: EventChecklistItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<EventChecklistItemEntity>)

    @Query("UPDATE event_checklist_items SET isChecked = :isChecked WHERE id = :id")
    suspend fun updateChecked(
        id: Long,
        isChecked: Boolean,
    )

    @Query("DELETE FROM event_checklist_items WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM event_checklist_items")
    suspend fun clearAll()
}
