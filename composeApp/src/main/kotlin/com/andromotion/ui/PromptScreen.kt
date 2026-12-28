package com.andromotion.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andromotion.core.MasterPromptSpec
import com.andromotion.data.ProjectStore
import kotlinx.coroutines.delay

@Composable
fun PromptScreen(
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var idea by rememberSaveable { mutableStateOf("") }
    var result by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val canGenerate = idea.isNotBlank() && !busy
    val btnColor by animateColorAsState(
        targetValue = if (canGenerate) cs.secondary else cs.outline,
        animationSpec = tween(180),
        label = "genColor"
    )

    LaunchedEffect(busy) {
        if (busy) {
            result = ""
            delay(4000L) // Exact 4-second smooth AI skeleton shimmer
            result = MasterPromptSpec.merge(idea)
            busy = false
        }
    }

    val presets = listOf("Palace Romance", "Kinetic Black Stage", "Painterly Story", "Red Duotone Finale")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        SegmentedStepBar(totalSteps = 3, activeStep = if (result.isNotEmpty()) 2 else 1)
        Spacer(Modifier.height(14.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("←", fontSize = 18.sp) }
                Text("Prompt Builder", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cs.onBackground)
            }
            Text("${idea.length} chars", fontSize = 12.sp, color = cs.onSurfaceVariant)
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = idea,
            onValueChange = { idea = it; result = "" },
            enabled = !busy,
            shape = RoundedCornerShape(20.dp),
            minLines = 5,
            maxLines = 9,
            placeholder = { Text("Describe video idea, mood, lyrics, transitions...") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { tag ->
                AssistChip(
                    onClick = { if (!busy) idea = if (idea.isBlank()) "Style: $tag. " else "$idea\nStyle: $tag." },
                    label = { Text(tag, fontSize = 12.sp) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { busy = true },
            enabled = canGenerate,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = btnColor, disabledContainerColor = cs.outline),
            modifier = Modifier.fillMaxWidth().height(54.dp)
        ) {
            Text(
                if (busy) "Generating your prompt..." else "Generate Full Prompt",
                color = if (canGenerate) cs.onSecondary else cs.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.height(14.dp))
        if (busy) {
            val inf = rememberInfiniteTransition(label = "shimmer")
            val x by inf.animateFloat(-300f, 900f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "sx")
            val brush = Brush.linearGradient(listOf(cs.surface, cs.outline, cs.surface), Offset(x, 0f), Offset(x + 300f, 180f))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Generating your prompt...", color = cs.onSurfaceVariant, fontSize = 13.sp)
                listOf(1f, 0.92f, 0.80f, 0.88f, 0.65f).forEach { w ->
                    Box(Modifier.fillMaxWidth(w).height(18.dp).clip(RoundedCornerShape(8.dp)).background(brush))
                }
            }
        }

        AnimatedVisibility(visible = result.isNotEmpty(), enter = fadeIn(tween(450)), modifier = Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(cs.surface)
                        .border(1.dp, cs.outline, RoundedCornerShape(18.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Text(result, color = cs.onSurface, fontSize = 13.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("AndroMotion prompt", result))
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.weight(1f)) { Text("Copy") }

                    OutlinedButton(onClick = {
                        val msg = ProjectStore.saveTextToDownloads(context, "AndroMotion_Prompt_${System.currentTimeMillis()}.txt", result)
                            .getOrElse { "Save failed: ${it.message}" }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.weight(1f)) { Text("Download") }

                    OutlinedButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, result)
                        context.startActivity(Intent.createChooser(send, "Share Prompt"))
                    }, modifier = Modifier.weight(1f)) { Text("Share") }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (!busy && result.isEmpty()) Spacer(Modifier.weight(1f))

        Button(
            onClick = onNext,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(54.dp)
        ) { Text("Next →", fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(14.dp))
    }
}
