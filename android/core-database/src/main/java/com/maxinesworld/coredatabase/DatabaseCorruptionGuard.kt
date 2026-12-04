package com.maxinesworld.coredatabase

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

private val Context.dbHealthDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "db_health_prefs")

/**
 * Classifies the on-disk database before Room opens it.
 *
 * Only a confirmed corruption may quarantine a file. A lock, full disk, or I/O
 * error is UNKNOWN: renaming there would destroy a recoverable database.
 */
object DatabaseCorruptionGuard {

    const val DB_NAME = "maxines_world.db"
    private const val QUARANTINE_SUFFIX = ".corrupt-"
    private val QUARANTINED_AT = longPreferencesKey("db_quarantined_at")

    enum class Outcome {
        HEALTHY,
        MISSING,
        CORRUPT_QUARANTINED,
        CORRUPT_KEPT_LOW_SPACE,
        UNKNOWN_ERROR,
    }

    suspend fun checkAndQuarantine(context: Context): Outcome = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath(DB_NAME)
        if (!dbFile.exists()) return@withContext Outcome.MISSING
        when (classify(dbFile)) {
            Classification.HEALTHY -> Outcome.HEALTHY
            Classification.UNKNOWN -> Outcome.UNKNOWN_ERROR
            Classification.CORRUPT -> quarantine(context, dbFile)
        }
    }

    /** Leaves room for the quarantined copy; never rename into a likely-full volume. */
    internal fun hasSpaceForQuarantine(dbSize: Long, usableSpace: Long): Boolean =
        usableSpace >= dbSize * 2L

    private fun classify(dbFile: File): Classification = try {
        SQLiteDatabase.openDatabase(
            dbFile.path,
            null,
            SQLiteDatabase.OPEN_READONLY,
        ).use { db ->
            db.rawQuery("PRAGMA quick_check(1)", null).use { cursor ->
                if (cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)) {
                    Classification.HEALTHY
                } else {
                    Classification.CORRUPT
                }
            }
        }
    } catch (_: SQLiteDatabaseCorruptException) {
        Classification.CORRUPT
    } catch (_: SQLiteException) {
        // Locked, out of space, or an I/O failure: let Room report it normally.
        Classification.UNKNOWN
    } catch (_: Exception) {
        Classification.UNKNOWN
    }

    private suspend fun quarantine(context: Context, dbFile: File): Outcome {
        val usable = dbFile.parentFile?.usableSpace ?: 0L
        if (!hasSpaceForQuarantine(dbFile.length(), usable)) {
            return Outcome.CORRUPT_KEPT_LOW_SPACE
        }
        val stamp = System.currentTimeMillis()
        val quarantineName = dbFile.name + QUARANTINE_SUFFIX + stamp
        if (!dbFile.renameTo(File(dbFile.parentFile, quarantineName))) {
            return Outcome.UNKNOWN_ERROR
        }
        listOf("-wal", "-shm").forEach { suffix ->
            val source = File(dbFile.path + suffix)
            if (source.exists()) {
                source.renameTo(File(source.path + QUARANTINE_SUFFIX + stamp))
            }
        }
        context.dbHealthDataStore.edit { prefs -> prefs[QUARANTINED_AT] = stamp }
        return Outcome.CORRUPT_QUARANTINED
    }

    /** Null when no quarantine has happened; epoch millis of the kept copy otherwise. */
    suspend fun quarantinedAt(context: Context): Long? =
        context.dbHealthDataStore.data.first()[QUARANTINED_AT]

    /** Test/support hook. Never call from production UI. */
    suspend fun clearQuarantineFlag(context: Context) {
        context.dbHealthDataStore.edit { prefs -> prefs.remove(QUARANTINED_AT) }
    }

    private enum class Classification { HEALTHY, CORRUPT, UNKNOWN }
}
