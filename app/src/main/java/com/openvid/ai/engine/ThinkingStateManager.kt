package com.openvid.ai.engine

import com.openvid.ai.core.*

/** Maps the activity that is REALLY running to one of the allowed high-level statuses. Nothing is random or timed. */
object ThinkingStateManager {
    fun derive(s: AgentRequestState): ThinkingStatus? = when (s.phase) {
        RequestPhase.COMPLETED -> ThinkingStatus.COMPLETED
        RequestPhase.FAILED, RequestPhase.CANCELLED -> null
        RequestPhase.RUNNING -> {
            val a = s.activities.lastOrNull { it.status == ActivityStatus.RUNNING }
            when (a?.type) {
                null -> ThinkingStatus.THINKING
                ActivityType.THINKING -> if (a?.id?.endsWith(":prepare") == true) ThinkingStatus.UNDERSTANDING else ThinkingStatus.THINKING
                ActivityType.PLANNING -> ThinkingStatus.PLANNING
                ActivityType.SEARCHING -> ThinkingStatus.SEARCHING
                ActivityType.COMPARING -> ThinkingStatus.COMPARING
                ActivityType.REVIEWING -> ThinkingStatus.REVIEWING
                ActivityType.GENERATING_RESPONSE, ActivityType.WRITING -> ThinkingStatus.PREPARING
                ActivityType.READING, ActivityType.CALCULATING, ActivityType.TOOL_EXECUTION, ActivityType.CODE_EXECUTION -> ThinkingStatus.ANALYZING
            }
        }
    }
}
