package com.thedone.fieldteams

import com.thedone.fieldteams.data.remote.TaskDto
import com.thedone.fieldteams.data.sync.LocalPendingOp
import com.thedone.fieldteams.data.sync.SyncEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert
import org.junit.Test
import kotlin.random.Random

class SeededRandomChaosTest {

    @Test
    fun twoClients_1000Rounds_preservesAllInvariants() = runBlocking {
        val seed = 20261231L
        val rng = Random(seed)

        val server = FakeSyncServer().apply {
            seedTask(
                TaskDto(
                    "t1",
                    "Görev 1",
                    "Açıklama",
                    "ASSIGNED",
                    "NORMAL",
                    "ekip-a",
                    "Ekip A",
                    1
                )
            )
        }
        val localA = FakeSyncLocalStore()
        val localB = FakeSyncLocalStore()
        val engineA = SyncEngine("dev-a", localA, server)
        val engineB = SyncEngine("dev-b", localB, server)

        val statusOrder = listOf("ASSIGNED", "STARTED", "COMPLETED")
        var prevStatusRank = 0
        val createdNotes = mutableSetOf<String>()

        repeat(1000) { round ->
            val targetLocal = if (rng.nextBoolean()) localA else localB
            val targetEngine = if (targetLocal === localA) engineA else engineB
            val knownVersion = server.tasks["t1"]!!.version
            val opId = "chaos-$round"

            // Rastgele işlem üret
            when (rng.nextInt(3)) {
                0 -> {
                    createdNotes += opId
                    targetLocal.enqueue(
                        LocalPendingOp(
                            opId,
                            "t1",
                            "ADD_NOTE",
                            knownVersion,
                            """{"text":"Not $round"}"""
                        )
                    )
                }
                1 -> {
                    val status = statusOrder[rng.nextInt(statusOrder.size)]
                    targetLocal.enqueue(
                        LocalPendingOp(
                            opId,
                            "t1",
                            "CHANGE_STATUS",
                            knownVersion,
                            """{"status":"$status"}"""
                        )
                    )
                }
                2 -> {
                    val prio = listOf("LOW", "NORMAL", "HIGH")[rng.nextInt(3)]
                    targetLocal.enqueue(
                        LocalPendingOp(
                            opId,
                            "t1",
                            "CHANGE_PRIORITY",
                            knownVersion,
                            """{"priority":"$prio"}"""
                        )
                    )
                }
            }

            // Rastgele hata enjeksiyonu (%20 dropResponse, %10 failMidBatch)
            server.fault = when (rng.nextInt(10)) {
                0, 1 -> SimulatedFault.DROP_RESPONSE
                2 -> SimulatedFault.FAIL_MID_BATCH
                else -> SimulatedFault.NONE
            }

            // Gönder ve gerekirse tekrar dene
            if (!targetEngine.pushPending("u")) {
                server.fault = SimulatedFault.NONE
                targetEngine.pushPending("u")
            }

            // DEĞİŞMEZ 1: Hiçbir işlem iki kez uygulanmaz
            Assert.assertTrue(
                "Seed=$seed round=$round çift işlem!",
                server.appliedCountByOpId.values.all { it == 1 }
            )

            val currentTask = server.tasks["t1"]!!
            val currentRank = statusOrder.indexOf(currentTask.status)

            // DEĞİŞMEZ 2: Durum geriye gidemez, adım atlanamaz
            Assert.assertTrue(
                "Seed=$seed round=$round durum kuralı bozuldu: $prevStatusRank -> $currentRank",
                currentRank >= prevStatusRank && (currentRank - prevStatusRank) <= 1
            )
            prevStatusRank = currentRank

            // DEĞİŞMEZ 3: Notu olmayan görev COMPLETED olamaz
            if (currentTask.status == "COMPLETED") {
                Assert.assertTrue(
                    "Seed=$seed round=$round notsuz COMPLETED!",
                    server.notes.values.any { it.taskId == "t1" }
                )
            }
        }

        // DEĞİŞMEZ 4: Uygulanan tüm notlar sunucuda korunur (append-only)
        val appliedNotes = server.appliedOpIds.intersect(createdNotes)
        Assert.assertTrue(appliedNotes.all { it in server.notes.keys })
    }
}