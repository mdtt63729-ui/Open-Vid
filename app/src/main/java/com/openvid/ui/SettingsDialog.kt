package com.openvid.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.openvid.ai.provider.AgentSettings
import com.openvid.ai.provider.ModelCatalogFetcher
import com.openvid.ai.provider.RemoteModel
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
    var colorfulIcons by remember { mutableStateOf(s0.colorfulIcons) }
    var cleared by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var test by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var fetchingModels by remember { mutableStateOf(false) }
    var fetchedModels by remember { mutableStateOf<List<RemoteModel>>(emptyList()) }
    var modelFetchMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val hasKey = remember(provider) { vm.keys.has(provider) }
    val cap = vm.providers.get(provider).capabilities
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.providers.all().forEach { p -> FilterChip(provider == p.id, { provider = p.id; model = vm.settings.modelFor(p.id); fetchedModels = emptyList(); modelFetchMessage = null }, { Text(p.displayName) }) }
                }
                OutlinedTextField(key, { key = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (provider == "openai_compat") "API key (optional for local servers)" else if (hasKey) "API key (saved - leave blank to keep)" else "API key") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (provider == "openai_compat") OutlinedTextField(baseUrl, { baseUrl = it; fetchedModels = emptyList(); modelFetchMessage = null }, singleLine = true, label = { Text("API Base URL") }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("https://api.openai.com/v1") })
                if (provider == "openai_compat") Text("Use an OpenAI-compatible API endpoint. The app will request its /models list.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Text("Gemini models are fetched directly from Google using your API key.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(model, { model = it }, singleLine = true, label = { Text("Selected model ID") }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Enter a model ID or fetch models below") })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        enabled = !fetchingModels && (provider != "gemini" || key.isNotBlank() || hasKey) && (provider != "openai_compat" || baseUrl.isNotBlank()),
                        onClick = {
                            fetchingModels = true
                            fetchedModels = emptyList()
                            modelFetchMessage = null
                            val effectiveKey = key.trim().ifBlank { vm.keys.get(provider).orEmpty() }
                            val effectiveBase = baseUrl.trim()
                            scope.launch {
                                runCatching { ModelCatalogFetcher.fetch(provider, effectiveKey, effectiveBase) }
                                    .onSuccess { found ->
                                        fetchedModels = found
                                        modelFetchMessage = if (found.isEmpty()) "No models were returned by this API." else "${found.size} models found. Tap one to select it."
                                    }
                                    .onFailure { error ->
                                        modelFetchMessage = "Fetch failed: ${error.message ?: "Unable to load models."}"
                                    }
                                fetchingModels = false
                            }
                        }
                    ) { Text(if (fetchingModels) "Fetching…" else "Fetch models") }
                    Text("Loads models from the selected API", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                modelFetchMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("Fetch failed")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
                if (fetchedModels.isNotEmpty()) {
                    Text("Available models · ${fetchedModels.size}", style = MaterialTheme.typography.titleSmall)
                    Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        fetchedModels.forEach { item ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable { model = item.id },
                                shape = MaterialTheme.shapes.medium,
                                color = if (model == item.id) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = if (model == item.id) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                            ) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.label, style = MaterialTheme.typography.bodyMedium)
                                        if (item.label != item.id) Text(item.id, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (model == item.id) Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(system, { system = it }, minLines = 2, label = { Text("System instruction (optional)") }, modifier = Modifier.fillMaxWidth())
                if (cap.webSearch) SwitchRow("Web search (replaces local tools)", web) { web = it }
                if (cap.codeExecution) SwitchRow("Code execution (provider sandbox)", code) { code = it }
                if (cap.thoughtSummaries) SwitchRow("Show thought summaries", thoughts) { thoughts = it }
                if (android.os.Build.VERSION.SDK_INT >= 31) SwitchRow("Use system colors", dynamic) { dynamic = it }
                Text("App icon style", style = MaterialTheme.typography.titleSmall)
                Text("Choose how icons appear throughout the entire app.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = colorfulIcons, onClick = { colorfulIcons = true }, label = { Text("Colorful") })
                    FilterChip(selected = !colorfulIcons, onClick = { colorfulIcons = false }, label = { Text("Legacy monochrome") })
                }
                Text(if (colorfulIcons) "Colorful semantic icons are enabled by default." else "Icons follow the theme: white in dark mode and black in light mode.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        enabled = !testing,
                        onClick = {
                            testing = true; test = null
                            val snap = AgentSettings(provider, model.trim(), system.trim(), web && cap.webSearch, thoughts && cap.thoughtSummaries, baseUrl.trim(), code && cap.codeExecution, dynamic, colorfulIcons)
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
                Text("Your key stays on this device (encrypted) and is sent only to the provider you choose. OpenAI-compatible local servers may not require a key. Never ship a key inside a public app: it can be extracted.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton({
                vm.saveSettings(AgentSettings(provider, model.trim(), system.trim(), web && cap.webSearch, thoughts && cap.thoughtSummaries, baseUrl.trim(), code && cap.codeExecution, dynamic, colorfulIcons), key)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
