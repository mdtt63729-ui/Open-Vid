package com.openvid.ai.presentation

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.openvid.ai.core.*
import com.openvid.ai.engine.SummaryManager
import com.openvid.ai.viewmodel.AgentActivityViewModel
import com.openvid.ui.AppType
import com.openvid.ui.OpenVidIcon
import com.openvid.ui.LocalColorfulIcons
import kotlinx.coroutines.delay

@Composable
fun ActivityPanel(requestId: String, modifier: Modifier = Modifier, vm: AgentActivityViewModel = viewModel()) {
    val cs = MaterialTheme.colorScheme
    val state by remember(requestId) { vm.state(requestId) }.collectAsState(initial = null)
    val st = state ?: return
    val expanded by remember(requestId) { vm.isExpanded(requestId) }.collectAsState(false)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = st.phase == RequestPhase.RUNNING
    LaunchedEffect(running) { while (running) { now = System.currentTimeMillis(); delay(1000) } }

    val summary = remember(st, now) { SummaryManager.build(st, now) }
    val completedCount = st.activities.count { it.status == ActivityStatus.COMPLETED }
    val totalCount = st.activities.size
    val current = st.activities.lastOrNull { it.status == ActivityStatus.RUNNING }
        ?: st.activities.lastOrNull { it.status != ActivityStatus.PENDING }
    // The compact, tappable label is the live status itself. It starts as Thinking
    // and changes only when the engine reports a real running activity.
    val liveLabel = when (st.phase) {
        RequestPhase.RUNNING -> current?.title?.takeIf { it.isNotBlank() }
            ?: st.thinkingStatus?.label ?: "Thinking..."
        RequestPhase.COMPLETED -> "Completed"
        RequestPhase.FAILED -> "Task failed"
        RequestPhase.CANCELLED -> "Cancelled"
    }
    val accent = when (st.phase) {
        RequestPhase.RUNNING -> Color(0xFF3988D8)
        RequestPhase.COMPLETED -> Color(0xFF239B68)
        RequestPhase.FAILED -> cs.error
        RequestPhase.CANCELLED -> cs.onSurfaceVariant
    }
    val headerIcon = when (st.phase) {
        RequestPhase.RUNNING -> Icons.Default.AutoAwesome
        RequestPhase.COMPLETED -> Icons.Default.CheckCircle
        RequestPhase.FAILED -> Icons.Default.ErrorOutline
        RequestPhase.CANCELLED -> Icons.Default.Cancel
    }

    Surface(
        modifier.fillMaxWidth().animateContentSize(spring(.88f, 420f)),
        shape = RoundedCornerShape(20.dp),
        color = cs.surfaceContainerLowest,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = .55f))
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) "Collapse activity" else "Expand activity") { vm.toggle(requestId) }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).then(Modifier), Alignment.Center) {
                    Surface(color = accent.copy(alpha = .13f), shape = RoundedCornerShape(14.dp)) {
                        Box(Modifier.size(40.dp), Alignment.Center) {
                            if (running) {
                                val pulse by rememberInfiniteTransition(label = "thinking-pulse").animateFloat(.82f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")
                                OpenVidIcon(headerIcon, null, tint = accent, modifier = Modifier.size((22 * pulse).dp))
                            } else OpenVidIcon(headerIcon, null, tint = accent, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.Center) {
                    AnimatedContent(liveLabel, label = "live-thinking-status", transitionSpec = {
                        (fadeIn(tween(220)) + slideInVertically { it / 2 }) togetherWith
                            (fadeOut(tween(140)) + slideOutVertically { -it / 3 })
                    }) { label ->
                        Text(label, style = AppType.body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                            color = if (running) cs.onSurface else accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(formatDuration(summary.elapsedMs), style = AppType.label.copy(fontSize = 11.sp), color = cs.onSurfaceVariant)
                    if (totalCount > 0) Text("$completedCount/$totalCount", style = AppType.label.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = accent)
                }
                val rotation by animateFloatAsState(if (expanded) 180f else 0f, spring(.7f, 450f), label = "activity-chevron")
                OpenVidIcon(Icons.Default.KeyboardArrowDown, null, Modifier.padding(start = 7.dp).size(22.dp).rotate(rotation), tint = cs.onSurfaceVariant)
            }

            val progress = summary.progress
            if (running && progress != null && !expanded) {
                val animated by animateFloatAsState(progress, spring(.9f, 300f), label = "activity-progress")
                LinearProgressIndicator({ animated }, Modifier.fillMaxWidth().height(2.dp), color = accent, trackColor = cs.surfaceContainerHigh)
            }

            AnimatedVisibility(expanded, enter = expandVertically(spring(.9f, 420f)) + fadeIn(tween(180)), exit = shrinkVertically(tween(200)) + fadeOut(tween(100))) {
                Column(Modifier.fillMaxWidth().padding(start = 15.dp, end = 15.dp, bottom = 15.dp)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        Surface(color = accent.copy(alpha = .11f), shape = CircleShape) {
                            Text(if (running) "LIVE" else st.phase.name, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp), style = AppType.label.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = accent)
                        }
                    }
                    st.thoughtSummary?.takeIf { it.isNotBlank() }?.let {
                        Surface(color = cs.surfaceContainerLow, shape = RoundedCornerShape(12.dp)) {
                            Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.Top) {
                                OpenVidIcon(Icons.Default.AutoAwesome, null, tint = Color(0xFF9A73D2), modifier = Modifier.padding(top = 2.dp).size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(it, style = AppType.body.copy(fontSize = 13.sp, lineHeight = 19.sp, fontStyle = FontStyle.Italic), color = cs.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (st.activities.isNotEmpty()) {
                        ActivityTimeline(requestId, st.activities, now, vm)
                    } else {
                        Text("More details will appear here as the task progresses.", style = AppType.label, color = cs.onSurfaceVariant)
                    }
                    st.error?.let { Text(it.message, style = AppType.label, color = cs.error, modifier = Modifier.padding(top = 12.dp)) }
                }
            }
        }
    }
}
