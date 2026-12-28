package com.andromotion.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andromotion.update.GitHubUpdater
import com.andromotion.update.UpdateInfo
import java.io.File
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateBottomSheet(info: UpdateInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var pct by remember { mutableFloatStateOf(0f) }
    var apkFile by remember { mutableStateOf<File?>(null) }
    var status by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Update Available · ${info.latestTag}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("${info.apkSize / (1024 * 1024)} MB · GitHub Release", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (info.notes.isNotBlank()) Text(info.notes, fontSize = 13.sp, maxLines = 6)

            if (downloading) {
                LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth())
                Text("Downloading ${(pct * 100).toInt()}% (SHA-256 will verify)", fontSize = 12.sp)
            }
            if (status.isNotBlank()) Text(status, fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, shape = CircleShape, modifier = Modifier.weight(1f)) { Text("Later") }
                Button(
                    enabled = !downloading,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val ready = apkFile
                        if (ready != null) {
                            GitHubUpdater.installApk(context, ready)
                        } else {
                            scope.launch {
                                downloading = true
                                val res = GitHubUpdater.downloadAndVerify(context, info) { pct = it }
                                downloading = false
                                res.onSuccess {
                                    apkFile = it
                                    status = "Verified! Tap Install."
                                }.onFailure { status = "Failed: ${it.message}" }
                            }
                        }
                    }
                ) { Text(if (apkFile != null) "Install" else "Update Now") }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
