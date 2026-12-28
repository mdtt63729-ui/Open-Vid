package com.andromotion.ui

import android.opengl.GLSurfaceView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.ui.viewinterop.AndroidView
import com.andromotion.core.*
import com.andromotion.data.ProjectStore
import com.andromotion.engine.AudioAnalyzer
import com.andromotion.engine.GlVideoRenderer
import java.io.File
import kotlinx.coroutines.delay

@Composable
fun StudioScreen(
    projectDir: File,
    onBack: () -> Unit,
    onEditFile: (File) -> Unit,
    onExport: (Int) -> Unit,
    shaderError: String,
    onShaderStatus: (String) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var doc by remember(projectDir) { mutableStateOf(ProjectStore.readTimeline(projectDir)) }
    val history = remember(projectDir) { UndoRedoStack<TimelineDoc>(30) }
    val audioFile = remember(projectDir) { ProjectStore.firstAudio(projectDir) }
    val env = remember(audioFile, doc.durationMs) { AudioAnalyzer.analyze(audioFile, doc.fps, doc.durationMs) }
    val legacy = LocalLegacy.current
    var exportSheet by remember { mutableStateOf(false) }
    var drawerOpen by remember { mutableStateOf(false) }
    var resolution by remember { mutableIntStateOf(1080) }
    var resMenu by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var overlayOn by remember { mutableStateOf(true) }
    var currentMs by remember { mutableLongStateOf(0L) }
    var fileRefresh by remember { mutableIntStateOf(0) }
    var addTextDialog by remember { mutableStateOf(false) }
    var newTextVal by remember { mutableStateOf("") }

    val renderer = remember(projectDir) {
        GlVideoRenderer(projectDir, doc, env, ProjectStore.firstShader(projectDir)) { st ->
            onShaderStatus(if (st.ok) "Shader Ready" else st.errorMessage)
        }
    }

    LaunchedEffect(doc, env) {
        renderer.updateScene(doc, env, ProjectStore.firstShader(projectDir))
    }
    LaunchedEffect(playing) {
        renderer.isPlaying = playing
        while (playing) {
            currentMs = renderer.currentTimeMs
            delay(50L)
        }
    }
    LaunchedEffect(overlayOn) { renderer.overlayEnabled = overlayOn }

    val addFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEachIndexed { idx, uri ->
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "asset_$idx.png"
            val folder = when (name.substringAfterLast('.').lowercase()) {
                "frag" -> "shaders"
                "json" -> "timeline"
                "mp3", "m4a", "aac", "wav" -> "audio"
                else -> "images"
            }
            val dst = File(projectDir, "$folder/$name")
            dst.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { i -> dst.outputStream().use { i.copyTo(it) } }
        }
        renderer.clearCache()
        fileRefresh++
    }

    fun applyDoc(next: TimelineDoc) {
        history.push(doc)
        doc = next
        ProjectStore.writeTimelineAtomic(projectDir, next)
    }

    Box(Modifier.fillMaxSize().background(cs.background)) {
        Column(Modifier.fillMaxSize()) {
            // Top Bar (709803.jpg inspired)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text(if (legacy) "‹" else "✕", fontSize = if (legacy) 28.sp else 18.sp) }
                    Text("Studio", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = cs.onBackground)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        FilledTonalButton(onClick = { resMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Text("${resolution}P ▾", fontSize = 12.sp)
                        }
                        DropdownMenu(expanded = resMenu, onDismissRequest = { resMenu = false }) {
                            DropdownMenuItem(text = { Text("1080P (High)") }, onClick = { resolution = 1080; resMenu = false })
                            DropdownMenuItem(text = { Text("720P (Fast)") }, onClick = { resolution = 720; resMenu = false })
                        }
                    }
                    Button(
                        onClick = { if (legacy) exportSheet = true else onExport(resolution) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = cs.secondary),
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) { Text("Export", color = cs.onSecondary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                    FilledTonalButton(onClick = { drawerOpen = true }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                        Text("Files", fontSize = 12.sp)
                    }
                }
            }

            // Live OpenGL ES 3.0 9:16 Preview Stage
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                AndroidView(
                    factory = { ctx ->
                        GLSurfaceView(ctx).apply {
                            setEGLContextClientVersion(3)
                            setRenderer(renderer)
                            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                        }
                    },
                    modifier = Modifier.fillMaxHeight().aspectRatio(9f / 16f).clip(RoundedCornerShape(12.dp))
                )
            }

            // Transport & Undo/Redo Strip
            Row(
                Modifier.fillMaxWidth().background(cs.surface).padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${currentMs / 1000}s / ${doc.durationMs / 1000}s", fontSize = 12.sp, color = cs.onSurfaceVariant)
                Button(onClick = { playing = !playing }, shape = CircleShape, contentPadding = PaddingValues(horizontal = 20.dp)) {
                    Text(if (playing) "❚❚" else "▶", fontSize = 14.sp)
                }
                Row {
                    TextButton(onClick = { overlayOn = !overlayOn }) { Text(if (overlayOn) "TXT" else "OFF", fontSize = 11.sp) }
                    TextButton(enabled = history.canUndo, onClick = {
                        history.undo(doc)?.let { doc = it; ProjectStore.writeTimelineAtomic(projectDir, it) }
                    }) { Text("↶", fontSize = 18.sp) }
                    TextButton(enabled = history.canRedo, onClick = {
                        history.redo(doc)?.let { doc = it; ProjectStore.writeTimelineAtomic(projectDir, it) }
                    }) { Text("↷", fontSize = 18.sp) }
                }
            }

            if (legacy) LegacyTimeline(doc, currentMs, audioFile?.name) {
                currentMs = it
                renderer.currentTimeMs = it
            } else Column(Modifier.fillMaxWidth().background(cs.surface).padding(horizontal = 14.dp, vertical = 6.dp)) {
                Slider(
                    value = (currentMs.toFloat() / doc.durationMs.coerceAtLeast(1000L)).coerceIn(0f, 1f),
                    onValueChange = {
                        val t = (it * doc.durationMs).toLong()
                        currentMs = t
                        renderer.currentTimeMs = t
                    }
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { drawerOpen = true }, label = { Text("Shots: ${doc.shots.size}") })
                    AssistChip(onClick = { addTextDialog = true }, label = { Text("+ Text (${doc.lyrics.size})") })
                    AssistChip(onClick = { addFileLauncher.launch(arrayOf("audio/*")) }, label = { Text(audioFile?.name?.take(14) ?: "+ Audio") })
                    AssistChip(onClick = { addFileLauncher.launch(arrayOf("image/*")) }, label = { Text("+ Photo") })
                }
            }

            // Bottom Tool Dock
            Row(
                Modifier.fillMaxWidth().background(cs.background).border(1.dp, cs.outline).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(onClick = {
                    val idx = doc.shots.indexOfFirst { currentMs in it.startMs..it.endMs }
                    if (idx >= 0) {
                        val s = doc.shots[idx]
                        if (currentMs - s.startMs > 300 && s.endMs - currentMs > 300) {
                            val list = doc.shots.toMutableList()
                            list[idx] = s.copy(endMs = currentMs)
                            list.add(idx + 1, s.copy(id = "${s.id}_b", startMs = currentMs))
                            applyDoc(doc.copy(shots = list))
                            Toast.makeText(context, "Split done", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { DockLabel("✂", "Split") }
                TextButton(onClick = { addFileLauncher.launch(arrayOf("audio/*")) }) { DockLabel("♪", "Audio") }
                TextButton(onClick = { addTextDialog = true }) { DockLabel("T", "Text") }
                TextButton(onClick = {
                    val updated = doc.shots.map { it.copy(godRays = if (it.godRays > 0.1f) 0f else 0.18f) }
                    applyDoc(doc.copy(shots = updated))
                }) { DockLabel("✦", "Effects") }
                TextButton(onClick = { overlayOn = !overlayOn }) { DockLabel("▣", "Overlay") }
                TextButton(onClick = { onEditFile(File(projectDir, "timeline/timeline.json")) }) { DockLabel("{ }", "JSON") }
            }
        }

        // Right-to-Left Android Studio File Explorer Sidebar
        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it }),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            FileExplorerDrawer(
                projectDir = projectDir,
                shaderStatusLabel = shaderError.ifBlank { "Live GLES3 Synced" },
                refreshKey = fileRefresh,
                onClose = { drawerOpen = false },
                onEditFile = { drawerOpen = false; onEditFile(it) },
                onAddFiles = { addFileLauncher.launch(arrayOf("*/*")) },
                onFilesChanged = { renderer.clearCache(); fileRefresh++ }
            )
        }
    }

    if (exportSheet) LegacyExportSheet(resolution, { resolution = it }, { exportSheet = false }) {
        exportSheet = false
        onExport(resolution)
    }

    if (addTextDialog) {
        AlertDialog(
            onDismissRequest = { addTextDialog = false },
            title = { Text("Add Lyric Cue at ${currentMs / 1000}s") },
            text = { OutlinedTextField(newTextVal, { newTextVal = it }, label = { Text("Word / Line") }) },
            confirmButton = {
                Button(onClick = {
                    if (newTextVal.isNotBlank()) {
                        val next = doc.lyrics + LyricCue(newTextVal.trim(), currentMs, (currentMs + 1500L).coerceAtMost(doc.durationMs))
                        applyDoc(doc.copy(lyrics = next))
                        newTextVal = ""
                    }
                    addTextDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { addTextDialog = false }) { Text("Cancel") } }
        )
    }
}
