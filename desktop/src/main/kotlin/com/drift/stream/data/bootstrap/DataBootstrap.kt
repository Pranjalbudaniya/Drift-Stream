package com.drift.stream.data.bootstrap

import com.drift.stream.data.profile.ActiveProfileHolder
import com.drift.stream.domain.repository.ProfileRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class DataBootstrap(
    private val profileRepository: ProfileRepository,
    private val activeProfileHolder: ActiveProfileHolder,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val mutex = Mutex()

    fun start() {
        scope.launch {
            ensureInitialized()
        }
    }

    suspend fun ensureInitialized() {
        withContext(ioDispatcher) {
            mutex.withLock {
                profileRepository.ensureOwnerProfile()
                activeProfileHolder.resolve()
            }
        }
    }
}
