package com.example.gym

import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.example.gym.data.LiftLogDatabase
import com.example.gym.data.seed.Importer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.rules.ExternalResource
import java.io.File
import java.time.LocalDate

/**
 * The log the tests run on: an invented one from test resources, or a real export when the
 * LIFTLOG_EXPORT environment variable points at one. "Today" is the day it was exported.
 */
object TestLog {
    private val personalExport: String? = System.getenv("LIFTLOG_EXPORT")?.takeIf { it.isNotBlank() }

    /** True when running on somebody's real log: nothing derived from it may reach the repository. */
    val isPersonal: Boolean get() = personalExport != null

    val json: String =
        if (personalExport != null) File(personalExport).readText()
        else checkNotNull(TestLog::class.java.getResource("/sample-log.json")).readText()

    val today: LocalDate = LocalDate.parse(Regex("\"exportedAt\":\\s*\"([^\"]+)\"").find(json)!!.groupValues[1])
}

/** Starts each test with the real app holding [json], on a fixed day, in a database of its own. */
class LiftLogRule(
    private val json: String = TestLog.json,
    private val today: LocalDate = TestLog.today,
) : ExternalResource() {
    val app: LiftLogApp get() = ApplicationProvider.getApplicationContext()
    val db: LiftLogDatabase get() = app.database

    override fun before() {
        CurrentDate.source = { today }
        runBlocking {
            // Let the first-launch seeding finish, so it can't add to the log imported next.
            withTimeout(20_000) { while (db.dao().categoryCount() == 0) delay(20) }
            check(Importer.import(db, json) is Importer.Result.Success)
        }
    }

    override fun after() {
        CurrentDate.source = { LocalDate.now() }
        // Two process-wide singletons would carry this test's app into the next one: the database,
        // and the factory that hands view models their Application.
        db.close()
        clearStatic(LiftLogDatabase::class.java, "instance")
        clearStatic(ViewModelProvider.AndroidViewModelFactory::class.java, "_instance")
    }

    private fun clearStatic(owner: Class<*>, field: String) =
        owner.getDeclaredField(field).apply { isAccessible = true }.set(null, null)
}
