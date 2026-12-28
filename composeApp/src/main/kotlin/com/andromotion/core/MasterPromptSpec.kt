package com.andromotion.core

object MasterPromptSpec {
    private val HEADER = """
You are generating a ready-to-import project .ZIP for **AndroMotion**, an offline Android OpenGL ES 3.0 + Hardware MediaCodec video studio.

Return ONE valid .ZIP archive with this exact structure:
project.zip
├── timeline/timeline.json   // width:1080, height:1920, fps:30, durationMs, bandRatio, shots[], lyrics[]
├── shaders/*.frag           // Optional OpenGL ES 3.0 fragment shaders (must begin with "#version 300 es")
├── images/*.png             // Clean artwork layers referenced by shots[].image (no watermarks)
└── audio/*.mp3 | *.wav      // Trimmed audio track

Supported transitions: "crossDissolve", "pullbackWhipBlur", "whipUp", "flameBlast", "redDuotoneCut".
Supported easing: "inOut", "outExpo", "backOut", "linear".
Do NOT use Remotion, GSAP, React, Chromium, FFmpeg, or Kotlin/Java code. Emit ONLY declarative timeline JSON, GLSL shaders, and media assets.
Sync every lyric cue accurately to vocal onsets. Keep text away from character faces.

[USER CREATIVE BRIEF]
""".trimIndent()

    fun merge(userPrompt: String): String = "$HEADER\n${userPrompt.trim()}"
}
