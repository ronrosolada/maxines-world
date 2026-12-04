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
    fun everyShippedVersionReachesCurrentWithRowsIntact() {
        val starts = listOf(
            1 to SchemaSource.Exported,
            3 to SchemaSource.Exported,
            4 to SchemaSource.Exported,
            5 to SchemaSource.Asset("legacy/5-snake.json"),
            5 to SchemaSource.Asset("legacy/5-camel.json"),
            6 to SchemaSource.Exported,
            7 to SchemaSource.Exported,
            8 to SchemaSource.Exported,
            9 to SchemaSource.Exported,
            10 to SchemaSource.Exported,
            11 to SchemaSource.Asset("legacy/11-shipped.json"),
            12 to SchemaSource.Exported,
            13 to SchemaSource.Exported,
        )
        starts.forEachIndexed { index, (version, source) ->
            verifyUpgrade("legacy-$version-$index.db", version, source)
        }
    }

    private fun verifyUpgrade(name: String, version: Int, source: SchemaSource) {
        context.deleteDatabase(name)
        val schema = when (source) {
            is SchemaSource.Exported -> readAsset("com.maxinesworld.coredatabase.MaxinesDatabase/$version.json")
            is SchemaSource.Asset -> readAsset(source.path)
        }
        val database = JSONObject(schema).getJSONObject("database")
        val tables = createAndSeed(name, version, database)

        val room = Room.databaseBuilder(context, MaxinesDatabase::class.java, name)
            .addMigrations(*MaxinesMigrations.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        openDatabases += room
        val db = room.openHelper.writableDatabase

        assertEquals("v$version user_version", 14, db.version)
        db.query("PRAGMA quick_check(1)").use {
            assertTrue("v$version quick_check", it.moveToFirst() && it.getString(0) == "ok")
        }
        tables.forEach { table ->
            db.query("SELECT COUNT(*) FROM `$table`").use {
                assertTrue("v$version lost rows in $table", it.moveToFirst() && it.getInt(0) >= 1)
            }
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
    private fun createAndSeed(name: String, version: Int, database: JSONObject): List<String> {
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

    private sealed interface SchemaSource {
        data object Exported : SchemaSource
        data class Asset(val path: String) : SchemaSource
    }
}
