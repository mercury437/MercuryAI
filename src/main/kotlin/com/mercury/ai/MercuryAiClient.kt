package com.mercury.ai

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class ChatTurn(val role: String, val content: String)

/** Callbacks are invoked on a background thread. */
interface StreamListener {
    fun onDelta(text: String)
    fun onDone()
    fun onError(message: String)
    fun onFailure(failure: ApiFailure) = onError(failure.detail)
}

/** Lets the caller stop a running request. */
class StreamHandle {
    private val stopped = AtomicBoolean()

    val cancelled: Boolean get() = stopped.get()

    @Volatile
    private var request: CompletableFuture<*>? = null

    @Volatile
    private var stream: InputStream? = null

    internal fun attachRequest(request: CompletableFuture<*>) {
        this.request = request
        if (cancelled) request.cancel(true)
    }

    internal fun attachStream(stream: InputStream) {
        this.stream = stream
        if (cancelled) closeStream()
    }

    fun cancel() {
        stopped.set(true)
        request?.cancel(true)
        closeStream()
    }

    private fun closeStream() {
        runCatching { stream?.close() }
    }
}

private class ProviderException(message: String, val status: Int? = null) : Exception(message)

object MercuryAiClient {
    private val http: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()
    }

    private val deadlineExecutor = ScheduledThreadPoolExecutor(1) { task ->
        Thread(task, "Mercury AI request timeout").apply { isDaemon = true }
    }.apply { removeOnCancelPolicy = true }

    fun stream(
        config: ProviderConfig,
        system: String,
        turns: List<ChatTurn>,
        listener: StreamListener,
        handle: StreamHandle = StreamHandle(),
        maxTokens: Int = config.maxTokens
    ): StreamHandle {
        inBackground {
            if (handle.cancelled) return@inBackground
            val finished = AtomicBoolean()
            val timeout = deadlineExecutor.schedule({
                if (finished.compareAndSet(false, true) && !handle.cancelled) {
                    handle.cancel()
                    listener.onFailure(ApiFailure(FailureKind.TIMEOUT, ""))
                }
            }, 120, TimeUnit.SECONDS)

            try {
                run(config, system, turns, maxTokens, handle, listener)
                if (finished.compareAndSet(false, true) && !handle.cancelled) listener.onDone()
            } catch (e: Exception) {
                if (finished.compareAndSet(false, true) && !handle.cancelled) {
                    val cause = e.cause ?: e
                    val status = (cause as? ProviderException)?.status
                    val detail = cause.message ?: cause.javaClass.simpleName
                    listener.onFailure(ApiFailure(classifyApiFailure(status, detail, cause), redact(detail, config.apiKey), status))
                }
            } finally {
                timeout.cancel(false)
            }
        }
        return handle
    }

    private fun run(
        config: ProviderConfig,
        system: String,
        turns: List<ChatTurn>,
        maxTokens: Int,
        handle: StreamHandle,
        listener: StreamListener
    ) {
        if (handle.cancelled) return
        val request = buildRequest(config, system, turns, maxTokens)
        val pending = http.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream())
        handle.attachRequest(pending)
        val response = pending.get()
        response.body().use { body ->
            handle.attachStream(body)
            if (handle.cancelled) return
            if (response.statusCode() !in 200..299) {
                val detail = String(body.readNBytes(4096), StandardCharsets.UTF_8)
                throw ProviderException(describeError(detail), response.statusCode())
            }
            readProviderStream(config.provider, body, { handle.cancelled }, listener::onDelta)
        }
    }

    internal fun readProviderStream(
        provider: MercuryProvider,
        stream: InputStream,
        isCancelled: () -> Boolean,
        onDelta: (String) -> Unit
    ) {
        val reader = BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8))
        val event = mutableListOf<String>()
        var completed = false
        var receivedText = false
        while (!isCancelled()) {
            val line = reader.readLine()
            if (line.isNullOrEmpty() && event.isNotEmpty()) {
                val data = event.joinToString("\n")
                event.clear()
                val frame = parseFrame(provider, data)
                if (!frame.text.isNullOrEmpty()) {
                    receivedText = true
                    onDelta(frame.text)
                }
                completed = completed || frame.complete
                if (frame.limitReached) throw ProviderException("Provider response exceeded its output limit.")
                if (frame.terminal) break
            }
            if (line == null) break
            if (line.startsWith("data:")) event.add(line.removePrefix("data:").removePrefix(" "))
        }
        if (isCancelled()) return
        if (!completed) throw ProviderException("Provider stream ended before completion.")
        if (!receivedText) throw ProviderException("Provider returned no text.")
    }

    private fun buildRequest(
        config: ProviderConfig,
        system: String,
        turns: List<ChatTurn>,
        maxTokens: Int
    ): HttpRequest {
        val base = checkNotNull(normalizedBaseUrl(config.baseUrl))
        val messages = JsonArray()
        val body = JsonObject()
        config.temperature?.let { body.addProperty("temperature", it) }
        val builder: HttpRequest.Builder

        when (config.provider) {
            MercuryProvider.OPENAI -> {
                if (system.isNotBlank()) messages.add(message("system", system))
                turns.forEach { messages.add(message(it.role, it.content)) }
                body.addProperty("model", config.model.trim())
                body.addProperty("stream", true)
                val tokenField = if (URI(base).host == "api.openai.com") "max_completion_tokens" else "max_tokens"
                body.addProperty(tokenField, maxTokens)
                body.add("messages", messages)
                builder = HttpRequest.newBuilder(URI.create("$base/chat/completions"))
                if (config.apiKey.isNotBlank()) builder.header("Authorization", "Bearer ${config.apiKey.trim()}")
            }
            MercuryProvider.ANTHROPIC -> {
                turns.forEach { messages.add(message(it.role, it.content)) }
                body.addProperty("model", config.model.trim())
                body.addProperty("max_tokens", maxTokens)
                body.addProperty("stream", true)
                if (system.isNotBlank()) body.addProperty("system", system)
                body.add("messages", messages)
                builder = HttpRequest.newBuilder(URI.create("$base/v1/messages"))
                builder.header("x-api-key", config.apiKey.trim())
                builder.header("anthropic-version", "2023-06-01")
            }
        }

        return builder
            .timeout(Duration.ofMinutes(5))
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
            .build()
    }

    private fun message(role: String, content: String): JsonObject {
        val obj = JsonObject()
        obj.addProperty("role", role)
        obj.addProperty("content", content)
        return obj
    }

    private data class Frame(
        val text: String? = null,
        val complete: Boolean = false,
        val terminal: Boolean = false,
        val limitReached: Boolean = false
    )

    private fun parseFrame(provider: MercuryProvider, data: String): Frame {
        if (provider == MercuryProvider.OPENAI && data.trim() == "[DONE]") {
            return Frame(complete = true, terminal = true)
        }
        val obj = runCatching { JsonParser.parseString(data).asJsonObject }.getOrNull()
            ?: throw ProviderException("Provider returned an invalid streaming event.")
        if (obj.has("error")) throw ProviderException(describeError(data))
        return when (provider) {
            MercuryProvider.OPENAI -> {
                val choices = obj.getAsJsonArray("choices")
                if (choices == null || choices.size() == 0) return Frame()
                val choice = choices.get(0).asJsonObject
                val delta = choice.getAsJsonObject("delta")
                val content = delta?.get("content")?.takeIf { it.isJsonPrimitive }?.asString
                val reason = choice.get("finish_reason")?.takeUnless { it.isJsonNull }?.asString
                Frame(text = content, complete = reason != null, limitReached = reason == "length")
            }
            MercuryProvider.ANTHROPIC -> when (obj.get("type")?.asString) {
                "content_block_delta" -> {
                    val delta = obj.getAsJsonObject("delta")
                    Frame(text = delta?.takeIf { it.get("type")?.asString == "text_delta" }?.get("text")?.asString)
                }
                "message_delta" -> {
                    if (obj.getAsJsonObject("delta")?.get("stop_reason")?.asString == "max_tokens") {
                        throw ProviderException("Provider response exceeded its output limit.")
                    }
                    Frame()
                }
                "message_stop" -> Frame(complete = true, terminal = true)
                "error" -> throw ProviderException(errorText(obj))
                else -> Frame()
            }
        }
    }

    private fun redact(detail: String, key: String): String =
        (if (key.isBlank()) detail else detail.replace(key.trim(), "[redacted]")).take(400)

    private fun errorText(obj: JsonObject): String {
        val error = obj.get("error") ?: return "Provider error"
        if (error.isJsonObject) {
            val message = error.asJsonObject.get("message")
            if (message != null && message.isJsonPrimitive) return message.asString
        }
        if (error.isJsonPrimitive) return error.asString
        return "Provider error"
    }

    private fun describeError(body: String): String {
        val json = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return body.take(200)
        val error = json.get("error")?.takeIf { it.isJsonObject }?.asJsonObject
        val code = listOf("code", "type").firstNotNullOfOrNull { field ->
            error?.get(field)?.takeIf { it.isJsonPrimitive }?.asString
        }
        return listOfNotNull(code, errorText(json)).joinToString(" · ")
    }
}
