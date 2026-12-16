package com.drift.stream.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drift.stream.domain.model.SourceFingerprint
import com.drift.stream.domain.repository.SourceMemoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val SOURCE_MEMORY_FILE_NAME = "source_memory.preferences_pb"

@Serializable
private data class SourceMemoryEntry(
    val fp: SourceFingerprint,
    val at: Long,
)

class SourceMemoryRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : SourceMemoryRepository {
    private val json =
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

    override suspend fun get(key: String): SourceFingerprint? {
        val prefKey = stringPreferencesKey("$KEY_PREFIX$key")
        return try {
            val prefs = dataStore.data.first()
            val raw = prefs[prefKey] ?: return null
            json.decodeFromString(SourceMemoryEntry.serializer(), raw).fp
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun remember(
        key: String,
        fingerprint: SourceFingerprint,
    ) {
        val prefKey = stringPreferencesKey("$KEY_PREFIX$key")
        val entry = SourceMemoryEntry(fp = fingerprint, at = clock())
        val encoded = json.encodeToString(SourceMemoryEntry.serializer(), entry)

        dataStore.edit { prefs ->
            prefs[prefKey] = encoded
            pruneIfNeeded(prefs)
        }
    }

    override suspend fun forget(key: String) {
        val prefKey = stringPreferencesKey("$KEY_PREFIX$key")
        dataStore.edit { prefs ->
            prefs.remove(prefKey)
        }
    }

    private fun pruneIfNeeded(prefs: MutablePreferences) {
        val srcEntries = prefs.asMap().filterKeys { it.name.startsWith(KEY_PREFIX) }
        if (srcEntries.size <= MAX_ENTRIES) return

        val toRemoveCount = srcEntries.size - MAX_ENTRIES
        val sorted = srcEntries.entries.sortedBy { (_, rawValue) -> entryTimestamp(rawValue) }
        for (i in 0 until toRemoveCount) {
            prefs.remove(sorted[i].key)
        }
    }

    private fun entryTimestamp(rawValue: Any?): Long {
        val str = rawValue as? String
        if (str.isNullOrBlank()) return Long.MIN_VALUE
        return try {
            json.decodeFromString(SourceMemoryEntry.serializer(), str).at
        } catch (_: Exception) {
            Long.MIN_VALUE
        }
    }

    companion object {
        const val MAX_ENTRIES = 400
        private const val KEY_PREFIX = "src."
    }
}
