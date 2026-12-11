package com.openvid.ai.engine

import com.openvid.ai.core.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Single entry point for events. Creates standardized events with real timestamps and drops duplicates.
 * Lifecycle events have deterministic ids (request:type:activity) so a repeated event is ignored.
 */
class ActivityEventManager(private val sink: (AgentEvent) -> Unit) {
    private val counter = AtomicLong()
    private val seen = ConcurrentHashMap<String, MutableSet<String>>()

    fun publish(e: AgentEvent): Boolean {
        val set = seen.getOrPut(e.requestId) { ConcurrentHashMap.newKeySet() }
        if (!set.add(e.eventId)) return false
        sink(e); return true
    }
    fun release(requestId: String) { seen.remove(requestId) }

    private fun now() = System.currentTimeMillis()
    private fun life(rid: String, t: EventType, aid: String?, e: (String) -> AgentEvent) = publish(e("$rid:${t.name}:${aid ?: counter.incrementAndGet()}"))
    private fun uniq(rid: String) = "$rid:e${counter.incrementAndGet()}"

    fun requestStarted(rid: String, cid: String) = life(rid, EventType.REQUEST_STARTED, null) { AgentEvent(it, rid, EventType.REQUEST_STARTED, now(), conversationId = cid) }
    fun plan(rid: String, items: List<PlannedActivity>) = life(rid, EventType.PLAN_CREATED, null) { AgentEvent(it, rid, EventType.PLAN_CREATED, now(), plan = items) }

    fun created(rid: String, id: String, type: ActivityType, title: String, desc: String = "", running: Boolean = false, meta: Map<String, String> = emptyMap()) =
        life(rid, EventType.ACTIVITY_CREATED, id) { AgentEvent(it, rid, EventType.ACTIVITY_CREATED, now(), id, type, title, desc, if (running) ActivityStatus.RUNNING else ActivityStatus.PENDING, metadata = meta) }
    fun started(rid: String, id: String, desc: String? = null) =
        life(rid, EventType.ACTIVITY_STARTED, id) { AgentEvent(it, rid, EventType.ACTIVITY_STARTED, now(), id, description = desc, status = ActivityStatus.RUNNING) }
    fun updated(rid: String, id: String, desc: String? = null, meta: Map<String, String> = emptyMap()) =
        publish(AgentEvent(uniq(rid), rid, EventType.ACTIVITY_UPDATED, now(), id, description = desc, metadata = meta))
    fun completed(rid: String, id: String, desc: String? = null, meta: Map<String, String> = emptyMap()) =
        life(rid, EventType.ACTIVITY_COMPLETED, id) { AgentEvent(it, rid, EventType.ACTIVITY_COMPLETED, now(), id, description = desc, status = ActivityStatus.COMPLETED, metadata = meta) }
    fun failed(rid: String, id: String, err: AgentError, desc: String? = null) =
        life(rid, EventType.ACTIVITY_FAILED, id) { AgentEvent(it, rid, EventType.ACTIVITY_FAILED, now(), id, description = desc, status = ActivityStatus.FAILED, error = err) }

    fun toolStarted(rid: String, id: String, type: ActivityType, title: String, desc: String, meta: Map<String, String>) =
        life(rid, EventType.TOOL_STARTED, id) { AgentEvent(it, rid, EventType.TOOL_STARTED, now(), id, type, title, desc, ActivityStatus.RUNNING, metadata = meta) }
    fun toolCompleted(rid: String, id: String, desc: String, meta: Map<String, String> = emptyMap()) =
        life(rid, EventType.TOOL_COMPLETED, id) { AgentEvent(it, rid, EventType.TOOL_COMPLETED, now(), id, description = desc, status = ActivityStatus.COMPLETED, metadata = meta) }
    fun toolFailed(rid: String, id: String, type: ActivityType, title: String, err: AgentError, meta: Map<String, String> = emptyMap()) =
        life(rid, EventType.TOOL_FAILED, id) { AgentEvent(it, rid, EventType.TOOL_FAILED, now(), id, type, title, err.message, ActivityStatus.FAILED, error = err, metadata = meta) }

    fun thinking(rid: String, text: String) = publish(AgentEvent(uniq(rid), rid, EventType.THINKING_UPDATED, now(), text = text))
    fun chunk(rid: String, text: String) = publish(AgentEvent(uniq(rid), rid, EventType.RESPONSE_CHUNK, now(), text = text))
    fun responseCompleted(rid: String) = life(rid, EventType.RESPONSE_COMPLETED, null) { AgentEvent(it, rid, EventType.RESPONSE_COMPLETED, now()) }
    fun cancelled(rid: String) = life(rid, EventType.REQUEST_CANCELLED, null) { AgentEvent(it, rid, EventType.REQUEST_CANCELLED, now(), error = AgentError(ErrorKind.CANCELLED, "Cancelled", true)) }
    fun requestFailed(rid: String, err: AgentError) = life(rid, EventType.REQUEST_FAILED, null) { AgentEvent(it, rid, EventType.REQUEST_FAILED, now(), error = err) }
}
