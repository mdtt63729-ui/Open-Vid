package com.openvid.ai.presentation

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.openvid.ai.core.*
import com.openvid.ai.engine.SummaryManager
import com.openvid.ai.viewmodel.AgentActivityViewModel
import com.openvid.ui.AppType
import kotlinx.coroutines.delay

/**
 * Compact "Thinking / Working" row that expands into the Activity Summary + timeline.
 * Everything shown comes from the engine's real state; the 1 s ticker only refreshes elapsed time text.
 */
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
    val overall = when (st.phase) {
        RequestPhase.RUNNING -> ActivityStatus.RUNNING; RequestPhase.COMPLETED -> ActivityStatus.COMPLETED
        RequestPhase.FAILED -> ActivityStatus.FAILED; RequestPhase.CANCELLED -> ActivityStatus.CANCELLED
    }
    val title = when (st.phase) {
        RequestPhase.RUNNING -> st.thinkingStatus?.label ?: "Working..."
        RequestPhase.COMPLETED -> "Completed"
        RequestPhase.FAILED -> "Stopped with an error"
        RequestPhase.CANCELLED -> "Cancelled"
    }
    val steps = st.activities.count { it.status == ActivityStatus.COMPLETED }
    val subtitle = when (st.phase) {
        RequestPhase.RUNNING -> summary.current?.title.orEmpty()
        else -> "$steps ${if (steps == 1) "step" else "steps"} done"
    }

    Surface(modifier.fillMaxWidth().animateContentSize(spring(0.88f, 400f)), RoundedCornerShape(18.dp), cs.surfaceContainerLowest,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f))) {
        Column {
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) "Collapse activity" else "Expand activity") { vm.toggle(requestId) }
                .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusGlyph(overall, 24.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                    AnimatedContent(title, label = "title", transitionSpec = {
                        (fadeIn(tween(220, 60)) + slideInVertically(spring(0.85f, 500f)) { it / 3 }) togetherWith (fadeOut(tween(120)) + slideOutVertically { -it / 4 })
                    }) { Text(it, style = AppType.body.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    AnimatedVisibility(subtitle.isNotBlank()) {
                        Text(subtitle, style = AppType.label.copy(fontSize = 12.sp), color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(formatDuration(summary.elapsedMs), style = AppType.label.copy(fontSize = 12.sp), color = cs.onSurfaceVariant)
                val rot by animateFloatAsState(if (expanded) 180f else 0f, spring(0.7f, 450f), label = "chev")
                Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.padding(start = 6.dp).size(20.dp).rotate(rot), tint = cs.onSurfaceVariant)
            }
            // Step-based progress, only when the plan is known (never an invented percentage).
            val p = summary.progress
            if (running && p != null && !expanded) {
                val ap by animateFloatAsState(p, spring(0.9f, 300f), label = "prog")
                LinearProgressIndicator({ ap }, Modifier.fillMaxWidth().height(2.dp), color = cs.primary, trackColor = cs.outlineVariant.copy(alpha = 0.4f))
            }
            AnimatedVisibility(expanded, enter = expandVertically(spring(0.9f, 420f)) + fadeIn(tween(200)), exit = shrinkVertically(tween(220)) + fadeOut(tween(120))) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 16.dp)) {
                    Text(summary.heading, style = AppType.label, color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
                    st.thoughtSummary?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = AppType.body.copy(fontSize = 14.sp, lineHeight = 20.sp, fontStyle = FontStyle.Italic), color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
                    }
                    ActivityTimeline(requestId, st.activities, now, vm)
                    st.error?.let { Text(it.message, style = AppType.label, color = cs.error, modifier = Modifier.padding(top = 12.dp)) }
                }
            }
        }
    }
}
