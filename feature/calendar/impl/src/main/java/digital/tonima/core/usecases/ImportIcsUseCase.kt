package digital.tonima.core.usecases

import digital.tonima.core.data.repository.CalendarRepository
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.core.utils.IcsParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import logcat.LogPriority
import logcat.logcat
import javax.inject.Inject

/** Failures the UI explains to the user; anything else is reported as a generic import error. */
sealed class ImportIcsException(message: String) : Exception(message) {
    class NoEvents : ImportIcsException("No events found in the ICS content")

    class CalendarCreationFailed : ImportIcsException("Could not create the local calendar")
}

class ImportIcsUseCase
    @Inject
    constructor(
        private val calendarRepository: CalendarRepository,
        private val appPreferencesRepository: AppPreferencesRepository,
    ) {
        suspend operator fun invoke(
            content: String,
            calendarName: String,
            color: Int,
            alarmsEnabled: Boolean,
        ): Result<Unit> =
            withContext(Dispatchers.IO) {
                try {
                    val parsedEvents = IcsParser.parseIcsWithMetadata(content)
                    if (parsedEvents.isEmpty()) return@withContext Result.failure(ImportIcsException.NoEvents())

                    val calendarId =
                        calendarRepository.createLocalCalendar(calendarName, color)
                            ?: return@withContext Result.failure(ImportIcsException.CalendarCreationFailed())

                    val disabledSeriesToAdd = mutableSetOf<String>()
                    for (parsed in parsedEvents) {
                        val event = parsed.event
                        val insertedId =
                            calendarRepository.insertEvent(
                                calendarId = calendarId,
                                title = event.title,
                                description = parsed.description,
                                location = event.location,
                                startTime = event.startTime,
                                endTime = event.endTime,
                                isAllDay = event.isAllDay,
                                rrule = parsed.rrule,
                            )

                        if (insertedId != null && !alarmsEnabled) {
                            disabledSeriesToAdd.add(insertedId.toString())
                        }
                    }

                    if (disabledSeriesToAdd.isNotEmpty()) {
                        val currentDisabled =
                            appPreferencesRepository.getDisabledSeriesIds().firstOrNull().orEmpty()
                        appPreferencesRepository.setDisabledSeriesIds(currentDisabled + disabledSeriesToAdd)
                    }

                    Result.success(Unit)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.ERROR) { "ICS import failed: ${e.message}" }
                    Result.failure(e)
                }
            }
    }
