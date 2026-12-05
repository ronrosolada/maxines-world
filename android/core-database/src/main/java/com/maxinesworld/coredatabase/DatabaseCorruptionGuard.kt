package com.maxinesworld.coredatabase

import android.content.Context
import android.database.DatabaseErrorHandler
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
 * Nothing here may delete, rename, or recreate the file: a database that looks
 * corrupt still holds Maxine's progress. A confirmed corruption marks the
 * install recovery-required and the app shows a recovery screen instead of the
 * child UI. A lock, full disk, or I/O error is UNKNOWN — Room reports it
 * normally.
 */
object DatabaseCorruptionGuard {

    const val DB_NAME = "maxines_world.db"
    private val RECOVERY_REQUIRED_AT = longPreferencesKey("db_recovery_required_at")

    /** Written by releases before WP2, which moved corrupt files aside. Read-only now. */
    private val LEGACY_QUARANTINED_AT = longPreferencesKey("db_quarantined_at")

    enum class Outcome {
        HEALTHY,
        MISSING,
        RECOVERY_REQUIRED,
        UNKNOWN_ERROR,
    }

    suspend fun checkAndQuarantine(context: Context): Outcome = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath(DB_NAME)
        if (!dbFile.exists()) return@withContext Outcome.MISSING
        when (classify(dbFile)) {
            Classification.HEALTHY -> Outcome.HEALTHY
            Classification.UNKNOWN -> Outcome.UNKNOWN_ERROR
            Classification.CORRUPT -> {
                markRecoveryRequired(context)
                Outcome.RECOVERY_REQUIRED
            }
        }
    }

    private fun classify(dbFile: File): Classification = try {
        // The platform's default error handler deletes a corrupt file. Keep it.
        val keepFiles = DatabaseErrorHandler { /* never delete child progress */ }
        SQLiteDatabase.openDatabase(
            dbFile.path,
            null,
            SQLiteDatabase.OPEN_READONLY,
            keepFiles,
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

    private suspend fun markRecoveryRequired(context: Context) {
        context.dbHealthDataStore.edit { prefs ->
            prefs[RECOVERY_REQUIRED_AT] = System.currentTimeMillis()
        }
    }

    /** True once a corruption was confirmed; the child UI must not open. */
    suspend fun isRecoveryRequired(context: Context): Boolean = recoveryRequiredAt(context) != null

    /** Epoch millis of the confirmed corruption, or null when recovery is not required. */
    suspend fun recoveryRequiredAt(context: Context): Long? =
        context.dbHealthDataStore.data.first()[RECOVERY_REQUIRED_AT]

    /** Test/support hook. Never call from production UI. */
    suspend fun clearRecoveryFlag(context: Context) {
        context.dbHealthDataStore.edit { prefs -> prefs.remove(RECOVERY_REQUIRED_AT) }
    }

    /** Marks the install recovery-required without touching the database file. Test/support hook. */
    suspend fun markRecoveryRequiredForTest(context: Context) = markRecoveryRequired(context)

    /** Legacy marker from pre-WP2 quarantines; still surfaced on the parent dashboard. */
    suspend fun quarantinedAt(context: Context): Long? =
        context.dbHealthDataStore.data.first()[LEGACY_QUARANTINED_AT]

    private enum class Classification { HEALTHY, CORRUPT, UNKNOWN }
}