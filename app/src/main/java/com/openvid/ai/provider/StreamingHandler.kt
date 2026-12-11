package com.openvid.ai.provider

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.HttpURLConnection
import java.net.URL

/**
 * Server-sent-events plumbing shared by providers. Reads line by line, so a JSON event split across
 * network packets is only parsed once complete. Cancelling the collector disconnects the socket.
 */
class StreamingHandler {
    fun events(
        url: String, headers: Map<String, String>, body: String, secret: String?,
        onData: suspend ProducerScope<ProviderEvent>.(String) -> Unit,
    ): Flow<ProviderEvent> = callbackFlow {
        val producer = this
        val conn = URL(url).openConnection() as HttpURLConnection
        val worker = launch(Dispatchers.IO) {
            try {
                post(conn, headers, body, secret) { data -> producer.onData(data) }
                close()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                trySend(ProviderEvent.Failure(ErrorMapper.map(t, secret))); close()
            }
        }
        awaitClose { conn.disconnect(); worker.cancel() }
    }

    private suspend fun post(conn: HttpURLConnection, headers: Map<String, String>, body: String, secret: String?, onData: suspend (String) -> Unit) {
        conn.requestMethod = "POST"; conn.connectTimeout = 15_000; conn.readTimeout = 60_000; conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("Accept", "text/event-stream")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) {
            val err = conn.errorStream?.bufferedReader()?.use { it.readText().take(2000) }.orEmpty()
            throw HttpStatusException(code, ErrorMapper.redact(err, secret))
        }
        conn.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
            val data = StringBuilder()
            while (true) {
                currentCoroutineContext().ensureActive()
                val line = r.readLine() ?: break
                when {
                    line.isEmpty() -> if (data.isNotEmpty()) { onData(data.toString()); data.setLength(0) }
                    line.startsWith("data:") -> { if (data.isNotEmpty()) data.append('\n'); data.append(line.substring(5).trimStart()) }
                }
            }
            if (data.isNotEmpty()) onData(data.toString())
        }
    }
}
