package com.andromotion.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andromotion.data.ProjectStore
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LIMIT_BYTES = 300L * 1024 * 1024

data class ImportOutcome(val projectDir: File?, val summary: String, val ok: Boolean, val counts: Map<String, Int> = emptyMap())

private fun extractZip(context: Context, uri: Uri): ImportOutcome {
    val dir = File(ProjectStore.projectsRoot(context), "${System.currentTimeMillis()}")
    return try {
        val root = dir.canonicalPath + File.separator
        var total = 0L
        val counts = sortedMapOf<String, Int>()
        val input = context.contentResolver.openInputStream(uri) ?: error("Cannot open file")
        ZipInputStream(input.buffered()).use { zip ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val entry = zip.nextEntry ?: break
                require(File(dir, entry.name).canonicalPath.startsWith(root)) { "Unsafe path in zip" }
                if (entry.isDirectory) continue
                val name = File(entry.name).name
                val folder = when (name.substringAfterLast('.').lowercase()) {
                    "json" -> "timeline"
                    "frag" -> "shaders"
                    "png", "jpg", "jpeg", "webp" -> "images"
                    "mp3", "m4a", "aac", "wav" -> "audio"
                    else -> continue
                }
                val out = File(dir, "$folder/$name")
                out.parentFile?.mkdirs()
                out.outputStream().use { o ->
                    while (true) {
                        val n = zip.read(buf)
                        if (n < 0) break
                        total += n
                        require(total <= LIMIT_BYTES) { "Project exceeds 300 MB limit" }
                        o.write(buf, 0, n)
                    }
                }
                counts[folder] = (counts[folder] ?: 0) + 1
            }
        }
        require(File(dir, "timeline/timeline.json").exists()) { "timeline.json not found inside ZIP" }
        ImportOutcome(dir, "Imported successfully", true, counts)
    } catch (e: Exception) {
        dir.deleteRecursively()
        ImportOutcome(null, "Import failed: ${e.message}", false)
    }
}

private fun importSingleFiles(context: Context, uris: List<Uri>): ImportOutcome {
    val dir = File(ProjectStore.projectsRoot(context), "${System.currentTimeMillis()}")
    return try {
        val counts = sortedMapOf<String, Int>()
        uris.forEachIndexed { i, uri ->
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "file_$i"
            val ext = name.substringAfterLast('.', "").lowercase()
            val folder = when (ext) {
                "json" -> "timeline"
                "frag" -> "shaders"
                "png", "jpg", "jpeg", "webp" -> "images"
                "mp3", "m4a", "aac", "wav" -> "audio"
                else -> "images"
            }
            val safeName = if (folder == "timeline" && !name.endsWith(".json")) "$name.json" else name
            val out = File(dir, "$folder/$safeName")
            out.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { inp -> out.outputStream().use { inp.copyTo(it) } }
            counts[folder] = (counts[folder] ?: 0) + 1
        }
        if (!File(dir, "timeline/timeline.json").exists()) {
            ProjectStore.writeTimelineAtomic(dir, com.andromotion.core.TimelineDoc())
        }
        ImportOutcome(dir, "Individual files imported", true, counts)
    } catch (e: Exception) {
        dir.deleteRecursively()
        ImportOutcome(null, "Import failed: ${e.message}", false)
    }
}

@Composable
fun ImportScreen(onBack: () -> Unit, onOpenStudio: (File) -> Unit) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var outcome by remember { mutableStateOf<ImportOutcome?>(null) }
    var busy by remember { mutableStateOf(false) }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            outcome = withContext(Dispatchers.IO) { extractZip(context.applicationContext, uri) }
            busy = false
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            outcome = withContext(Dispatchers.IO) { importSingleFiles(context.applicationContext, uris) }
            busy = false
        }
    }

    if (LocalLegacy.current && busy) {
        LegacyImporting()
        return
    }

    Column(
        Modifier.fillMaxSize().background(cs.background).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        SegmentedStepBar(totalSteps = 3, activeStep = 2)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("←", fontSize = 18.sp) }
            Text("Upload ZIP / Code", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cs.onBackground)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(cs.surface)
                .border(1.dp, cs.outline, RoundedCornerShape(24.dp))
                .clickable(enabled = !busy) { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed")) },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (busy) "Extracting & validating..." else "Upload Project .ZIP", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Spacer(Modifier.height(6.dp))
                Text("Zip-Slip protected · max 300 MB", fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
        }

        OutlinedButton(
            onClick = { filePicker.launch(arrayOf("*/*")) },
            enabled = !busy,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) { Text("Upload Individual Files") }

        outcome?.let { res ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surface)
                    .border(1.dp, if (res.ok) cs.secondary else cs.error, RoundedCornerShape(18.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(res.summary, fontWeight = FontWeight.SemiBold, color = if (res.ok) cs.secondary else cs.error)
                res.counts.forEach { (k, v) -> Text("• $k/ : $v file(s)", fontSize = 13.sp, color = cs.onSurface) }
            }
        }

        Spacer(Modifier.weight(1f))
        Button(
            onClick = { outcome?.projectDir?.let(onOpenStudio) },
            enabled = outcome?.ok == true,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(54.dp)
        ) { Text("Open in Studio →", fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(14.dp))
    }
}
