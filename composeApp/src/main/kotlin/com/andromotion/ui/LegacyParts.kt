package com.andromotion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andromotion.app.BuildConfig
import com.andromotion.core.TimelineDoc

@Composable
fun DockLabel(icon: String, name: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (LocalLegacy.current) Text(icon, fontSize = 18.sp, color = Color.White)
        Text(name, fontSize = if (LocalLegacy.current) 10.sp else 12.sp)
    }
}

@Composable
fun LegacyImporting() {
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        CircularProgressIndicator(Modifier.size(96.dp), strokeWidth = 7.dp)
        Spacer(Modifier.height(24.dp))
        Text("Importing your project", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(40.dp))
        Text("Please do not lock the screen or switch to other apps.",
            Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF2C2C2E)).padding(16.dp), fontSize = 13.sp)
    }
}

@Composable
fun LegacyTimeline(doc: TimelineDoc, currentMs: Long, audio: String?, onSeek: (Long) -> Unit) {
    val total = doc.durationMs.coerceAtLeast(1000L)
    BoxWithConstraints(Modifier.fillMaxWidth().height(132.dp).pointerInput(total) {
        detectTapGestures { onSeek((it.x / size.width * total).toLong()) }
    }) {
        val width = maxWidth
        @Composable
        fun Clip(start: Long, end: Long, row: Int, color: Color, label: String) {
            Text(label, Modifier.offset(width * (start.toFloat() / total), (row * 33).dp)
                .width(width * ((end - start).toFloat() / total)).height(30.dp).padding(horizontal = 1.dp)
                .clip(RoundedCornerShape(6.dp)).background(color).padding(6.dp), fontSize = 10.sp, color = Color.White, maxLines = 1)
        }
        doc.shots.forEachIndexed { i, s -> Clip(s.startMs, s.endMs, 0, Color(0xFF2F6F8F), "Shot ${i + 1}") }
        doc.lyrics.forEach { Clip(it.startMs, it.endMs, 1, Color(0xFF8E5CF7), "Text") }
        if (audio != null) Clip(0, total, 2, Color(0xFF14665C), audio)
        Box(Modifier.offset(x = width * (currentMs.toFloat() / total).coerceIn(0f, 1f)).width(2.dp).fillMaxHeight().background(Color.White))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegacyExportSheet(resolution: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit, onSave: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(14.dp)) {
            Text("Choose Resolution", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(720, 1080).forEach { r ->
                    OutlinedButton({ onPick(r) }, Modifier.weight(1f), shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(if (r == resolution) 2.dp else 1.dp, if (r == resolution) Color.White else Color.Gray)) {
                        Text("${r}p", color = Color.White)
                    }
                }
            }
            Text("Video format: MP4", fontSize = 13.sp)
            Button(onSave, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(10.dp)) { Text("Save") }
        }
    }
}

@Composable
private fun SettingRow(color: Color, title: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(color))
        Text(title, Modifier.padding(start = 12.dp).weight(1f))
        Text("$value  ›", color = Color.Gray, fontSize = 13.sp)
    }
}

@Composable
fun LegacySettings(
    bitrate: Int, cacheMb: Long, onToggleLegacy: () -> Unit, onBitrate: (Int) -> Unit,
    onUpdates: () -> Unit, onBack: () -> Unit, onClear: () -> Unit
) {
    val group = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1C1E))
    Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onBack) { Text("‹ Back") }
            Text("Setting", fontWeight = FontWeight.Bold)
        }
        Column(group) {
            SettingRow(Color(0xFF0A84FF), "Legacy mode", "On", onToggleLegacy)
            SettingRow(Color(0xFF30D158), "Export bitrate", "$bitrate Mbps") { onBitrate(if (bitrate >= 16) 8 else if (bitrate >= 12) 16 else 12) }
            SettingRow(Color(0xFFFF453A), "Clear Cache", "$cacheMb MB", onClear)
        }
        Column(group) {
            SettingRow(Color(0xFF64D2FF), "Check for Updates", "", onUpdates)
            SettingRow(Color(0xFF5E5CE6), "About AndroMotion", BuildConfig.VERSION_NAME) {}
        }
    }
}
