package com.mercury.ai

import com.google.gson.JsonParser
import com.intellij.openapi.wm.RegisterToolWindowTask
import com.intellij.openapi.wm.ToolWindowAnchor
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.xmlb.XmlSerializer
import com.sun.net.httpserver.HttpServer
import java.awt.Component
import java.awt.Container
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JComboBox
import javax.swing.JLabel

class MercuryToolWindowTest : BasePlatformTestCase() {
    fun testToolWindowOpensEachWorkflow() {
        val window = ToolWindowManager.getInstance(project).registerToolWindow(
            RegisterToolWindowTask(id = "Mercury AI Test", anchor = ToolWindowAnchor.RIGHT)
        )
        MercuryToolWindowFactory().createToolWindowContent(project, window)
        val panel = window.contentManager.contents.single().component
        assertEquals(0, descendants(panel).filterIsInstance<JComboBox<*>>().single().selectedIndex)
        val buttons = descendants(panel).filterIsInstance<MercuryButton>()

        for ((tab, control) in listOf(
            "Анализ" to "Анализировать",
            "Исправление" to "Предложить исправление",
            "Генерация" to "Сгенерировать",
            "Контекст" to "Выбрать файлы",
            "Настройки" to "Проверить подключение"
        )) {
            val button = buttons.single { it.toolTipText == tab }
            assertEquals(tab, button.accessibleContext.accessibleName)
            button.action()
            assertTrue(descendants(panel).filterIsInstance<MercuryButton>().any { it.label == control })
        }

        buttons.single { it.toolTipText == "Чат" }.action()
        assertTrue(descendants(panel).filterIsInstance<JLabel>().any { it.text == "Контекст запроса" })
    }

    fun testStreamingAgainstALocalProvider() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val payload = AtomicReference<String>()
        server.createContext("/v1/chat/completions") { exchange ->
            val request = exchange.requestBody.bufferedReader().use { it.readText() }
            payload.set(request)
            val events = """
                data: {"choices":[{"delta":{"content":"OK"},"finish_reason":"stop"}]}

                data: [DONE]

            """.trimIndent().toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/event-stream")
            exchange.sendResponseHeaders(200, events.size.toLong())
            exchange.responseBody.use { it.write(events) }
        }
        server.start()
        try {
            val result = StringBuilder()
            val error = AtomicReference<String>()
            val done = CountDownLatch(1)
            val request = MercuryAiClient.stream(
                ProviderConfig(MercuryProvider.OPENAI, "http://127.0.0.1:${server.address.port}/v1", "test-model", ""),
                "",
                listOf(ChatTurn("user", "ping")),
                object : StreamListener {
                    override fun onDelta(text: String) { result.append(text) }
                    override fun onDone() = done.countDown()
                    override fun onError(message: String) {
                        error.set(message)
                        done.countDown()
                    }
                }
            )
            try {
                assertTrue("The provider request did not finish", done.await(15, TimeUnit.SECONDS))
                assertNull(error.get())
                assertEquals("OK", result.toString())
                val json = JsonParser.parseString(payload.get()).asJsonObject
                assertEquals("test-model", json["model"].asString)
                assertEquals(4096, json["max_tokens"].asInt)
                assertTrue(json["messages"].toString().contains("ping"))
            } finally {
                request.cancel()
            }
        } finally {
            server.stop(0)
        }
    }

    fun testSettingsAndHistorySurviveReload() {
        val settings = MercurySettings()
        settings.save(ProviderConfig(MercuryProvider.OPENAI, "https://example.com/v1", "model-a", "", 0.3, 800))
        settings.save(ProviderConfig(MercuryProvider.ANTHROPIC, "https://example.org", "model-b", "", null, 1300))
        val restored = MercurySettings()
        restored.loadState(XmlSerializer.deserialize(XmlSerializer.serialize(settings.getState()), MercurySettings.State::class.java))
        assertEquals(MercuryProvider.ANTHROPIC, restored.provider)
        assertEquals("model-a", restored.config(MercuryProvider.OPENAI).model)
        assertEquals(0.3, restored.config(MercuryProvider.OPENAI).temperature)
        assertEquals(1300, restored.config().maxTokens)

        val store = MercuryChatStore()
        val chat = store.createChat("Review", "Welcome")
        store.addMessage(chat.id, "You", "Review my code")
        store.addMessage(chat.id, "Mercury", "First reply")
        assertTrue(store.resetLastResponse(chat.id))
        store.setLastMessageText(chat.id, "Regenerated reply")
        val reopened = MercuryChatStore()
        reopened.loadState(XmlSerializer.deserialize(XmlSerializer.serialize(store.getState()), MercuryChatStore.State::class.java))
        assertEquals(listOf("Welcome", "Review my code", "Regenerated reply"), reopened.activeChat()!!.messages.map { it.text })
        reopened.deleteChat(chat.id)
        assertTrue(reopened.chats().isEmpty())
    }

    fun testMarkdownSupportsTablesAndNeverLoadsRemoteImages() {
        val message = """
            | Item | Value |
            |---|---|
            | a | ~~old~~ |

            ![asset](https://example.invalid/track.gif)

            ```java
            int v = 2;
            ```

            <script>bad()</script>
        """.trimIndent()
        val rendered = MercuryMarkdown.render(message, project)
        assertEquals(listOf("int v = 2;"), rendered.codeBlocks)
        assertTrue(rendered.html.contains("<table>"))
        assertTrue(rendered.html.contains("<del>old</del>"))
        assertFalse(rendered.html.contains("track.gif"))
        assertFalse(rendered.html.contains("<script>"))
    }

    private fun descendants(root: Component): List<Component> =
        listOf(root) + if (root is Container) root.components.flatMap(::descendants) else emptyList()
}
