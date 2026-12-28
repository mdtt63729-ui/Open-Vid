package com.andromotion.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.*
import android.os.Build
import android.os.PowerManager
import com.andromotion.core.TimelineDoc
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

data class ExportProgress(
    val frame: Int,
    val totalFrames: Int,
    val percent: Int,
    val etaSeconds: Int,
    val thermalLabel: String
)

object HwMp4Encoder {
    suspend fun export(
        context: Context,
        projectDir: File,
        timeline: TimelineDoc,
        audioFile: File?,
        customFrag: String?,
        outWidth: Int,
        outHeight: Int,
        bitrateMbps: Int,
        outFile: File,
        onProgress: (ExportProgress) -> Unit
    ): Result<File> = runCatching {
        val fps = timeline.fps.coerceIn(24, 60)
        val totalFrames = ((timeline.durationMs / 1000f) * fps).toInt().coerceAtLeast(1)
        val env = AudioAnalyzer.analyze(audioFile, fps, timeline.durationMs)
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateMbps * 1_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val vers = IntArray(2)
        EGL14.eglInitialize(eglDisplay, vers, 0, vers, 1)
        val attrib = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, 0x0040, // EGL_OPENGL_ES3_BIT_KHR
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numCfg = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, attrib, 0, configs, 0, 1, numCfg, 0)
        val eglCtx = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        val eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], inputSurface, intArrayOf(EGL14.EGL_NONE), 0)
        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglCtx)

        val renderer = GlVideoRenderer(projectDir, timeline, env, customFrag)
        renderer.onSurfaceCreated(null, null)
        renderer.onSurfaceChanged(null, outWidth, outHeight)

        outFile.parentFile?.mkdirs()
        if (outFile.exists()) outFile.delete()
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrack = -1
        var muxStarted = false
        val info = MediaCodec.BufferInfo()
        val startWall = System.currentTimeMillis()

        fun drain(endOfStream: Boolean) {
            if (endOfStream) encoder.signalEndOfInputStream()
            while (true) {
                val idx = encoder.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
                if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!endOfStream) break
                } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    videoTrack = muxer.addTrack(encoder.outputFormat)
                    if (!muxStarted) { muxer.start(); muxStarted = true }
                } else if (idx >= 0) {
                    val buf = encoder.getOutputBuffer(idx)!!
                    if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0
                    if (info.size > 0 && muxStarted) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        muxer.writeSampleData(videoTrack, buf, info)
                    }
                    encoder.releaseOutputBuffer(idx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }

        try {
            val bandH = (outWidth * 9 / 16).coerceAtLeast(180)
            for (f in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val thermal = if (Build.VERSION.SDK_INT >= 29) pm.currentThermalStatus else 0
                renderer.thermalScale = if (thermal >= PowerManager.THERMAL_STATUS_MODERATE) 0.5f else 1.0f
                val tMs = (f * 1000L) / fps
                renderer.drawFrameAt(tMs, outWidth, bandH)
                EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, tMs * 1_000_000L)
                EGL14.eglSwapBuffers(eglDisplay, eglSurface)
                drain(false)

                val pct = (((f + 1).toFloat() / totalFrames) * 100).toInt().coerceIn(0, 100)
                val elapsed = ((System.currentTimeMillis() - startWall) / 1000f).coerceAtLeast(0.1f)
                val eta = ((elapsed / (f + 1)) * (totalFrames - f - 1)).toInt().coerceAtLeast(0)
                val tLabel = if (thermal >= PowerManager.THERMAL_STATUS_MODERATE) "Warm (Auto-Throttled)" else "Cool"
                onProgress(ExportProgress(f + 1, totalFrames, pct, eta, tLabel))
            }
            drain(true)

            // Mux AAC/M4A audio if already AAC-compatible
            if (audioFile != null && audioFile.exists() && audioFile.extension.lowercase() in listOf("m4a", "aac", "mp4") && muxStarted) {
                val ex = MediaExtractor()
                runCatching {
                    ex.setDataSource(audioFile.absolutePath)
                    for (i in 0 until ex.trackCount) {
                        val af = ex.getTrackFormat(i)
                        if (af.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                            ex.selectTrack(i)
                            val aTrack = muxer.addTrack(af)
                            val buf = ByteBuffer.allocate(256 * 1024)
                            val ai = MediaCodec.BufferInfo()
                            while (true) {
                                val sz = ex.readSampleData(buf, 0)
                                if (sz < 0 || ex.sampleTime > timeline.durationMs * 1000L) break
                                ai.offset = 0; ai.size = sz; ai.presentationTimeUs = ex.sampleTime; ai.flags = ex.sampleFlags
                                muxer.writeSampleData(aTrack, buf, ai)
                                ex.advance()
                            }
                            break
                        }
                    }
                }
                ex.release()
            }
            outFile
        } catch (ce: CancellationException) {
            outFile.delete()
            throw ce
        } finally {
            renderer.clearCache()
            runCatching { if (muxStarted) muxer.stop() }
            runCatching { muxer.release() }
            runCatching { encoder.stop(); encoder.release() }
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
            EGL14.eglDestroyContext(eglDisplay, eglCtx)
            EGL14.eglTerminate(eglDisplay)
        }
    }
}
