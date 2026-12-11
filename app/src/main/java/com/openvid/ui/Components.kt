package com.openvid.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/* ---------- helpers ---------- */
fun Context.nameOf(uri: Uri): String = runCatching {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
}.getOrNull() ?: uri.lastPathSegment ?: "File"

fun Context.kindOf(uri: Uri): Kind {
    val t = contentResolver.getType(uri) ?: ""
    return when { t.startsWith("image/") -> Kind.Image; t.startsWith("video/") -> Kind.Video; else -> Kind.File }
}

/* ---------- text-to-speech for the speaker icon ---------- */
class Speaker(ctx: Context) {
    var speakingId by mutableLongStateOf(-1L)
    private var ready = false
    private val tts = TextToSpeech(ctx.applicationContext) { ready = it == TextToSpeech.SUCCESS }
    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(u: String?) {}
            override fun onDone(u: String?) { speakingId = -1 }
            @Deprecated("Deprecated in Java") override fun onError(u: String?) { speakingId = -1 }
        })
    }
    fun toggle(id: Long, text: String) {
        if (speakingId == id) { tts.stop(); speakingId = -1; return }
        if (!ready) return
        tts.stop(); speakingId = id
        tts.speak(text.replace(Regex("[*`#]"), ""), TextToSpeech.QUEUE_FLUSH, null, id.toString())
    }
    fun shutdown() { tts.stop(); tts.shutdown() }
}

/* ---------- premium reveal: rise + scale + blur-in with a soft spring ---------- */
@Composable
fun Modifier.reveal(key: Any, delayMs: Long, rise: Dp = 26.dp): Modifier {
    val p = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { delay(delayMs); p.animateTo(1f, spring(0.85f, 90f)) }
    val rpx = with(LocalDensity.current) { rise.toPx() }
    return this.graphicsLayer {
        val v = p.value
        alpha = (v * 1.5f).coerceIn(0f, 1f)
        translationY = (1f - v) * rpx
        val s = 0.94f + 0.06f * v.coerceAtMost(1.05f)
        scaleX = s; scaleY = s
        val b = (1f - v) * 16f
        renderEffect = if (Build.VERSION.SDK_INT >= 31 && b > 0.5f) BlurEffect(b, b, TileMode.Decal) else null
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RevealText(text: String, key: Any, style: androidx.compose.ui.text.TextStyle, startDelay: Long, color: Color = Color.Unspecified) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp, androidx.compose.ui.Alignment.CenterHorizontally)) {
        text.split(" ").forEachIndexed { i, w ->
            Text(w, style = style, color = color, modifier = Modifier.reveal(key, startDelay + i * 85L))
        }
    }
}

/* ---------- animated sparkle logo: rays bloom in sequence, then breathe ---------- */
@Composable
fun Sparkle(key: Any, modifier: Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val rays = 10
    val prog = remember(key) { List(rays) { Animatable(0f) } }
    val rot = remember(key) { Animatable(-80f) }
    LaunchedEffect(key) {
        launch { rot.animateTo(0f, spring(0.6f, Spring.StiffnessVeryLow)) }
        prog.forEachIndexed { i, a -> launch { delay(i * 45L); a.animateTo(1f, spring(0.55f, Spring.StiffnessLow)) } }
    }
    val breathe by rememberInfiniteTransition(label = "breathe").animateFloat(
        0.94f, 1.05f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b"
    )
    androidx.compose.foundation.Canvas(modifier.graphicsLayer { rotationZ = rot.value; scaleX = breathe; scaleY = breathe }) {
        val c = center; val r = size.minDimension / 2f; val inner = r * 0.16f
        for (i in 0 until rays) {
            val a = Math.toRadians(i * 360.0 / rays - 90.0)
            val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
            val outer = maxOf(inner, r * (if (i % 2 == 0) 1f else 0.72f) * prog[i].value)
            drawLine(color, Offset(c.x + dx * inner, c.y + dy * inner), Offset(c.x + dx * outer, c.y + dy * outer),
                strokeWidth = size.minDimension * 0.08f, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun ThinkingDots() {
    val t = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(vertical = 10.dp)) {
        repeat(3) { i ->
            val s by t.animateFloat(0.45f, 1f, infiniteRepeatable(tween(560, easing = FastOutSlowInEasing), RepeatMode.Reverse, StartOffset(i * 160)), label = "d$i")
            Box(Modifier.size(9.dp).graphicsLayer { scaleX = s; scaleY = s; alpha = s }.background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}

@Composable
fun GlowBackground(visible: Boolean, modifier: Modifier = Modifier) {
    val a by animateFloatAsState(if (visible) 1f else 0f, tween(800), label = "glow")
    val pulse by rememberInfiniteTransition(label = "gp").animateFloat(0.85f, 1.1f, infiniteRepeatable(tween(5000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "gp")
    val accent = MaterialTheme.colorScheme.primary
    Box(modifier.fillMaxSize().drawBehind {
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.18f * a), Color.Transparent),
            center = Offset(size.width / 2, size.height), radius = size.width * 0.95f * pulse))
    })
}

/* ---------- light markdown: **bold**, `code`, ``` blocks, paragraphs ---------- */
private fun inline(s: String, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < s.length) {
        if (s.startsWith("**", i)) {
            val e = s.indexOf("**", i + 2)
            if (e > 0) { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(s.substring(i + 2, e)) }; i = e + 2; continue }
        }
        if (s[i] == '`') {
            val e = s.indexOf('`', i + 1)
            if (e > 0) { withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) { append(s.substring(i + 1, e)) }; i = e + 1; continue }
        }
        append(s[i]); i++
    }
}

@Composable
fun RichText(text: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    SelectionContainer {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            text.split("```").forEachIndexed { i, part ->
                if (i % 2 == 0) {
                    part.split("\n\n").filter { it.isNotBlank() }.forEach { p ->
                        Text(inline(p.trim(), cs.surfaceContainerHigh), style = AppType.reply)
                    }
                } else {
                    val code = part.substringAfter('\n', part).trimEnd()
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cs.surfaceContainerLow)
                        .horizontalScroll(rememberScrollState()).padding(14.dp)) { Text(code, style = AppType.code) }
                }
            }
        }
    }
}
