package com.drift.stream.data.local.prefs

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.drift.stream.domain.repository.AppStateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

const val APP_STATE_FILE_NAME = "app_state.preferences_pb"

class AppStateRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
) : AppStateRepository {
    override val defaultAddonsSeededProfiles: Flow<Set<Long>> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException || exception is CorruptionException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }.map { prefs ->
                val stringSet = prefs[DEFAULT_ADDONS_SEEDED_PROFILES_KEY] ?: emptySet()
                stringSet.mapNotNull { it.toLongOrNull() }.toSet()
            }.distinctUntilChanged()

    override suspend fun markDefaultAddonsSeeded(profileId: Long) {
        dataStore.edit { prefs ->
            val current = prefs[DEFAULT_ADDONS_SEEDED_PROFILES_KEY] ?: emptySet()
            prefs[DEFAULT_ADDONS_SEEDED_PROFILES_KEY] = current + profileId.toString()
        }
    }

    private companion object {
        val DEFAULT_ADDONS_SEEDED_PROFILES_KEY = stringSetPreferencesKey("default_addons_seeded_profiles")
    }
}
