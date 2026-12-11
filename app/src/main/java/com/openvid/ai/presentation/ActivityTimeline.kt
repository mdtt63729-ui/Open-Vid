package com.openvid.ai.presentation

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.openvid.ai.core.*
import com.openvid.ai.viewmodel.AgentActivityViewModel
import com.openvid.ui.AppType
import com.openvid.ui.OpenVidIcon
import com.openvid.ui.LocalColorfulIcons
import com.openvid.ui.LocalIconDarkTheme

fun formatDuration(ms: Long): String = when {
    ms < 1000 -> "$ms ms"
    ms < 60_000 -> String.format("%.1f s", ms / 1000f)
    else -> "${ms / 60_000}m ${(ms % 60_000) / 1000}s"
}

private data class ActivityVisual(val color: Color, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
private fun visualFor(type: ActivityType): ActivityVisual {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    return when (type) {
        ActivityType.THINKING -> ActivityVisual(Color(0xFF4285F4), Icons.Default.Lightbulb)
        ActivityType.PLANNING -> ActivityVisual(Color(0xFF6875D9), Icons.Default.Tune)
        ActivityType.SEARCHING -> ActivityVisual(Color(0xFF0796C7), Icons.Default.Search)
        ActivityType.READING -> ActivityVisual(Color(0xFF159B83), Icons.Default.Description)
        ActivityType.WRITING -> ActivityVisual(Color(0xFFE58A25), Icons.Default.Edit)
        ActivityType.COMPARING -> ActivityVisual(Color(0xFF9165D8), Icons.Default.CompareArrows)
        ActivityType.CALCULATING -> ActivityVisual(Color(0xFF269B62), Icons.Default.Calculate)
        ActivityType.TOOL_EXECUTION -> ActivityVisual(Color(0xFFC18A20), Icons.Default.Build)
        ActivityType.CODE_EXECUTION -> ActivityVisual(Color(0xFF168D75), Icons.Default.Terminal)
        ActivityType.REVIEWING -> ActivityVisual(Color(0xFF477CCB), Icons.Default.Visibility)
        ActivityType.GENERATING_RESPONSE -> ActivityVisual(Color(0xFFAA69B9), Icons.Default.Chat)
    }
}

@Composable
fun ActivityTypeIcon(type: ActivityType, modifier: Modifier = Modifier, size: Dp = 38.dp) {
    val visual = visualFor(type)
    val colorful = LocalColorfulIcons.current
    val dark = LocalIconDarkTheme.current
    val iconTint = if (colorful) visual.color else if (dark) Color.White else Color.Black
    val bg = if (colorful) visual.color.copy(alpha = if (dark) .20f else .12f) else Color.Transparent
    Box(modifier.size(size).clip(RoundedCornerShape(13.dp)).background(bg), Alignment.Center) {
        OpenVidIcon(visual.icon, contentDescription = type.name.lowercase().replace('_', ' '), tint = iconTint, modifier = Modifier.size(size * .52f))
    }
}

/** Status remains independent from the semantic, colorful activity icon. */
@Composable
fun StatusGlyph(status: ActivityStatus, dim: Dp = 22.dp) {
    val cs = MaterialTheme.colorScheme
    val tint = when (status) {
        ActivityStatus.PENDING -> cs.outline
        ActivityStatus.RUNNING -> Color(0xFF2587D8)
        ActivityStatus.COMPLETED -> Color(0xFF239B68)
        ActivityStatus.FAILED -> cs.error
        ActivityStatus.CANCELLED -> cs.onSurfaceVariant
    }
    AnimatedContent(status, label = "activity-status", transitionSpec = {
        (scaleIn(spring(0.55f, 500f), .6f) + fadeIn(tween(140))) togetherWith (scaleOut(tween(100), .7f) + fadeOut(tween(100)))
    }) { current ->
        Box(Modifier.size(dim), Alignment.Center) {
            when (current) {
                ActivityStatus.PENDING -> Canvas(Modifier.fillMaxSize()) { drawCircle(tint, style = Stroke(1.7.dp.toPx())) }
                ActivityStatus.RUNNING -> {
                    val rotation by rememberInfiniteTransition(label = "status-spin").animateFloat(0f, 360f, infiniteRepeatable(tween(950, easing = LinearEasing)), label = "rotation")
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(tint.copy(alpha = .16f), style = Stroke(2.dp.toPx()))
                        drawArc(tint, rotation, 245f, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
                ActivityStatus.COMPLETED -> OpenVidIcon(Icons.Default.CheckCircle, null, tint = tint, modifier = Modifier.fillMaxSize())
                ActivityStatus.FAILED -> OpenVidIcon(Icons.Default.Error, null, tint = tint, modifier = Modifier.fillMaxSize())
                ActivityStatus.CANCELLED -> OpenVidIcon(Icons.Default.RemoveCircle, null, tint = tint, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
fun ActivityTimeline(requestId: String, activities: List<AgentActivity>, now: Long, vm: AgentActivityViewModel, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        activities.forEachIndexed { index, activity ->
            key(activity.id) { ActivityItem(requestId, activity, index == activities.lastIndex, now, vm) }
        }
    }
}

private val metadataLabels = mapOf("tool" to "Tool", "purpose" to "Purpose", "sources" to "Sources", "skipped" to "Skipped", "reportedBy" to "Reported by", "language" to "Language", "code" to "Code", "output" to "Output")

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ActivityItem(requestId: String, a: AgentActivity, last: Boolean, now: Long, vm: AgentActivityViewModel) {
    val cs = MaterialTheme.colorScheme
    val itemKey = "$requestId/${a.id}"
    val expanded by remember(itemKey) { vm.isExpanded(itemKey) }.collectAsState(false)
    val hasDetails = a.description.isNotBlank() || a.metadata.isNotEmpty() || a.error != null
    val visual = visualFor(a.type)
    val duration = a.durationMs ?: a.startedAt?.takeIf { a.status == ActivityStatus.RUNNING }?.let { (now - it).coerceAtLeast(0) }
    val statusLabel = when (a.status) {
        ActivityStatus.PENDING -> "Queued"
        ActivityStatus.RUNNING -> "In progress"
        ActivityStatus.COMPLETED -> "Completed"
        ActivityStatus.FAILED -> "Failed"
        ActivityStatus.CANCELLED -> "Cancelled"
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(42.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ActivityTypeIcon(a.type, size = 36.dp)
            if (!last) Box(Modifier.padding(top = 5.dp, bottom = 2.dp).width(2.dp).weight(1f).clip(CircleShape).background(visual.color.copy(alpha = .25f)))
        }
        Column(Modifier.weight(1f).padding(start = 11.dp, bottom = if (last) 0.dp else 13.dp).animateContentSize(spring(.88f, 420f))) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .then(if (hasDetails) Modifier.clickable(onClickLabel = if (expanded) "Collapse activity details" else "Expand activity details") { vm.toggle(itemKey) } else Modifier)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(a.title, style = AppType.body.copy(fontSize = 14.sp, fontWeight = if (a.status == ActivityStatus.RUNNING) FontWeight.SemiBold else FontWeight.Medium), color = if (a.status == ActivityStatus.PENDING) cs.onSurfaceVariant else cs.onSurface)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusGlyph(a.status, 13.dp)
                        Text(statusLabel, style = AppType.label.copy(fontSize = 11.sp), color = when (a.status) { ActivityStatus.RUNNING -> Color(0xFF2587D8); ActivityStatus.COMPLETED -> Color(0xFF239B68); ActivityStatus.FAILED -> cs.error; else -> cs.onSurfaceVariant })
                        if (duration != null && a.status != ActivityStatus.PENDING) Text("· ${formatDuration(duration)}", style = AppType.label.copy(fontSize = 11.sp), color = cs.onSurfaceVariant)
                    }
                }
                if (hasDetails) OpenVidIcon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (expanded) "Collapse" else "Expand", tint = cs.onSurfaceVariant, modifier = Modifier.size(21.dp))
            }
            AnimatedVisibility(expanded && hasDetails, enter = expandVertically(spring(.9f, 420f)) + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 3.dp, start = 11.dp).padding(start = 10.dp).background(cs.surfaceContainerLow, RoundedCornerShape(10.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (a.description.isNotBlank()) Text(a.description, style = AppType.body.copy(fontSize = 13.sp, lineHeight = 19.sp), color = cs.onSurfaceVariant)
                    a.metadata.forEach { (key, value) -> if (value.isNotBlank()) Text("${metadataLabels[key] ?: key}: $value", style = AppType.label.copy(fontSize = 12.sp), color = cs.onSurfaceVariant) }
                    a.error?.let { Text(it.message, style = AppType.label.copy(fontSize = 12.sp), color = cs.error) }
                }
            }
        }
    }
}
