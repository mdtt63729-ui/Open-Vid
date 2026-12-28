package com.andromotion.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import com.andromotion.core.Easing
import com.andromotion.core.TimelineDoc
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

data class ShaderCompileStatus(val ok: Boolean, val errorMessage: String = "")

class GlVideoRenderer(
    private val projectDir: File,
    private var timeline: TimelineDoc,
    private var envelope: AudioEnvelope,
    private var customFragSource: String? = null,
    private val onShaderStatus: (ShaderCompileStatus) -> Unit = {}
) : GLSurfaceView.Renderer {

    @Volatile var currentTimeMs: Long = 0L
    @Volatile var isPlaying: Boolean = false
    @Volatile var overlayEnabled: Boolean = true
    @Volatile var thermalScale: Float = 1.0f

    private var program = 0
    private var lastWallNs = 0L
    private val texCache = mutableMapOf<String, Int>()
    private var textTexId = 0
    private var fallbackTexId = 0
    private var textBitmap: Bitmap? = null
    private var dirtyShader = true

    private val quadBuf: FloatBuffer = ByteBuffer.allocateDirect(4 * 4 * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            // x, y, u, v
            put(floatArrayOf(
                -1f, -1f, 0f, 1f,
                 1f, -1f, 1f, 1f,
                -1f,  1f, 0f, 0f,
                 1f,  1f, 1f, 0f
            ))
            position(0)
        }

    fun updateScene(doc: TimelineDoc, env: AudioEnvelope, frag: String?) {
        timeline = doc
        envelope = env
        if (frag != customFragSource) {
            customFragSource = frag
            dirtyShader = true
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        fallbackTexId = createSolidTexture(16, 16)
        textTexId = createSolidTexture(16, 16)
        compileProgram()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (dirtyShader) compileProgram()
        val now = System.nanoTime()
        if (isPlaying && lastWallNs != 0L) {
            currentTimeMs = (currentTimeMs + (now - lastWallNs) / 1_000_000L) % timeline.durationMs.coerceAtLeast(1000L)
        }
        lastWallNs = now
        drawFrameAt(currentTimeMs, 540, 304)
    }

    fun drawFrameAt(timeMs: Long, textW: Int, textH: Int) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        if (program == 0) return
        GLES30.glUseProgram(program)

        val shots = timeline.shots
        val shotIdx = shots.indexOfFirst { timeMs in it.startMs..it.endMs }.takeIf { it >= 0 } ?: 0
        val shotA = shots.getOrNull(shotIdx)
        val shotB = shots.getOrNull((shotIdx + 1).coerceAtMost((shots.size - 1).coerceAtLeast(0)))

        val texA = shotA?.let { loadImageTexture(it.image) } ?: fallbackTexId
        val texB = shotB?.let { loadImageTexture(it.image) } ?: texA

        val uShot = if (shotA != null && shotA.endMs > shotA.startMs) {
            ((timeMs - shotA.startMs).toFloat() / (shotA.endMs - shotA.startMs)).coerceIn(0f, 1f)
        } else 0f
        val eased = Easing.ease(shotA?.ease ?: "inOut", uShot)
        val zoom = Easing.lerp(shotA?.zoomFrom ?: 1f, shotA?.zoomTo ?: 1.1f, eased)

        var trans = 0f
        var transType = 0
        if (shotA != null && shotB != null && shotA != shotB && shotA.transitionMs > 0) {
            val rem = shotA.endMs - timeMs
            if (rem in 0..shotA.transitionMs) {
                trans = 1f - (rem.toFloat() / shotA.transitionMs)
                transType = when (shotA.transition) {
                    "pullbackWhipBlur" -> 1
                    "whipUp" -> 2
                    "flameBlast" -> 3
                    "redDuotoneCut" -> 4
                    else -> 0
                }
            }
        }

        // Reuse single Bitmap for zero per-frame allocation
        var hasText = 0
        if (overlayEnabled && timeline.lyrics.isNotEmpty()) {
            val bmp = textBitmap?.takeIf { it.width == textW && it.height == textH }
                ?: Bitmap.createBitmap(textW, textH, Bitmap.Config.ARGB_8888).also { textBitmap = it }
            if (IndicTextCache.renderOverlay(textW, textH, timeline.lyrics, timeMs, bmp)) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textTexId)
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
                hasText = 1
            }
        }

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texA)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTexA"), 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texB)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTexB"), 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTextTex"), 2)

        val bass = envelope.bassAt(timeMs)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uTime"), timeMs / 1000f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uTransition"), trans)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTransitionType"), transType)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uZoom"), zoom)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program, "uPan"), (shotA?.panX ?: 0f) * eased, (shotA?.panY ?: 0f) * eased)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uRgbSplit"), (shotA?.rgbSplit ?: 0f) * thermalScale + if (bass > 0.85f) 0.004f else 0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uRadialBlur"), if (trans > 0f && transType == 1) 0.14f * thermalScale else 0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uGodRays"), (shotA?.godRays ?: 0.08f) * thermalScale)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uGrain"), 0.025f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uBass"), bass)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uBandRatio"), timeline.bandRatio)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uHasText"), hasText)

        quadBuf.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, quadBuf)
        quadBuf.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, quadBuf)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun compileProgram() {
        dirtyShader = false
        val frag = customFragSource?.takeIf { it.contains("#version 300 es") } ?: DefaultShaders.FRAGMENT
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, DefaultShaders.VERTEX)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, frag)
        if (vs.first == 0 || fs.first == 0) {
            onShaderStatus(ShaderCompileStatus(false, fs.second.ifBlank { vs.second }))
            if (program == 0) {
                val safeFs = compileShader(GLES30.GL_FRAGMENT_SHADER, DefaultShaders.FRAGMENT)
                program = link(vs.first, safeFs.first)
            }
            return
        }
        val next = link(vs.first, fs.first)
        if (next != 0) {
            if (program != 0) GLES30.glDeleteProgram(program)
            program = next
            onShaderStatus(ShaderCompileStatus(true))
        }
    }

    private fun compileShader(type: Int, src: String): Pair<Int, String> {
        val sh = GLES30.glCreateShader(type)
        GLES30.glShaderSource(sh, src)
        GLES30.glCompileShader(sh)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(sh, GLES30.GL_COMPILE_STATUS, ok, 0)
        return if (ok[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(sh)
            GLES30.glDeleteShader(sh)
            0 to log
        } else sh to ""
    }

    private fun link(vs: Int, fs: Int): Int {
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, vs)
        GLES30.glAttachShader(p, fs)
        GLES30.glLinkProgram(p)
        return p
    }

    private fun loadImageTexture(name: String): Int {
        if (name.isBlank()) return fallbackTexId
        texCache[name]?.let { return it }
        val file = File(projectDir, "images/$name")
        if (!file.exists()) return fallbackTexId
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return fallbackTexId
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        texCache[name] = ids[0]
        return ids[0]
    }

    private fun createSolidTexture(w: Int, h: Int): Int {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.rgb(20, 18, 22))
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        return ids[0]
    }

    fun clearCache() {
        texCache.clear()
        textBitmap?.recycle()
        textBitmap = null
    }
}
