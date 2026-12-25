package digital.tonima.core.ai.appfunctions

import android.content.Context
import androidx.appfunctions.AppFunctionDeclaration
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import digital.tonima.core.ai.usecases.BriefingResult
import digital.tonima.core.ai.usecases.GenerateDailyBriefingUseCase
import digital.tonima.core.data.usecases.CreateEventUseCase
import digital.tonima.core.data.usecases.GenerateOfflineBriefingUseCase
import digital.tonima.core.data.usecases.GetAvailableCalendarsUseCase
import digital.tonima.core.data.usecases.GetEventsForMonthUseCase
import digital.tonima.core.data.usecases.UpdateAppPreferenceUseCase
import digital.tonima.core.delegates.ProUserProvider
import digital.tonima.core.service.AlarmSchedulingWorker
import digital.tonima.core.utils.localDate
import digital.tonima.kairos.core.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/**
 * Funções do Kairos expostas para o sistema Android.
 *
 * `androidx.appfunctions` is stable at 1.0.0 (1.1.0 is still alpha). This file is the only
 * surface in the app exposed to the system, so any API change stays contained here.
 */
class KairosAppFunctions
    @Inject
    constructor(
        @ApplicationContext private val appContext: Context,
        private val createEventUseCase: CreateEventUseCase,
        private val generateDailyBriefingUseCase: GenerateDailyBriefingUseCase,
        private val getEventsForMonthUseCase: GetEventsForMonthUseCase,
        private val getAvailableCalendarsUseCase: GetAvailableCalendarsUseCase,
        private val proUserProvider: ProUserProvider,
        private val generateOfflineBriefingUseCase: GenerateOfflineBriefingUseCase,
        private val updateAppPreferenceUseCase: UpdateAppPreferenceUseCase,
    ) {
        /**
         * Cria um novo evento no calendário do usuário.
         * Use esta função quando o usuário pedir para agendar, criar ou adicionar um compromisso, reunião ou lembrete.
         *
         * @param title O título ou nome do evento (ex: "Reunião de Time").
         * @param startTime O horário de início em milissegundos desde a época (epoch millis).
         * @param endTime O horário de término em milissegundos desde a época (epoch millis).
         * Se não informado, presume-se que o evento dure 1 hora.
         * @param calendarId O identificador do calendário (use 1 como padrão se não souber).
         * Se esse calendário não existir, o evento é criado no primeiro calendário disponível.
         * @param description Notas ou detalhes adicionais sobre o compromisso.
         * @param location O local onde o evento ocorrerá (presencial ou link).
         * @param isAllDay Se verdadeiro, o evento será marcado para o dia inteiro, ignorando as horas.
         * @return O ID numérico do evento criado no banco de dados, ou -1 se falhar.
         */
        @AppFunctionDeclaration(isDescribedByKDoc = true)
        suspend fun createEvent(
            title: String,
            startTime: Long,
            endTime: Long? = null,
            calendarId: Long = 1L,
            description: String? = null,
            location: String? = null,
            isAllDay: Boolean = false,
        ): Long =
            withContext(Dispatchers.IO) {
                val trimmedTitle = title.trim()
                if (trimmedTitle.isEmpty() || startTime <= 0L) {
                    return@withContext -1L
                }
                val calculatedEndTime = endTime ?: (startTime + 3_600_000L) // +1 hour in millis
                if (calculatedEndTime <= startTime) {
                    return@withContext -1L
                }
                // The model is told to default to 1, which may not exist on this device.
                val calendars = getAvailableCalendarsUseCase()
                val targetCalendarId =
                    calendars.firstOrNull { it.id == calendarId && it.isWritable }?.id
                        ?: calendars.firstOrNull { it.isWritable }?.id
                        ?: return@withContext -1L

                createEventUseCase(
                    calendarId = targetCalendarId,
                    title = trimmedTitle,
                    description = description,
                    location = location,
                    startTime = startTime,
                    endTime = calculatedEndTime,
                    isAllDay = isAllDay,
                ) ?: -1L
            }

        /**
         * Gera e retorna um resumo inteligente dos eventos e compromissos agendados para o dia de hoje.
         * O resumo inclui informações contextuais sobre o clima e proatividade.
         *
         * @return Um texto amigável com o briefing do dia.
         */
        @AppFunctionDeclaration(isDescribedByKDoc = true)
        suspend fun getDailyBriefing(): String =
            withContext(Dispatchers.IO) {
                if (!proUserProvider.isAiUser.value) {
                    // Without the AI plan the briefing is still useful: build it offline from the calendar.
                    return@withContext generateOfflineBriefingUseCase()
                }
                val today = LocalDate.now()
                val events =
                    getEventsForMonthUseCase(
                        YearMonth.from(today).atDay(1).toEpochDay(),
                    )
                        .filter { it.localDate() == today }

                when (
                    val result =
                        generateDailyBriefingUseCase(
                            events = events,
                            languageInstruction = appContext.getString(R.string.ai_briefing_instruction),
                            wakeUpTime = null,
                            city = null,
                        )
                ) {
                    is BriefingResult.Success -> result.text
                    is BriefingResult.Cached -> result.text
                    is BriefingResult.Error -> result.message.asString(appContext)
                }
            }

        /**
         * Lista os próximos compromissos do calendário do usuário, do mais próximo ao mais distante.
         * Use esta função quando o usuário perguntar o que tem na agenda ou qual é o próximo compromisso.
         *
         * @param limit Quantidade máxima de compromissos a retornar (entre 1 e 20; padrão 5).
         * @return Um texto com um compromisso por linha (data, hora e título), ou vazio se não houver nenhum.
         */
        @AppFunctionDeclaration(isDescribedByKDoc = true)
        suspend fun getUpcomingEvents(limit: Int = DEFAULT_UPCOMING_LIMIT): String =
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val month = YearMonth.now()
                val zone = ZoneId.systemDefault()
                (
                    getEventsForMonthUseCase(month.atDay(1).toEpochDay()) +
                        getEventsForMonthUseCase(month.plusMonths(1).atDay(1).toEpochDay())
                ).distinctBy { it.id to it.startTime }
                    .filter { it.startTime >= now }
                    .sortedBy { it.startTime }
                    .take(limit.coerceIn(1, MAX_UPCOMING_LIMIT))
                    .joinToString("\n") { event ->
                        "${Instant.ofEpochMilli(event.startTime).atZone(zone).toLocalDateTime()} ${event.title}"
                    }
            }

        /**
         * Pausa todos os alarmes de eventos por um número de horas (férias, doença, descanso).
         * Use esta função quando o usuário pedir para não ser acordado ou para pausar os alarmes.
         *
         * @param hours Quantidade de horas de pausa (entre 0 e 720). Use 0 para retomar os alarmes agora.
         * @return O horário de retomada em milissegundos desde a época, ou 0 se os alarmes foram retomados.
         */
        @AppFunctionDeclaration(isDescribedByKDoc = true)
        suspend fun pauseAlarms(hours: Int): Long =
            withContext(Dispatchers.IO) {
                val clamped = hours.coerceIn(0, MAX_PAUSE_HOURS)
                val until = if (clamped == 0) null else System.currentTimeMillis() + clamped * MILLIS_PER_HOUR
                updateAppPreferenceUseCase.setPauseUntilEpochMillis(until)
                if (WorkManager.isInitialized()) {
                    val request = OneTimeWorkRequestBuilder<AlarmSchedulingWorker>().build()
                    WorkManager.getInstance(appContext).enqueueUniqueWork(
                        RESCHEDULE_ALARMS_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        request,
                    )
                }
                until ?: 0L
            }

        private companion object {
            const val DEFAULT_UPCOMING_LIMIT = 5
            const val MAX_UPCOMING_LIMIT = 20
            const val MAX_PAUSE_HOURS = 24 * 30
            const val MILLIS_PER_HOUR = 3_600_000L
            const val RESCHEDULE_ALARMS_WORK_NAME = "reschedule-alarms-ai"
        }
    }
