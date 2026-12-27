package com.mihaicrisan.busucluj.data.local

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Runs the migration Room generated against a store built from the shipped
 * schema (`app/schemas`), on real SQLite. Room refuses to open a store whose
 * tables differ from its entities, so the migrated ones have to match exactly.
 */
class BusuDatabaseMigrationTest {
    @Test
    fun `1 to 2 keeps the rider's data and adds an empty stops table`() {
        BundledSQLiteDriver().open(":memory:").use { db ->
            tables(1).values.forEach(db::execSQL)
            db.execSQL("INSERT INTO favorite_routes VALUES (25, '25', NULL, 3, '25_0', 1800000000000)")
            db.execSQL("INSERT INTO routes VALUES (25, 2, '25', 'Bucium - Unirii', 3, NULL, NULL, 1800000000000)")
            db.execSQL("INSERT INTO schedules VALUES ('25', 'lv', 'L', 'S', '01.09.2026', 'A', 'B', '[\"05:45\"]', '[]', 1800000000000)")

            BusuDatabase_AutoMigration_1_2_Impl().migrate(db)

            assertEquals(tables(2), db.tables())
            assertEquals(listOf("25|25_0|1800000000000"), db.rows("SELECT routeId || '|' || shapeId || '|' || addedAt FROM favorite_routes"))
            assertEquals(listOf("Bucium - Unirii"), db.rows("SELECT longName FROM routes"))
            assertEquals(listOf("[\"05:45\"]"), db.rows("SELECT inDepartures FROM schedules"))
            assertEquals(emptyList<String>(), db.rows("SELECT name FROM stops"))
        }
    }

    /** Each table's CREATE statement, by name, as Room exported version [version]. */
    private fun tables(version: Int): Map<String, String> {
        val schema = Json.parseToJsonElement(File("schemas/${BusuDatabase::class.java.name}/$version.json").readText())
        return schema.jsonObject.getValue("database").jsonObject.getValue("entities").jsonArray.associate { table ->
            val name = table.jsonObject.getValue("tableName").jsonPrimitive.content
            name to table.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", name)
        }
    }

    /** The tables SQLite holds, in the shape of [tables]: it keeps each statement without "IF NOT EXISTS". */
    private fun SQLiteConnection.tables(): Map<String, String> =
        rows("SELECT sql FROM sqlite_master WHERE type = 'table'").associate { sql ->
            sql.substringAfter('`').substringBefore('`') to sql.replaceFirst("CREATE TABLE ", "CREATE TABLE IF NOT EXISTS ")
        }

    private fun SQLiteConnection.rows(query: String): List<String> = prepare(query).use { statement ->
        buildList { while (statement.step()) add(statement.getText(0)) }
    }
}
