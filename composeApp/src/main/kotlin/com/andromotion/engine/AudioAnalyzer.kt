package com.andromotion.engine

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteOrder
import kotlin.math.sqrt

data class AudioEnvelope(
    val fps: Int,
    val bass: FloatArray,
    val vocal: FloatArray,
    val durationMs: Long
) {
    fun bassAt(ms: Long): Float {
        if (bass.isEmpty()) return 0f
        val idx = ((ms / 1000f) * fps).toInt().coerceIn(0, bass.lastIndex)
        return bass[idx]
    }
}

object AudioAnalyzer {
    fun analyze(audioFile: File?, fps: Int = 30, fallbackDurationMs: Long = 15000L): AudioEnvelope {
        if (audioFile == null || !audioFile.exists()) {
            val n = ((fallbackDurationMs / 1000f) * fps).toInt().coerceAtLeast(1)
            return AudioEnvelope(fps, FloatArray(n) { 0f }, FloatArray(n) { 0f }, fallbackDurationMs)
        }
        return runCatching {
            val extractor = MediaExtractor()
            extractor.setDataSource(audioFile.absolutePath)
            var trackIdx = -1
            var fmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    trackIdx = i; fmt = f; break
                }
            }
            if (trackIdx < 0 || fmt == null) {
                extractor.release()
                val n = ((fallbackDurationMs / 1000f) * fps).toInt().coerceAtLeast(1)
                return AudioEnvelope(fps, FloatArray(n), FloatArray(n), fallbackDurationMs)
            }
            extractor.selectTrack(trackIdx)
            val durUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else fallbackDurationMs * 1000L
            val mime = fmt.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(fmt, null, null, 0)
            codec.start()

            val samplesPerFrame = (sampleRate / fps).coerceAtLeast(1)
            val bassList = ArrayList<Float>()
            val vocList = ArrayList<Float>()
            var acc = 0.0
            var accPrev = 0f
            var diffAcc = 0.0
            var count = 0
            val info = MediaCodec.BufferInfo()
            var eos = false
            var outEos = false
            val maxSamples = sampleRate * 90 // cap scan to 90s for speed & low heat
            var totalSamples = 0

            while (!outEos && totalSamples < maxSamples) {
                if (!eos) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val ib = codec.getInputBuffer(inIdx)!!
                        val read = extractor.readSampleData(ib, 0)
                        if (read < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eos = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                if (outIdx >= 0) {
                    val ob = codec.getOutputBuffer(outIdx)!!
                    ob.order(ByteOrder.LITTLE_ENDIAN)
                    val shorts = ob.asShortBuffer()
                    while (shorts.hasRemaining()) {
                        val v = shorts.get() / 32768f
                        acc += (v * v)
                        diffAcc += ((v - accPrev) * (v - accPrev))
                        accPrev = v
                        count++
                        totalSamples++
                        if (count >= samplesPerFrame) {
                            val rms = sqrt(acc / count).toFloat()
                            val hi = sqrt(diffAcc / count).toFloat()
                            bassList += rms
                            vocList += hi
                            acc = 0.0; diffAcc = 0.0; count = 0
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outEos = true
                }
            }
            codec.stop(); codec.release(); extractor.release()
            val maxB = (bassList.maxOrNull() ?: 1f).coerceAtLeast(0.01f)
            val maxV = (vocList.maxOrNull() ?: 1f).coerceAtLeast(0.01f)
            AudioEnvelope(
                fps = fps,
                bass = FloatArray(bassList.size) { (bassList[it] / maxB).coerceIn(0f, 1f) },
                vocal = FloatArray(vocList.size) { (vocList[it] / maxV).coerceIn(0f, 1f) },
                durationMs = (durUs / 1000L).coerceAtLeast(1000L)
            )
        }.getOrElse {
            val n = ((fallbackDurationMs / 1000f) * fps).toInt().coerceAtLeast(1)
            AudioEnvelope(fps, FloatArray(n), FloatArray(n), fallbackDurationMs)
        }
    }
}
