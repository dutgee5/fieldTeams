package com.thedone.fieldteams

import com.thedone.fieldteams.data.remote.AuthTokens
import com.thedone.fieldteams.data.remote.InMemoryTokenStore
import com.thedone.fieldteams.data.remote.SingleFlightTokenRefresher
import com.thedone.fieldteams.data.remote.TaskDto
import com.thedone.fieldteams.data.sync.LocalPendingOp
import com.thedone.fieldteams.data.sync.SyncEngine
import com.thedone.fieldteams.domain.model.OperationState
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SyncEngineScenarioTest {

    private fun baseTask(
        id: String = "t1",
        status: String = "ASSIGNED",
        priority: String = "NORMAL",
        version: Long = 1,
    ) =
        TaskDto(id, "Görev", "Açıklama", status, priority, "ekip-a", "Ekip A", version)

    @Test
    fun batchOf10_with6thRejected_handlesEachIndividually() = runBlocking {
        val server = FakeSyncServer().apply { seedTask(baseTask()) }
        val local = FakeSyncLocalStore()
        val engine = SyncEngine("dev-a", local, server)

        repeat(10) { i ->
            val idx = i + 1
            if (idx == 6) {
                // Notsuz COMPLETED -> rejected olmalı
                local.enqueue(
                    LocalPendingOp(
                        "op-$idx",
                        "t1",
                        "CHANGE_STATUS",
                        1,
                        """{"status":"COMPLETED"}"""
                    )
                )
            } else {
                local.enqueue(
                    LocalPendingOp(
                        "op-$idx",
                        "t1",
                        "ADD_NOTE",
                        1,
                        """{"text":"Not $idx"}"""
                    )
                )
            }
        }

        Assert.assertTrue(engine.pushPending("u1"))
        Assert.assertEquals(OperationState.REJECTED, local.opStates["op-6"])
        Assert.assertNotNull(local.opReasons["op-6"])
        Assert.assertEquals(9, server.notes.size)
        Assert.assertNull(local.ops["op-1"]) // applied -> kuyruktan silindi
    }

    @Test
    fun twoClientsChangePriority_secondGetsConflict() = runBlocking {
        val server = FakeSyncServer().apply { seedTask(baseTask(priority = "NORMAL", version = 1)) }
        val localA = FakeSyncLocalStore()
        val localB = FakeSyncLocalStore()
        val engineA = SyncEngine("dev-a", localA, server)
        val engineB = SyncEngine("dev-b", localB, server)

        localA.enqueue(
            LocalPendingOp(
                "op-a",
                "t1",
                "CHANGE_PRIORITY",
                1,
                """{"priority":"HIGH"}"""
            )
        )
        localB.enqueue(LocalPendingOp("op-b", "t1", "CHANGE_PRIORITY", 1, """{"priority":"LOW"}"""))

        Assert.assertTrue(engineA.pushPending("u1"))
        Assert.assertTrue(engineB.pushPending("u2"))

        Assert.assertEquals("HIGH", server.tasks["t1"]?.priority)
        Assert.assertEquals(OperationState.CONFLICT, localB.opStates["op-b"])
        Assert.assertNotNull(localB.opReasons["op-b"])
    }

    @Test
    fun completedTaskRejectsOfflinePriorityChange() = runBlocking {
        val server = FakeSyncServer().apply { seedTask(baseTask(status = "STARTED", version = 2)) }
        val localA = FakeSyncLocalStore()
        val localB = FakeSyncLocalStore()
        val engineA = SyncEngine("dev-a", localA, server)
        val engineB = SyncEngine("dev-b", localB, server)

        localA.enqueue(LocalPendingOp("op-n", "t1", "ADD_NOTE", 2, """{"text":"Bitti"}"""))
        localA.enqueue(
            LocalPendingOp(
                "op-done",
                "t1",
                "CHANGE_STATUS",
                2,
                """{"status":"COMPLETED"}"""
            )
        )
        localB.enqueue(
            LocalPendingOp(
                "op-prio",
                "t1",
                "CHANGE_PRIORITY",
                2,
                """{"priority":"HIGH"}"""
            )
        )

        engineA.pushPending("u1")
        engineB.pushPending("u2")

        Assert.assertEquals("COMPLETED", server.tasks["t1"]?.status)
        Assert.assertEquals(OperationState.REJECTED, localB.opStates["op-prio"])
    }

    @Test
    fun expiredToken_5ConcurrentRequests_singleRefreshCall() = runBlocking {
        val refreshCount = AtomicInteger(0)
        val store = InMemoryTokenStore().apply {
            saveTokens(AuthTokens("expired-token", "refresh-1"))
        }
        val refresher = SingleFlightTokenRefresher(store) {
            refreshCount.incrementAndGet()
            delay(50)
            AuthTokens("new-token", "refresh-2")
        }

        val tokens = (1..5).map {
            async { refresher.refreshIfNeeded("expired-token") }
        }.awaitAll()

        Assert.assertEquals(1, refreshCount.get())
        Assert.assertTrue(tokens.all { it == "new-token" })
    }
}