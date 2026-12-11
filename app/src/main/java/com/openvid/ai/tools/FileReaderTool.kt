package com.openvid.ai.tools

import android.content.Context
import com.openvid.ai.core.ActivityType
import com.openvid.ai.engine.AttachmentReader
import com.openvid.ai.provider.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Reads text from files the USER attached in this request, in chunks. It cannot open any other path. */
class FileReaderTool(ctx: Context) : Tool {
    private val reader = AttachmentReader(ctx)
    override val spec = ToolSpec("read_file", "Read a chunk of text from a file the user attached. Use the exact attachment name.",
        """{"type":"object","properties":{"name":{"type":"string","description":"Exact attachment file name"},"offset":{"type":"integer","description":"Character offset to start from (default 0)"},"length":{"type":"integer","description":"Characters to read (default 20000, max 50000)"}},"required":["name"]}""")
    override val activityType = ActivityType.READING
    override val title = "Reading file"
    override fun isAvailable(ctx: ToolContext) = ctx.attachments.isNotEmpty()
    override fun describe(args: JSONObject) = args.optString("name").take(120)

    override suspend fun execute(args: JSONObject, ctx: ToolContext): ToolResult = withContext(Dispatchers.IO) {
        val name = args.optString("name")
        val att = ctx.attachments.firstOrNull { it.name == name } ?: throw ToolException("No attachment named \"$name\"")
        val offset = args.optInt("offset", 0).coerceAtLeast(0)
        val length = args.optInt("length", 20_000).coerceIn(1, 50_000)
        val text = try { reader.readChars(att.uri, offset, length) }
        catch (e: SecurityException) { throw ToolException("Permission to read this file was not granted") }
        catch (e: java.io.IOException) { throw ToolException("The file could not be read") }
        val end = text.length < length
        ToolResult("Read ${text.length} characters from $name", text + if (end) "\n[end of file]" else "\n[more content may follow; call again with offset=${offset + text.length}]")
    }
}
