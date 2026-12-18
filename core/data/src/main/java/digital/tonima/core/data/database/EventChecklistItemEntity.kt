package digital.tonima.core.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import digital.tonima.kairos.core.model.ChecklistItem

@Entity(
    tableName = "event_checklist_items",
    indices = [Index("eventId")],
)
data class EventChecklistItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val eventId: Long,
    val text: String,
    val isChecked: Boolean = false,
) {
    fun toDomain(): ChecklistItem =
        ChecklistItem(
            id = id,
            eventId = eventId,
            text = text,
            isChecked = isChecked,
        )

    companion object {
        fun fromDomain(item: ChecklistItem): EventChecklistItemEntity =
            EventChecklistItemEntity(
                id = item.id,
                eventId = item.eventId,
                text = item.text,
                isChecked = item.isChecked,
            )
    }
}
