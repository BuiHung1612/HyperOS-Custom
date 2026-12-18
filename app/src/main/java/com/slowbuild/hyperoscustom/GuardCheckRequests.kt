package com.slowbuild.hyperoscustom

import kotlinx.coroutines.channels.Channel

/** Main-thread queue: one consumer, at most one pending pass, and manual feedback is not lost when coalescing. */
internal class GuardCheckRequests {
    internal data class Request(val repair: Boolean, val manual: Boolean)

    private val signal = Channel<Unit>(Channel.CONFLATED)
    private var pending: Request? = null
    val hasPendingManual: Boolean get() = pending?.manual == true

    fun request(repair: Boolean = true, manual: Boolean = false) {
        pending = Request(repair || manual || pending?.repair == true, manual || pending?.manual == true)
        signal.trySend(Unit)
    }

    suspend fun consume(check: suspend (Request) -> Unit) {
        for (event in signal) {
            val request = pending ?: continue
            pending = null
            check(request)
        }
    }
}
