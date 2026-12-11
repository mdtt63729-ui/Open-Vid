package com.openvid.ai.presentation

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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

fun formatDuration(ms: Long): String = when {
    ms < 1000 -> "$ms ms"
    ms < 60_000 -> String.format("%.1f s", ms / 1000f)
    else -> "${ms / 60_000}m ${(ms % 60_000) / 1000}s"
}

/** One glyph per status: hollow ring, rotating arc, drawn check, error mark, cancelled dash. */
@Composable
fun StatusGlyph(status: ActivityStatus, size: Dp = 22.dp) {
    val cs = MaterialTheme.colorScheme
    AnimatedContent(status, label = "glyph", transitionSpec = {
        (scaleIn(spring(0.55f, 500f), 0.6f) + fadeIn(tween(140))) togetherWith (scaleOut(tween(100), 0.7f) + fadeOut(tween(100)))
    }) { s ->
        Box(Modifier.size(size), Alignment.Center) {
            when (s) {
                ActivityStatus.PENDING -> Canvas(Modifier.fillMaxSize()) {
                    drawCircle(cs.outlineVariant, size.minDimension / 2 - 1.5.dp.toPx(), style = Stroke(1.6.dp.toPx()))
                }
                ActivityStatus.RUNNING -> {
                    val rot by rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(950, easing = LinearEasing)), label = "r")
                    val c = cs.primary
                    Canvas(Modifier.fillMaxSize()) {
                        val w = 2.dp.toPx(); val inset = w
                        drawCircle(c.copy(alpha = 0.18f), size.minDimension / 2 - inset, style = Stroke(w))
                        drawArc(c, rot, 250f, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(w, cap = StrokeCap.Round))
                    }
                }
                ActivityStatus.COMPLETED -> {
                    val p = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { p.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
                    val c = cs.primary
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(c.copy(alpha = 0.14f * p.value))
                        val w = 2.dp.toPx(); val a = Offset(size.width * .28f, size.height * .52f); val b = Offset(size.width * .44f, size.height * .68f); val d = Offset(size.width * .73f, size.height * .36f)
                        val t1 = (p.value * 2f).coerceIn(0f, 1f); val t2 = (p.value * 2f - 1f).coerceIn(0f, 1f)
                        drawLine(c, a, a + (b - a) * t1, w, StrokeCap.Round)
                        if (t2 > 0f) drawLine(c, b, b + (d - b) * t2, w, StrokeCap.Round)
                    }
                }
                ActivityStatus.FAILED -> {
                    val c = cs.error
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(c.copy(alpha = 0.16f)); val w = 2.dp.toPx(); val x = size.width / 2
                        drawLine(c, Offset(x, size.height * .28f), Offset(x, size.height * .56f), w, StrokeCap.Round)
                        drawCircle(c, w * 0.7f, Offset(x, size.height * .72f))
                    }
                }
                ActivityStatus.CANCELLED -> {
                    val c = cs.onSurfaceVariant
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(c.copy(alpha = 0.16f))
                        drawLine(c, Offset(size.width * .3f, size.height / 2), Offset(size.width * .7f, size.height / 2), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
        }
    }
}

@Composable
fun ActivityTimeline(requestId: String, activities: List<AgentActivity>, now: Long, vm: AgentActivityViewModel, modifier: Modifier = Modifier) {
    var sheet by remember { mutableStateOf<String?>(null) }
    activities.firstOrNull { it.id == sheet }?.let { ActivityDetailSheet(it) { sheet = null } }
    Column(modifier) {
        activities.forEachIndexed { i, a ->
            key(a.id) { ActivityItem(requestId, a, i == activities.lastIndex, now, vm) { sheet = a.id } }
        }
    }
}

private val labels = mapOf("tool" to "Tool", "purpose" to "Purpose", "sources" to "Sources", "skipped" to "Skipped", "reportedBy" to "Reported by", "language" to "Language", "code" to "Code", "output" to "Output")

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ActivityItem(requestId: String, a: AgentActivity, last: Boolean, now: Long, vm: AgentActivityViewModel, onLongPress: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val key = "$requestId/${a.id}"
    val open by remember(key) { vm.isExpanded(key) }.collectAsState(false)
    val hasDetails = a.description.isNotBlank() || a.metadata.isNotEmpty() || a.error != null
    val titleColor by animateColorAsState(
        when (a.status) { ActivityStatus.RUNNING -> cs.primary; ActivityStatus.PENDING -> cs.onSurfaceVariant.copy(alpha = 0.7f); else -> cs.onSurface }, tween(250), label = "tc"
    )
    val dur = a.durationMs ?: a.startedAt?.takeIf { a.status == ActivityStatus.RUNNING }?.let { now - it }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            StatusGlyph(a.status, 22.dp)
            if (!last) Box(Modifier.padding(vertical = 3.dp).width(2.dp).weight(1f).background(cs.outlineVariant.copy(alpha = 0.7f), androidx.compose.foundation.shape.CircleShape))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, bottom = if (last) 0.dp else 14.dp).animateContentSize(spring(0.9f, 420f))) {
            Row(Modifier.fillMaxWidth().heightIn(min = 22.dp).then(if (hasDetails) Modifier.combinedClickable(onClickLabel = "Show details", onLongClickLabel = "Open full details", onLongClick = onLongPress) { vm.toggle(key) } else Modifier),
                verticalAlignment = Alignment.CenterVertically) {
                Text(a.title, Modifier.weight(1f), style = AppType.body.copy(fontSize = 15.sp, fontWeight = if (a.status == ActivityStatus.RUNNING) FontWeight.Medium else FontWeight.Normal), color = titleColor)
                if (dur != null && a.status != ActivityStatus.PENDING) Text(formatDuration(dur), style = AppType.label.copy(fontSize = 12.sp), color = cs.onSurfaceVariant)
            }
            AnimatedVisibility(open && hasDetails, enter = expandVertically(spring(0.9f, 420f)) + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (a.description.isNotBlank()) Text(a.description, style = AppType.body.copy(fontSize = 14.sp, lineHeight = 20.sp), color = cs.onSurfaceVariant)
                    a.metadata.forEach { (k, v) -> if (v.isNotBlank()) Text("${labels[k] ?: k}: $v", style = AppType.label.copy(fontSize = 12.sp), color = cs.onSurfaceVariant) }
                    a.error?.let { Text(it.message, style = AppType.label.copy(fontSize = 13.sp), color = cs.error) }
                }
            }
        }
    }
}
