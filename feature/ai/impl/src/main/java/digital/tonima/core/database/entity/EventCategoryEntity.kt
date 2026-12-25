package digital.tonima.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Category the assistant (or the user, through it) assigned to a calendar event. */
@Entity(tableName = "event_categories")
data class EventCategoryEntity(
    @PrimaryKey
    val eventId: Long,
    val category: String,
)
