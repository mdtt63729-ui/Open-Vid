package com.openvid.ai.data

import com.openvid.ai.core.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

/** One transactional write per FINISHED request (no per-event writes). Stores no keys, prompts or raw payloads. */
class ActivityRepository(private val dao: ActivityDao) {
    suspend fun save(s: AgentRequestState, userRef: Long, responseRef: Long) {
        if (!s.phase.isTerminal) return
        val req = RequestEntity(s.requestId, s.conversationId, userRef, responseRef, s.startedAt, s.completedAt, s.phase.name, s.error?.kind?.name, s.error?.message)
        val acts = s.activities.mapIndexed { i, a ->
            ActivityEntity(s.requestId, a.id, i, a.title, a.description, a.type.name, a.status.name, a.startedAt, a.completedAt,
                JSONObject(a.metadata as Map<*, *>).toString(), a.error?.kind?.name, a.error?.message)
        }
        dao.saveAll(req, acts)
    }
    /** Marks the request as running in storage so a crash can be detected on the next launch. */
    suspend fun begin(s: AgentRequestState, userRef: Long, responseRef: Long) =
        dao.insertRequest(RequestEntity(s.requestId, s.conversationId, userRef, responseRef, s.startedAt, null, RequestPhase.RUNNING.name, null, null))
    suspend fun recover(before: Long) = dao.markInterrupted(before)
    fun observe(conversationId: String): Flow<List<RequestWithActivities>> = dao.observeConversation(conversationId)
    suspend fun load(requestId: String) = dao.get(requestId)
    suspend fun clearAll() = dao.clearAll()
    suspend fun clearConversation(id: String) = dao.clearConversation(id)
}

/** Rebuilds a UI state from stored history (used when a request is no longer in memory). */
fun RequestWithActivities.toState(): AgentRequestState = AgentRequestState(
    request.requestId, request.conversationId, RequestPhase.valueOf(request.phase),
    activities.sortedBy { it.orderIndex }.map { a ->
        AgentActivity(a.id, a.requestId, a.title, a.description, ActivityType.valueOf(a.type), ActivityStatus.valueOf(a.status), a.startedAt, a.completedAt,
            runCatching { JSONObject(a.metadataJson).let { j -> j.keys().asSequence().associateWith { k -> j.optString(k) } } }.getOrDefault(emptyMap()),
            a.errorKind?.let { AgentError(ErrorKind.valueOf(it), a.errorMessage.orEmpty(), false) })
    },
    planKnown = false, startedAt = request.startedAt, completedAt = request.completedAt,
    error = request.errorKind?.let { AgentError(ErrorKind.valueOf(it), request.errorMessage.orEmpty(), true) },
)
