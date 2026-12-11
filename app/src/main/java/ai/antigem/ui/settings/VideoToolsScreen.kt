package ai.antigem.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.antigem.data.local.VideoTools
import ai.antigem.theme.QuotaGreen
import kotlinx.coroutines.launch

/**
 * Settings → Video tools: installs ffmpeg (and the still-image helper) into the app's own Linux environment, and
 * hands the user the prompt that makes Antigravity do the edit with it.
 *
 * Nothing is installed up front: the packages come from the Termux apt repository the first time the user taps
 * Install, and the app rewrites them for its own package name as they land, like every other package it installs.
 */
@Composable
fun VideoToolsScreen(cardBg: Color, cardBorder: BorderStroke) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val c = ai.antigem.theme.AppColors

    val state by VideoTools.state.collectAsState()
    val installed by VideoTools.installed.collectAsState()
    val version by VideoTools.version.collectAsState()
    val log by VideoTools.log.collectAsState()

    LaunchedEffect(Unit) {
        VideoTools.init(context)
        VideoTools.readVersion(context)
    }

    val installing = state is VideoTools.State.Installing

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---- status ----
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cardBg,
            border = cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Movie, contentDescription = null, tint = c.accentIndigo)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Video tools",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        when {
                            installing -> "Installing…"
                            installed -> "Installed"
                            else -> "Not installed"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            installing -> c.warning
                            installed -> QuotaGreen
                            else -> c.danger
                        }
                    )
                }
                Text(
                    version ?: "ffmpeg, ffprobe and imagemagick, in this app's Linux environment. " +
                        "Antigravity uses them for the edit; the terminal has them too.",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!installed) {
                    Button(
                        onClick = { scope.launch { VideoTools.install(context) } },
                        enabled = !installing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (installing) "Installing…" else "Install video tools")
                    }
                    Text(
                        "Needs the Linux environment (Settings → Servers → local). About 120 MB of packages.",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when (val s = state) {
                    is VideoTools.State.Installing -> Text(
                        s.line,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                    is VideoTools.State.Failed -> Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.Warning, contentDescription = null, tint = c.danger, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(s.message, fontSize = 12.sp, color = c.danger)
                    }
                    else -> Unit
                }
            }
        }

        // ---- installer output ----
        if (log.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardBg,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Installer output", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    SelectionContainer {
                        Text(
                            log.takeLast(12).joinToString("\n"),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // ---- the prompt that makes Antigravity do the edit ----
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cardBg,
            border = cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Make a video from photos and a reference clip", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(
                    "Paste this into a chat with Antigravity, then attach your reference video and photos. " +
                        "It inspects the reference with ffprobe and builds the result with ffmpeg.",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        VideoTools.EDIT_PROMPT,
                        modifier = Modifier.padding(12.dp),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { clipboard.setText(AnnotatedString(VideoTools.EDIT_PROMPT)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copy the prompt")
                }
            }
        }

        if (installed) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardBg,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("In the terminal", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    SelectionContainer {
                        Text(
                            "ffmpeg -i reference.mp4 -vf \"scale=1080:1920\" -c:v libx264 -crf 20 -c:a aac out.mp4",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}
