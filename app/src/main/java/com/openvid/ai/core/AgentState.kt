package com.openvid.ai.core

import android.net.Uri
import com.openvid.ai.engine.ThinkingStateManager

enum class RequestPhase { RUNNING, COMPLETED, FAILED, CANCELLED; val isTerminal get() = this != RUNNING }

enum class ThinkingStatus(val label: String) {
    THINKING("Thinking..."), UNDERSTANDING("Understanding your request..."), ANALYZING("Analyzing information..."),
    PLANNING("Planning the task..."), SEARCHING("Searching..."), COMPARING("Comparing information..."),
    REVIEWING("Reviewing results..."), PREPARING("Preparing the response..."), COMPLETED("Completed.")
}

data class AgentRequestState(
    val requestId: String,
    val conversationId: String,
    val phase: RequestPhase,
    val activities: List<AgentActivity> = emptyList(),
    /** True once PLAN_CREATED was received, i.e. pending activities are meaningful. */
    val planKnown: Boolean = false,
    val responseText: String = "",
    /** Provider-supplied thought summary (only when the user enabled it and the provider supports it). */
    val thoughtSummary: String? = null,
    val startedAt: Long,
    val completedAt: Long? = null,
    val error: AgentError? = null,
) {
    /** Derived from the activity that is actually running. Null when the request ended with failure/cancel. */
    val thinkingStatus: ThinkingStatus? get() = ThinkingStateManager.derive(this)
}

/* ---- conversation model shared by engine and providers ---- */
enum class TurnRole { USER, MODEL }
sealed interface Part {
    data class Text(val text: String) : Part
    data class Inline(val mimeType: String, val base64: String) : Part
    data class FunctionCall(val name: String, val argsJson: String, val signature: String? = null, val id: String? = null) : Part
    data class FunctionResponse(val name: String, val responseJson: String, val callId: String? = null) : Part
}
data class Turn(val role: TurnRole, val parts: List<Part>)

data class AttachmentRef(val uri: Uri, val name: String, val mimeType: String? = null)
data class AgentInput(
    val conversationId: String,
    val userMessageRef: Long,
    val responseRef: Long,
    val history: List<Turn>,
    val userText: String,
    val attachments: List<AttachmentRef>,
)
