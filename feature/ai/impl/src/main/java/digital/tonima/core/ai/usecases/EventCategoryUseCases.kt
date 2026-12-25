package digital.tonima.core.ai.usecases

import digital.tonima.core.ai.repository.EventCategoryRepository
import javax.inject.Inject

class SetEventCategoryUseCase
    @Inject
    constructor(
        private val repository: EventCategoryRepository,
    ) {
        /** Returns false when the id is not a calendar event id or the category is blank. */
        suspend operator fun invoke(
            eventId: String,
            category: String,
        ): Boolean {
            val id = eventId.trim().toLongOrNull()
            val name = category.trim()
            if (id == null || name.isEmpty()) return false
            repository.setCategory(id, name)
            return true
        }
    }

class GetEventCategoriesUseCase
    @Inject
    constructor(
        private val repository: EventCategoryRepository,
    ) {
        suspend operator fun invoke(): Map<Long, String> = repository.getCategories()
    }
