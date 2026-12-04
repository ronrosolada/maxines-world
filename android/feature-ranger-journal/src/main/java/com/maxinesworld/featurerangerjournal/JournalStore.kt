package com.maxinesworld.featurerangerjournal

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Persistence contract for the Ranger Journal. */
interface JournalStore {
    suspend fun entries(childId: String): List<JournalEntry>

    /**
     * True when the stored journal cannot be decoded. Writers must refuse to
     * save in this state: overwriting the raw value would destroy every memory
     * the child ever captured (T3.6).
     */
    suspend fun needsRepair(childId: String): Boolean
    suspend fun add(entry: JournalEntry): Boolean
    suspend fun delete(childId: String, entryId: String): Boolean
    suspend fun setFavorite(childId: String, entryId: String, favorite: Boolean): Boolean
}

private val Context.rangerJournalDataStore: DataStore<Preferences> by preferencesDataStore(name = "ranger_journal")

private const val CORRUPT_BACKUP_PREFIX = "journal_corrupt_backup_"

/**
 * DataStore-backed store: one Preferences key per child holding the whole
 * journal as an encoded JSON array. Survives restarts; no Room migration
 * surface is touched.
 */
class DataStoreJournalStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) : JournalStore {

    constructor(context: Context) : this(context.rangerJournalDataStore)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val listSerializer = ListSerializer(JournalEntry.serializer())

    private fun keyFor(childId: String) = stringPreferencesKey("journal_$childId")

    override suspend fun entries(childId: String): List<JournalEntry> {
        val key = keyFor(childId)
        val raw = dataStore.data.first()[key] ?: return emptyList()
        val decoded = decode(raw)
        if (decoded.isFailure) {
            backupCorrupt(raw)
            return emptyList()
        }
        return decoded.getOrThrow().sortedByDescending { it.takenAtEpochMillis }
    }

    override suspend fun needsRepair(childId: String): Boolean {
        val raw = dataStore.data.first()[keyFor(childId)] ?: return false
        return decode(raw).isFailure
    }

    override suspend fun add(entry: JournalEntry): Boolean {
        val key = keyFor(entry.childId)
        var written = false
        dataStore.edit { prefs ->
            val raw = prefs[key]
            val decoded = decode(raw)
            if (decoded.isFailure) {
                backupCorruptIn(prefs, raw.orEmpty())
                return@edit
            }
            val current = decoded.getOrThrow()
            if (current.any { it.id == entry.id }) {
                // Already saved: report success without rewriting the payload.
                written = true
                return@edit
            }
            prefs[key] = json.encodeToString(listSerializer, current + entry)
            written = true
        }
        return written
    }

    override suspend fun delete(childId: String, entryId: String): Boolean {
        val key = keyFor(childId)
        var written = false
        dataStore.edit { prefs ->
            val raw = prefs[key]
            val decoded = decode(raw)
            if (decoded.isFailure) {
                backupCorruptIn(prefs, raw.orEmpty())
                return@edit
            }
            prefs[key] = json.encodeToString(
                listSerializer,
                decoded.getOrThrow().filterNot { it.id == entryId },
            )
            written = true
        }
        return written
    }

    override suspend fun setFavorite(childId: String, entryId: String, favorite: Boolean): Boolean {
        val key = keyFor(childId)
        var written = false
        dataStore.edit { prefs ->
            val raw = prefs[key]
            val decoded = decode(raw)
            if (decoded.isFailure) {
                backupCorruptIn(prefs, raw.orEmpty())
                return@edit
            }
            prefs[key] = json.encodeToString(
                listSerializer,
                decoded.getOrThrow().map { if (it.id == entryId) it.copy(isFavorite = favorite) else it },
            )
            written = true
        }
        return written
    }

    private suspend fun backupCorrupt(raw: String) {
        dataStore.edit { prefs -> backupCorruptIn(prefs, raw) }
    }

    /** Keeps the exact broken payload without ever replacing an earlier copy. */
    private fun backupCorruptIn(prefs: MutablePreferences, raw: String) {
        if (raw.isBlank()) return
        val alreadyBackedUp = prefs.asMap().entries.any { (key, value) ->
            key.name.startsWith(CORRUPT_BACKUP_PREFIX) && value == raw
        }
        if (alreadyBackedUp) return
        var suffix = System.currentTimeMillis()
        while (prefs.asMap().keys.any { it.name == CORRUPT_BACKUP_PREFIX + suffix }) suffix++
        prefs[stringPreferencesKey(CORRUPT_BACKUP_PREFIX + suffix)] = raw
    }

    private fun decode(raw: String?): Result<List<JournalEntry>> {
        if (raw.isNullOrBlank()) return Result.success(emptyList())
        return runCatching { json.decodeFromString(listSerializer, raw) }
    }
}

/** In-memory store for unit tests. */
class InMemoryJournalStore : JournalStore {
    private val byChild = mutableMapOf<String, MutableList<JournalEntry>>()

    override suspend fun entries(childId: String): List<JournalEntry> =
        byChild[childId].orEmpty().sortedByDescending { it.takenAtEpochMillis }

    override suspend fun needsRepair(childId: String): Boolean = false

    override suspend fun add(entry: JournalEntry): Boolean {
        val list = byChild.getOrPut(entry.childId) { mutableListOf() }
        if (list.none { it.id == entry.id }) list += entry
        return true
    }

    override suspend fun delete(childId: String, entryId: String): Boolean {
        byChild[childId]?.removeAll { it.id == entryId }
        return true
    }

    override suspend fun setFavorite(childId: String, entryId: String, favorite: Boolean): Boolean {
        val list = byChild[childId] ?: return true
        val index = list.indexOfFirst { it.id == entryId }
        if (index >= 0) list[index] = list[index].copy(isFavorite = favorite)
        return true
    }
}
