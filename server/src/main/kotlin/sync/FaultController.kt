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

    fun set(mode: FaultMode, delayMillis: Long = 3000L) {
        current.set(mode)
        delayMs.set(delayMillis)
    }

    fun mode(): FaultMode = current.get()
    fun delayMillis(): Long = delayMs.get()
}