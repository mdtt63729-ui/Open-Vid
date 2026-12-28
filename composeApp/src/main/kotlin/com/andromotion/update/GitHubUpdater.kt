package com.andromotion.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val latestTag: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256Url: String?,
    val notes: String
)

object GitHubUpdater {
    // Replace with your real GitHub repository slug before publishing releases
    const val DEFAULT_OWNER = "YOUR_GITHUB_USERNAME"
    const val DEFAULT_REPO = "AndroMotion"

    suspend fun checkLatest(
        owner: String = DEFAULT_OWNER,
        repo: String = DEFAULT_REPO,
        currentVersion: String
    ): UpdateInfo? = withContext(Dispatchers.IO) {
        if (owner == "YOUR_GITHUB_USERNAME") return@withContext null
        val conn = (URL("https://api.github.com/repos/$owner/$repo/releases/latest").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            connectTimeout = 8000
            readTimeout = 8000
        }
        try {
            if (conn.responseCode != 200) return@withContext null
            val root = JSONObject(conn.inputStream.bufferedReader().readText())
            val tag = root.optString("tag_name", "")
            if (tag.isBlank() || tag.removePrefix("v") == currentVersion.removePrefix("v")) return@withContext null
            val assets = root.optJSONArray("assets") ?: return@withContext null
            var apkUrl = ""
            var apkSize = 0L
            var shaUrl: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name", "")
                if (name.endsWith(".apk") && apkUrl.isEmpty()) {
                    apkUrl = a.optString("browser_download_url", "")
                    apkSize = a.optLong("size", 0L)
                } else if (name.endsWith(".sha256")) {
                    shaUrl = a.optString("browser_download_url", "")
                }
            }
            if (apkUrl.isEmpty()) null else UpdateInfo(tag, apkUrl, apkSize, shaUrl, root.optString("body", ""))
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadAndVerify(
        context: Context,
        info: UpdateInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apk = File(dir, "AndroMotion-${info.latestTag}.apk")
            val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 20000
            }
            val total = conn.contentLengthLong.coerceAtLeast(1L)
            var got = 0L
            conn.inputStream.use { inp ->
                apk.outputStream().use { out ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        got += n
                        onProgress((got.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            conn.disconnect()

            if (!info.sha256Url.isNullOrBlank()) {
                val expected = URL(info.sha256Url).readText().trim().split(Regex("\\s+")).first().lowercase()
                val actual = sha256(apk)
                if (expected.length == 64 && actual != expected) {
                    apk.delete()
                    error("SHA-256 verification failed")
                }
            }
            apk
        }
    }

    fun installApk(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { inp ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = inp.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
