package digital.tonima.core.data.usecases

import digital.tonima.core.data.repository.CalendarRepository
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.kairos.core.model.IcsSubscription
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncIcsSubscriptionUseCaseTest {
    private val okHttpClient: OkHttpClient = mockk()
    private val calendarRepository: CalendarRepository = mockk(relaxed = true)
    private val prefsRepository: AppPreferencesRepository = mockk(relaxed = true)

    private val useCase = SyncIcsSubscriptionUseCaseImpl(okHttpClient, calendarRepository, prefsRepository)

    @Test
    fun `normalizeUrl converts webcal scheme to https`() {
        assertEquals("https://example.com/cal.ics", useCase.normalizeUrl("  webcal://example.com/cal.ics  "))
        assertEquals("https://example.com/cal.ics", useCase.normalizeUrl("https://example.com/cal.ics"))
    }

    @Test
    fun `invoke rejects unsupported schemes`() =
        runTest {
            every { prefsRepository.getIcsSubscriptions() } returns flowOf(emptyList())
            val sub = IcsSubscription(id = "1", url = "ftp://example.com/cal.ics", calendarName = "Bad")

            val result = useCase(sub)

            assertTrue(result.isFailure)
        }

    @Test
    fun `invoke handles 304 Not Modified without clearing events`() =
        runTest {
            val sub =
                IcsSubscription(
                    id = "1",
                    url = "https://example.com/cal.ics",
                    calendarName = "Work",
                    calendarId = 10L,
                    lastEtag = "\"v1\"",
                )
            every { prefsRepository.getIcsSubscriptions() } returns flowOf(listOf(sub))
            stubHttpResponse(sub.url, code = 304, body = "")

            val result = useCase(sub)

            assertTrue(result.isSuccess)
            assertNull(result.getOrThrow().lastError)
            coVerify(exactly = 0) { calendarRepository.deleteEventsForCalendar(any()) }
        }

    @Test
    fun `invoke downloads ICS, inserts RRULE event, and persists subscription`() =
        runTest {
            val ics =
                """
                BEGIN:VCALENDAR
                BEGIN:VEVENT
                UID:u1
                DTSTART:20260603T100000Z
                DTEND:20260603T110000Z
                RRULE:FREQ=WEEKLY;BYDAY=MO
                SUMMARY:Weekly Sync
                END:VEVENT
                END:VCALENDAR
                """.trimIndent()
            val sub = IcsSubscription(id = "sub-1", url = "webcal://example.com/cal.ics", calendarName = "Work")
            every { prefsRepository.getIcsSubscriptions() } returns flowOf(listOf(sub))
            every { prefsRepository.getDisabledSeriesIds() } returns flowOf(emptySet())
            coEvery { calendarRepository.createLocalCalendar("Work", any()) } returns 55L
            coEvery {
                calendarRepository.insertEvent(
                    55L,
                    "Weekly Sync",
                    null,
                    null,
                    any(),
                    any(),
                    false,
                    "FREQ=WEEKLY;BYDAY=MO",
                )
            } returns 200L
            stubHttpResponse("https://example.com/cal.ics", code = 200, body = ics, etag = "\"v2\"")

            val result = useCase(sub)

            assertTrue(result.isSuccess)
            val updated = result.getOrThrow()
            assertEquals(55L, updated.calendarId)
            assertEquals("\"v2\"", updated.lastEtag)
            coVerify { prefsRepository.setIcsSubscriptions(match { it.single().calendarId == 55L }) }
        }

    private fun stubHttpResponse(
        url: String,
        code: Int,
        body: String,
        etag: String? = null,
    ) {
        val call: Call = mockk()
        val responseBuilder =
            Response.Builder()
                .request(okhttp3.Request.Builder().url(url).build())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(body.toResponseBody())
        if (etag != null) {
            responseBuilder.header("ETag", etag)
        }
        every { okHttpClient.newCall(any()) } returns call
        every { call.execute() } returns responseBuilder.build()
    }
}
