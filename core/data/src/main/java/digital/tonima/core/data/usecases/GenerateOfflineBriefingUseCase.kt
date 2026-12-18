package digital.tonima.core.data.usecases

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import digital.tonima.core.utils.LocalizedDateTime
import digital.tonima.core.utils.localDate
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.OfflineBriefingGenerator
import digital.tonima.kairos.core.model.OfflineBriefingStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GenerateOfflineBriefingUseCase
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val getEventsForMonthUseCase: GetEventsForMonthUseCase,
    ) {
        suspend operator fun invoke(): String =
            withContext(Dispatchers.IO) {
                val today = LocalDate.now()
                val eventsToday =
                    getEventsForMonthUseCase(YearMonth.from(today).atDay(1).toEpochDay())
                        .filter { it.localDate() == today }
                val strings =
                    OfflineBriefingStrings(
                        noEvents = context.getString(R.string.offline_briefing_no_events),
                        summaryFormat = context.getString(R.string.offline_briefing_summary),
                        firstEventFormat = context.getString(R.string.offline_briefing_first_event),
                        conflictsFormat = context.getString(R.string.offline_briefing_conflicts),
                        backToBackFormat = context.getString(R.string.offline_briefing_back_to_back),
                        allDayFormat = context.getString(R.string.offline_briefing_all_day),
                    )
                val formatter = LocalizedDateTime.time(context)
                OfflineBriefingGenerator.build(eventsToday, strings) { epochMs ->
                    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(formatter)
                }
            }
    }
