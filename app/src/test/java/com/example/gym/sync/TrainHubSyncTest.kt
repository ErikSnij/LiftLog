package com.example.gym.sync

import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.example.gym.LiftLogRule
import com.example.gym.TestLog
import com.example.gym.data.LogEntryEntity
import com.example.gym.data.SyncQueueEntity
import com.example.gym.exerciseId
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/** The real worker and HTTP client against a stand-in for the TrainHub server. */
@RunWith(RobolectricTestRunner::class)
class TrainHubSyncTest {
    @get:Rule
    val log = LiftLogRule()

    private val today = TestLog.today
    private val dao get() = log.db.dao()

    /** How many sets each session that reached the server had. */
    private val received = CopyOnWriteArrayList<Int>()
    private var answer = 201

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/strength-sessions") { exchange ->
            val session = Json.parseToJsonElement(exchange.requestBody.reader().readText()).jsonObject
            if (session.getValue("session_date").jsonPrimitive.content == today.toString()) {
                received += session.getValue("exercises").jsonArray.sumOf { it.jsonObject.getValue("sets").jsonArray.size }
            }
            val body = """{"id":1,"source":"liftlog","session_date":"$today","exercises":[],"created_at":""}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(answer, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        start()
    }

    @Before
    fun configure() = runBlocking {
        SyncSettingsStore.save(log.app, "http://127.0.0.1:${server.address.port}", "test")
    }

    @After
    fun stop() = server.stop(0)

    private suspend fun logSet(exercise: String, area: String) {
        val row = dao.setRowsOf(log.exerciseId(exercise, area)).first().id
        dao.insertLogEntry(LogEntryEntity(setRowId = row, reps = 5f, weight = 50f, date = today))
        dao.enqueueDateForSync(SyncQueueEntity(date = today))
    }

    private suspend fun sync() = TestListenableWorkerBuilder<TrainHubSyncWorker>(log.app).build().doWork()

    @Test
    fun everySetOfAWorkoutArrives() = runBlocking {
        logSet("Bench press", "Chest")
        sync()
        logSet("Pulldown", "Lats")
        answer = 200 // an update rather than a new session
        assertEquals(ListenableWorker.Result.success(), sync())
        assertEquals(listOf(1, 2), received)

        assertTrue(dao.pendingSyncs().none { it.date == today })
        sync()
        assertEquals("nothing left to send", listOf(1, 2), received)

        answer = 503 // the server is down: keep it for later
        logSet("Leg curl", "Hamstrings")
        assertEquals(ListenableWorker.Result.retry(), sync())
        assertTrue(dao.pendingSyncs().any { it.date == today })
    }
}
