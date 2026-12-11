package com.openvid.ai.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.openvid.ai.core.AgentRequestState
import com.openvid.ai.data.toState
import com.openvid.ai.engine.AgentSummary
import com.openvid.ai.engine.SummaryManager
import com.openvid.OpenVidApp
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** State holder for the Summary / Timeline UI. Expanded flags live here, so they survive recomposition and rotation. */
class AgentActivityViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as OpenVidApp).graph
    private val expanded = MutableStateFlow<Set<String>>(emptySet())

    /** Live state while the engine holds it; otherwise restored from Room history. */
    fun state(requestId: String): Flow<AgentRequestState?> = flow {
        if (graph.engine.snapshot(requestId) == null) emit(graph.repository.load(requestId)?.toState())
        else emitAll(graph.engine.observe(requestId))
    }
    fun summary(requestId: String): Flow<AgentSummary?> = state(requestId).map { s -> s?.let { SummaryManager.build(it) } }
    fun isExpanded(key: String): Flow<Boolean> = expanded.map { key in it }.distinctUntilChanged()
    fun toggle(key: String) = expanded.update { if (key in it) it - key else it + key }
    fun history(conversationId: String) = graph.repository.observe(conversationId)
    fun clearHistory() { viewModelScope.launch { graph.repository.clearAll() } }
}
