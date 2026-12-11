package com.openvid.ai.engine

import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap

/** Owns one coroutine per request (structured under the engine scope) so each can be cancelled independently. */
class AgentTaskManager(private val scope: CoroutineScope) {
    private val jobs = ConcurrentHashMap<String, Job>()
    fun launch(requestId: String, block: suspend CoroutineScope.() -> Unit): Job {
        val j = scope.launch(block = block)
        jobs[requestId] = j
        j.invokeOnCompletion { jobs.remove(requestId) }
        return j
    }
    fun cancel(requestId: String) { jobs[requestId]?.cancel(CancellationException("Cancelled by user")) }
    fun isActive(requestId: String) = jobs[requestId]?.isActive == true
    fun cancelAll() { jobs.values.forEach { it.cancel() } }
}
