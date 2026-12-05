package com.maxinesworld.coredatabase.snapshot

import android.content.Context
import android.database.Cursor
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import androidx.room.withTransaction
import com.maxinesworld.coredatabase.DatabaseCorruptionGuard
import com.maxinesworld.coredatabase.MaxinesDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Reads and writes [ProgressSnapshotEnvelope] files against the live Room database.
 *
 * Export walks every table through SQL so the file is schema-independent. Import validates the
 * whole file first, keeps a copy of the current database, then replaces all rows inside one
 * transaction and verifies row counts before the transaction commits.
 */
@Singleton
class ProgressSnapshotStore @Inject constructor(
    private val database: MaxinesDatabase,
    @ApplicationContext private val context: Context,
) {

    data class ExportReceipt(
        val tableCount: Int,
        val rowCount: Int,
        val sha256: String,
        val dbVersion: Int,
    )

    data class ImportReceipt(
        val tableCount: Int,
        val rowCount: Int,
        val sha256: String,
        val preRestoreCopy: File,
    )

    suspend fun export(target: OutputStream): ExportReceipt = withContext(Dispatchers.IO) {
        val tables = tableNames().associateWith { name -> readTable(name) }
        val envelope = ProgressSnapshotEnvelope(
            schemaVersion = ProgressSnapshotCodec.SCHEMA_VERSION,
            dbVersion = database.openHelper.readableDatabase.version,
            appVersionCode = appVersionCode(),
            exportedAt = System.currentTimeMillis(),
            deviceTag = deviceTag(),
            tables = tables,
            sha256 = ProgressSnapshotCodec.payloadHash(tables),
        )
        val text = ProgressSnapshotCodec.encode(envelope)
        target.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
        ExportReceipt(
            tableCount = tables.size,
            rowCount = tables.values.sumOf { it.size },
            sha256 = envelope.sha256,
            dbVersion = envelope.dbVersion,
        )
    }

    suspend fun importFrom(source: InputStream): ImportReceipt = withContext(Dispatchers.IO) {
        val text = source.bufferedReader(Charsets.UTF_8).use { readBounded(it) }
        val tables = tableNames()
        val currentVersion = database.openHelper.readableDatabase.version
        val envelope = ProgressSnapshotCodec.decode(text, tables.toSet(), currentVersion)

        val preRestoreCopy = snapshotCurrentDatabase()
        var rowCount = 0

        database.withTransaction {
            envelope.tables.forEach { (table, rows) ->
                val columns = columnNames(table)
                rows.forEach { row -> validateRow(table, columns, row) }
                database.openHelper.writableDatabase.execSQL("DELETE FROM \"$table\"")
                rows.forEach { row -> insertRow(table, row) }
                rowCount += rows.size

                // Verification inside the transaction: a mismatch rolls the whole restore back.
                val stored = countRows(table)
                if (stored != rows.size) {
                    throw SnapshotValidationException(
                        "Restore verification failed for '$table': wrote ${rows.size}, found $stored"
                    )
                }
            }
        }

        ImportReceipt(
            tableCount = envelope.tables.size,
            rowCount = rowCount,
            sha256 = envelope.sha256,
            preRestoreCopy = preRestoreCopy,
        )
    }

    internal fun tableNames(): List<String> {
        val names = mutableListOf<String>()
        database.openHelper.readableDatabase.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' " +
                "AND name NOT LIKE 'sqlite_%' AND name NOT IN ('room_master_table', 'android_metadata') " +
                "ORDER BY name"
        ).use { cursor ->
            while (cursor.moveToNext()) names += cursor.getString(0)
        }
        return names
    }

    private fun readTable(name: String): List<JsonObject> {
        val rows = mutableListOf<JsonObject>()
        database.openHelper.readableDatabase.query("SELECT * FROM \"$name\"").use { cursor ->
            val columns = cursor.columnNames
            while (cursor.moveToNext()) {
                rows += buildJsonObject {
                    columns.forEachIndexed { index, column ->
                        when (cursor.getType(index)) {
                            Cursor.FIELD_TYPE_NULL -> put(column, JsonNull)
                            Cursor.FIELD_TYPE_INTEGER -> put(column, cursor.getLong(index))
                            Cursor.FIELD_TYPE_FLOAT -> put(column, cursor.getDouble(index))
                            Cursor.FIELD_TYPE_STRING -> put(column, cursor.getString(index))
                            Cursor.FIELD_TYPE_BLOB -> throw SnapshotValidationException(
                                "Table '$name' column '$column' stores a BLOB; snapshots carry primitives only"
                            )

                            else -> throw SnapshotValidationException(
                                "Table '$name' column '$column' has an unsupported type"
                            )
                        }
                    }
                }
            }
        }
        return rows
    }

    private fun countRows(table: String): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM \"$table\"").use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }

    private data class ColumnInfo(val name: String, val nullable: Boolean, val hasDefault: Boolean, val primaryKey: Boolean)

    private fun columnNames(table: String): List<ColumnInfo> {
        val columns = mutableListOf<ColumnInfo>()
        database.openHelper.readableDatabase.query("PRAGMA table_info(\"$table\")").use { cursor ->
            while (cursor.moveToNext()) {
                columns += ColumnInfo(
                    name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                    nullable = cursor.getInt(cursor.getColumnIndexOrThrow("notnull")) == 0,
                    hasDefault = !cursor.isNull(cursor.getColumnIndexOrThrow("dflt_value")),
                    primaryKey = cursor.getInt(cursor.getColumnIndexOrThrow("pk")) > 0,
                )
            }
        }
        return columns
    }

    private fun validateRow(table: String, columns: List<ColumnInfo>, row: JsonObject) {
        val known = columns.map { it.name }.toSet()
        row.keys.forEach { key ->
            if (key !in known) {
                throw SnapshotValidationException("Column '$table.$key' does not exist in this build")
            }
        }
        columns.forEach { column ->
            // INTEGER PRIMARY KEY columns are filled by SQLite when absent; everything else
            // that cannot be null and has no default must be present in the file.
            if (!column.nullable && !column.hasDefault && !column.primaryKey && column.name !in row) {
                throw SnapshotValidationException("Column '$table.${column.name}' is required but missing")
            }
        }
    }

    private fun insertRow(table: String, row: JsonObject) {
        if (row.isEmpty()) return
        val columns = row.keys.sorted()
        val sql = buildString {
            append("INSERT INTO \"").append(table).append("\" (")
            append(columns.joinToString(",") { "\"$it\"" })
            append(") VALUES (")
            append(columns.joinToString(",") { "?" })
            append(")")
        }
        database.openHelper.writableDatabase.execSQL(sql, columns.map { bindValue(row.getValue(it)) }.toTypedArray())
    }

    private fun bindValue(value: JsonElement): Any? = when {
        value is JsonNull -> null
        value !is JsonPrimitive -> throw SnapshotValidationException("Only primitive values are portable")
        value.isString -> value.content
        value.content == "true" -> 1L
        value.content == "false" -> 0L
        else -> value.content.toLongOrNull()
            ?: value.content.toDoubleOrNull()
            ?: throw SnapshotValidationException("Unsupported value '${value.content}'")
    }

    private fun readBounded(reader: java.io.Reader): String {
        val builder = StringBuilder()
        val buffer = CharArray(8 * 1024)
        while (true) {
            val read = reader.read(buffer)
            if (read < 0) break
            builder.append(buffer, 0, read)
            if (builder.length > ProgressSnapshotCodec.DEFAULT_MAX_CHARS) {
                throw SnapshotValidationException(
                    "Snapshot is larger than the ${ProgressSnapshotCodec.DEFAULT_MAX_CHARS}-char limit"
                )
            }
        }
        return builder.toString()
    }

    /**
     * Copies the live database (plus WAL/SHM) into app-private storage before a restore replaces
     * it. Requires twice the database size free so a full volume cannot strand the copy.
     */
    private fun snapshotCurrentDatabase(): File {
        val source = context.getDatabasePath(DatabaseCorruptionGuard.DB_NAME)
        val dbSize = source.length()
        val targetDir = File(context.filesDir, "restore-snapshots/${System.currentTimeMillis()}").apply { mkdirs() }
        val usable = StatFs(targetDir.path).availableBytes
        if (!hasSpaceForPreRestoreCopy(dbSize, usable)) {
            throw SnapshotValidationException("Not enough free space to keep a pre-restore copy")
        }
        listOf("", "-wal", "-shm").forEach { suffix ->
            val from = File(source.path + suffix)
            if (from.exists()) from.copyTo(File(targetDir, from.name), overwrite = true)
        }
        return targetDir
    }

    private fun appVersionCode(): Int = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
    } catch (_: Exception) {
        0
    }

    /** Informational tag; hashed so no raw device identifier ever leaves the tablet. */
    private fun deviceTag(): String {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(("mw-progress-snapshot:" + androidId).toByteArray(Charsets.UTF_8))
        return "MW-" + digest.joinToString(separator = "") { "%02x".format(it) }.take(8)
    }

    internal companion object {
        /** The pre-restore copy needs room for the database plus WAL growth: twice its size. */
        internal fun hasSpaceForPreRestoreCopy(dbSize: Long, usableSpace: Long): Boolean =
            usableSpace >= dbSize * 2L
    }
}
