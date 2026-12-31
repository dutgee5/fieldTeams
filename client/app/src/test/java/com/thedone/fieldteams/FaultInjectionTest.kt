package com.thedone.fieldteams

import com.thedone.fieldteams.data.remote.TaskDto
import com.thedone.fieldteams.data.sync.LocalPendingOp
import com.thedone.fieldteams.data.sync.SyncEngine
import com.thedone.fieldteams.domain.model.OperationState
import kotlinx.coroutines.runBlocking
import org.junit.Assert
import org.junit.Test

class FaultInjectionTest {

    @Test
    fun dropResponse_retryDoesNotDuplicateNote() = runBlocking {
        val server = FakeSyncServer().apply {
            seedTask(
                TaskDto(
                    "t1",
                    "Görev",
                    "Açıklama",
                    "ASSIGNED",
                    "NORMAL",
                    "ekip-a",
                    "Ekip A",
                    1
                )
            )
            fault = SimulatedFault.DROP_RESPONSE
        }
        val local = FakeSyncLocalStore()
        val engine = SyncEngine("dev-a", local, server)

        local.enqueue(LocalPendingOp("op-note-1", "t1", "ADD_NOTE", 1, """{"text":"Tek not"}"""))

        // İlk gönderimde yanıt düşer
        Assert.assertFalse(engine.pushPending("u1"))
        Assert.assertEquals(OperationState.FAILED, local.opStates["op-note-1"])
        Assert.assertEquals(1, server.notes.size) // Sunucu kaydetmiş!

        // Retry -> duplicate döner, not çoğalmaz
        Assert.assertTrue(engine.pushPending("u1"))
        Assert.assertEquals(1, server.notes.size)
        Assert.assertEquals(1, server.appliedCountByOpId["op-note-1"])
        Assert.assertNull(local.ops["op-note-1"])
    }

    @Test
    fun failMidBatch_partialSaveThenCleanRetry() = runBlocking {
        val server = FakeSyncServer().apply {
            seedTask(
                TaskDto(
                    "t1",
                    "Görev",
                    "Açıklama",
                    "ASSIGNED",
                    "NORMAL",
                    "ekip-a",
                    "Ekip A",
                    1
                )
            )
            fault = SimulatedFault.FAIL_MID_BATCH
            failAfterOperations = 2
        }
        val local = FakeSyncLocalStore()
        val engine = SyncEngine("dev-a", local, server)

        (1..5).forEach { i ->
            local.enqueue(LocalPendingOp("op-$i", "t1", "ADD_NOTE", 1, """{"text":"Not $i"}"""))
        }

        // İlk 2 kaydedilir, 3.'de 500 döner
        Assert.assertFalse(engine.pushPending("u1"))
        Assert.assertEquals(2, server.notes.size)

        // Retry -> ilk 2 duplicate, kalan 3 applied
        Assert.assertTrue(engine.pushPending("u1"))
        Assert.assertEquals(5, server.notes.size)
        Assert.assertTrue(server.appliedCountByOpId.values.all { it == 1 })
    }
}