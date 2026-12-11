package com.openvid.ai.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openvid.ai.core.AgentActivity
import com.openvid.ui.AppType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityDetailSheet(a: AgentActivity, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = cs.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActivityTypeIcon(a.type, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.title, style = AppType.sub.copy(fontSize = 19.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Start))
                    Text(a.status.name.lowercase().replaceFirstChar { it.uppercase() } + (a.durationMs?.let { " · ${formatDuration(it)}" } ?: ""), style = AppType.label, color = cs.onSurfaceVariant)
                }
                StatusGlyph(a.status, 23.dp)
            }
            if (a.description.isNotBlank()) Surface(color = cs.surfaceContainerLow, shape = RoundedCornerShape(13.dp)) {
                Text(a.description, Modifier.fillMaxWidth().padding(13.dp), style = AppType.body.copy(fontSize = 14.sp), color = cs.onSurfaceVariant)
            }
            a.metadata.forEach { (key, value) -> if (value.isNotBlank()) Text("${key.replaceFirstChar { it.uppercase() }}: $value", style = AppType.label, color = cs.onSurfaceVariant) }
            a.error?.let { Text(it.message, style = AppType.body, color = cs.error) }
        }
    }
}
