package com.andromotion.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andromotion.data.ProjectStore
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileExplorerDrawer(
    projectDir: File,
    shaderStatusLabel: String,
    refreshKey: Int,
    onClose: () -> Unit,
    onEditFile: (File) -> Unit,
    onAddFiles: () -> Unit,
    onFilesChanged: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val expanded = remember { mutableStateMapOf("timeline" to true, "shaders" to true, "images" to true, "audio" to true) }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(300.dp)
            .background(cs.surface)
            .border(1.dp, cs.outline)
            .padding(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Project Files", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = cs.onSurface)
                Text(shaderStatusLabel, fontSize = 11.sp, color = cs.secondary)
            }
            TextButton(onClick = onClose) { Text("✕", fontSize = 16.sp) }
        }
        Spacer(Modifier.height(10.dp))

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProjectStore.FOLDERS.forEach { folder ->
                val isOpen = expanded[folder] != false
                val items = remember(refreshKey, folder) { ProjectStore.listFolderFiles(projectDir, folder) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(cs.surfaceVariant)
                        .clickable { expanded[folder] = !isOpen }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${if (isOpen) "▾" else "▸"} $folder/", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = cs.onSurface)
                    Text("${items.size}", fontSize = 11.sp, color = cs.onSurfaceVariant)
                }
                if (isOpen) {
                    items.forEach { file ->
                        var menu by remember { mutableStateOf(false) }
                        Box(Modifier.fillMaxWidth().padding(start = 18.dp)) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .combinedClickable(onClick = { onEditFile(file) }, onLongClick = { menu = true })
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(file.name, fontSize = 12.sp, color = cs.onSurface, maxLines = 1, modifier = Modifier.weight(1f))
                                Text("⋮", fontSize = 14.sp, color = cs.onSurfaceVariant, modifier = Modifier.clickable { menu = true }.padding(horizontal = 6.dp))
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEditFile(file) })
                                DropdownMenuItem(text = { Text("Duplicate") }, onClick = {
                                    menu = false
                                    val copy = File(file.parentFile, "copy_${file.name}")
                                    file.copyTo(copy, overwrite = true)
                                    onFilesChanged()
                                })
                                DropdownMenuItem(text = { Text("Delete") }, onClick = {
                                    menu = false
                                    file.delete()
                                    onFilesChanged()
                                })
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Button(onClick = onAddFiles, modifier = Modifier.fillMaxWidth()) { Text("Add Files") }
    }
}
