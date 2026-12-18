package digital.tonima.kairos.ui.widget

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontStyle
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.google.common.collect.ImmutableList
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import digital.tonima.core.ai.repository.DailyBriefingRepository
import digital.tonima.core.analytics.CrashReporter
import digital.tonima.core.data.usecases.GetEventsForMonthUseCase
import digital.tonima.core.delegates.ProUserProvider
import digital.tonima.core.utils.LocalizedDateTime
import digital.tonima.core.utils.localDate
import digital.tonima.kairos.MainActivity
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.Event
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import logcat.LogPriority
import logcat.logcat
import java.time.Instant.ofEpochMilli
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId.systemDefault
import androidx.glance.appwidget.action.actionStartActivity as actionStartAppWidgetActivity

class DailyBriefingWidget : GlanceAppWidget() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface DailyBriefingEntryPoint {
        fun dailyBriefingRepository(): DailyBriefingRepository

        fun getEventsForMonthUseCase(): GetEventsForMonthUseCase

        fun proUserProvider(): ProUserProvider

        fun crashReporter(): CrashReporter
    }

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val entryPoint =
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                DailyBriefingEntryPoint::class.java,
            )
        val repository = entryPoint.dailyBriefingRepository()
        val getEventsForMonth = entryPoint.getEventsForMonthUseCase()
        val proUserProvider = entryPoint.proUserProvider()

        // Buscar eventos de hoje
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        val events =
            try {
                val filteredList =
                    getEventsForMonth(YearMonth.from(today).atDay(1).toEpochDay())
                        .filter { event ->
                            event.localDate() == today && (event.isAllDay || event.endTime > now)
                        }
                        .sortedBy { it.startTime }
                        .take(3)
                ImmutableList.copyOf(filteredList)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                logcat(LogPriority.WARN) { "DailyBriefingWidget: calendar permission missing: ${e.message}" }
                ImmutableList.of()
            } catch (e: Exception) {
                entryPoint.crashReporter().recordNonFatal(e, "DailyBriefingWidget: failed to load today's events")
                ImmutableList.of()
            }

        provideContent {
            val briefing by repository.getDailyBriefing().collectAsState(initial = null)
            val isAiUser by proUserProvider.isAiUser.collectAsState()

            GlanceTheme {
                WidgetContent(briefing, events, isAiUser || briefing != null)
            }
        }
    }

    @Composable
    private fun WidgetContent(
        briefing: String?,
        events: ImmutableList<Event>,
        isPro: Boolean,
    ) {
        val context = LocalContext.current

        Column(
            modifier =
                GlanceModifier
                    .fillMaxSize()
                    .background(GlanceTheme.colors.background)
                    .padding(12.dp)
                    .clickable(actionStartActivity<MainActivity>()),
        ) {
            if (isPro) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "✨ " + context.getString(R.string.daily_briefing_title),
                        style =
                            TextStyle(
                                color = GlanceTheme.colors.primary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                    )
                }

                Spacer(modifier = GlanceModifier.height(8.dp))

                Box(
                    modifier =
                        GlanceModifier
                            .fillMaxWidth()
                            .background(GlanceTheme.colors.surface)
                            .padding(8.dp),
                ) {
                    Text(
                        text = briefing ?: context.getString(R.string.widget_no_briefing),
                        style =
                            TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontSize = 14.sp,
                            ),
                        maxLines = 4,
                    )
                }

                Spacer(modifier = GlanceModifier.height(12.dp))
            }

            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_k_monochrome),
                    contentDescription = context.getString(R.string.cd_app_logo),
                    modifier = GlanceModifier.size(18.dp),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Text(
                    text = context.getString(R.string.next_events_title),
                    style =
                        TextStyle(
                            color = GlanceTheme.colors.primary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                )
            }

            Spacer(modifier = GlanceModifier.height(4.dp))

            if (events.isNotEmpty()) {
                Column(modifier = GlanceModifier.fillMaxWidth()) {
                    events.forEach { event ->
                        EventItem(event)
                    }
                }
            } else {
                Text(
                    text = context.getString(R.string.no_more_events_today),
                    style =
                        TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 14.sp,
                            fontStyle = FontStyle.Italic,
                        ),
                )
            }
        }
    }

    @Composable
    private fun EventItem(event: Event) {
        val context = LocalContext.current
        val timeFormatter = remember(context) { LocalizedDateTime.time(context) }
        val startTime =
            ofEpochMilli(event.startTime)
                .atZone(systemDefault())
                .toLocalTime()
        val timeStr =
            if (event.isAllDay) {
                context.getString(R.string.all_day_event)
            } else {
                startTime.format(
                    timeFormatter,
                )
            }

        val openEventIntent =
            Intent(Intent.ACTION_VIEW).apply {
                data = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startTime)
            }

        Row(
            modifier =
                GlanceModifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable(actionStartAppWidgetActivity(openEventIntent)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    GlanceModifier
                        .width(4.dp)
                        .height(20.dp)
                        .background(GlanceTheme.colors.primary),
            ) {}

            Spacer(modifier = GlanceModifier.width(8.dp))

            Text(
                text = timeStr,
                style =
                    TextStyle(
                        fontSize = 14.sp,
                        color = GlanceTheme.colors.onSurfaceVariant,
                    ),
            )

            Spacer(modifier = GlanceModifier.width(8.dp))

            Text(
                text = event.title,
                style =
                    TextStyle(
                        fontSize = 14.sp,
                        color = GlanceTheme.colors.onSurface,
                        fontWeight = FontWeight.Medium,
                    ),
                maxLines = 1,
            )
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    DailyBriefingWidget().updateAll(context.applicationContext)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.WARN) { "DailyBriefingWidget: refreshAll failed: ${e.message}" }
                }
            }
        }
    }
}

class DailyBriefingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailyBriefingWidget()
}
