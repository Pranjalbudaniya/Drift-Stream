package com.drift.stream.data.profile

import com.drift.stream.data.local.db.dao.ProfileDao
import com.drift.stream.domain.repository.ActiveProfileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class ActiveProfileHolder(
    private val profileDao: ProfileDao,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ActiveProfileProvider {
    private val mutableActiveProfileId = MutableStateFlow<Long?>(null)
    override val activeProfileId: StateFlow<Long?> = mutableActiveProfileId.asStateFlow()

    suspend fun resolve(): Long? =
        withContext(ioDispatcher) {
            val targetId = (profileDao.getOwner() ?: profileDao.getLowestId())?.id
            if (targetId != null) {
                mutableActiveProfileId.value = targetId
            }
            targetId
        }

    suspend fun setActive(id: Long): Boolean =
        withContext(ioDispatcher) {
            val profile = profileDao.getById(id)
            if (profile == null) {
                false
            } else {
                mutableActiveProfileId.value = id
                profileDao.update(profile.copy(lastUsedAt = clock()))
                true
            }
        }

    fun setActiveForTest(id: Long?) {
        mutableActiveProfileId.value = id
    }
}
