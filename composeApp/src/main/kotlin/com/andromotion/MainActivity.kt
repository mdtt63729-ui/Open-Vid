package com.andromotion

import android.graphics.Color as AColor
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.andromotion.app.BuildConfig
import com.andromotion.ui.*
import com.andromotion.update.GitHubUpdater
import com.andromotion.update.UpdateInfo
import java.io.File
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("andromotion_prefs", MODE_PRIVATE)
        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()

            var amoledBlack by remember { mutableStateOf(prefs.getBoolean("amoled_black", true)) }
            var legacy by remember { mutableStateOf(prefs.getBoolean("legacy", false)) }
            var bitrateMbps by remember { mutableIntStateOf(prefs.getInt("bitrate_mbps", 14)) }
            var screen by rememberSaveable { mutableStateOf("home") }
            var projectPath by rememberSaveable { mutableStateOf("") }
            var editFilePath by rememberSaveable { mutableStateOf("") }
            var exportRes by rememberSaveable { mutableIntStateOf(1080) }
            var shaderError by remember { mutableStateOf("") }
            var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
            var showUpdateSheet by remember { mutableStateOf(false) }

            LaunchedEffect(amoledBlack, legacy) {
                val bar = if (amoledBlack || legacy) SystemBarStyle.dark(AColor.TRANSPARENT)
                else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
                enableEdgeToEdge(bar, bar)
            }

            // Silent background GitHub release check
            LaunchedEffect(Unit) {
                updateInfo = GitHubUpdater.checkLatest(currentVersion = BuildConfig.VERSION_NAME)
            }

            AndroMotionTheme(amoledBlack = amoledBlack, legacy = legacy) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                        BackHandler(screen != "home") {
                            screen = when (screen) {
                                "editor", "export" -> "studio"
                                else -> "home"
                            }
                        }

                        when (screen) {
                            "prompt" -> PromptScreen(
                                onBack = { screen = "home" },
                                onNext = { screen = "import" }
                            )
                            "import" -> ImportScreen(
                                onBack = { screen = "home" },
                                onOpenStudio = { dir -> projectPath = dir.absolutePath; screen = "studio" }
                            )
                            "studio" -> StudioScreen(
                                projectDir = File(projectPath),
                                onBack = { screen = "home" },
                                onEditFile = { f -> editFilePath = f.absolutePath; screen = "editor" },
                                onExport = { res -> exportRes = res; screen = "export" },
                                shaderError = shaderError,
                                onShaderStatus = { shaderError = if (it == "Shader Ready") "" else it }
                            )
                            "editor" -> CodeFileEditorScreen(
                                file = File(editFilePath),
                                compileError = shaderError,
                                onBack = { screen = "studio" },
                                onSaved = { shaderError = "" }
                            )
                            "export" -> ExportScreen(
                                projectDir = File(projectPath),
                                resolution = exportRes,
                                bitrateMbps = bitrateMbps,
                                onBack = { screen = "studio" }
                            )
                            "settings" -> SettingsScreen(
                                legacy = legacy,
                                onToggleLegacy = {
                                    legacy = !legacy
                                    prefs.edit().putBoolean("legacy", legacy).apply()
                                },
                                amoledBlack = amoledBlack,
                                bitrateMbps = bitrateMbps,
                                onToggleTheme = {
                                    amoledBlack = !amoledBlack
                                    prefs.edit().putBoolean("amoled_black", amoledBlack).apply()
                                },
                                onChangeBitrate = {
                                    bitrateMbps = it
                                    prefs.edit().putInt("bitrate_mbps", it).apply()
                                },
                                onCheckUpdates = {
                                    scope.launch {
                                        val u = GitHubUpdater.checkLatest(currentVersion = BuildConfig.VERSION_NAME)
                                        if (u != null) { updateInfo = u; showUpdateSheet = true }
                                        else Toast.makeText(context, "Up to date (configure repo slug in GitHubUpdater.kt)", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onBack = { screen = "home" }
                            )
                            else -> if (legacy) LegacyHome(
                                onCreateNew = { screen = "prompt" },
                                onImportZip = { screen = "import" },
                                onOpenProject = { dir -> projectPath = dir.absolutePath; screen = "studio" },
                                onOpenSettings = { screen = "settings" }
                            ) else HomeScreen(
                                amoledBlack = amoledBlack,
                                hasUpdate = updateInfo != null,
                                onCreateNew = { screen = "prompt" },
                                onImportZip = { screen = "import" },
                                onOpenProject = { dir -> projectPath = dir.absolutePath; screen = "studio" },
                                onOpenSettings = { screen = "settings" },
                                onOpenUpdate = { showUpdateSheet = true },
                                onToggleTheme = {
                                    amoledBlack = !amoledBlack
                                    prefs.edit().putBoolean("amoled_black", amoledBlack).apply()
                                }
                            )
                        }

                        if (showUpdateSheet && updateInfo != null) {
                            UpdateBottomSheet(info = updateInfo!!, onDismiss = { showUpdateSheet = false })
                        }
                    }
                }
            }
        }
    }
}
