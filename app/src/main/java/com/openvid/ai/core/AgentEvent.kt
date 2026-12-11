package com.openvid.ai.core

enum class EventType {
    REQUEST_STARTED, THINKING_UPDATED, PLAN_CREATED, ACTIVITY_CREATED, ACTIVITY_STARTED, ACTIVITY_UPDATED,
    ACTIVITY_COMPLETED, ACTIVITY_FAILED, TOOL_STARTED, TOOL_COMPLETED, TOOL_FAILED,
    RESPONSE_CHUNK, RESPONSE_COMPLETED, REQUEST_CANCELLED, REQUEST_FAILED
}

enum class ActivityType { THINKING, PLANNING, SEARCHING, READING, WRITING, COMPARING, CALCULATING, TOOL_EXECUTION, CODE_EXECUTION, REVIEWING, GENERATING_RESPONSE }

enum class ActivityStatus {
    PENDING, RUNNING, COMPLETED, FAILED, CANCELLED;
    val isTerminal get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

enum class ErrorKind { NETWORK_UNAVAILABLE, AUTH_FAILED, RATE_LIMITED, TIMEOUT, PROVIDER_ERROR, TOOL_FAILED, STREAMING_INTERRUPTED, CANCELLED }

/** User-safe error. Never contains keys, prompts or raw provider payloads. */
data class AgentError(val kind: ErrorKind, val message: String, val retryable: Boolean)
class AgentException(val error: AgentError) : Exception(error.message)

data class PlannedActivity(val id: String, val type: ActivityType, val title: String, val description: String = "")

/** Unified event. [timestamp] is always the real wall-clock time at which the engine published it. */
data class AgentEvent(
    val eventId: String,
    val requestId: String,
    val type: EventType,
    val timestamp: Long,
    val activityId: String? = null,
    val activityType: ActivityType? = null,
    val title: String? = null,
    val description: String? = null,
    val status: ActivityStatus? = null,
    val text: String? = null,
    val error: AgentError? = null,
    val plan: List<PlannedActivity> = emptyList(),
    val metadata: Map<String, String> = emptyMap(),
    val conversationId: String? = null,
)
