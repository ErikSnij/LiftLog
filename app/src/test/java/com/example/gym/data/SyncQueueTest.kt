package com.example.gym.data

import com.example.gym.LiftLogRule
import com.example.gym.TestLog
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which days still have to be sent to TrainHub. */
@RunWith(RobolectricTestRunner::class)
class SyncQueueTest {
    @get:Rule
    val log = LiftLogRule()

    private val dao get() = log.db.dao()
    private val today = TestLog.today

    @Test
    fun aSentDayIsSentAgainAfterAChange() = runBlocking {
        dao.enqueueDateForSync(SyncQueueEntity(date = today))
        dao.markSynced(dao.pendingSyncs().single { it.date == today }.id)
        dao.enqueueDateForSync(SyncQueueEntity(date = today))
        assertTrue(dao.pendingSyncs().any { it.date == today })
    }

    @Test
    fun aSetLoggedWhileTheDayIsBeingSentIsStillSent() = runBlocking {
        dao.enqueueDateForSync(SyncQueueEntity(date = today))
        val beingSent = dao.pendingSyncs().single { it.date == today }
        dao.enqueueDateForSync(SyncQueueEntity(date = today))
        dao.markSynced(beingSent.id)
        assertTrue(dao.pendingSyncs().any { it.date == today })
    }

    @Test
    fun aSentBodyWeightIsSentAgainAfterAChange() = runBlocking {
        dao.enqueueDateForBodyMetricsSync(BodyMetricsSyncQueueEntity(date = today))
        dao.markBodyMetricsSynced(dao.pendingBodyMetricsSyncs().single { it.date == today }.id)
        dao.enqueueDateForBodyMetricsSync(BodyMetricsSyncQueueEntity(date = today))
        assertTrue(dao.pendingBodyMetricsSyncs().any { it.date == today })
    }
}
