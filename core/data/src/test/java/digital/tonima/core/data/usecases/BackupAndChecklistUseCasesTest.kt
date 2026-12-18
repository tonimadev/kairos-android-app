package digital.tonima.core.data.usecases

import digital.tonima.core.data.database.EventChecklistDao
import digital.tonima.core.data.database.EventChecklistItemEntity
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.core.repository.RawAppPreferences
import digital.tonima.kairos.core.model.ChecklistItem
import digital.tonima.kairos.core.model.KairosBackupCodec
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupAndChecklistUseCasesTest {
    private val prefsRepo: AppPreferencesRepository = mockk(relaxed = true)
    private val checklistDao: EventChecklistDao = mockk(relaxed = true)

    @Test
    fun `ExportBackupUseCase and ImportBackupUseCase round-trip preferences and checklists`() =
        runTest {
            every { prefsRepo.observeAllPreferences() } returns
                flowOf(
                    RawAppPreferences(
                        isGlobalAlarmEnabled = true,
                        vibrateOnly = false,
                        allDayAlarmsEnabled = true,
                        allDayAlarmHour = 8,
                        alarmOffsetMinutes = 15L,
                        isLocationAlarmEnabled = false,
                        preferredTransportMode = "driving",
                        enabledCalendarIds = emptySet(),
                        snoozeTimeMinutes = 10,
                        autostartSuggestionDismissed = false,
                        disabledEventIds = emptySet(),
                        disabledSeriesIds = emptySet(),
                        vibrateOnlyEventIds = emptySet(),
                        exactAlarmPermissionSkipped = false,
                        fullScreenIntentPermissionSkipped = false,
                        skipWeekendsEnabled = true,
                        autoDismissMinutes = 10,
                        isTemperatureInCelsius = true,
                        isAutoJoinEnabled = false,
                        isAutoFocusModeEnabled = false,
                        isLiveCountdownEnabled = true,
                        isMeetingEndGuardEnabled = true,
                        meetingEndGuardMinutes = 5,
                        isWearWristOnlyAlarmEnabled = true,
                        isAutomationIntentsEnabled = true,
                    ),
                )
            coEvery { checklistDao.getAllItems() } returns
                listOf(EventChecklistItemEntity(id = 1L, eventId = 42L, text = "Badge", isChecked = true))

            val exportUseCase = ExportBackupUseCase(prefsRepo, checklistDao)
            val json = exportUseCase()
            val decoded = KairosBackupCodec.decode(json)
            assertTrue(decoded.isSuccess)
            assertEquals(15L, decoded.getOrThrow().alarmOffsetMinutes)
            assertEquals(listOf(ChecklistItem(1L, 42L, "Badge", true)), decoded.getOrThrow().checklists)

            val importUseCase = ImportBackupUseCase(prefsRepo, checklistDao)
            val result = importUseCase(json)
            assertTrue(result.isSuccess)
            coVerify { prefsRepo.setAlarmOffsetMinutes(15L) }
            coVerify { prefsRepo.setLiveCountdownEnabled(true) }
            coVerify { checklistDao.clearAll() }
            coVerify { checklistDao.insertAll(any()) }
        }

    @Test
    fun `AddChecklistItemUseCase ignores blank text and inserts trimmed text`() =
        runTest {
            coEvery { checklistDao.insert(any()) } returns 7L
            val addUseCase = AddChecklistItemUseCase(checklistDao)

            assertEquals(-1L, addUseCase(10L, "   "))
            assertEquals(7L, addUseCase(10L, "  Laptop charger  "))
            coVerify {
                checklistDao.insert(match { it.eventId == 10L && it.text == "Laptop charger" })
            }
        }
}
