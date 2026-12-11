package com.openvid.ai.tools

import com.openvid.ai.core.*
import com.openvid.ai.engine.ActivityEventManager
import com.openvid.ai.provider.ToolSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class ToolException(message: String) : Exception(message)
data class ToolContext(val requestId: String, val attachments: List<AttachmentRef>)
data class ToolResult(val summary: String, val output: String)

interface Tool {
    val spec: ToolSpec
    val activityType: ActivityType
    val title: String
    val timeoutMs: Long get() = 15_000
    /** Capability-based: a tool that can't work right now is simply not offered to the model. */
    fun isAvailable(ctx: ToolContext): Boolean
    /** Short, safe description of what is about to run (no secrets). */
    fun describe(args: JSONObject): String
    suspend fun execute(args: JSONObject, ctx: ToolContext): ToolResult
}

class ToolRegistry(private val tools: List<Tool>) {
    fun find(name: String) = tools.firstOrNull { it.spec.name == name }
    fun specsFor(ctx: ToolContext) = tools.filter { it.isAvailable(ctx) }.map { it.spec }
}

/** Runs a tool and publishes its REAL lifecycle: TOOL_STARTED then TOOL_COMPLETED or TOOL_FAILED. */
class ToolExecutor(private val registry: ToolRegistry) {
    suspend fun run(rid: String, activityId: String, call: Part.FunctionCall, ctx: ToolContext, bus: ActivityEventManager): Part.FunctionResponse {
        val tool = registry.find(call.name)
        val args = runCatching { JSONObject(call.argsJson) }.getOrElse { JSONObject() }
        if (tool == null || !tool.isAvailable(ctx)) {
            val err = AgentError(ErrorKind.TOOL_FAILED, "The requested tool \"${call.name}\" is not available.", false)
            bus.toolFailed(rid, activityId, ActivityType.TOOL_EXECUTION, "Tool unavailable", err, mapOf("tool" to call.name))
            return resp(call.name, "error", err.message, call.id)
        }
        bus.toolStarted(rid, activityId, tool.activityType, tool.title, tool.describe(args), mapOf("tool" to tool.spec.name, "purpose" to tool.spec.description))
        return try {
            val r = withTimeout(tool.timeoutMs) { tool.execute(args, ctx) }
            bus.toolCompleted(rid, activityId, r.summary)
            resp(call.name, "result", r.output, call.id)
        } catch (e: TimeoutCancellationException) {
            val err = AgentError(ErrorKind.TOOL_FAILED, "${tool.title} timed out.", true)
            bus.toolFailed(rid, activityId, tool.activityType, tool.title, err); resp(call.name, "error", err.message, call.id)
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) {
            val err = AgentError(ErrorKind.TOOL_FAILED, (e.message ?: "Tool failed").take(200), false)
            bus.toolFailed(rid, activityId, tool.activityType, tool.title, err); resp(call.name, "error", err.message, call.id)
        }
    }
    private fun resp(name: String, k: String, v: String, callId: String?) = Part.FunctionResponse(name, JSONObject().put(k, v).toString(), callId)
}
