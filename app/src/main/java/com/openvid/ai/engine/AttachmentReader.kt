package com.openvid.ai.engine

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.openvid.ai.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Really reads user-picked files (content URIs the user granted). Reports what it could and could not read. */
class AttachmentReader(private val ctx: Context) {
    data class Result(val parts: List<Part>, val read: Int, val failures: List<String>)

    suspend fun read(items: List<AttachmentRef>, inlineMedia: Boolean, toolForLargeText: Boolean, inlineMimeTypes: Set<String> = emptySet()): Result = withContext(Dispatchers.IO) {
        val parts = mutableListOf<Part>(); val fails = mutableListOf<String>(); var ok = 0
        for (a in items) {
            ensureActive()
            try {
                val mime = a.mimeType ?: ctx.contentResolver.getType(a.uri) ?: "application/octet-stream"
                when {
                    isText(mime, a.name) -> {
                        val t = readChars(a.uri, 0, INLINE_TEXT_LIMIT + 1)
                        parts += when {
                            t.length <= INLINE_TEXT_LIMIT -> Part.Text("[Attachment: ${a.name}]\n$t")
                            toolForLargeText -> Part.Text("[Attachment: ${a.name} is a large text file (over $INLINE_TEXT_LIMIT characters). Use the read_file tool with this exact name to read it in parts.]")
                            else -> Part.Text("[Attachment: ${a.name} (truncated to first $INLINE_TEXT_LIMIT characters)]\n${t.take(INLINE_TEXT_LIMIT)}")
                        }
                        ok++
                    }
                    inlineMedia && inlineMimeTypes.any { allowed -> allowed.endsWith("/*") && mime.startsWith(allowed.removeSuffix("*")) || allowed.equals(mime, ignoreCase = true) } -> {
                        val bytes = readBytes(a.uri, MAX_INLINE_BYTES)
                        if (bytes == null) fails += "${a.name}: larger than ${MAX_INLINE_BYTES / 1_000_000} MB"
                        else { parts += Part.Text("[Attachment: ${a.name}]"); parts += Part.Inline(mime, Base64.encodeToString(bytes, Base64.NO_WRAP)); ok++ }
                    }
                    else -> fails += "${a.name}: this file type isn't supported by the selected provider"
                }
            } catch (e: SecurityException) { fails += "${a.name}: permission denied"
            } catch (e: IOException) { fails += "${a.name}: couldn't be read" }
        }
        Result(parts, ok, fails)
    }

    /** Display name, MIME type and size (bytes, -1 if unknown) of a user-picked file. */
    fun info(uri: Uri): Triple<String, String, Long> {
        var name = uri.lastPathSegment ?: "File"; var size = -1L
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) { it.getString(0)?.let { n -> name = n }; if (!it.isNull(1)) size = it.getLong(1) }
            }
        }
        return Triple(name, ctx.contentResolver.getType(uri) ?: "unknown", size)
    }

    /** Reads [length] chars starting at char [offset]. Used by the file reader tool. */
    fun readChars(uri: Uri, offset: Int, length: Int): String =
        ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { r ->
            if (offset > 0) r.skip(offset.toLong())
            val buf = CharArray(length); var n = 0
            while (n < length) { val k = r.read(buf, n, length - n); if (k < 0) break; n += k }
            String(buf, 0, n)
        } ?: throw IOException("cannot open")

    private fun readBytes(uri: Uri, max: Int): ByteArray? =
        ctx.contentResolver.openInputStream(uri)?.use { s ->
            val out = ByteArrayOutputStream(); val buf = ByteArray(64 * 1024)
            while (true) { val k = s.read(buf); if (k < 0) break; out.write(buf, 0, k); if (out.size() > max) return null }
            out.toByteArray()
        } ?: throw IOException("cannot open")

    private fun isText(mime: String, name: String) = mime.startsWith("text/") ||
        mime in setOf("application/json", "application/xml", "application/x-yaml", "application/javascript") ||
        name.substringAfterLast('.', "").lowercase() in setOf("txt", "md", "csv", "json", "xml", "yaml", "yml", "kt", "java", "py", "js", "ts", "html", "css", "log", "srt", "vtt")

    companion object { const val INLINE_TEXT_LIMIT = 30_000; const val MAX_INLINE_BYTES = 10_000_000 }
}
