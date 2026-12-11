package ai.antigem.ui.premium

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * The motion language of the chat surface, ported from the Open-Vid test UI: a reveal that lifts content into
 * place, a sparkle that draws itself, thinking dots, a soft glow behind an empty conversation, a pulsing tail
 * while an answer streams, and the three-line menu button that squashes and tilts under the finger.
 *
 * Everything here is drawing-only or animates a graphics layer, so a running animation never re-lays out the
 * screen it sits in.
 */

/** Lifts the content into place once: a short rise with a fade, delayed by [delayMs]. */
@Composable
fun Modifier.reveal(key: Any, delayMs: Long, rise: Dp = 18.dp): Modifier {
    var shown by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        delay(delayMs)
        shown = true
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "reveal"
    )
    return this.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * rise.toPx()
    }
}

/** Text that rises into place after [startDelay] ms. */
@Composable
fun RevealText(
    text: String,
    key: Any,
    style: TextStyle,
    startDelay: Long,
    color: Color = Color.Unspecified
) {
    Text(
        text = text,
        style = style,
        color = color,
        textAlign = TextAlign.Center,
        modifier = Modifier.reveal(key, startDelay)
    )
}

/** A small four-point star that draws itself and turns slowly. */
@Composable
fun Sparkle(key: Any, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    var shown by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        delay(120)
        shown = true
    }
    val grow by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 400f),
        label = "sparkle"
    )
    val turn by rememberInfiniteTransition(label = "sparkleTurn").animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = FastOutSlowInEasing)), label = "turn"
    )
    Canvas(modifier.graphicsLayer { scaleX = grow; scaleY = grow; rotationZ = turn }) {
        val r = size.minDimension / 2f
        val c = center
        val w = r * 0.17f
        drawPath(
            path = androidx.compose.ui.graphics.Path().apply {
                moveTo(c.x, c.y - r)
                quadraticTo(c.x + w, c.y - w, c.x + r, c.y)
                quadraticTo(c.x + w, c.y + w, c.x, c.y + r)
                quadraticTo(c.x - w, c.y + w, c.x - r, c.y)
                quadraticTo(c.x - w, c.y - w, c.x, c.y - r)
                close()
            },
            color = color
        )
        drawCircle(color.copy(alpha = 0.18f), radius = r * 0.42f, center = c)
    }
}

/** Three dots that breathe in sequence: the quiet "the agent is working" state. */
@Composable
fun ThinkingDots(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val t = rememberInfiniteTransition(label = "thinking")
    val phases = listOf(0, 1, 2).map { i ->
        t.animateFloat(
            initialValue = 0.25f, targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(520, delayMillis = i * 140, easing = FastOutSlowInEasing),
                RepeatMode.Reverse
            ),
            label = "dot$i"
        )
    }
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        phases.forEach { a ->
            Box(
                Modifier
                    .padding(horizontal = 2.dp)
                    .size(7.dp)
                    .graphicsLayer { alpha = a.value; scaleX = 0.7f + 0.3f * a.value; scaleY = 0.7f + 0.3f * a.value }
                    .background(color, CircleShape)
            )
        }
    }
}

/** A soft radial glow behind an empty conversation. Drawn, never laid out. */
@Composable
fun GlowBackground(visible: Boolean, modifier: Modifier = Modifier) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(600), label = "glow")
    val color = MaterialTheme.colorScheme.primary
    Box(
        modifier.drawBehind {
            if (alpha <= 0.01f) return@drawBehind
            val radius = size.minDimension * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.14f * alpha), Color.Transparent),
                    center = Offset(size.width / 2f, size.height * 0.42f),
                    radius = radius
                ),
                radius = radius,
                center = Offset(size.width / 2f, size.height * 0.42f)
            )
        }
    )
}

/** The pulsing tail under an answer that is still arriving. */
@Composable
fun StreamingTail(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val a by rememberInfiniteTransition(label = "tail").animateFloat(
        initialValue = 0.2f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(560, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "a"
    )
    Box(
        modifier
            .padding(top = 8.dp)
            .size(8.dp)
            .graphicsLayer { alpha = a; scaleX = 0.6f + 0.4f * a; scaleY = 0.6f + 0.4f * a }
            .background(color, CircleShape)
    )
}

/**
 * The three-line menu button: three bars that squash under the finger and tilt as the drawer opens, with a soft
 * circular surface behind them. Same size and hit area as an IconButton, so it drops into a header unchanged.
 */
@Composable
fun MenuBarsButton(
    contentDescription: String,
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    surface: Color = MaterialTheme.colorScheme.surfaceContainerLowest
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 600f),
        label = "menuScale"
    )
    val openProgress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 380f),
        label = "menuOpen"
    )
    val barWidth = size * 0.44f

    Box(
        modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(surface)
            .clickable(src, null, role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = barWidth.toPx()
            val h = size.toPx()
            val thickness = h * 0.055f
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val gap = h * 0.155f
            // the middle bar shrinks to nothing as the menu opens; the outer two tilt toward each other
            val middleScale = 1f - openProgress
            drawLine(
                color = tint,
                start = Offset(cx - w / 2f, cy - gap),
                end = Offset(cx + w / 2f, cy - gap + openProgress * gap * 0.35f),
                strokeWidth = thickness, cap = StrokeCap.Round
            )
            if (middleScale > 0.02f) {
                drawLine(
                    color = tint,
                    start = Offset(cx - w / 2f * middleScale, cy),
                    end = Offset(cx + w / 2f * middleScale, cy),
                    strokeWidth = thickness, cap = StrokeCap.Round
                )
            }
            drawLine(
                color = tint,
                start = Offset(cx - w / 2f, cy + gap),
                end = Offset(cx + w / 2f, cy + gap - openProgress * gap * 0.35f),
                strokeWidth = thickness, cap = StrokeCap.Round
            )
        }
    }
}
