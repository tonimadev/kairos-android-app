package digital.tonima.core.data.usecases

import com.paulrybitskyi.hiltbinder.BindType
import digital.tonima.core.data.repository.CalendarRepository
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.core.utils.IcsParser
import digital.tonima.kairos.core.model.IcsSubscription
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import logcat.LogPriority
import logcat.logcat
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

interface SyncIcsSubscriptionUseCase {
    suspend operator fun invoke(subscription: IcsSubscription): Result<IcsSubscription>

    fun normalizeUrl(rawUrl: String): String
}

@BindType(installIn = BindType.Component.SINGLETON, to = SyncIcsSubscriptionUseCase::class)
@Singleton
class SyncIcsSubscriptionUseCaseImpl
    @Inject
    constructor(
        private val okHttpClient: OkHttpClient,
        private val calendarRepository: CalendarRepository,
        private val appPreferencesRepository: AppPreferencesRepository,
    ) : SyncIcsSubscriptionUseCase {
        override fun normalizeUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            return if (trimmed.startsWith("webcal://", ignoreCase = true)) {
                "https://" + trimmed.substring("webcal://".length)
            } else {
                trimmed
            }
        }

        override suspend fun invoke(subscription: IcsSubscription): Result<IcsSubscription> =
            withContext(Dispatchers.IO) {
                try {
                    val normalizedUrl = normalizeUrl(subscription.url)
                    val uri = URI(normalizedUrl)
                    val scheme = uri.scheme?.lowercase()
                    require(scheme == "http" || scheme == "https") {
                        "Unsupported URL scheme: $scheme"
                    }

                    val requestBuilder = Request.Builder().url(normalizedUrl)
                    subscription.lastEtag?.let { requestBuilder.header("If-None-Match", it) }

                    val response = okHttpClient.newCall(requestBuilder.build()).execute()
                    response.use { res ->
                        val now = System.currentTimeMillis()
                        if (res.code == HTTP_NOT_MODIFIED) {
                            val updated = subscription.copy(lastSyncedAt = now, lastError = null)
                            persistSubscriptionUpdate(updated)
                            return@withContext Result.success(updated)
                        }
                        if (!res.isSuccessful) {
                            val errorMsg = "HTTP ${res.code}"
                            persistSubscriptionUpdate(subscription.copy(lastError = errorMsg))
                            return@withContext Result.failure(IllegalStateException(errorMsg))
                        }

                        val bodyBytes = res.body?.bytes() ?: ByteArray(0)
                        require(bodyBytes.size <= MAX_ICS_BYTES) { "ICS feed exceeds 5 MB limit" }
                        val content = bodyBytes.toString(Charsets.UTF_8)
                        val parsedEvents = IcsParser.parseIcsWithMetadata(content)
                        check(parsedEvents.isNotEmpty()) { "No events found in ICS feed" }

                        val calendarId = resolveCalendarId(subscription)
                        val disabledToAdd = mutableSetOf<String>()
                        for (parsed in parsedEvents) {
                            val ev = parsed.event
                            val insertedId =
                                calendarRepository.insertEvent(
                                    calendarId = calendarId,
                                    title = ev.title,
                                    description = parsed.description,
                                    location = ev.location,
                                    startTime = ev.startTime,
                                    endTime = ev.endTime,
                                    isAllDay = ev.isAllDay,
                                    rrule = parsed.rrule,
                                )
                            if (insertedId != null && !subscription.alarmsEnabled) {
                                disabledToAdd.add(insertedId.toString())
                            }
                        }

                        if (disabledToAdd.isNotEmpty()) {
                            val currentDisabled =
                                appPreferencesRepository.getDisabledSeriesIds().firstOrNull().orEmpty()
                            appPreferencesRepository.setDisabledSeriesIds(currentDisabled + disabledToAdd)
                        }

                        val updated =
                            subscription.copy(
                                url = normalizedUrl,
                                calendarId = calendarId,
                                lastSyncedAt = now,
                                lastEtag = res.header("ETag") ?: subscription.lastEtag,
                                lastError = null,
                            )
                        persistSubscriptionUpdate(updated)
                        Result.success(updated)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.WARN) { "ICS sync failed for ${subscription.calendarName}: ${e.message}" }
                    persistSubscriptionUpdate(subscription.copy(lastError = e.message ?: "Sync failed"))
                    Result.failure(e)
                }
            }

        private suspend fun resolveCalendarId(subscription: IcsSubscription): Long {
            if (subscription.calendarId > 0L) {
                calendarRepository.deleteEventsForCalendar(subscription.calendarId)
                return subscription.calendarId
            }
            return calendarRepository.createLocalCalendar(subscription.calendarName, subscription.color)
                ?: throw IllegalStateException("Could not create local calendar")
        }

        private suspend fun persistSubscriptionUpdate(updated: IcsSubscription) {
            val current = appPreferencesRepository.getIcsSubscriptions().first()
            val next =
                if (current.any { it.id == updated.id }) {
                    current.map { if (it.id == updated.id) updated else it }
                } else {
                    current + updated
                }
            appPreferencesRepository.setIcsSubscriptions(next)
        }

        private companion object {
            const val HTTP_NOT_MODIFIED = 304
            const val MAX_ICS_BYTES = 5 * 1024 * 1024
        }
    }
