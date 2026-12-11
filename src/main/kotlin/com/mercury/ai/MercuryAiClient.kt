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

data class ChatTurn(val role: String, val content: String)

/** Callbacks are invoked on a background thread. */
interface StreamListener {
    fun onDelta(text: String)
    fun onDone()
    fun onError(message: String)
}

/** Lets the caller stop a running request. */
class StreamHandle {
    @Volatile
    var cancelled: Boolean = false
        private set

    @Volatile
    private var stream: InputStream? = null

    internal fun attach(stream: InputStream) {
        this.stream = stream
        if (cancelled) closeQuietly()
    }

    fun cancel() {
        cancelled = true
        closeQuietly()
    }

    private fun closeQuietly() {
        try {
            stream?.close()
        } catch (_: Exception) {
        }
    }
}

private class ProviderException(message: String) : Exception(message)

object MercuryAiClient {
    private val http: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()
    }

    fun stream(
        config: ProviderConfig,
        system: String,
        turns: List<ChatTurn>,
        listener: StreamListener,
        handle: StreamHandle = StreamHandle(),
        maxTokens: Int = 4096
    ): StreamHandle {
        inBackground {
            try {
                run(config, system, turns, maxTokens, handle, listener)
            } catch (e: Exception) {
                if (!handle.cancelled) listener.onError(e.message ?: e.javaClass.simpleName)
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
        val request = buildRequest(config, system, turns, maxTokens)
        val response = http.send(request, HttpResponse.BodyHandlers.ofInputStream())
        handle.attach(response.body())
        if (handle.cancelled) return

        if (response.statusCode() !in 200..299) {
            val body = response.body().bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            listener.onError(describeError(response.statusCode(), body))
            return
        }

        BufferedReader(InputStreamReader(response.body(), StandardCharsets.UTF_8)).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                if (handle.cancelled) return
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isEmpty()) continue
                if (data == "[DONE]") break
                val text = try {
                    parseDelta(config.provider, data)
                } catch (e: ProviderException) {
                    listener.onError(e.message ?: "Provider error")
                    return
                } catch (_: Exception) {
                    null // not a delta we understand; skip the line
                }
                if (!text.isNullOrEmpty()) listener.onDelta(text)
            }
        }
        if (!handle.cancelled) listener.onDone()
    }

    private fun buildRequest(
        config: ProviderConfig,
        system: String,
        turns: List<ChatTurn>,
        maxTokens: Int
    ): HttpRequest {
        val base = config.baseUrl.trim().trimEnd('/')
        val messages = JsonArray()
        val body = JsonObject()
        val builder: HttpRequest.Builder

        when (config.provider) {
            MercuryProvider.OPENAI -> {
                if (system.isNotBlank()) messages.add(message("system", system))
                turns.forEach { messages.add(message(it.role, it.content)) }
                body.addProperty("model", config.model.trim())
                body.addProperty("stream", true)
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

    private fun parseDelta(provider: MercuryProvider, data: String): String? {
        val json = JsonParser.parseString(data)
        if (!json.isJsonObject) return null
        val obj = json.asJsonObject
        return when (provider) {
            MercuryProvider.OPENAI -> {
                if (obj.has("error")) throw ProviderException(errorText(obj))
                val choices = obj.getAsJsonArray("choices")
                if (choices == null || choices.size() == 0) return null
                val delta = choices.get(0).asJsonObject.getAsJsonObject("delta") ?: return null
                val content = delta.get("content")
                if (content != null && content.isJsonPrimitive) content.asString else null
            }
            MercuryProvider.ANTHROPIC -> when (obj.get("type")?.asString) {
                "content_block_delta" -> {
                    val delta = obj.getAsJsonObject("delta")
                    if (delta?.get("type")?.asString == "text_delta") delta.get("text")?.asString else null
                }
                "error" -> throw ProviderException(errorText(obj))
                else -> null
            }
        }
    }

    private fun errorText(obj: JsonObject): String {
        val error = obj.get("error") ?: return "Provider error"
        if (error.isJsonObject) {
            val message = error.asJsonObject.get("message")
            if (message != null && message.isJsonPrimitive) return message.asString
        }
        if (error.isJsonPrimitive) return error.asString
        return "Provider error"
    }

    private fun describeError(status: Int, body: String): String {
        val detail = try {
            val json = JsonParser.parseString(body)
            if (json.isJsonObject) errorText(json.asJsonObject) else body.take(200)
        } catch (_: Exception) {
            body.take(200)
        }
        return "HTTP $status: $detail"
    }
}
