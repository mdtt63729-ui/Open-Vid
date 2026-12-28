package com.andromotion.ui

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andromotion.data.ProjectStore
import java.io.File

@Composable
fun LegacyHome(onCreateNew: () -> Unit, onImportZip: () -> Unit, onOpenProject: (File) -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val projects = remember { ProjectStore.listProjects(context) }
    var drafts by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(cs.background)) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                if (drafts) Text("Projects", Modifier.padding(top = 32.dp), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                else Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(20.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1F6F78), Color.Black)))) {
                    projects.firstOrNull()?.let { ProjectThumb(it.dir, Modifier.fillMaxSize()) }
                    TextButton(onOpenSettings, Modifier.align(Alignment.TopEnd)) { Text("⚙", fontSize = 22.sp) }
                    Text("Let’s start", Modifier.align(Alignment.BottomStart).padding(14.dp), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            if (!drafts) item {
                Box(Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFE45C), Color(0xFFB8E986))))
                    .clickable(onClick = onCreateNew), Alignment.Center) {
                    Text("⊞  New Project", color = Color.Black, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (!drafts) item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf<Triple<String, String, () -> Unit>>(
                        Triple("✦", "Prompt", onCreateNew),
                        Triple("⇩", "Import", onImportZip),
                        Triple("▶", "Studio", { projects.firstOrNull()?.let { onOpenProject(it.dir) } ?: onImportZip() }),
                        Triple("⚙", "Settings", onOpenSettings)
                    ).forEach { (icon, name, action) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(cs.surface)
                            .clickable(onClick = action).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(icon, fontSize = 20.sp)
                            Text(name, fontSize = 11.sp)
                        }
                    }
                }
            }
            if (!drafts) item {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Recent Projects", fontWeight = FontWeight.Bold)
                    TextButton({ drafts = true }) { Text("See all") }
                }
            }
            if (projects.isEmpty()) item {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Text("No projects yet? No problem!", fontWeight = FontWeight.Bold)
                    FilledTonalButton(onCreateNew, Modifier.fillMaxWidth()) { Text("Let’s Create!") }
                }
            }
            items(if (drafts) projects else projects.take(2)) { p ->
                Row(Modifier.fillMaxWidth().clickable { onOpenProject(p.dir) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    ProjectThumb(p.dir, Modifier.size(56.dp))
                    Column {
                        Text(p.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("${p.durationSec}s · ${p.fileCount} files", fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(cs.surface), Arrangement.SpaceAround) {
            TextButton({ drafts = false }) { Text("⌂\nHome", color = if (drafts) cs.onSurfaceVariant else Color.White) }
            TextButton({ drafts = true }) { Text("▣\nDrafts", color = if (drafts) Color.White else cs.onSurfaceVariant) }
            TextButton({ Toast.makeText(context, "Exported videos are in your gallery", Toast.LENGTH_SHORT).show() }) {
                Text("▤\nMy Videos", color = cs.onSurfaceVariant)
            }
        }
    }
}
