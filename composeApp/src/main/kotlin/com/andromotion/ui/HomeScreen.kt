package com.andromotion.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andromotion.data.ProjectStore
import com.andromotion.data.ProjectSummary
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ProjectThumb(dir: File, modifier: Modifier = Modifier) {
    val bmp by produceState<ImageBitmap?>(null, dir) {
        value = withContext(Dispatchers.IO) {
            val f = File(dir, "images").listFiles()?.minByOrNull { it.name }
            f?.let { BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }
        }
    }
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    amoledBlack: Boolean,
    hasUpdate: Boolean,
    onCreateNew: () -> Unit,
    onImportZip: () -> Unit,
    onOpenProject: (File) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdate: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var refreshKey by remember { mutableIntStateOf(0) }
    val projects = remember(refreshKey) { ProjectStore.listProjects(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("AndroMotion", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = cs.onBackground)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasUpdate) {
                    TextButton(onClick = onOpenUpdate) { Text("Update", color = cs.secondary) }
                }
                FilledTonalButton(onClick = onToggleTheme, shape = CircleShape, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text(if (amoledBlack) "White" else "Black", fontSize = 12.sp)
                }
                FilledTonalButton(onClick = onOpenSettings, shape = CircleShape, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text("Settings", fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Premium soft-pill Create New CTA
        Surface(
            onClick = onCreateNew,
            shape = CircleShape,
            color = cs.surfaceVariant,
            shadowElevation = if (amoledBlack) 0.dp else 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .border(1.dp, cs.outline, CircleShape)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(cs.secondary),
                    contentAlignment = Alignment.Center
                ) { Text("+", color = cs.onSecondary, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(12.dp))
                Text("Create New", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onImportZip, shape = CircleShape, modifier = Modifier.weight(1f)) {
                Text("Import ZIP", maxLines = 1, fontSize = 12.sp)
            }
            OutlinedButton(onClick = { projects.firstOrNull()?.dir?.let(onOpenProject) ?: onImportZip() }, shape = CircleShape, modifier = Modifier.weight(1f)) {
                Text("Audio Sync", maxLines = 1, fontSize = 12.sp)
            }
            OutlinedButton(onClick = { projects.firstOrNull()?.dir?.let(onOpenProject) ?: onImportZip() }, shape = CircleShape, modifier = Modifier.weight(1f)) {
                Text("Shaders", maxLines = 1, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Projects (${projects.size})", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = cs.onBackground)
        Spacer(Modifier.height(12.dp))

        if (projects.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No projects yet", color = cs.onSurfaceVariant, fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onCreateNew) { Text("Tap Create New to start", color = cs.secondary) }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(projects, key = { it.dir.name }) { item ->
                    ProjectCard(
                        item = item,
                        onOpen = { onOpenProject(item.dir) },
                        onDuplicate = {
                            ProjectStore.duplicateProject(context, item.dir)
                            refreshKey++
                        },
                        onDelete = {
                            item.dir.deleteRecursively()
                            refreshKey++
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectCard(
    item: ProjectSummary,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(22.dp))
                .background(cs.surface)
                .border(1.dp, cs.outline, RoundedCornerShape(22.dp))
                .combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true })
                .padding(12.dp)
        ) {
            ProjectThumb(item.dir, Modifier.fillMaxWidth().aspectRatio(9f / 11f))
            Spacer(Modifier.height(8.dp))
            Text(item.title, color = cs.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, fontSize = 14.sp)
            Text("${item.durationSec}s · ${item.fileCount} files", color = cs.onSurfaceVariant, fontSize = 11.sp)
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text("Open") }, onClick = { menuOpen = false; onOpen() })
            DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menuOpen = false; onDuplicate() })
            DropdownMenuItem(text = { Text("Delete") }, onClick = { menuOpen = false; onDelete() })
        }
    }
}
