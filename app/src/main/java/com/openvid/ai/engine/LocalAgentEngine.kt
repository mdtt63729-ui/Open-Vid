package com.openvid.ai.engine

import com.openvid.ai.core.*
import com.openvid.ai.data.ActivityRepository
import com.openvid.ai.provider.*
import com.openvid.ai.tools.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import java.util.UUID

object ContextManager {
    fun trim(turns: List<Turn>, maxTurns: Int = 24, maxChars: Int = 80_000): List<Turn> {
        fun size(l: List<Turn>) = l.sumOf { t -> t.parts.sumOf { (it as? Part.Text)?.text?.length ?: 0 } }
        var t = turns.takeLast(maxTurns)
        while (t.size > 1 && size(t) > maxChars) t = t.drop(1)
        while (t.isNotEmpty() && t.first().role == TurnRole.MODEL) t = t.drop(1)
        return t
    }
}

/**
 * Local agent engine. Every activity/tool/status in the state is published because the corresponding
 * operation really started/finished here; nothing is timed or scripted.
 */
class LocalAgentEngine(
    private val providers: AIProviderManager, private val settings: SettingsStore, private val tools: ToolRegistry,
    private val executor: ToolExecutor, private val attachments: AttachmentReader, private val network: NetworkMonitor,
    private val repository: ActivityRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tasks = AgentTaskManager(scope)
    private val states = MutableStateFlow<Map<String, AgentRequestState>>(emptyMap())
    private val _events = MutableSharedFlow<AgentEvent>(extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<AgentEvent> = _events

    private val bus = ActivityEventManager { e ->
        states.update { m -> AgentReducer.reduce(m[e.requestId], e)?.let { m + (e.requestId to it) } ?: m }
        _events.tryEmit(e)
    }

    fun observe(requestId: String): Flow<AgentRequestState?> = states.map { it[requestId] }.distinctUntilChanged()
    fun snapshot(requestId: String): AgentRequestState? = states.value[requestId]
    fun cancel(requestId: String) = tasks.cancel(requestId)
    fun close() { tasks.cancelAll(); scope.cancel() }

    /** Registers the request synchronously (so a "Thinking" state exists immediately) and runs it in the background. */
    fun start(input: AgentInput): String {
        val rid = "req_" + UUID.randomUUID().toString().substring(0, 12)
        bus.requestStarted(rid, input.conversationId)
        tasks.launch(rid) { run(rid, input) }
        return rid
    }

    /** Requests that were RUNNING when a previous process died are marked as interrupted. */
    fun recoverInterrupted() { val before = System.currentTimeMillis(); scope.launch { runCatching { repository.recover(before) } } }

    private suspend fun run(rid: String, input: AgentInput) {
        states.value[rid]?.let { s -> runCatching { repository.begin(s, input.userMessageRef, input.responseRef) } }
        val cfg = settings.snapshot()
        val provider = providers.get(cfg.providerId)
        val cap = provider.capabilities
        val prepId = "$rid:prepare"; val readId = "$rid:read"; val respondId = "$rid:respond"
        var round = 1
        var thinkId: String? = "$rid:model1"
        var respondStarted = false; var gotText = false
        var finishReason: String? = null
        val hasAtt = input.attachments.isNotEmpty()
        bus.plan(rid, buildList {
            add(PlannedActivity(prepId, ActivityType.THINKING, "Understanding your request", "Preparing conversation context"))
            if (hasAtt) add(PlannedActivity(readId, ActivityType.READING, "Reading attachments"))
            add(PlannedActivity("$rid:model1", ActivityType.THINKING, "Thinking", "Waiting for ${provider.displayName}"))
            add(PlannedActivity(respondId, ActivityType.GENERATING_RESPONSE, "Generating response"))
        })
        try {
            bus.started(rid, prepId)
            if (!network.isOnline()) throw AgentException(AgentError(ErrorKind.NETWORK_UNAVAILABLE, "No internet connection.", true))
            if (!provider.isConfigured()) throw AgentException(AgentError(ErrorKind.AUTH_FAILED, "Add your ${provider.displayName} API key in AI settings.", false))
            val turns = ContextManager.trim(input.history).toMutableList()
            val toolCtx = ToolContext(rid, input.attachments)
            val useSearch = cfg.enableWebSearch && cap.webSearch
            val useCode = cfg.enableCode && cap.codeExecution
            val specs = if (cap.toolCalling && !useSearch && !useCode) tools.specsFor(toolCtx) else emptyList()
            bus.completed(rid, prepId, "Conversation context ready")

            val userParts = mutableListOf<Part>(Part.Text(input.userText.ifBlank { "(See the attached files.)" }))
            if (hasAtt) {
                bus.started(rid, readId)
                val r = attachments.read(input.attachments, cap.inlineMedia, specs.any { it.name == "read_file" }, cap.inlineMimeTypes)
                userParts += r.parts
                when {
                    r.failures.isEmpty() -> bus.completed(rid, readId, "${r.read} attachment(s) read")
                    r.read == 0 -> bus.failed(rid, readId, AgentError(ErrorKind.TOOL_FAILED, r.failures.joinToString("; ").take(300), false))
                    else -> bus.completed(rid, readId, "${r.read} read, ${r.failures.size} skipped", mapOf("skipped" to r.failures.joinToString("; ").take(300)))
                }
                if (r.failures.isNotEmpty()) userParts += Part.Text("[Some attachments could not be read: ${r.failures.joinToString("; ")}]")
            }
            turns += Turn(TurnRole.USER, userParts)

            var searchCount = 0; var codeCount = 0; var openCode: String? = null
            bus.started(rid, thinkId!!, "Waiting for ${provider.displayName}")
            while (true) {
                val calls = mutableListOf<Part.FunctionCall>()
                val roundText = StringBuilder()
                val req = ProviderRequest(cfg.model.ifBlank { settings.modelFor(cfg.providerId) }, cfg.systemPrompt, turns, specs, useSearch, cfg.includeThoughts && cap.thoughtSummaries, useCode)
                provider.stream(req).collect { ev ->
                    when (ev) {
                        is ProviderEvent.TextDelta -> {
                            thinkId?.let { bus.completed(rid, it) }; thinkId = null
                            if (!respondStarted) { bus.started(rid, respondId, "Receiving the answer"); respondStarted = true }
                            roundText.append(ev.text); gotText = true; bus.chunk(rid, ev.text)
                        }
                        is ProviderEvent.ThoughtSummary -> bus.thinking(rid, ev.text)
                        is ProviderEvent.ToolCall -> { thinkId?.let { bus.completed(rid, it) }; thinkId = null; calls += ev.call }
                        is ProviderEvent.SearchPerformed -> {
                            thinkId?.let { bus.completed(rid, it) }; thinkId = null
                            val id = "$rid:search:${searchCount++}"
                            bus.created(rid, id, ActivityType.SEARCHING, "Searching the web", ev.queries.joinToString(", ").take(200), true, mapOf("reportedBy" to provider.displayName))
                            bus.completed(rid, id, "Found ${ev.sources.size} source(s)", mapOf("sources" to ev.sources.take(5).joinToString("; ")))
                        }
                        is ProviderEvent.CodeStarted -> {
                            thinkId?.let { bus.completed(rid, it) }; thinkId = null
                            val id = "$rid:code:${codeCount++}"; openCode = id
                            bus.created(rid, id, ActivityType.CODE_EXECUTION, "Running code", "Executing ${ev.language.lowercase()} in the provider sandbox", true,
                                mapOf("language" to ev.language.lowercase(), "code" to ev.code.take(300), "reportedBy" to provider.displayName))
                        }
                        is ProviderEvent.CodeFinished -> {
                            openCode?.let { id ->
                                if (ev.outcome.contains("OK")) bus.completed(rid, id, "Code finished", mapOf("output" to ev.output.take(300)))
                                else bus.failed(rid, id, AgentError(ErrorKind.TOOL_FAILED, "Code execution ${ev.outcome.lowercase().replace('_', ' ')}", false))
                            }; openCode = null
                        }
                        is ProviderEvent.Finished -> finishReason = ev.reason
                        is ProviderEvent.Failure -> throw AgentException(ev.error)
                    }
                }
                if (calls.isEmpty()) break
                if (round >= MAX_ROUNDS) throw AgentException(AgentError(ErrorKind.PROVIDER_ERROR, "Stopped after $MAX_ROUNDS tool steps.", true))
                turns += Turn(TurnRole.MODEL, buildList { if (roundText.isNotEmpty()) add(Part.Text(roundText.toString())); addAll(calls) })
                val responses = coroutineScope {
                    calls.mapIndexed { i, c -> async { executor.run(rid, "$rid:tool:r$round:$i", c, toolCtx, bus) } }.awaitAll()
                }
                turns += Turn(TurnRole.USER, responses)
                round++
                thinkId = "$rid:model$round"
                bus.created(rid, thinkId!!, ActivityType.REVIEWING, "Reviewing tool results", "Waiting for ${provider.displayName} to use the results", true)
            }
            if (!gotText) {
                val blocked = finishReason != null && finishReason !in OK_REASONS
                throw AgentException(AgentError(ErrorKind.PROVIDER_ERROR,
                    if (blocked) "The response was stopped by the provider ($finishReason)." else "The model returned an empty response.", true))
            }
            thinkId?.let { bus.completed(rid, it) }
            bus.completed(rid, respondId)
            bus.responseCompleted(rid)
        } catch (e: CancellationException) {
            bus.cancelled(rid); throw e
        } catch (e: AgentException) {
            bus.requestFailed(rid, remap(e.error, respondStarted))
        } catch (t: Throwable) {
            bus.requestFailed(rid, remap(ErrorMapper.map(t), respondStarted))
        } finally {
            withContext(NonCancellable) {
                states.value[rid]?.let { runCatching { repository.save(it, input.userMessageRef, input.responseRef) } }
                bus.release(rid); prune()
            }
        }
    }

    private fun remap(e: AgentError, streamed: Boolean) =
        if (streamed && (e.kind == ErrorKind.NETWORK_UNAVAILABLE || e.kind == ErrorKind.TIMEOUT))
            AgentError(ErrorKind.STREAMING_INTERRUPTED, "The connection was lost while the answer was streaming.", true) else e

    private fun prune() = states.update { m ->
        if (m.size <= 200) m else m - m.values.filter { it.phase.isTerminal }.sortedBy { it.startedAt }.take(m.size - 200).map { it.requestId }.toSet()
    }

    private companion object { const val MAX_ROUNDS = 6; val OK_REASONS = setOf("STOP", "MAX_TOKENS", "stop", "length") }
}
