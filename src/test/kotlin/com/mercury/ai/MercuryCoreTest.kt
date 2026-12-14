package com.mercury.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CompletableFuture

class MercuryCoreTest {
    @Test
    fun openAiHandlesMultilineEventsAndVerifiesCompletion() {
        val sent = mutableListOf<String>()
        val body = """
            : heartbeat

            data: {"choices":
            data: [{"delta":{"content":"hi"}}]}

            data: {"choices":[{"delta":{"content":" there"},"finish_reason":"stop"}]}

            data: [DONE]
        """.trimIndent()
        MercuryAiClient.readProviderStream(MercuryProvider.OPENAI, body.byteInputStream(), { false }, sent::add)
        assertEquals(listOf("hi", " there"), sent)
    }

    @Test
    fun anthropicRequiresAMessageStopEvent() {
        val body = """
            event: content_block_delta
            data: {"type":"content_block_delta","delta":{"type":"text_delta","text":"hi"}}

            event: message_stop
            data: {"type":"message_stop"}
        """.trimIndent()
        val sent = mutableListOf<String>()
        MercuryAiClient.readProviderStream(MercuryProvider.ANTHROPIC, body.byteInputStream(), { false }, sent::add)
        assertEquals(listOf("hi"), sent)
        val partial = body.substringBefore("event: message_stop").byteInputStream()
        val error = assertThrows(Exception::class.java) {
            MercuryAiClient.readProviderStream(MercuryProvider.ANTHROPIC, partial, { false }) {}
        }
        assertTrue(error.message.orEmpty().contains("before completion"))
    }

    @Test
    fun completionWithoutTextFailsTheConnectionCheck() {
        val error = assertThrows(Exception::class.java) {
            MercuryAiClient.readProviderStream(MercuryProvider.OPENAI, "data: [DONE]\n\n".byteInputStream(), { false }) {}
        }
        assertTrue(error.message.orEmpty().contains("no text"))
    }

    @Test
    fun providerErrorsAndTruncatedFixesAreReported() {
        val bodies = listOf(
            """{"error":{"message":"provider is unavailable"}}""" to "provider is unavailable",
            """{"choices":[{"delta":{},"finish_reason":"length"}]}""" to "output limit"
        )
        for ((json, message) in bodies) {
            val error = assertThrows(Exception::class.java) {
                MercuryAiClient.readProviderStream(MercuryProvider.OPENAI, "data: $json\n\n".byteInputStream(), { false }) {}
            }
            assertTrue(error.message.orEmpty().contains(message))
        }
    }

    @Test
    fun stopCancelsTheRequestEvenBeforeHeadersArrive() {
        val before = StreamHandle()
        val beforeHeaders = CompletableFuture<String>()
        before.attachRequest(beforeHeaders)
        before.cancel()
        assertTrue(beforeHeaders.isCancelled)

        val later = StreamHandle()
        later.cancel()
        val lateRequest = CompletableFuture<String>()
        later.attachRequest(lateRequest)
        assertTrue(lateRequest.isCancelled)
    }

    @Test
    fun validatesAndCanonicalizesProviderUrl() {
        assertEquals("https://example.com/v1", normalizedBaseUrl("HTTPS://EXAMPLE.COM:443/v1/"))
        assertEquals("http://[::1]:11434/v1", normalizedBaseUrl("http://[::1]:11434/v1"))
        assertNull(normalizedBaseUrl("http://example.com/v1"))
        assertNull(normalizedBaseUrl("https://user@example.com/v1"))
        assertNull(normalizedBaseUrl("https://example.com/v1?api_key=x"))
    }

    @Test
    fun relativeExclusionsCoverRootAndNestedFiles() {
        val rules = listOf("**/private/**")
        assertTrue(isExcludedPath("src/.env.local", emptyList()))
        assertTrue(isExcludedPath(".ssh/config", emptyList()))
        assertTrue(isExcludedPath("private/settings.py", rules))
        assertTrue(isExcludedPath("src/private/settings.py", rules))
        assertFalse(isExcludedPath("src/public.py", rules))
        assertEquals("[", invalidContextGlob(listOf("**/private/**", "[")))
    }

    @Test
    fun projectBatchesPreserveAllSelectedSource() {
        val source = "abc".repeat(12_000)
        val attachments = listOf(ContextAttachment("main.py", source), ContextAttachment("config.py", "FLAG = True"))
        val batches = batchProjectContext(attachments)
        assertTrue(batches.size > 1)
        assertTrue(batches.all { batch -> batch.sumOf { it.text.length } <= MercuryContext.MAX_CHARS })
        assertEquals(source + "FLAG = True", batches.flatten().joinToString("") { it.text })
    }

    @Test
    fun onlyACompleteStringReplacementCanBeReviewed() {
        assertEquals("print('ok')\n", parseReplacement("""{"replacement":"print('ok')\n"}"""))
        assertNull(parseReplacement("""{"replacement":"print('ok')"""))
        assertNull(parseReplacement("""{"replacement":12}"""))
        assertNull(parseReplacement("""{"replacement":"ok","path":"other.py"}"""))
    }
}
