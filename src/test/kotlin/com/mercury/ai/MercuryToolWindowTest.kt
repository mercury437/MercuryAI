package com.mercury.ai

import com.google.gson.JsonParser
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.testFramework.PsiTestUtil
import java.nio.file.Files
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
        val selectors = descendants(panel).filterIsInstance<JComboBox<*>>()
        assertEquals(0, selectors.single { it.accessibleContext.accessibleName == "Контекст запроса" }.selectedIndex)
        val profile = selectors.single { it.accessibleContext.accessibleName == "Профиль API" }
        assertTrue((0 until profile.itemCount).any { profile.getItemAt(it) == "Ollama" })
        for (command in listOf("Explain", "Review", "Tests", "Refactor")) {
            assertNotNull(ActionManager.getInstance().getAction("MercuryAI.Editor.$command"))
        }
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

    fun testEditorCommandsPreferSelectionAndRefreshTheOriginalSource() {
        val dir = FileUtil.createTempDirectory("mercury-test", null, true).toPath()
        val path = Files.writeString(dir.resolve("example.txt"), "header\noriginal\nfooter")
        PsiTestUtil.addContentRoot(module, checkNotNull(VfsUtil.findFile(dir, true)))
        val file = checkNotNull(VfsUtil.findFile(path, true))
        myFixture.openFileInEditor(file)
        val editor = myFixture.editor
        val context = MercuryContext(project)
        assertEquals("header\noriginal\nfooter", context.captureForCommand(editor).single().text)
        editor.selectionModel.setSelection(7, 15)
        val first = context.captureForCommand(editor)
        assertEquals("original", first.single().text)
        assertEquals(2, first.single().firstLine)
        assertTrue(context.canResend(first))
        WriteCommandAction.runWriteCommandAction(project) { editor.document.replaceString(7, 15, "revision") }
        val refreshed = checkNotNull(context.refreshAttachments(first))
        assertEquals("original", first.single().text)
        assertEquals("revision", refreshed.single().text)
        context.exclusions = listOf("example.txt")
        assertFalse(context.canResend(first))
        assertNull(context.refreshAttachments(first))
        assertTrue(context.captureForCommand(editor).isEmpty())
    }

    fun testApplyingOnlyOneFixHunkPreservesOtherLines() {
        val original = "one\nkeep-a\nkeep-b\nkeep-c\nfive\n"
        val updated = "ONE\nkeep-a\nkeep-b\nkeep-c\nFIVE\n"
        val hunks = fixHunks(original, updated)
        assertEquals(2, hunks.size)
        assertEquals("ONE\nkeep-a\nkeep-b\nkeep-c\nfive\n", applyFixHunks(original, hunks.take(1)))
        assertEquals(updated, applyFixHunks(original, hunks))
        for ((before, after) in listOf("a" to "a\n", "a\n" to "a", "" to "new", "old" to "")) {
            assertEquals(after, applyFixHunks(before, fixHunks(before, after)))
        }
    }

    fun testNamedProfilesMigrateAndKeepSettingsSeparate() {
        val previous = MercurySettings.State().apply {
            openai.baseUrl = "https://example.com/v1"
            openai.model = "previous-model"
        }
        val settings = MercurySettings()
        settings.loadState(previous)
        assertEquals("previous-model", settings.config().model)
        val original = settings.activeProfileId
        settings.saveProfile("secondary", "Secondary", settings.config().copy(model = "other-model"))
        assertEquals("secondary", settings.config().profileId)
        settings.activateProfile(original)
        assertEquals("previous-model", settings.config().model)
        val reopened = MercurySettings()
        reopened.loadState(XmlSerializer.deserialize(XmlSerializer.serialize(settings.getState()), MercurySettings.State::class.java))
        assertEquals(original, reopened.activeProfileId)
        assertEquals("other-model", reopened.config("secondary")?.model)
        assertTrue(reopened.profiles().any { it.second == "Ollama" })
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
