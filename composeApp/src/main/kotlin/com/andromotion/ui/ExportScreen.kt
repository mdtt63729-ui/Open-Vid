package com.andromotion.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.andromotion.data.ProjectStore
import com.andromotion.engine.ExportProgress
import com.andromotion.engine.HwMp4Encoder
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun ExportScreen(
    projectDir: File,
    resolution: Int,
    bitrateMbps: Int,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf(ExportProgress(0, 1, 0, 0, "Cool")) }
    var resultFile by remember { mutableStateOf<File?>(null) }
    var errorMsg by remember { mutableStateOf("") }

    val w = if (resolution >= 1080) 1080 else 720
    val h = if (resolution >= 1080) 1920 else 1280

    val job = remember {
        scope.launch(Dispatchers.Default) {
            val out = File(File(context.cacheDir, "exports").apply { mkdirs() }, "AndroMotion_${System.currentTimeMillis()}.mp4")
            val doc = ProjectStore.readTimeline(projectDir)
            val audio = ProjectStore.firstAudio(projectDir)
            val frag = ProjectStore.firstShader(projectDir)
            val res = HwMp4Encoder.export(context, projectDir, doc, audio, frag, w, h, bitrateMbps, out) { p ->
                progress = p
            }
            res.onSuccess { resultFile = it }
                .onFailure { if (it !is CancellationException) errorMsg = it.message ?: "Export failed" }
        }
    }

    Column(
        Modifier.fillMaxSize().background(cs.background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Export ${w}×${h}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = cs.onBackground)
        Spacer(Modifier.height(24.dp))

        if (resultFile != null) {
            val f = resultFile!!
            Text("Export Complete!", color = cs.secondary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text("${f.length() / (1024 * 1024)} MB · H.264 Hardware", color = cs.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.height(24.dp))
            Button(onClick = {
                val msg = ProjectStore.saveVideoToGallery(context, f).fold({ "Saved to Movies/AndroMotion" }, { "Save failed: ${it.message}" })
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Save to Gallery") }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                val send = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(send, "Share Video"))
            }, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Share") }
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onBack) { Text("Back to Studio") }
        } else if (errorMsg.isNotBlank()) {
            Text(errorMsg, color = cs.error, fontSize = 14.sp)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onBack) { Text("Back to Studio") }
        } else {
            CircularProgressIndicator(progress = { progress.percent / 100f }, modifier = Modifier.size(96.dp), strokeWidth = 6.dp)
            Spacer(Modifier.height(16.dp))
            Text("${progress.percent}%", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = cs.onBackground)
            Text("Frame ${progress.frame} / ${progress.totalFrames} · ETA ${progress.etaSeconds}s", color = cs.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            AssistChip(onClick = {}, label = { Text("Thermal: ${progress.thermalLabel}") })
            Spacer(Modifier.height(24.dp))
            OutlinedButton(onClick = { job.cancel(); onBack() }, shape = CircleShape) { Text("Cancel") }
        }
    }
}
