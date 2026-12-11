package com.openvid.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.openvid.ai.provider.AgentSettings
import kotlinx.coroutines.launch

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); Switch(checked, onChange) }

/** Provider, user-supplied API key (stored encrypted), model, capability toggles, history clearing. */
@Composable
fun SettingsDialog(vm: ChatViewModel, onDismiss: () -> Unit) {
    val s0 = vm.settings.snapshot()
    var provider by remember { mutableStateOf(s0.providerId) }
    var model by remember { mutableStateOf(s0.model) }
    var baseUrl by remember { mutableStateOf(s0.baseUrl) }
    var system by remember { mutableStateOf(s0.systemPrompt) }
    var web by remember { mutableStateOf(s0.enableWebSearch) }
    var code by remember { mutableStateOf(s0.enableCode) }
    var thoughts by remember { mutableStateOf(s0.includeThoughts) }
    var dynamic by remember { mutableStateOf(s0.dynamicColor) }
    var cleared by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var test by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val hasKey = remember(provider) { vm.keys.has(provider) }
    val cap = vm.providers.get(provider).capabilities
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.providers.all().forEach { p -> FilterChip(provider == p.id, { provider = p.id; model = vm.settings.modelFor(p.id) }, { Text(p.displayName) }) }
                }
                OutlinedTextField(key, { key = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (hasKey) "API key (saved - leave blank to keep)" else "API key") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                OutlinedTextField(model, { model = it }, singleLine = true, label = { Text("Model") }, modifier = Modifier.fillMaxWidth())
                if (provider == "openai_compat") OutlinedTextField(baseUrl, { baseUrl = it }, singleLine = true, label = { Text("Base URL") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(system, { system = it }, minLines = 2, label = { Text("System instruction (optional)") }, modifier = Modifier.fillMaxWidth())
                if (cap.webSearch) SwitchRow("Web search (replaces local tools)", web) { web = it }
                if (cap.codeExecution) SwitchRow("Code execution (provider sandbox)", code) { code = it }
                if (cap.thoughtSummaries) SwitchRow("Show thought summaries", thoughts) { thoughts = it }
                if (android.os.Build.VERSION.SDK_INT >= 31) SwitchRow("Use system colors", dynamic) { dynamic = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        enabled = !testing,
                        onClick = {
                            testing = true; test = null
                            val snap = AgentSettings(provider, model.trim(), system.trim(), web && cap.webSearch, thoughts && cap.thoughtSummaries, baseUrl.trim(), code && cap.codeExecution, dynamic)
                            scope.launch {
                                test = vm.testConnection(snap, key)
                                testing = false
                            }
                        }
                    ) { Text(if (testing) "Testing..." else "Test connection") }
                    test?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 12.dp))
                    }
                }
                TextButton({ vm.clearActivityHistory(); cleared = true }) { Text(if (cleared) "Activity history cleared" else "Clear activity history") }
                Text("Your key stays on this device (encrypted) and is sent only to the provider you choose. Never ship a key inside a public app: it can be extracted.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton({
                vm.saveSettings(AgentSettings(provider, model.trim(), system.trim(), web && cap.webSearch, thoughts && cap.thoughtSummaries, baseUrl.trim(), code && cap.codeExecution, dynamic), key)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
