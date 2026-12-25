package digital.tonima.core.ai.repository

import com.paulrybitskyi.hiltbinder.BindType
import digital.tonima.core.database.dao.EventCategoryDao
import digital.tonima.core.database.entity.EventCategoryEntity
import javax.inject.Inject
import javax.inject.Singleton

interface EventCategoryRepository {
    suspend fun setCategory(
        eventId: Long,
        category: String,
    )

    suspend fun getCategories(): Map<Long, String>
}

@Singleton
@BindType(installIn = BindType.Component.SINGLETON, to = EventCategoryRepository::class)
class EventCategoryRepositoryImpl
    @Inject
    constructor(
        private val dao: EventCategoryDao,
    ) : EventCategoryRepository {
        override suspend fun setCategory(
            eventId: Long,
            category: String,
        ) = dao.upsert(EventCategoryEntity(eventId, category))

        override suspend fun getCategories(): Map<Long, String> = dao.getAll().associate { it.eventId to it.category }
    }
