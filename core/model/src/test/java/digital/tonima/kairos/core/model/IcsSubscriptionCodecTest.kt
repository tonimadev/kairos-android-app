package digital.tonima.kairos.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class IcsSubscriptionCodecTest {
    @Test
    fun `encodeList and decodeList round-trip and handle invalid JSON`() {
        val subs =
            listOf(
                IcsSubscription(
                    id = "sub-1",
                    url = "https://example.com/cal.ics",
                    calendarName = "Holidays",
                    calendarId = 42L,
                    syncIntervalHours = 12,
                    lastSyncedAt = 999_000L,
                    lastEtag = "\"abc\"",
                ),
            )
        assertEquals(subs, IcsSubscriptionCodec.decodeList(IcsSubscriptionCodec.encodeList(subs)))
        assertEquals(emptyList<IcsSubscription>(), IcsSubscriptionCodec.decodeList(null))
        assertEquals(emptyList<IcsSubscription>(), IcsSubscriptionCodec.decodeList("corrupt"))
    }
}
