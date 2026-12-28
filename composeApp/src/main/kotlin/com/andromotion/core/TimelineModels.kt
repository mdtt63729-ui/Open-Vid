package com.andromotion.core

import org.json.JSONArray
import org.json.JSONObject

data class ShotSpec(
    val id: String,
    val image: String,
    val startMs: Long,
    val endMs: Long,
    val zoomFrom: Float = 1.0f,
    val zoomTo: Float = 1.12f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val ease: String = "inOut",
    val transition: String = "crossDissolve",
    val transitionMs: Long = 500L,
    val godRays: Float = 0.10f,
    val rgbSplit: Float = 0.0f
)

data class LyricCue(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val x: Float = 0.5f,
    val y: Float = 0.72f,
    val sizeFrac: Float = 0.058f
)

data class TimelineDoc(
    val width: Int = 1080,
    val height: Int = 1920,
    val fps: Int = 30,
    val durationMs: Long = 15000L,
    val bandRatio: Float = 0.317f,
    val shots: List<ShotSpec> = emptyList(),
    val lyrics: List<LyricCue> = emptyList()
)

object TimelineCodec {
    fun parse(jsonText: String): Result<TimelineDoc> = runCatching {
        val o = JSONObject(jsonText)
        val shotsArr = o.optJSONArray("shots") ?: JSONArray()
        val shots = mutableListOf<ShotSpec>()
        for (i in 0 until shotsArr.length()) {
            val s = shotsArr.getJSONObject(i)
            val cam = s.optJSONObject("camera")
            val zoomArr = cam?.optJSONArray("zoom")
            shots += ShotSpec(
                id = s.optString("id", "shot_$i"),
                image = s.optString("image", ""),
                startMs = s.optLong("startMs", (s.optDouble("t0", 0.0) * 1000).toLong()),
                endMs = s.optLong("endMs", (s.optDouble("t1", 3.0) * 1000).toLong()),
                zoomFrom = zoomArr?.optDouble(0, 1.0)?.toFloat() ?: 1.0f,
                zoomTo = zoomArr?.optDouble(1, 1.12)?.toFloat() ?: 1.12f,
                panX = cam?.optDouble("panX", 0.0)?.toFloat() ?: 0f,
                panY = cam?.optDouble("panY", 0.0)?.toFloat() ?: 0f,
                ease = cam?.optString("ease", "inOut") ?: "inOut",
                transition = s.optString("transition", "crossDissolve"),
                transitionMs = s.optLong("transitionMs", 500L),
                godRays = s.optDouble("godRays", 0.10).toFloat(),
                rgbSplit = s.optDouble("rgbSplit", 0.0).toFloat()
            )
        }
        val lyrArr = o.optJSONArray("lyrics") ?: o.optJSONArray("words") ?: JSONArray()
        val lyrics = mutableListOf<LyricCue>()
        for (i in 0 until lyrArr.length()) {
            val l = lyrArr.getJSONObject(i)
            val st = l.optLong("startMs", (l.optDouble("t", 0.0) * 1000).toLong())
            lyrics += LyricCue(
                text = l.optString("text", ""),
                startMs = st,
                endMs = l.optLong("endMs", st + 1200L),
                x = l.optDouble("x", 0.5).toFloat(),
                y = l.optDouble("y", 0.72).toFloat(),
                sizeFrac = l.optDouble("size", 0.058).toFloat()
            )
        }
        val dur = o.optLong("durationMs", shots.maxOfOrNull { it.endMs } ?: 15000L)
        TimelineDoc(
            width = o.optInt("width", 1080),
            height = o.optInt("height", 1920),
            fps = o.optInt("fps", 30).coerceIn(15, 60),
            durationMs = dur.coerceAtLeast(1000L),
            bandRatio = o.optDouble("bandRatio", 0.317).toFloat().coerceIn(0.25f, 1.0f),
            shots = shots,
            lyrics = lyrics
        )
    }

    fun toJson(doc: TimelineDoc): String {
        val root = JSONObject()
        root.put("width", doc.width)
        root.put("height", doc.height)
        root.put("fps", doc.fps)
        root.put("durationMs", doc.durationMs)
        root.put("bandRatio", doc.bandRatio.toDouble())
        val sa = JSONArray()
        doc.shots.forEach { s ->
            sa.put(JSONObject().apply {
                put("id", s.id)
                put("image", s.image)
                put("startMs", s.startMs)
                put("endMs", s.endMs)
                put("transition", s.transition)
                put("transitionMs", s.transitionMs)
                put("godRays", s.godRays.toDouble())
                put("rgbSplit", s.rgbSplit.toDouble())
                put("camera", JSONObject().apply {
                    put("zoom", JSONArray().put(s.zoomFrom.toDouble()).put(s.zoomTo.toDouble()))
                    put("panX", s.panX.toDouble())
                    put("panY", s.panY.toDouble())
                    put("ease", s.ease)
                })
            })
        }
        root.put("shots", sa)
        val la = JSONArray()
        doc.lyrics.forEach { l ->
            la.put(JSONObject().apply {
                put("text", l.text)
                put("startMs", l.startMs)
                put("endMs", l.endMs)
                put("x", l.x.toDouble())
                put("y", l.y.toDouble())
                put("size", l.sizeFrac.toDouble())
            })
        }
        root.put("lyrics", la)
        return root.toString(2)
    }
}
