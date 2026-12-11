package com.openvid.ai

import android.app.Application
import com.openvid.ai.data.*
import com.openvid.ai.engine.*
import com.openvid.ai.provider.*
import com.openvid.ai.tools.*

/** Manual dependency graph (no DI library). Everything runs inside the app: no backend. */
class AppGraph(app: Application) {
    val keys = SecureKeyStore(app)
    val settings = SettingsStore(app)
    val providers = AIProviderManager(keys, settings)
    val repository = ActivityRepository(ActivityDatabase.get(app).dao())
    private val registry = ToolRegistry(listOf(CalculatorTool(), FileReaderTool(app), FileInfoTool(app), DocumentAnalysisTool(app), CompareTool(app)))
    val engine = LocalAgentEngine(providers, settings, registry, ToolExecutor(registry), AttachmentReader(app), NetworkMonitor(app), repository)
    init { engine.recoverInterrupted() }
}
