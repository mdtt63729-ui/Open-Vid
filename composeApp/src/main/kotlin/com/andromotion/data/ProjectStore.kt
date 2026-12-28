package com.andromotion.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.andromotion.core.TimelineCodec
import com.andromotion.core.TimelineDoc
import java.io.File

data class ProjectSummary(
    val dir: File,
    val title: String,
    val durationSec: Int,
    val fileCount: Int,
    val updatedMs: Long
)

object ProjectStore {
    val FOLDERS = listOf("timeline", "shaders", "images", "audio")

    fun projectsRoot(context: Context): File = File(context.filesDir, "projects").apply { mkdirs() }

    fun listProjects(context: Context): List<ProjectSummary> =
        projectsRoot(context).listFiles()
            ?.filter { it.isDirectory && File(it, "timeline/timeline.json").exists() }
            ?.sortedByDescending { it.lastModified() }
            ?.map { dir ->
                val doc = readTimeline(dir)
                val count = FOLDERS.sumOf { File(dir, it).listFiles()?.size ?: 0 }
                ProjectSummary(
                    dir = dir,
                    title = File(dir, "title.txt").takeIf { it.exists() }?.readText()?.trim()?.ifBlank { "Project" } ?: "Project ${dir.name.takeLast(4)}",
                    durationSec = (doc.durationMs / 1000L).toInt(),
                    fileCount = count,
                    updatedMs = dir.lastModified()
                )
            }.orEmpty()

    fun readTimeline(dir: File): TimelineDoc {
        val f = File(dir, "timeline/timeline.json")
        if (!f.exists()) return TimelineDoc()
        return TimelineCodec.parse(f.readText()).getOrElse { TimelineDoc() }
    }

    fun writeTimelineAtomic(dir: File, doc: TimelineDoc) {
        val target = File(dir, "timeline/timeline.json")
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "timeline.json.tmp")
        tmp.writeText(TimelineCodec.toJson(doc))
        tmp.renameTo(target)
        dir.setLastModified(System.currentTimeMillis())
    }

    fun listFolderFiles(dir: File, folder: String): List<File> =
        File(dir, folder).listFiles()?.filter { it.isFile }?.sortedBy { it.name }.orEmpty()

    fun duplicateProject(context: Context, src: File): File {
        val dst = File(projectsRoot(context), "${System.currentTimeMillis()}")
        src.copyRecursively(dst, overwrite = true)
        File(dst, "title.txt").writeText("Copy of ${File(src, "title.txt").takeIf { it.exists() }?.readText() ?: "Project"}")
        return dst
    }

    fun firstAudio(dir: File): File? = File(dir, "audio").listFiles()?.firstOrNull { it.isFile }
    fun firstShader(dir: File): String? = File(dir, "shaders").listFiles()?.firstOrNull { it.extension == "frag" }?.readText()

    fun saveTextToDownloads(context: Context, fileName: String, content: String): Result<String> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                ?: error("Cannot create Download entry")
            context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            "Saved to Downloads/$fileName"
        } else {
            val out = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
            out.writeText(content)
            "Saved: ${out.name}"
        }
    }

    fun saveVideoToGallery(context: Context, videoFile: File): Result<Uri> = runCatching {
        val cv = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, videoFile.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/AndroMotion")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv)
            ?: error("Cannot insert into Gallery")
        context.contentResolver.openOutputStream(uri)?.use { out ->
            videoFile.inputStream().use { it.copyTo(out) }
        }
        uri
    }

    fun cacheSizeBytes(context: Context): Long =
        context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
