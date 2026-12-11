package com.openvid.ai.engine

import com.openvid.ai.core.*
import com.openvid.ai.core.ActivityStatus.*

/** Pure function: (state, event) -> state. Idempotent per activity id; finished activities are never revived. */
object AgentReducer {
    fun reduce(s: AgentRequestState?, e: AgentEvent): AgentRequestState? {
        if (e.type == EventType.REQUEST_STARTED)
            return AgentRequestState(e.requestId, e.conversationId.orEmpty(), RequestPhase.RUNNING, startedAt = e.timestamp)
        val st = s ?: return null
        if (st.phase.isTerminal) return st
        return when (e.type) {
            EventType.PLAN_CREATED -> st.copy(planKnown = true, activities = e.plan.fold(st.activities) { acc, p ->
                if (acc.any { it.id == p.id }) acc
                else acc + AgentActivity(p.id, st.requestId, p.title, p.description, p.type, PENDING, null, null, emptyMap(), null)
            })
            EventType.ACTIVITY_CREATED ->
                st.change(e) { if (e.status == RUNNING) it.copy(status = RUNNING, startedAt = e.timestamp) else it }
            EventType.ACTIVITY_STARTED, EventType.TOOL_STARTED ->
                st.change(e) { it.copy(status = RUNNING, startedAt = it.startedAt ?: e.timestamp) }
            EventType.ACTIVITY_UPDATED -> st.change(e) { it }
            EventType.ACTIVITY_COMPLETED, EventType.TOOL_COMPLETED ->
                st.change(e) { it.copy(status = COMPLETED, startedAt = it.startedAt ?: e.timestamp, completedAt = e.timestamp) }
            EventType.ACTIVITY_FAILED, EventType.TOOL_FAILED ->
                st.change(e) { it.copy(status = FAILED, startedAt = it.startedAt ?: e.timestamp, completedAt = e.timestamp, error = e.error) }
            EventType.THINKING_UPDATED -> st.copy(thoughtSummary = e.text)
            EventType.RESPONSE_CHUNK -> st.copy(responseText = st.responseText + e.text.orEmpty())
            EventType.RESPONSE_COMPLETED -> st.finish(RequestPhase.COMPLETED, e.timestamp, null)
            EventType.REQUEST_CANCELLED -> st.finish(RequestPhase.CANCELLED, e.timestamp, null)
            EventType.REQUEST_FAILED -> st.finish(RequestPhase.FAILED, e.timestamp, e.error)
            EventType.REQUEST_STARTED -> st
        }
    }

    private fun AgentRequestState.change(e: AgentEvent, f: (AgentActivity) -> AgentActivity): AgentRequestState {
        val id = e.activityId ?: return this
        val i = activities.indexOfFirst { it.id == id }
        val base = if (i >= 0) activities[i] else AgentActivity(
            id, requestId, e.title ?: "Working", e.description.orEmpty(), e.activityType ?: ActivityType.TOOL_EXECUTION,
            PENDING, null, null, emptyMap(), null
        )
        if (base.status.isTerminal) return this
        val u = f(base).let { it.copy(title = e.title ?: it.title, description = e.description ?: it.description, metadata = it.metadata + e.metadata) }
        return copy(activities = if (i >= 0) activities.toMutableList().also { it[i] = u } else activities + u)
    }

    private fun AgentRequestState.finish(phase: RequestPhase, at: Long, err: AgentError?) = copy(
        phase = phase, completedAt = at, error = err,
        activities = activities.map { a ->
            when (a.status) {
                RUNNING -> when (phase) {
                    RequestPhase.COMPLETED -> a.copy(status = COMPLETED, completedAt = at)
                    RequestPhase.CANCELLED -> a.copy(status = CANCELLED, completedAt = at)
                    else -> a.copy(status = FAILED, completedAt = at, error = err)
                }
                PENDING -> a.copy(status = CANCELLED)
                else -> a
            }
        }
    )
}
