package com.openvid.ai.engine

import com.openvid.ai.core.*

data class AgentSummary(
    val heading: String = "Activity Summary",
    val current: AgentActivity?,
    val completed: List<AgentActivity>,
    val running: List<AgentActivity>,
    /** Only filled when the task plan is known. */
    val pending: List<AgentActivity>,
    val failed: List<AgentActivity>,
    val cancelled: List<AgentActivity>,
    val elapsedMs: Long,
    /** Step-based (completed / known steps). Null unless the plan is known. Never a made-up percentage. */
    val progress: Float?,
)

object SummaryManager {
    fun build(s: AgentRequestState, now: Long = System.currentTimeMillis()): AgentSummary {
        fun by(st: ActivityStatus) = s.activities.filter { it.status == st }
        val done = by(ActivityStatus.COMPLETED)
        return AgentSummary(
            current = s.activities.lastOrNull { it.status == ActivityStatus.RUNNING },
            completed = done, running = by(ActivityStatus.RUNNING),
            pending = if (s.planKnown) by(ActivityStatus.PENDING) else emptyList(),
            failed = by(ActivityStatus.FAILED), cancelled = by(ActivityStatus.CANCELLED),
            elapsedMs = (s.completedAt ?: now) - s.startedAt,
            progress = if (s.planKnown && s.activities.isNotEmpty()) done.size.toFloat() / s.activities.size else null,
        )
    }
}
