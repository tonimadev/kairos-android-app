package digital.tonima.core.data.usecases

import digital.tonima.core.data.database.EventChecklistDao
import digital.tonima.core.data.database.EventChecklistItemEntity
import digital.tonima.kairos.core.model.ChecklistItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ObserveEventChecklistUseCase
    @Inject
    constructor(
        private val dao: EventChecklistDao,
    ) {
        operator fun invoke(eventId: Long): Flow<List<ChecklistItem>> =
            dao.observeItems(eventId).map { list -> list.map { it.toDomain() } }
    }

@Singleton
class GetEventChecklistUseCase
    @Inject
    constructor(
        private val dao: EventChecklistDao,
    ) {
        suspend operator fun invoke(eventId: Long): List<ChecklistItem> = dao.getItems(eventId).map { it.toDomain() }
    }

@Singleton
class AddChecklistItemUseCase
    @Inject
    constructor(
        private val dao: EventChecklistDao,
    ) {
        suspend operator fun invoke(
            eventId: Long,
            text: String,
        ): Long {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return -1L
            return dao.insert(EventChecklistItemEntity(eventId = eventId, text = trimmed))
        }
    }

@Singleton
class ToggleChecklistItemUseCase
    @Inject
    constructor(
        private val dao: EventChecklistDao,
    ) {
        suspend operator fun invoke(
            itemId: Long,
            isChecked: Boolean,
        ) = dao.updateChecked(itemId, isChecked)
    }

@Singleton
class DeleteChecklistItemUseCase
    @Inject
    constructor(
        private val dao: EventChecklistDao,
    ) {
        suspend operator fun invoke(itemId: Long) = dao.delete(itemId)
    }
