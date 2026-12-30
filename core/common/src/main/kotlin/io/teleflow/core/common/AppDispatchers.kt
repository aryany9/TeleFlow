package io.teleflow.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

interface AppDispatchers {
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
    val main: CoroutineDispatcher
}

class DefaultAppDispatchers : AppDispatchers {
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
    override val main: CoroutineDispatcher = Dispatchers.Main
}

interface Clock {
    fun nowMs(): Long
    fun nowEpochSeconds(): Long = nowMs() / 1000L
}

object SystemClock : Clock {
    override fun nowMs(): Long = System.currentTimeMillis()
}
