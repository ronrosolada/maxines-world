package com.maxinesworld.coredatabase.snapshot

import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A snapshot file that failed validation. Nothing has been written when this is thrown. */
class SnapshotValidationException(message: String) : IllegalArgumentException(message)

/**
 * Logical, table-keyed progress snapshot.
 *
 * The payload is row-level JSON generated through SQL against the live database, so an
 * import runs through Room's normal migrations instead of pinning one on-disk schema.
 */
data class ProgressSnapshotEnvelope(
    val schemaVersion: Int,
    val dbVersion: Int,
    val appVersionCode: Int,
    val exportedAt: Long,
    val deviceTag: String,
    val tables: Map<String, List<JsonObject>>,
    val sha256: String,
)

@Serializable
internal data class ProgressSnapshotWire(
    val format: String,
    val schemaVersion: Int,
    val dbVersion: Int,
    val appVersionCode: Int,
    val exportedAt: Long,
    val deviceTag: String,
    val tables: Map<String, List<JsonObject>>,
    val sha256: String,
)

object ProgressSnapshotCodec {

    const val FORMAT = "maxines-world-progress"
    const val SCHEMA_VERSION = 1

    /** 25 MB of UTF-16 chars is far beyond any household snapshot seen so far. */
    const val DEFAULT_MAX_CHARS = 25 * 1024 * 1024

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = false
        explicitNulls = true
    }

    /**
     * Reproducible JSON text: object keys sorted, no insignificant whitespace. The hash is
     * computed over this form, so two exports of the same rows match regardless of query
     * or map iteration order.
     */
    fun canonicalJson(element: JsonElement): String = when (element) {
        is JsonObject -> element.entries
            .sortedBy { it.key }
            .joinToString(separator = ",", prefix = "{", postfix = "}") { (key, value) ->
                JsonPrimitive(key).toString() + ":" + canonicalJson(value)
            }

        is JsonArray -> element.joinToString(separator = ",", prefix = "[", postfix = "]") {
            canonicalJson(it)
        }

        is JsonPrimitive -> element.toString()

        else -> throw SnapshotValidationException("Unsupported JSON element ${element::class.simpleName}")
    }

    /** SHA-256 over the canonical payload: tables sorted by name, rows sorted by their canonical text. */
    fun payloadHash(tables: Map<String, List<JsonObject>>): String {
        val canonical = tables.entries
            .sortedBy { it.key }
            .joinToString(separator = ",", prefix = "{", postfix = "}") { (name, rows) ->
                JsonPrimitive(name).toString() + ":" +
                    rows.map { canonicalJson(it) }
                        .sorted()
                        .joinToString(separator = ",", prefix = "[", postfix = "]")
            }
        return sha256Hex(canonical)
    }

    fun encode(envelope: ProgressSnapshotEnvelope): String {
        val wire = ProgressSnapshotWire(
            format = FORMAT,
            schemaVersion = envelope.schemaVersion,
            dbVersion = envelope.dbVersion,
            appVersionCode = envelope.appVersionCode,
            exportedAt = envelope.exportedAt,
            deviceTag = envelope.deviceTag,
            tables = envelope.tables,
            sha256 = envelope.sha256,
        )
        return json.encodeToString(ProgressSnapshotWire.serializer(), wire)
    }

    fun decode(
        text: String,
        allowedTables: Set<String>,
        currentDbVersion: Int,
        maxChars: Int = DEFAULT_MAX_CHARS,
    ): ProgressSnapshotEnvelope {
        if (text.length > maxChars) {
            throw SnapshotValidationException("Snapshot is larger than the ${maxChars}-char limit")
        }
        val wire = try {
            json.decodeFromString(ProgressSnapshotWire.serializer(), text)
        } catch (e: SerializationException) {
            throw SnapshotValidationException("Snapshot is not valid progress JSON: ${e.message}")
        } catch (e: IllegalArgumentException) {
            throw SnapshotValidationException("Snapshot is not valid progress JSON: ${e.message}")
        }

        if (wire.format != FORMAT) {
            throw SnapshotValidationException("Not a Maxine's World progress file (format='${wire.format}')")
        }
        if (wire.schemaVersion != SCHEMA_VERSION) {
            throw SnapshotValidationException(
                "Unsupported snapshot schema ${wire.schemaVersion}; this build reads $SCHEMA_VERSION"
            )
        }
        if (wire.dbVersion > currentDbVersion) {
            throw SnapshotValidationException(
                "Snapshot was written by a newer database (${wire.dbVersion} > $currentDbVersion)"
            )
        }

        for ((name, rows) in wire.tables) {
            if (name !in allowedTables) {
                throw SnapshotValidationException("Unknown table '$name' in snapshot")
            }
            rows.forEachIndexed { index, row ->
                row.forEach { (column, value) ->
                    if (value !is JsonPrimitive) {
                        throw SnapshotValidationException(
                            "Column '$name.$column' row $index holds a nested value; only primitives are portable"
                        )
                    }
                }
            }
        }

        val recomputed = payloadHash(wire.tables)
        if (!recomputed.equals(wire.sha256, ignoreCase = true)) {
            throw SnapshotValidationException("Snapshot hash mismatch; the file was modified or truncated")
        }

        return ProgressSnapshotEnvelope(
            schemaVersion = wire.schemaVersion,
            dbVersion = wire.dbVersion,
            appVersionCode = wire.appVersionCode,
            exportedAt = wire.exportedAt,
            deviceTag = wire.deviceTag,
            tables = wire.tables,
            sha256 = recomputed,
        )
    }

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { "%02x".format(it) }
    }
}