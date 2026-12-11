package com.openvid.ai.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openvid.ai.core.AgentActivity
import com.openvid.ui.AppType

/** Full details of one activity (opened with a long press): status, duration, tool info, result summary, error. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityDetailSheet(a: AgentActivity, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = cs.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusGlyph(a.status, 26.dp); Spacer(Modifier.width(12.dp))
                Text(a.title, style = AppType.sub.copy(fontSize = 20.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Start))
            }
            Text("${a.status.name.lowercase().replaceFirstChar { it.uppercase() }}" + (a.durationMs?.let { " · ${formatDuration(it)}" } ?: ""), style = AppType.label, color = cs.onSurfaceVariant)
            if (a.description.isNotBlank()) Text(a.description, style = AppType.body)
            a.metadata.forEach { (k, v) -> if (v.isNotBlank()) Text("${k.replaceFirstChar { it.uppercase() }}: $v", style = AppType.label, color = cs.onSurfaceVariant) }
            a.error?.let { Text(it.message, style = AppType.body, color = cs.error) }
        }
    }
}
