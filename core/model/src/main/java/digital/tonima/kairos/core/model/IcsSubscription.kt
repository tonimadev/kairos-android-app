package digital.tonima.kairos.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class IcsSubscription(
    val id: String,
    val url: String,
    val calendarName: String,
    val calendarId: Long = -1L,
    val color: Int = DEFAULT_CALENDAR_COLOR,
    val alarmsEnabled: Boolean = true,
    val syncIntervalHours: Int = DEFAULT_SYNC_INTERVAL_HOURS,
    val lastSyncedAt: Long = 0L,
    val lastEtag: String? = null,
    val lastError: String? = null,
) {
    companion object {
        const val DEFAULT_CALENDAR_COLOR = 0xFF2196F3.toInt()
        const val DEFAULT_SYNC_INTERVAL_HOURS = 6
    }
}

object IcsSubscriptionCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeList(subscriptions: List<IcsSubscription>): String = json.encodeToString(subscriptions)

    fun decodeList(raw: String?): List<IcsSubscription> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<IcsSubscription>>(raw)
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
    }
}
