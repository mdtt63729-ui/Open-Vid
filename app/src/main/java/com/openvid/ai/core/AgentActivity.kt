package com.openvid.ai.core

data class AgentActivity(
    val id: String,
    val requestId: String,
    val title: String,
    val description: String,
    val type: ActivityType,
    val status: ActivityStatus,
    val startedAt: Long?,
    val completedAt: Long?,
    val metadata: Map<String, String>,
    val error: AgentError?,
) {
    val durationMs: Long? get() = if (startedAt != null && completedAt != null) completedAt - startedAt else null
}
