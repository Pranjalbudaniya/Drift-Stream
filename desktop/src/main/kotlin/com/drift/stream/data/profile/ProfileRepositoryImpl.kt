package com.drift.stream.data.profile

import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.data.local.db.TransactionRunner
import com.drift.stream.data.local.db.entity.ProfileEntity
import com.drift.stream.domain.model.Profile
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.DeleteResult
import com.drift.stream.domain.repository.ProfileRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private const val OWNER_PROFILE_ID = 1L
private const val OWNER_DEFAULT_NAME = "Me"

class ProfileRepositoryImpl(
    database: DriftDatabase,
    private val transactionRunner: TransactionRunner,
    private val ioDispatcher: CoroutineDispatcher,
    private val activeProfileProvider: ActiveProfileProvider,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ProfileRepository {
    private val profileDao = database.profileDao()
    private val addonDao = database.addonDao()
    private val profileAddonPrefsDao = database.profileAddonPrefsDao()
    private val progressDao = database.progressDao()
    private val libraryDao = database.libraryDao()
    private val searchHistoryDao = database.searchHistoryDao()
    private val downloadDao = database.downloadDao()

    override fun observeProfiles(): Flow<List<Profile>> =
        profileDao.observeAll().map { list ->
            list.map { it.toDomain() }
        }

    override suspend fun ensureOwnerProfile(): Profile =
        withContext(ioDispatcher) {
            transactionRunner.run {
                val count = profileDao.count()
                if (count == 0) {
                    val now = clock()
                    val entity =
                        ProfileEntity(
                            id = OWNER_PROFILE_ID,
                            name = OWNER_DEFAULT_NAME,
                            avatarColor = 0,
                            avatarEmoji = null,
                            isOwner = true,
                            needsSetup = true,
                            pinHash = null,
                            pinSalt = null,
                            pinIterations = null,
                            createdAt = now,
                            lastUsedAt = now,
                            sortOrder = 0,
                        )
                    profileDao.insert(entity)
                    entity.toDomain()
                } else {
                    profileDao.getLowestId()?.toDomain()
                        ?: error("Profiles table is not empty but no lowest id found")
                }
            }
        }

    override suspend fun get(id: Long): Profile? =
        withContext(ioDispatcher) {
            profileDao.getById(id)?.toDomain()
        }

    override suspend fun delete(id: Long): DeleteResult =
        withContext(ioDispatcher) {
            val profile = profileDao.getById(id)
            val total = profileDao.count()
            val rejection = refusalReason(profile = profile, totalCount = total)
            if (rejection != null) {
                rejection
            } else {
                transactionRunner.run {
                    profileAddonPrefsDao.deleteAllForProfile(id)
                    addonDao.deleteAllForProfile(id)
                    progressDao.deleteAllForProfile(id)
                    libraryDao.deleteAllForProfile(id)
                    searchHistoryDao.deleteAllForProfile(id)
                    downloadDao.deleteAllForProfile(id)
                    profileDao.deleteById(id)
                }
                DeleteResult.Deleted
            }
        }

    private fun refusalReason(
        profile: ProfileEntity?,
        totalCount: Int,
    ): DeleteResult? =
        when {
            profile == null -> DeleteResult.NotFound
            profile.isOwner -> DeleteResult.RefusedOwner
            totalCount <= 1 -> DeleteResult.RefusedLast
            profile.id == activeProfileProvider.activeProfileId.value -> DeleteResult.RefusedActive
            else -> null
        }
}

fun ProfileEntity.toDomain(): Profile =
    Profile(
        id = id,
        name = name,
        avatarColor = avatarColor,
        avatarEmoji = avatarEmoji,
        isOwner = isOwner,
        needsSetup = needsSetup,
        createdAt = createdAt,
        lastUsedAt = lastUsedAt,
        sortOrder = sortOrder,
        avatarCustomColor = avatarCustomColor,
        avatarPhotoStamp = avatarPhotoStamp,
        isLocked = pinHash != null,
    )
