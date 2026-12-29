package com.example.sync

import java.util.concurrent.atomic.AtomicReference

enum class FaultMode {
    NONE,
    DROP_RESPONSE,
    DELAY,
    FAIL_MID_BATCH
}

object FaultController {

    private val current = AtomicReference(FaultMode.NONE)
    private val delayMs = AtomicReference(3000L)
    private val afterOps = AtomicReference<Int?>(null)

    fun set(mode: FaultMode, delayMillis: Long = 3000L, afterOperations: Int? = null) {
        current.set(mode)
        delayMs.set(delayMillis)
        afterOps.set(afterOperations())
    }

    fun mode(): FaultMode = current.get()
    fun delayMillis(): Long = delayMs.get()
    fun afterOperations(): Int? = afterOps.get()

    fun shouldFailMidBatch(processedCount: Int): Boolean {
        val limit = afterOperations() ?: return false
        return mode() == FaultMode.FAIL_MID_BATCH && processedCount >= limit
    }
}