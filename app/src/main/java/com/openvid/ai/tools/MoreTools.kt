package com.openvid.ai.tools

import android.content.Context
import com.openvid.ai.core.ActivityType
import com.openvid.ai.engine.AttachmentReader
import com.openvid.ai.provider.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

private fun ToolContext.find(name: String) = attachments.firstOrNull { it.name == name }
private fun AttachmentReader.safeRead(uri: android.net.Uri, max: Int): String = try { readChars(uri, 0, max) }
    catch (e: SecurityException) { throw ToolException("Permission to read this file was not granted") }
    catch (e: IOException) { throw ToolException("The file could not be read") }
private val words = Regex("[\\p{L}\\p{N}']+")
private val stop = setOf("the", "and", "that", "with", "this", "from", "have", "for", "are", "was", "were", "not", "you", "your", "but", "can", "will", "has", "had", "its", "their", "they", "them", "then", "than", "into", "about")

/** Local file processing: metadata of the files the user attached. */
class FileInfoTool(ctx: Context) : Tool {
    private val reader = AttachmentReader(ctx)
    override val spec = ToolSpec("list_attachments", "List the files the user attached with their type and size.", """{"type":"object","properties":{}}""")
    override val activityType = ActivityType.READING
    override val title = "Inspecting files"
    override fun isAvailable(ctx: ToolContext) = ctx.attachments.isNotEmpty()
    override fun describe(args: JSONObject) = "Reading attachment details"
    override suspend fun execute(args: JSONObject, ctx: ToolContext): ToolResult = withContext(Dispatchers.IO) {
        val lines = ctx.attachments.map { a -> val (_, mime, size) = reader.info(a.uri); "${a.name} | $mime | ${if (size >= 0) "$size bytes" else "size unknown"}" }
        ToolResult("Listed ${lines.size} file(s)", lines.joinToString("\n"))
    }
}

/** Document analysis: real statistics computed on-device from an attached text file. */
class DocumentAnalysisTool(ctx: Context) : Tool {
    private val reader = AttachmentReader(ctx)
    override val spec = ToolSpec("analyze_document", "Compute statistics for an attached text file: size, words, lines, markdown headings and most frequent terms.",
        """{"type":"object","properties":{"name":{"type":"string","description":"Exact attachment file name"}},"required":["name"]}""")
    override val activityType = ActivityType.READING
    override val title = "Analyzing document"
    override val timeoutMs = 20_000L
    override fun isAvailable(ctx: ToolContext) = ctx.attachments.isNotEmpty()
    override fun describe(args: JSONObject) = args.optString("name").take(120)
    override suspend fun execute(args: JSONObject, ctx: ToolContext): ToolResult = withContext(Dispatchers.IO) {
        val name = args.optString("name")
        val att = ctx.find(name) ?: throw ToolException("No attachment named \"$name\"")
        val text = reader.safeRead(att.uri, 400_000)
        val w = words.findAll(text).map { it.value.lowercase() }.toList()
        val top = w.filter { it.length > 3 && it !in stop }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8)
        val headings = text.lines().filter { it.startsWith("#") }.take(10)
        val out = buildString {
            append("characters: ${text.length}${if (text.length >= 400_000) " (first 400000 analysed)" else ""}\nwords: ${w.size}\nlines: ${text.lines().size}\n")
            append("paragraphs: ${text.split(Regex("\\n\\s*\\n")).count { it.isNotBlank() }}\n")
            if (headings.isNotEmpty()) append("headings: ${headings.joinToString(" | ")}\n")
            append("top terms: ${top.joinToString(", ") { "${it.key} (${it.value})" }}")
        }
        ToolResult("Analysed $name: ${w.size} words", out)
    }
}

/** Information comparison: real set/line comparison of two attachments or two literal texts. */
class CompareTool(ctx: Context) : Tool {
    private val reader = AttachmentReader(ctx)
    override val spec = ToolSpec("compare_texts", "Compare two texts. Each of a and b is either an attachment file name or literal text. Returns similarity and the lines unique to each.",
        """{"type":"object","properties":{"a":{"type":"string"},"b":{"type":"string"}},"required":["a","b"]}""")
    override val activityType = ActivityType.COMPARING
    override val title = "Comparing information"
    override fun isAvailable(ctx: ToolContext) = true
    override fun describe(args: JSONObject) = "Comparing two sources"
    override suspend fun execute(args: JSONObject, ctx: ToolContext): ToolResult = withContext(Dispatchers.IO) {
        fun load(k: String): String { val v = args.optString(k); if (v.isBlank()) throw ToolException("Missing \"$k\""); return ctx.find(v)?.let { reader.safeRead(it.uri, 200_000) } ?: v }
        val a = load("a"); val b = load("b")
        val wa = words.findAll(a).map { it.value.lowercase() }.toSet(); val wb = words.findAll(b).map { it.value.lowercase() }.toSet()
        val union = (wa + wb).size
        val sim = if (union == 0) 0.0 else (wa intersect wb).size.toDouble() / union
        val la = a.lines().map { it.trim() }.filter { it.isNotEmpty() }; val lb = b.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val onlyA = la.filter { it !in lb.toSet() }.take(10); val onlyB = lb.filter { it !in la.toSet() }.take(10)
        val out = "word similarity (Jaccard): ${"%.2f".format(sim)}\nidentical lines: ${la.count { it in lb.toSet() }}\nonly in A: ${onlyA.joinToString(" | ")}\nonly in B: ${onlyB.joinToString(" | ")}"
        ToolResult("Similarity ${"%.0f".format(sim * 100)}%", out)
    }
}
