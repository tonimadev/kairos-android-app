package digital.tonima.kairos.core.model

import kotlinx.serialization.Serializable

@Serializable
data class ChecklistItem(
    val id: Long = 0L,
    val eventId: Long,
    val text: String,
    val isChecked: Boolean = false,
)
