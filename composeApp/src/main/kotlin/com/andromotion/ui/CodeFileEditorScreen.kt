package com.andromotion.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andromotion.core.UndoRedoStack
import java.io.File

@Composable
fun CodeFileEditorScreen(
    file: File,
    compileError: String,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val isImage = file.extension.lowercase() in listOf("png", "jpg", "jpeg", "webp")
    var text by remember(file) { mutableStateOf(if (!isImage && file.exists()) file.readText() else "") }
    val history = remember(file) { UndoRedoStack<String>(30) }
    var saveState by remember { mutableStateOf("Auto-Saved") }

    val replaceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            context.contentResolver.openInputStream(uri)?.use { inp -> file.outputStream().use { inp.copyTo(it) } }
            saveState = "Replaced"
            onSaved()
        }
    }

    Column(Modifier.fillMaxSize().background(cs.background)) {
        Row(
            Modifier.fillMaxWidth().background(cs.surface).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                TextButton(onClick = onBack) { Text("←", fontSize = 18.sp) }
                Column {
                    Text(file.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, color = cs.onSurface)
                    Text(saveState, fontSize = 10.sp, color = cs.secondary)
                }
            }
            if (!isImage) {
                Row {
                    TextButton(enabled = history.canUndo, onClick = {
                        history.undo(text)?.let { text = it; file.writeText(it); onSaved() }
                    }) { Text("↶") }
                    TextButton(enabled = history.canRedo, onClick = {
                        history.redo(text)?.let { text = it; file.writeText(it); onSaved() }
                    }) { Text("↷") }
                    Button(onClick = {
                        file.writeText(text)
                        saveState = "Saved & Reloaded"
                        onSaved()
                    }) { Text("Apply", fontSize = 12.sp) }
                }
            }
        }

        if (isImage) {
            val bmp = remember(file, saveState) { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }
            Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                bmp?.let { Image(it, null, Modifier.fillMaxWidth().height(320.dp), contentScale = ContentScale.Fit) }
                Spacer(Modifier.height(18.dp))
                Button(onClick = { replaceLauncher.launch(arrayOf("image/*")) }) { Text("Replace Image") }
            }
        } else {
            val lineCount = text.count { it == '\n' } + 1
            Row(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(10.dp)) {
                Text(
                    text = (1..lineCount).joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(end = 10.dp)
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { next ->
                        history.push(text)
                        text = next
                        // Auto-save on edit
                        runCatching { file.writeText(next); saveState = "Auto-Saved" }
                    },
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 460.dp)
                )
            }
            if (compileError.isNotBlank()) {
                Box(Modifier.fillMaxWidth().background(cs.errorContainer).padding(10.dp)) {
                    Text(compileError, color = cs.onErrorContainer, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}
