package digital.tonima.core.usecases

import digital.tonima.core.data.repository.CalendarRepository
import digital.tonima.core.repository.AppPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportIcsUseCaseTest {
    private val calendarRepository = mockk<CalendarRepository>(relaxed = true)
    private val appPreferencesRepository =
        mockk<AppPreferencesRepository>(relaxed = true) {
            every { getDisabledSeriesIds() } returns flowOf(emptySet())
        }

    private val useCase = ImportIcsUseCase(calendarRepository, appPreferencesRepository)

    @Test
    fun `invoke should create calendar and insert events`() =
        runTest {
            val icsContent =
                """
                BEGIN:VCALENDAR
                BEGIN:VEVENT
                UID:test
                DTSTART:20260603T103000Z
                SUMMARY:Reunião
                END:VEVENT
                END:VCALENDAR
                """.trimIndent()

            coEvery { calendarRepository.createLocalCalendar(any(), any()) } returns 99L
            coEvery {
                calendarRepository.insertEvent(
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                )
            } returns 101L

            val result = useCase(icsContent, "Meu Calendário", 0xFF0000, alarmsEnabled = true)

            assertTrue(result.isSuccess)
            coVerify(exactly = 1) {
                calendarRepository.createLocalCalendar("Meu Calendário", 0xFF0000)
            }
            coVerify(exactly = 1) {
                calendarRepository.insertEvent(99L, "Reunião", null, null, any(), match { it > 0L }, false)
            }
            coVerify(exactly = 0) {
                appPreferencesRepository.setDisabledSeriesIds(any())
            } // alarms enabled, doesn't disable
        }

    @Test
    fun `invoke should disable alarms if alarmsEnabled is false`() =
        runTest {
            val icsContent =
                """
                BEGIN:VCALENDAR
                BEGIN:VEVENT
                UID:test2
                DTSTART:20260603T103000Z
                SUMMARY:Reunião
                END:VEVENT
                END:VCALENDAR
                """.trimIndent()

            coEvery { calendarRepository.createLocalCalendar(any(), any()) } returns 99L
            coEvery {
                calendarRepository.insertEvent(any(), any(), any(), any(), any(), any(), any())
            } returns 101L

            val result = useCase(icsContent, "Meu Calendário", 0xFF0000, alarmsEnabled = false)

            assertTrue(result.isSuccess)
            coVerify(exactly = 1) { appPreferencesRepository.setDisabledSeriesIds(setOf("101")) }
        }

    @Test
    fun `content without events fails with NoEvents and creates nothing`() =
        runTest {
            val result = useCase("BEGIN:VCALENDAR\nEND:VCALENDAR", "Vazio", 0, alarmsEnabled = true)

            assertTrue(result.exceptionOrNull() is ImportIcsException.NoEvents)
            coVerify(exactly = 0) { calendarRepository.createLocalCalendar(any(), any()) }
        }

    @Test
    fun `failing to create the local calendar fails with CalendarCreationFailed`() =
        runTest {
            coEvery { calendarRepository.createLocalCalendar(any(), any()) } returns null
            val ics =
                """
                BEGIN:VCALENDAR
                BEGIN:VEVENT
                UID:test
                DTSTART:20260603T103000Z
                SUMMARY:Reunião
                END:VEVENT
                END:VCALENDAR
                """.trimIndent()

            val result = useCase(ics, "Feriados", 0, alarmsEnabled = true)

            assertTrue(result.exceptionOrNull() is ImportIcsException.CalendarCreationFailed)
        }
}
