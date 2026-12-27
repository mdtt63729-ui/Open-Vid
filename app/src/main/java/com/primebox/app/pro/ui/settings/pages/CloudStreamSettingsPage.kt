package com.primebox.app.pro.ui.settings.pages

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lagradost.api.CloudStreamManager
import com.lagradost.api.CloudStreamMetadata
import com.lagradost.api.CloudStreamProviders
import com.lagradost.api.CloudStreamSettings
import com.lagradost.api.CloudStreamStartup
import com.lagradost.api.RepoPipeline
import com.primebox.app.pro.core.registry.PluginRegistry
import com.primebox.app.pro.data.CloudStreamCatalog
import com.primebox.app.pro.ui.settings.components.OpenSettingsSectionHeader
import com.primebox.app.pro.ui.settings.components.SettingsScaffold
import com.primebox.app.pro.ui.theme.Dimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The CloudStream Extensions page: the same job as the JS plugin page, for .cs3 files.
 *
 * Add a CloudStream repo.json, see the installed extensions with their icons, switch one
 * on/off, or remove it. Every change is mirrored into the shared PluginRegistry, so a
 * .cs3 extension behaves exactly like a JavaScript plugin everywhere in the app.
 */
@Composable
fun CloudStreamSettingsPage(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var repo by remember { mutableStateOf(CloudStreamSettings.repoUrl(context) ?: CloudStreamStartup.savedRepo(context) ?: "") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var failures by remember { mutableStateOf(emptyList<String>()) }
    var installed by remember { mutableStateOf(CloudStreamManager.installed(context)) }
    var loaded by remember { mutableStateOf(CloudStreamProviders.names()) }
    var reloadKey by remember { mutableStateOf(0) }

    SettingsScaffold(title = "CloudStream Extensions", onBack = onBack, modifier = modifier) { _ ->
        OpenSettingsSectionHeader(title = "Repository")

        Spacer(Modifier.height(Dimens.spacing8))
        Text(
            "${installed.size} installed · ${loaded.size} loaded",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(Dimens.spacing12))
        OutlinedTextField(
            value = repo,
            onValueChange = { repo = it },
            label = { Text("CloudStream repo.json link") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(Dimens.spacing8))
        OutlinedButton(
            enabled = !busy && repo.isNotBlank(),
            onClick = {
                busy = true
                status = "Fetching…"
                scope.launch {
                    val report = withContext(Dispatchers.IO) {
                        runCatching {
                            CloudStreamSettings.setRepoUrl(context, repo)
                            CloudStreamStartup.setRepo(context, repo)
                            RepoPipeline.installAll(context, repo)
                        }.getOrNull()
                    }
                    installed = CloudStreamManager.installed(context)
                    loaded = CloudStreamProviders.names()
                    runCatching { CloudStreamCatalog.registerLoaded(PluginRegistry.Default) }
                    busy = false
                    failures = report?.failed ?: emptyList()
                    status = when {
                        report == null -> "Could not reach the repository"
                        else -> "${report.installed} of ${report.found} installed" +
                            if (report.failed.isEmpty()) "" else " · ${report.failed.size} failed"
                    }
                    reloadKey++
                }
            }
        ) { Text(if (busy) "Working…" else "Fetch extensions", color = MaterialTheme.colorScheme.onSurface) }

        if (status.isNotBlank()) {
            Spacer(Modifier.height(Dimens.spacing8))
            Text(status, style = MaterialTheme.typography.bodySmall)
        }

        if (failures.isNotEmpty()) {
            Spacer(Modifier.height(Dimens.spacing8))
            Text("Why they failed", style = MaterialTheme.typography.titleSmall)
            failures.take(10).forEach { why ->
                Text(
                    "• $why",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        Spacer(Modifier.height(Dimens.spacing20))
        OpenSettingsSectionHeader(title = "Installed (${installed.size})")

        if (installed.isEmpty()) {
            Spacer(Modifier.height(Dimens.spacing8))
            Text(
                "Nothing installed yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            installed.forEach { name ->
                val icon = remember(name, reloadKey) { CloudStreamMetadata.iconUrl(context, name) }
                val desc = remember(name, reloadKey) { CloudStreamMetadata.description(context, name) }
                val working = loaded.any { it.equals(name, true) || it.contains(name, true) }
                var enabled by remember(name) { mutableStateOf(CloudStreamSettings.isPluginEnabled(context, name)) }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                ) {
                    // Extension icon (from the repo's plugins.json iconUrl), like a JS plugin logo.
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(Dimens.HairlineWidth, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!icon.isNullOrBlank()) {
                            AsyncImage(
                                model = icon,
                                contentDescription = name,
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Text(
                                name.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            desc ?: if (working) "Working" else "Not loaded",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (working) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            maxLines = 2
                        )
                    }

                    Switch(checked = enabled, onCheckedChange = { on ->
                        enabled = on
                        CloudStreamSettings.setPluginEnabled(context, name, on)
                        PluginRegistry.Default.setPluginEnabled(name, on)
                    })

                    OutlinedButton(onClick = {
                        CloudStreamManager.uninstall(context, name)
                        runCatching { PluginRegistry.Default.unregisterPlugin(name) }
                        installed = CloudStreamManager.installed(context)
                        loaded = CloudStreamProviders.names()
                        reloadKey++
                    }) { Text("Remove", color = MaterialTheme.colorScheme.onSurface) }
                }
            }
        }

        Spacer(Modifier.height(Dimens.spacing24))
    }
}
