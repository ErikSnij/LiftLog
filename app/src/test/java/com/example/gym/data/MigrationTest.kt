package com.example.gym.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * Upgrades a database with rows in it the way a phone does: the old file is created from its
 * exported schema, then opened with the app's own builder (so its real migrations run, and Room
 * checks the result against the current schema).
 *
 * When adding version N+1, add a test here that starts from N with rows in every table it touches.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class) // not LiftLogApp: it would open the file first
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    @After
    fun closeDatabase() {
        val field = LiftLogDatabase::class.java.getDeclaredField("instance").apply { isAccessible = true }
        (field.get(null) as LiftLogDatabase?)?.close()
        field.set(null, null)
    }

    private fun createVersion(version: Int, rows: SQLiteDatabase.() -> Unit) {
        val schema = File(System.getProperty("liftlog.schemas"), "com.example.gym.data.LiftLogDatabase/$version.json")
        val database = Json.parseToJsonElement(schema.readText()).jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath("liftlog.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            for (entity in database.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.getValue("tableName").jsonPrimitive.content
                fun run(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", table))
                run(entity.getValue("createSql").jsonPrimitive.content)
                entity["indices"]?.jsonArray?.forEach { run(it.jsonObject.getValue("createSql").jsonPrimitive.content) }
            }
            database.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.version = version
            db.rows()
        }
    }

    private fun day(iso: String) = LocalDate.parse(iso).toEpochDay()

    @Test
    fun version7KeepsEveryRow() = runBlocking {
        createVersion(7) {
            execSQL("INSERT INTO category VALUES (1, 'Upper', 1), (2, 'Lower', 0)")
            execSQL("INSERT INTO muscle_group VALUES (1, 1, 'Arms', 0)")
            execSQL("INSERT INTO area VALUES (1, 1, 'Triceps', 0)")
            execSQL("INSERT INTO exercise VALUES (1, 1, 'Weighted dips', 0), (2, 1, 'Pushdown', 1)")
            execSQL("INSERT INTO set_row VALUES (1, 1, 'lean forward', 'UP'), (2, 2, NULL, 'NONE')")
            execSQL(
                "INSERT INTO log_entry VALUES (1, 1, 7.5, 30.0, ${day("2026-05-01")}), " +
                    "(2, 1, 6.0, NULL, ${day("2026-05-08")}), (3, 2, NULL, 36.0, ${day("2026-05-08")})",
            )
            execSQL("INSERT INTO body_weight VALUES (1, 80.5, ${day("2026-05-02")})")
            execSQL("INSERT INTO sync_queue VALUES (1, ${day("2026-05-01")}, 1, 2, 123, NULL)")
            execSQL("INSERT INTO body_metrics_sync_queue VALUES (1, ${day("2026-05-02")}, 0, 3, 123, 'timeout')")
        }

        val dao = LiftLogDatabase.get(context).dao()

        assertEquals(listOf("Upper" to 1, "Lower" to 0), dao.allCategories().map { it.name to it.sortOrder })
        val (dips, pushdown) = dao.allExercises()
        assertTrue(dips.bodyweightBase) // "Weighted …" is logged on top of body weight
        assertEquals(ExerciseEntity(2, 1, "Pushdown", archived = true), pushdown)
        assertEquals(listOf("lean forward", null), dao.allSetRows().map { it.note })
        assertEquals(
            listOf(
                LogEntryEntity(1, 1, 7.5f, 30f, LocalDate.parse("2026-05-01")),
                LogEntryEntity(2, 1, 6f, null, LocalDate.parse("2026-05-08")),
                LogEntryEntity(3, 2, null, 36f, LocalDate.parse("2026-05-08")),
            ),
            dao.allLogEntries(),
        )
        assertEquals(listOf(80.5f), dao.allBodyWeights().map { it.weight })
        assertTrue(dao.pendingSyncs().isEmpty())
        assertEquals("timeout", dao.pendingBodyMetricsSyncs().single().lastError)
    }

    @Test
    fun version1KeepsEveryRow() = runBlocking {
        createVersion(1) {
            execSQL("INSERT INTO category VALUES (1, 'Upper'), (2, 'Lower')")
            execSQL("INSERT INTO area VALUES (1, 1, 'Triceps'), (2, 2, 'Something else')")
            execSQL("INSERT INTO exercise VALUES (1, 1, 'Pushdown'), (2, 2, 'Sled')")
            execSQL("INSERT INTO set_row VALUES (1, 1, NULL, 'NONE', 0), (2, 1, NULL, 'NONE', 1), (3, 2, NULL, 'NONE', 1)")
            execSQL(
                "INSERT INTO log_entry VALUES (1, 1, 8.0, 36.0, ${day("2025-05-01")}), " +
                    "(2, 2, 9.0, 32.0, ${day("2025-05-08")}), (3, 3, 10.0, NULL, ${day("2025-05-08")})",
            )
        }

        val dao = LiftLogDatabase.get(context).dao()

        assertEquals(listOf("Arms", "Other"), dao.allMuscleGroups().map { it.name }.sorted())
        // Archived only when every one of its rows was.
        assertEquals(listOf(false, true), dao.allExercises().map { it.archived })
        assertEquals(listOf(36f, 32f, null), dao.allLogEntries().map { it.weight })
        assertNull(dao.allLogEntries().first().extraKg)
        assertEquals(2, dao.pendingSyncs().size)
    }
}
