package com.andromotion.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andromotion.app.BuildConfig
import com.andromotion.data.ProjectStore

@Composable
fun SettingsScreen(
    legacy: Boolean,
    onToggleLegacy: () -> Unit,
    amoledBlack: Boolean,
    bitrateMbps: Int,
    onToggleTheme: () -> Unit,
    onChangeBitrate: (Int) -> Unit,
    onCheckUpdates: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var cacheMb by remember { mutableLongStateOf(ProjectStore.cacheSizeBytes(context) / (1024 * 1024)) }

    if (LocalLegacy.current) {
        LegacySettings(bitrateMbps, cacheMb, onToggleLegacy, onChangeBitrate, onCheckUpdates, onBack) {
            context.cacheDir.deleteRecursively()
            cacheMb = 0
        }
        return
    }

    Column(Modifier.fillMaxSize().background(cs.background).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("←", fontSize = 18.sp) }
            Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = cs.onBackground)
        }

        Card(colors = CardDefaults.cardColors(containerColor = cs.surface)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Legacy mode", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Switch(checked = legacy, onCheckedChange = { onToggleLegacy() })
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = cs.surface)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("AMOLED Theme", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    Text(if (amoledBlack) "Pure Black (#000000)" else "Pure White (#FFFFFF)", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
                Switch(checked = amoledBlack, onCheckedChange = { onToggleTheme() }, enabled = !legacy)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = cs.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Hardware Export Bitrate", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(8, 12, 16).forEach { mbps ->
                        FilterChip(selected = bitrateMbps == mbps, onClick = { onChangeBitrate(mbps) }, label = { Text("${mbps} Mbps") })
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = cs.surface)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Cache Storage", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    Text("$cacheMb MB", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
                OutlinedButton(onClick = {
                    context.cacheDir.deleteRecursively()
                    cacheMb = 0
                    Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                }) { Text("Clear") }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = cs.surface)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("AndroMotion", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    Text("Version ${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
                Button(onClick = onCheckUpdates) { Text("Check Updates") }
            }
        }
    }
}
