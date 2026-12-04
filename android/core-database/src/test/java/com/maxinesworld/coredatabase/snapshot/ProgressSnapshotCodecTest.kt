package com.maxinesworld.coredatabase.snapshot

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProgressSnapshotCodecTest {

    private fun row(id: String, amount: Int) = buildJsonObject {
        put("id", id)
        put("amount", amount)
        put("note", "ok")
    }

    private fun tablesOf(vararg rows: JsonObject): Map<String, List<JsonObject>> =
        mapOf("reward_ledger" to rows.toList())

    private val allowed = setOf("reward_ledger", "child_profiles")

    @Test
    fun `payload hash ignores row order key order and table order`() {
        val a = linkedMapOf(
            "reward_ledger" to listOf(row("b", 2), row("a", 1)),
            "child_profiles" to emptyList(),
        )
        val b = linkedMapOf(
            "child_profiles" to emptyList(),
            "reward_ledger" to listOf(row("a", 1), row("b", 2)),
        )
        val reorderedKeys = buildJsonObject {
            put("note", "ok")
            put("amount", 1)
            put("id", "a")
        }
        val c = mapOf(
            "child_profiles" to emptyList<JsonObject>(),
            "reward_ledger" to listOf(reorderedKeys, row("b", 2)),
        )

        assertEquals(ProgressSnapshotCodec.payloadHash(a), ProgressSnapshotCodec.payloadHash(b))
        assertEquals(ProgressSnapshotCodec.payloadHash(a), ProgressSnapshotCodec.payloadHash(c))
    }

    @Test
    fun `different data produces a different hash`() {
        assertNotEquals(
            ProgressSnapshotCodec.payloadHash(tablesOf(row("a", 1))),
            ProgressSnapshotCodec.payloadHash(tablesOf(row("a", 2))),
        )
    }

    @Test
    fun `encode then decode round trips`() {
        val tables = linkedMapOf(
            "reward_ledger" to listOf(row("a", 1), row("b", 2)),
            "child_profiles" to emptyList(),
        )
        val envelope = ProgressSnapshotEnvelope(
            schemaVersion = ProgressSnapshotCodec.SCHEMA_VERSION,
            dbVersion = 14,
            appVersionCode = 8400,
            exportedAt = 1_764_888_000_000,
            deviceTag = "MW-0123abcd",
            tables = tables,
            sha256 = ProgressSnapshotCodec.payloadHash(tables),
        )

        val decoded = ProgressSnapshotCodec.decode(
            ProgressSnapshotCodec.encode(envelope),
            allowedTables = allowed,
            currentDbVersion = 14,
        )

        assertEquals(envelope.sha256, decoded.sha256)
        assertEquals(ProgressSnapshotCodec.payloadHash(decoded.tables), decoded.sha256)
        assertEquals(2, decoded.tables.getValue("reward_ledger").size)
        assertEquals("a", decoded.tables.getValue("reward_ledger").first().getValue("id").toString().trim('"'))
    }

    @Test
    fun `a tampered payload is rejected`() {
        val tables = tablesOf(row("a", 1))
        val envelope = ProgressSnapshotEnvelope(
            schemaVersion = ProgressSnapshotCodec.SCHEMA_VERSION,
            dbVersion = 14,
            appVersionCode = 8400,
            exportedAt = 1L,
            deviceTag = "MW-0123abcd",
            tables = tables,
            sha256 = ProgressSnapshotCodec.payloadHash(tables),
        )
        val original = ProgressSnapshotCodec.encode(envelope)
        // Flip the stored amount without touching the hash.
        val tampered = original.replace("\"amount\":1", "\"amount\":9")

        assertThrows(SnapshotValidationException::class.java) {
            ProgressSnapshotCodec.decode(tampered, allowed, currentDbVersion = 14)
        }
    }

    @Test
    fun `an unknown table is rejected`() {
        val tables = mapOf("sqlite_master" to listOf(row("a", 1)))
        val envelope = ProgressSnapshotEnvelope(
            schemaVersion = ProgressSnapshotCodec.SCHEMA_VERSION,
            dbVersion = 14,
            appVersionCode = 8400,
            exportedAt = 1L,
            deviceTag = "MW-0123abcd",
            tables = tables,
            sha256 = ProgressSnapshotCodec.payloadHash(tables),
        )

        assertThrows(SnapshotValidationException::class.java) {
            ProgressSnapshotCodec.decode(ProgressSnapshotCodec.encode(envelope), allowed, currentDbVersion = 14)
        }
    }

    @Test
    fun `nested values are rejected`() {
        val nested = buildJsonObject {
            put("id", "a")
            put("payload", buildJsonObject { put("x", 1) })
        }
        val tables = mapOf("reward_ledger" to listOf(nested))
        val envelope = ProgressSnapshotEnvelope(
            schemaVersion = ProgressSnapshotCodec.SCHEMA_VERSION,
            dbVersion = 14,
            appVersionCode = 8400,
            exportedAt = 1L,
            deviceTag = "MW-0123abcd",
            tables = tables,
            sha256 = ProgressSnapshotCodec.payloadHash(tables),
        )

        assertThrows(SnapshotValidationException::class.java) {
            ProgressSnapshotCodec.decode(ProgressSnapshotCodec.encode(envelope), allowed, currentDbVersion = 14)
        }
    }

    @Test
    fun `a snapshot from a newer database version is rejected`() {
        val tables = tablesOf(row("a", 1))
        val envelope = ProgressSnapshotEnvelope(
            schemaVersion = ProgressSnapshotCodec.SCHEMA_VERSION,
            dbVersion = 15,
            appVersionCode = 8400,
            exportedAt = 1L,
            deviceTag = "MW-0123abcd",
            tables = tables,
            sha256 = ProgressSnapshotCodec.payloadHash(tables),
        )

        assertThrows(SnapshotValidationException::class.java) {
            ProgressSnapshotCodec.decode(ProgressSnapshotCodec.encode(envelope), allowed, currentDbVersion = 14)
        }
    }

    @Test
    fun `oversized input is rejected`() {
        val tables = tablesOf(row("a", 1))
        val envelope = ProgressSnapshotEnvelope(
            schemaVersion = ProgressSnapshotCodec.SCHEMA_VERSION,
            dbVersion = 14,
            appVersionCode = 8400,
            exportedAt = 1L,
            deviceTag = "MW-0123abcd",
            tables = tables,
            sha256 = ProgressSnapshotCodec.payloadHash(tables),
        )
        val text = ProgressSnapshotCodec.encode(envelope)

        assertThrows(SnapshotValidationException::class.java) {
            ProgressSnapshotCodec.decode(text, allowed, currentDbVersion = 14, maxChars = text.length - 1)
        }
    }
}