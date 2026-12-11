package ai.antigem.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The video editing toolchain, installed into the app's own Linux environment at the moment the user asks for it.
 *
 * Nothing is bundled in the APK: [install] runs the same `apt-get install` the terminal runs, so the packages come
 * from the Termux apt repository and every file in them is rewritten for this app's package name by
 * [TermuxRelocation] while apt installs them — exactly like `termux-api` and the other packages the app installs.
 * Antigravity then finds `ffmpeg` on the PATH of the same environment and does the edit there.
 */
object VideoTools {
    /**
     * ffmpeg (edit, trim, concat, overlay, encode), ffprobe (inspect a clip: duration, size, frame rate) and
     * imagemagick (prepare the reference stills before ffmpeg uses them).
     */
    val PACKAGES = listOf("ffmpeg", "imagemagick")

    sealed interface State {
        data object Idle : State
        data class Installing(val line: String) : State
        data object Installed : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    /** The installer's output, newest last (the screen shows the tail). */
    val log: StateFlow<List<String>> = _log.asStateFlow()

    private val _installed = MutableStateFlow(false)
    /** ffmpeg is in the environment and runnable. */
    val installed: StateFlow<Boolean> = _installed.asStateFlow()

    private val _version = MutableStateFlow<String?>(null)
    /** `ffmpeg -version`'s first line, once known. */
    val version: StateFlow<String?> = _version.asStateFlow()

    fun init(context: Context) {
        refresh(context)
    }

    fun ffmpeg(context: Context): File = File(LocalEnvironmentManager.getBinDir(context), "ffmpeg")

    /** Reads the environment again (after an install, or when the screen opens). */
    fun refresh(context: Context) {
        val present = ffmpeg(context).exists()
        _installed.value = present
        if (present && _state.value !is State.Installing) _state.value = State.Installed
        if (!present && _state.value is State.Installed) _state.value = State.Idle
    }

    /** Reads `ffmpeg -version` for the screen's status line. */
    suspend fun readVersion(context: Context) {
        if (!ffmpeg(context).exists()) return
        val res = LocalEnvironmentManager.executeCommand(
            command = "ffmpeg -version 2>&1 | head -n 1",
            context = context,
            timeoutSeconds = 60
        )
        if (res.exitCode == 0) _version.value = res.output.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
    }

    /**
     * Installs the packages into the app's environment. Safe to call twice: a running install is not started again,
     * and an environment that already has ffmpeg only refreshes the state.
     */
    suspend fun install(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        if (_state.value is State.Installing) return@withContext Result.success(Unit)
        if (ffmpeg(context).exists()) {
            refresh(context)
            return@withContext Result.success(Unit)
        }
        _log.value = emptyList()
        _state.value = State.Installing("Preparing the package list…")
        val command = buildString {
            append("apt-get update -q")
            append(" && DEBIAN_FRONTEND=noninteractive apt-get install -y -q")
            append(" -o Dpkg::Options::=--force-confdef -o Dpkg::Options::=--force-confold")
            append(' ')
            append(PACKAGES.joinToString(" "))
        }
        val result = LocalEnvironmentManager.executeCommand(
            command = command,
            context = context,
            timeoutSeconds = 1800,
            onOutputLine = { line ->
                if (line.isNotBlank()) {
                    _log.value = (_log.value + line).takeLast(400)
                    _state.value = State.Installing(line.trim().take(160))
                }
            }
        )
        refresh(context)
        if (result.exitCode == 0 && ffmpeg(context).exists()) {
            readVersion(context)
            _state.value = State.Installed
            Result.success(Unit)
        } else {
            val message = "ffmpeg is not installed (exit ${result.exitCode}). " +
                "Open the terminal and run: pkg install ffmpeg"
            _state.value = State.Failed(message)
            Result.failure(IllegalStateException(message))
        }
    }

    /**
     * What the user pastes into the Antigravity chat to get a video made from their own stills and a reference clip.
     * The agent runs these steps with ffmpeg in the app's environment.
     */
    val EDIT_PROMPT: String = """
        Make a video for me with ffmpeg in this app's Linux environment.

        Inputs (I will attach or name them):
        - reference video: the clip whose look, pace and camera moves I want
        - reference photos: the stills that must appear in the result
        - any text, logo or music I ask for

        Steps:
        1. Inspect the reference with ffprobe: duration, resolution, frame rate, codec, audio.
        2. Match it: same resolution, frame rate and aspect ratio, same shot length and rhythm.
        3. Turn each photo into a shot of the reference's length (slow zoom or pan, no hard cuts unless the
           reference cuts), keeping the photos' colours natural.
        4. Join the shots in the order I give, add the transitions the reference uses, and lay the audio under them.
        5. Export H.264 + AAC, yuv420p, faststart, at the reference's resolution.
        6. Write the result to the project folder, then tell me its path, size and duration, and show me a still
           from the first, middle and last second.
        7. Keep the ffmpeg commands you used in a file next to the video so I can change one thing and re-run it.
    """.trimIndent()
}
