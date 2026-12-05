package com.maxinesworld.coredatabase

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T5.4: a real database at every shipped schema version must reach the current
 * version with its rows intact. Fixtures 5-snake, 5-camel, and 11-shipped are
 * the schemas devices actually ran; the rest come from Room's exported schemas.
 */
@RunWith(AndroidJUnit4::class)
class LegacyMigrationCoverageTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val openDatabases = mutableListOf<MaxinesDatabase>()

    @After
    fun tearDown() {
        openDatabases.forEach { it.close() }
    }

    @Test
    fun everyPublishedVersionReachesCurrentWithRowsIntact() {
        // Enumerate the committed Room schemas instead of a hand-kept list:
        // when v15 lands, v14 is covered automatically on the next run.
        val published = context.assets.list(SCHEMA_DIR).orEmpty()
            .mapNotNull { name -> Regex("(\\d+)\\.json").matchEntire(name)?.groupValues?.get(1)?.toInt() }
            .sorted()
        val current = MaxinesDatabase::class.java
            .getAnnotation(androidx.room.Database::class.java)?.version
            ?: published.maxOrNull()
            ?: error("no exported Room schemas found under $SCHEMA_DIR")
        assertTrue("expected schemas below v$current", published.any { it < current })

        val starts = buildList {
            // v5 shipped twice but never had an exported 5.json; keep both
            // real device shapes in the matrix even though the export is absent.
            if (5 !in published) {
                add(5 to SchemaSource.Asset("legacy/5-snake.json"))
                add(5 to SchemaSource.Asset("legacy/5-camel.json"))
            }
            published.filter { it < current }.forEach { version ->
                when (version) {
                    // Version 5 shipped twice: snake_case and camelCase devices.
                    5 -> {
                        add(version to SchemaSource.Asset("legacy/5-snake.json"))
                        add(version to SchemaSource.Asset("legacy/5-camel.json"))
                    }
                    11 -> {
                        // Two real v11 shapes: devices that predate the column
                        // (added with BEGINNER) and devices that already had a
                        // chosen proficiency (which must be preserved).
                        add(version to SchemaSource.Asset("legacy/11-shipped.json"))
                        add(version to SchemaSource.Asset("legacy/11-filipino.json"))
                    }
                    else -> add(version to SchemaSource.Exported)
                }
            }
        }
        assertTrue("v5 snake/camel matrix missing", starts.count { it.first == 5 } == 2)
        assertTrue("v11 shipped/filipino matrix missing", starts.count { it.first == 11 } == 2)
        starts.forEachIndexed { index, (version, source) ->
            verifyUpgrade("legacy-$version-$index.db", version, source, current)
        }
    }

    private fun verifyUpgrade(name: String, version: Int, source: SchemaSource, currentVersion: Int) {
        context.deleteDatabase(name)
        val schema = when (source) {
            is SchemaSource.Exported -> readAsset("$SCHEMA_DIR/$version.json")
            is SchemaSource.Asset -> readAsset(source.path)
        }
        val database = JSONObject(schema).getJSONObject("database")
        val filipinoMarker = source == SchemaSource.Asset("legacy/11-filipino.json")
        val tables = createAndSeed(name, version, database, filipinoMarker)

        val room = Room.databaseBuilder(context, MaxinesDatabase::class.java, name)
            .addMigrations(*MaxinesMigrations.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        openDatabases += room
        val db = room.openHelper.writableDatabase

        assertEquals("v$version user_version", currentVersion, db.version)
        db.query("PRAGMA quick_check(1)").use {
            assertTrue("v$version quick_check", it.moveToFirst() && it.getString(0) == "ok")
        }
        tables.forEach { table ->
            db.query("SELECT COUNT(*) FROM `$table`").use {
                assertTrue("v$version lost rows in $table", it.moveToFirst() && it.getInt(0) >= 1)
            }
        }
        if (filipinoMarker) {
            assertEquals(
                "v$version preserves the chosen Filipino proficiency",
                "FILIPINO_SEED",
                firstString(db, "SELECT filipinoProficiency FROM child_profiles"),
            )
        }
        if (version == 11 && !filipinoMarker) {
            assertEquals(
                "v$version defaults missing Filipino proficiency",
                "BEGINNER",
                firstString(db, "SELECT filipinoProficiency FROM child_profiles"),
            )
        }
        assertEquals(
            "v$version reward type",
            if (version < 11) "STAR" else "seed-rewards-type",
            firstString(db, "SELECT type FROM rewards"),
        )

        if (version == 5) {
            val snakeCase = source == SchemaSource.Asset("legacy/5-snake.json")
            assertEquals(
                "v$version reward ledger remap",
                if (snakeCase) "seed-reward_ledger-source_key" else "seed-reward_ledger-sourceKey",
                firstString(db, "SELECT sourceKey FROM reward_ledger"),
            )
            assertEquals(
                "v$version inventory remap",
                if (snakeCase) "seed-inventory-item_id" else "seed-inventory-itemId",
                firstString(db, "SELECT itemId FROM inventory"),
            )
        }
    }

    /** Creates the old schema from JSON, seeds every table, and sets its user_version. */
    private fun createAndSeed(
        name: String,
        version: Int,
        database: JSONObject,
        filipinoMarker: Boolean = false,
    ): List<String> {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(file, null)
        val entities = database.getJSONArray("entities")
        val tables = mutableListOf<String>()
        try {
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                tables += table
                sqlite.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                entity.optJSONArray("indices")?.let { indices ->
                    for (j in 0 until indices.length()) {
                        sqlite.execSQL(
                            indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table)
                        )
                    }
                }
                seed(sqlite, entity)
            }
            if (version < 11) {
                sqlite.execSQL("UPDATE rewards SET type = 'STARS'")
            }
            if (filipinoMarker) {
                sqlite.execSQL("UPDATE child_profiles SET filipinoProficiency = 'FILIPINO_SEED'")
            }
            sqlite.version = version
        } finally {
            sqlite.close()
        }
        return tables
    }

    private fun seed(sqlite: SQLiteDatabase, entity: JSONObject) {
        val fields = entity.getJSONArray("fields")
        val columns = mutableListOf<String>()
        val placeholders = mutableListOf<String>()
        val args = mutableListOf<Any?>()
        for (i in 0 until fields.length()) {
            val field = fields.getJSONObject(i)
            val column = field.getString("columnName")
            columns += "`$column`"
            placeholders += "?"
            val notNull = field.optBoolean("notNull", false)
            val affinity = field.optString("affinity", "TEXT")
            args += when {
                !notNull -> null
                affinity == "INTEGER" -> 1L
                affinity == "REAL" -> 1.0
                affinity == "BLOB" -> byteArrayOf(1)
                else -> "seed-${entity.getString("tableName")}-$column"
            }
        }
        sqlite.execSQL(
            "INSERT INTO `${entity.getString("tableName")}` (${columns.joinToString()}) VALUES (${placeholders.joinToString()})",
            args.toTypedArray(),
        )
    }

    private fun firstString(db: androidx.sqlite.db.SupportSQLiteDatabase, sql: String): String? =
        db.query(sql).use { if (it.moveToFirst()) it.getString(0) else null }

    private fun readAsset(path: String): String =
        context.assets.open(path).bufferedReader().use { it.readText() }

    private companion object {
        const val SCHEMA_DIR = "com.maxinesworld.coredatabase.MaxinesDatabase"
    }

    private sealed interface SchemaSource {
        data object Exported : SchemaSource
        data class Asset(val path: String) : SchemaSource
    }
}
