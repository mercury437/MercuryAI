package com.mercury.ai

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.content.ContentFactory
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.event.ActionEvent
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.AbstractAction
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JCheckBoxMenuItem
import javax.swing.JEditorPane
import javax.swing.JLabel
import javax.swing.JMenuItem
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JPasswordField
import javax.swing.JPopupMenu
import javax.swing.JScrollPane
import javax.swing.JTextField
import javax.swing.KeyStroke
import javax.swing.Scrollable
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.text.DefaultEditorKit

private enum class MercuryPage {
    CHAT, ANALYZE, FIX, GENERATE, CONTEXT, SETTINGS
}

class MercuryToolWindowFactory : ToolWindowFactory {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = MercuryChatPanel(project)
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        toolWindow.contentManager.addContent(content)
    }
}

private class MercuryChatPanel(private val project: Project) : JPanel(BorderLayout()) {
    private val chatStore = project.getService(MercuryChatStore::class.java)
    private var russian = true
    private var activePage = MercuryPage.CHAT
    private val headerHost = JPanel(BorderLayout())
    private val pageHost = JPanel(BorderLayout())
    private val navButtons = mutableMapOf<MercuryPage, MercuryButton>()

    // Streaming state
    private var streaming = false
    private var activeHandle: StreamHandle? = null
    private var streamingChatId = ""
    private var chatRefresh: () -> Unit = {}
    private var onStreamingChanged: (Boolean) -> Unit = {}

    private fun tr(ru: String, en: String): String = if (russian) ru else en

    init {
        background = MercuryTheme.surface
        preferredSize = Dimension(JBUI.scale(390), JBUI.scale(650))
        add(createRail(), BorderLayout.WEST)

        val content = JPanel(BorderLayout())
        content.background = MercuryTheme.surface
        headerHost.isOpaque = false
        pageHost.isOpaque = false
        content.add(headerHost, BorderLayout.NORTH)
        content.add(pageHost, BorderLayout.CENTER)
        add(content, BorderLayout.CENTER)

        showPage(MercuryPage.CHAT)
    }

    // ---------------------------------------------------------------------------------
    // Navigation rail and header
    // ---------------------------------------------------------------------------------

    private fun createRail(): JPanel {
        val rail = JPanel()
        rail.layout = BoxLayout(rail, BoxLayout.Y_AXIS)
        rail.background = MercuryTheme.rail
        rail.border = BorderFactory.createCompoundBorder(
            JBUI.Borders.customLine(MercuryTheme.border, 0, 0, 0, 1),
            JBUI.Borders.empty(14, 9, 12, 9)
        )
        rail.preferredSize = Dimension(JBUI.scale(58), 0)

        val brand = brandTile(36, 10)
        brand.alignmentX = Component.CENTER_ALIGNMENT
        rail.add(brand)
        rail.add(Box.createVerticalStrut(JBUI.scale(22)))

        listOf(
            MercuryPage.CHAT to Glyph.CHAT,
            MercuryPage.ANALYZE to Glyph.SCAN,
            MercuryPage.FIX to Glyph.WRENCH,
            MercuryPage.GENERATE to Glyph.CODE,
            MercuryPage.CONTEXT to Glyph.DOC
        ).forEach { (page, glyph) ->
            val button = navButton(glyph, page)
            navButtons[page] = button
            rail.add(button)
            rail.add(Box.createVerticalStrut(JBUI.scale(6)))
        }

        rail.add(Box.createVerticalGlue())
        val settings = navButton(Glyph.GEAR, MercuryPage.SETTINGS)
        navButtons[MercuryPage.SETTINGS] = settings
        rail.add(settings)
        rail.add(Box.createVerticalStrut(JBUI.scale(10)))
        rail.add(createAvatar())
        return rail
    }

    private fun navButton(glyph: Glyph, page: MercuryPage): MercuryButton {
        val button = MercuryButton(null, glyph, MercuryButton.Kind.NAV, 18)
        button.forcedSize = Dimension(JBUI.scale(40), JBUI.scale(40))
        button.alignmentX = Component.CENTER_ALIGNMENT
        button.action = { showPage(page) }
        return button
    }

    private fun createAvatar(): JPanel {
        val initial = System.getProperty("user.name").orEmpty().take(1).uppercase().ifEmpty { "D" }
        val avatar = RoundedPanel(MercuryTheme.raised, MercuryTheme.border, 999, BorderLayout())
        val d = Dimension(JBUI.scale(34), JBUI.scale(34))
        avatar.preferredSize = d
        avatar.minimumSize = d
        avatar.maximumSize = d
        avatar.alignmentX = Component.CENTER_ALIGNMENT
        val label = JLabel(initial, SwingConstants.CENTER)
        label.font = MercuryTheme.font(12f, Font.BOLD)
        label.foreground = MercuryTheme.text
        avatar.add(label, BorderLayout.CENTER)
        return avatar
    }

    private fun createHeader(): JPanel {
        val header = JPanel(BorderLayout())
        header.isOpaque = false
        header.border = BorderFactory.createCompoundBorder(
            JBUI.Borders.customLine(MercuryTheme.border, 0, 0, 1, 0),
            JBUI.Borders.empty(14, 16, 13, 16)
        )
        val title = JLabel("Mercury AI")
        title.font = MercuryTheme.font(15f, Font.BOLD)
        title.foreground = MercuryTheme.text
        val subtitle = JLabel(tr("Ассистент разработчика", "Developer assistant"))
        subtitle.font = MercuryTheme.font(11f)
        subtitle.foreground = MercuryTheme.muted
        header.add(vstack(3, title, subtitle), BorderLayout.CENTER)
        header.add(
            centered(
                pill(
                    tr("Предпросмотр", "Preview"),
                    MercuryTheme.mercury,
                    null,
                    MercuryTheme.border,
                    MercuryTheme.text
                )
            ),
            BorderLayout.EAST
        )
        return header
    }

    private fun showPage(page: MercuryPage) {
        activePage = page
        navButtons.forEach { (key, button) ->
            button.selected = key == page
            button.toolTipText = pageTitle(key)
        }
        headerHost.removeAll()
        headerHost.add(createHeader(), BorderLayout.CENTER)
        pageHost.removeAll()
        pageHost.add(
            when (page) {
                MercuryPage.CHAT -> createChatPage()
                MercuryPage.ANALYZE -> createInfoPage(
                    pageTitle(page),
                    tr("Изучение структуры, зависимостей и качества кода.", "Understand structure, dependencies and code quality."),
                    tr("Обзор проекта", "Project overview"),
                    tr("Здесь появится анализ модулей, архитектуры и потенциальных проблем проекта.", "Project modules, architecture and potential issues will be reviewed here.")
                )
                MercuryPage.FIX -> createInfoPage(
                    pageTitle(page),
                    tr("Проверяйте предлагаемые исправления перед применением.", "Review suggested fixes before applying changes."),
                    tr("Безопасное исправление", "Safe fixes"),
                    tr("Mercury покажет проблему и предложит diff. Изменения будут применяться только после вашего подтверждения.", "Mercury will explain the issue and prepare a diff. Changes will only be applied after your approval.")
                )
                MercuryPage.GENERATE -> createInfoPage(
                    pageTitle(page),
                    tr("Опишите задачу, а затем проверьте результат.", "Describe a task, then review the result."),
                    tr("Генерация кода", "Code generation"),
                    tr("Создание классов, функций, тестов и документации появится на следующем этапе.", "Class, function, test and documentation generation will be added in the next stage.")
                )
                MercuryPage.CONTEXT -> createInfoPage(
                    pageTitle(page),
                    tr("Файлы и информация, доступные Mercury.", "Files and information available to Mercury."),
                    tr("Контекст проекта", "Project context"),
                    tr("На следующем этапе Mercury научится безопасно читать структуру проекта и выбранные файлы.", "In the next stage, Mercury will safely read the project structure and selected files.")
                )
                MercuryPage.SETTINGS -> createSettingsPage()
            },
            BorderLayout.CENTER
        )
        headerHost.revalidate()
        headerHost.repaint()
        pageHost.revalidate()
        pageHost.repaint()
    }

    // ---------------------------------------------------------------------------------
    // Chat page
    // ---------------------------------------------------------------------------------

    // ---------------------------------------------------------------------------------
    // Requests to the AI provider
    // ---------------------------------------------------------------------------------

    /** The open editor's file, unless it looks like a secrets file (those are never attached). */
    private fun attachableFile(): Pair<Editor, VirtualFile>? {
        val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return null
        val file = FileDocumentManager.getInstance().getFile(editor.document) ?: return null
        val name = file.name.lowercase()
        val secret = name.startsWith(".env") ||
            name.startsWith("id_rsa") || name.startsWith("id_ed25519") ||
            listOf(".pem", ".key", ".p12", ".pfx", ".keystore", ".kdbx").any { name.endsWith(it) }
        return if (secret) null else editor to file
    }

    private fun buildSystemPrompt(): String {
        val limit = 15_000
        val sb = StringBuilder()
        sb.append("You are Mercury, an AI coding assistant embedded in a JetBrains IDE (PyCharm). ")
        sb.append("Be concise and precise. Format answers in Markdown and put code in fenced blocks with a language tag. ")
        sb.append("Reply in the language the user writes in. Project name: ${project.name}.")
        val attached = attachableFile()
        if (attached != null) {
            val (editor, file) = attached
            val text = editor.document.text
            val clipped = if (text.length > limit) text.take(limit) + "\n… (truncated)" else text
            sb.append("\n\nThe user currently has this file open: ${file.name}\n```\n$clipped\n```")
            val selection = editor.selectionModel.selectedText
            if (!selection.isNullOrBlank()) {
                sb.append("\n\nSelected fragment:\n```\n${selection.take(limit)}\n```")
            }
        }
        return sb.toString()
    }

    private fun buildTurns(chatId: String): List<ChatTurn> {
        val chat = chatStore.chats().firstOrNull { it.id == chatId } ?: return emptyList()
        return chat.messages
            .filter { it.text.isNotBlank() }
            .map { ChatTurn(if (it.author == "Mercury") "assistant" else "user", it.text) }
            .takeLast(30)
            .dropWhile { it.role == "assistant" }
    }

    private fun setStreaming(value: Boolean) {
        streaming = value
        onStreamingChanged(value)
    }

    private fun stopStreaming() {
        val handle = activeHandle ?: return
        handle.cancel()
        activeHandle = null
        val last = chatStore.lastMessage(streamingChatId)
        if (last != null && last.text.isBlank()) last.text = tr("(остановлено)", "(stopped)")
        setStreaming(false)
        chatRefresh()
    }

    private fun startStreaming(chatId: String) {
        val turns = buildTurns(chatId)
        val system = buildSystemPrompt()
        val settings = MercurySettings.getInstance()
        val provider = settings.provider
        val baseUrl = settings.baseUrl
        val model = settings.model

        val handle = StreamHandle()
        activeHandle = handle
        streamingChatId = chatId
        setStreaming(true)

        val app = ApplicationManager.getApplication()
        val buffer = StringBuilder()
        val scheduled = AtomicBoolean(false)

        fun snapshot(): String = synchronized(buffer) { buffer.toString() }

        fun finish(error: String?) {
            app.invokeLater({
                if (activeHandle !== handle) return@invokeLater
                activeHandle = null
                var text = snapshot()
                if (error != null) {
                    text = (if (text.isBlank()) "" else text + "\n\n") + "⚠ " + error
                } else if (text.isBlank()) {
                    text = tr("(пустой ответ)", "(empty response)")
                }
                chatStore.setLastMessageText(chatId, text)
                setStreaming(false)
                chatRefresh()
            }, ModalityState.any())
        }

        val listener = object : StreamListener {
            override fun onDelta(text: String) {
                synchronized(buffer) { buffer.append(text) }
                // Deltas that arrive while a UI update is pending are coalesced into it.
                if (scheduled.compareAndSet(false, true)) {
                    app.invokeLater({
                        scheduled.set(false)
                        if (activeHandle !== handle) return@invokeLater
                        chatStore.setLastMessageText(chatId, snapshot())
                        chatRefresh()
                    }, ModalityState.any())
                }
            }

            override fun onDone() = finish(null)
            override fun onError(message: String) = finish(message)
        }

        inBackground {
            val key = try {
                MercurySecrets.get().orEmpty()
            } catch (e: Exception) {
                ""
            }
            val config = ProviderConfig(provider, baseUrl, model, key)
            val problem = validateConfig(config, russian)
            if (problem != null) {
                finish(problem + tr(" Откройте настройки (⚙).", " Open Settings (⚙)."))
            } else {
                MercuryAiClient.stream(config, system, turns, listener, handle)
            }
        }
    }

    private fun createChatPage(): JPanel {
        val root = JPanel(BorderLayout(0, JBUI.scale(12)))
        root.background = MercuryTheme.surface
        root.border = JBUI.Borders.empty(16, 16, 12, 16)

        // Title row: "Chat" + chat menu on the left, "+" on the right
        val title = JLabel(tr("Чат", "Chat"))
        title.font = MercuryTheme.font(19f, Font.BOLD)
        title.foreground = MercuryTheme.text
        val chatsButton = MercuryButton(null, Glyph.CHEVRON, MercuryButton.Kind.GHOST, 14)
        chatsButton.forcedSize = Dimension(JBUI.scale(26), JBUI.scale(26))
        chatsButton.toolTipText = tr("Список чатов", "Chat list")
        val titleLine = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
        titleLine.isOpaque = false
        titleLine.add(title)
        titleLine.add(Box.createHorizontalStrut(JBUI.scale(6)))
        titleLine.add(chatsButton)

        val subtitle = JLabel(tr("Спросите о проекте или текущем файле.", "Ask about your project or current file."))
        subtitle.font = MercuryTheme.font(12f)
        subtitle.foreground = MercuryTheme.muted

        val plus = MercuryButton(null, Glyph.PLUS, MercuryButton.Kind.SECONDARY, 16)
        plus.forcedSize = Dimension(JBUI.scale(36), JBUI.scale(36))
        plus.toolTipText = tr("Новый чат", "New chat")

        val titleRow = JPanel(BorderLayout())
        titleRow.isOpaque = false
        titleRow.add(vstack(2, titleLine, subtitle), BorderLayout.CENTER)
        titleRow.add(centered(plus), BorderLayout.EAST)

        // Project context row
        val contextLabel = JLabel(
            tr("Контекст проекта", "Project context"),
            GlyphIcon(Glyph.FOLDER, 16, MercuryTheme.muted),
            SwingConstants.LEFT
        )
        contextLabel.iconTextGap = JBUI.scale(10)
        contextLabel.font = MercuryTheme.font(12.5f)
        contextLabel.foreground = MercuryTheme.text
        val contextName = JLabel(attachableFile()?.second?.name ?: project.name)
        contextName.font = MercuryTheme.font(12.5f)
        contextName.foreground = MercuryTheme.text
        val contextRow = RoundedPanel(MercuryTheme.bubble, MercuryTheme.border, 10, BorderLayout())
        contextRow.border = JBUI.Borders.empty(10, 12, 10, 14)
        contextRow.add(contextLabel, BorderLayout.WEST)
        contextRow.add(contextName, BorderLayout.EAST)

        root.add(vstack(12, titleRow, contextRow), BorderLayout.NORTH)

        // Conversation
        val conversation = object : JPanel(), Scrollable {
            init {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                background = MercuryTheme.surface
                border = JBUI.Borders.empty(4, 0, 8, 0)
            }

            // Keep the message column exactly as wide as the visible viewport.
            override fun getPreferredScrollableViewportSize(): Dimension = preferredSize
            override fun getScrollableUnitIncrement(visibleRect: Rectangle, orientation: Int, direction: Int): Int = 16
            override fun getScrollableBlockIncrement(visibleRect: Rectangle, orientation: Int, direction: Int): Int =
                if (orientation == SwingConstants.VERTICAL) (visibleRect.height - 16).coerceAtLeast(16)
                else (visibleRect.width - 16).coerceAtLeast(16)
            override fun getScrollableTracksViewportWidth(): Boolean = true
            override fun getScrollableTracksViewportHeight(): Boolean = false
        }
        val scroll = JBScrollPane(conversation)
        scroll.border = JBUI.Borders.empty()
        scroll.viewport.background = MercuryTheme.surface
        scroll.horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER

        var renderedWidth = -1
        fun renderMessages() {
            val width = scroll.viewport.width
            if (width <= 0) return
            renderedWidth = width
            conversation.removeAll()
            chatStore.activeChat()?.messages?.forEach { message ->
                addMessage(conversation, message.author, message.text, width)
            }
            conversation.revalidate()
            conversation.repaint()
            SwingUtilities.invokeLater { scroll.verticalScrollBar.value = scroll.verticalScrollBar.maximum }
        }
        scroll.viewport.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(event: ComponentEvent?) {
                if (scroll.viewport.width != renderedWidth) SwingUtilities.invokeLater { renderMessages() }
            }
        })

        chatStore.ensureChat(
            tr("Новый чат", "New chat"),
            tr(
                "Привет! Я Mercury — ассистент по коду рядом с вашим проектом. Могу объяснять код, разбирать проблемы и готовить изменения для вашей проверки.",
                "Hi! I’m Mercury, your project-side coding assistant. I can explain code, investigate issues, and prepare changes for your review."
            )
        )
        renderMessages()

        fun submit(value: String) {
            if (streaming) return
            val chat = chatStore.activeChat() ?: return
            chatStore.addMessage(chat.id, tr("Вы", "You"), value)
            if (chat.title == tr("Новый чат", "New chat")) chatStore.renameChat(chat.id, value.take(28))
            chatStore.addMessage(chat.id, "Mercury", "")
            contextName.text = attachableFile()?.second?.name ?: project.name
            renderMessages()
            startStreaming(chat.id)
        }

        fun showChatMenu(anchor: Component) {
            val menu = JPopupMenu()
            chatStore.chats().forEach { chat ->
                val item = JCheckBoxMenuItem(chat.title, chat.id == chatStore.activeChatId())
                item.addActionListener {
                    chatStore.setActiveChat(chat.id)
                    renderMessages()
                }
                menu.add(item)
            }
            menu.addSeparator()
            val rename = JMenuItem(tr("Переименовать чат…", "Rename chat…"))
            rename.addActionListener {
                val chat = chatStore.activeChat() ?: return@addActionListener
                val newTitle = JOptionPane.showInputDialog(
                    this@MercuryChatPanel,
                    tr("Название чата:", "Chat name:"),
                    chat.title
                )?.trim()
                if (!newTitle.isNullOrEmpty()) chatStore.renameChat(chat.id, newTitle)
            }
            menu.add(rename)
            val delete = JMenuItem(tr("Удалить чат", "Delete chat"))
            delete.isEnabled = chatStore.chats().size > 1
            delete.addActionListener {
                val chat = chatStore.activeChat() ?: return@addActionListener
                val answer = JOptionPane.showConfirmDialog(
                    this@MercuryChatPanel,
                    tr("Удалить чат «${chat.title}»?", "Delete chat “${chat.title}”?"),
                    tr("Удаление чата", "Delete chat"),
                    JOptionPane.YES_NO_OPTION
                )
                if (answer == JOptionPane.YES_OPTION) {
                    chatStore.deleteChat(chat.id)
                    renderMessages()
                }
            }
            menu.add(delete)
            menu.show(anchor, 0, anchor.height)
        }

        chatsButton.action = { showChatMenu(chatsButton) }
        plus.action = {
            chatStore.createChat(
                tr("Новый чат", "New chat"),
                tr("Новый диалог создан. Чем займёмся?", "A new conversation is ready. What would you like to work on?")
            )
            renderMessages()
        }

        // Quick actions
        val chips = JPanel(FlowWrapLayout(JBUI.scale(8), JBUI.scale(8)))
        chips.isOpaque = false
        listOf(
            tr("Объяснить текущий файл", "Explain the current file"),
            tr("Найти потенциальные баги", "Find potential bugs"),
            tr("Написать unit-тесты", "Write unit tests")
        ).forEach { prompt ->
            val chip = MercuryButton(prompt, null, MercuryButton.Kind.CHIP)
            chip.action = { submit(prompt) }
            chips.add(chip)
        }

        // Prompt field
        val input = PromptArea { tr("Сообщение для Mercury AI…", "Message Mercury AI...") }
        val inputScroll = JBScrollPane(input)
        inputScroll.border = JBUI.Borders.empty()
        inputScroll.isOpaque = false
        inputScroll.viewport.isOpaque = false
        inputScroll.horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        inputScroll.preferredSize = Dimension(10, JBUI.scale(46))

        val send = MercuryButton(tr("Отправить", "Send"), Glyph.SEND, MercuryButton.Kind.PRIMARY, 14)

        fun updateSendState() {
            if (streaming) {
                send.glyph = Glyph.STOP
                send.label = tr("Стоп", "Stop")
                send.isEnabled = true
            } else {
                send.glyph = Glyph.SEND
                send.label = tr("Отправить", "Send")
                send.isEnabled = input.text.isNotBlank()
            }
        }

        fun sendFromInput() {
            if (streaming) return
            val value = input.text.trim()
            if (value.isEmpty()) return
            input.text = ""
            submit(value)
        }
        send.action = { if (streaming) stopStreaming() else sendFromInput() }
        chatRefresh = { renderMessages() }
        onStreamingChanged = { updateSendState() }
        updateSendState()

        input.document.addDocumentListener(object : DocumentListener {
            private fun update() {
                updateSendState()
            }

            override fun insertUpdate(e: DocumentEvent?) = update()
            override fun removeUpdate(e: DocumentEvent?) = update()
            override fun changedUpdate(e: DocumentEvent?) = update()
        })
        // Enter sends, Shift+Enter inserts a new line.
        input.inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "mercury-send")
        input.actionMap.put("mercury-send", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) = sendFromInput()
        })
        input.inputMap.put(
            KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK),
            DefaultEditorKit.insertBreakAction
        )

        val hint = JLabel(tr("Enter — отправить · Shift+Enter — новая строка", "Enter to send · Shift + Enter for a new line"))
        hint.font = MercuryTheme.font(10f)
        hint.foreground = MercuryTheme.placeholder

        val footerRow = JPanel(BorderLayout(JBUI.scale(8), 0))
        footerRow.isOpaque = false
        footerRow.add(hint, BorderLayout.CENTER)
        footerRow.add(send, BorderLayout.EAST)

        val box = RoundedPanel(MercuryTheme.inputFill, MercuryTheme.border, 14, BorderLayout(0, JBUI.scale(6)))
        box.border = JBUI.Borders.empty(11, 13, 10, 10)
        box.add(inputScroll, BorderLayout.CENTER)
        box.add(footerRow, BorderLayout.SOUTH)
        input.addFocusListener(object : FocusAdapter() {
            override fun focusGained(e: FocusEvent?) {
                box.line = MercuryTheme.mercuryLine
                box.repaint()
            }

            override fun focusLost(e: FocusEvent?) {
                box.line = MercuryTheme.border
                box.repaint()
            }
        })

        val note = JLabel(
            tr("Демо-интерфейс · ИИ-провайдер будет подключён позже", "Demo interface · AI provider will be connected later"),
            SwingConstants.CENTER
        )
        note.font = MercuryTheme.font(10.5f)
        note.foreground = MercuryTheme.placeholder

        val above = JPanel(BorderLayout(0, JBUI.scale(12)))
        above.isOpaque = false
        above.add(divider(), BorderLayout.NORTH)
        above.add(chips, BorderLayout.CENTER)

        val bottom = JPanel(BorderLayout(0, JBUI.scale(10)))
        bottom.isOpaque = false
        bottom.add(above, BorderLayout.NORTH)
        bottom.add(box, BorderLayout.CENTER)
        bottom.add(note, BorderLayout.SOUTH)

        root.add(scroll, BorderLayout.CENTER)
        root.add(bottom, BorderLayout.SOUTH)
        return root
    }

    private fun addMessage(target: JPanel, author: String, message: String, viewportWidth: Int) {
        val isMercury = author == "Mercury"
        val avatarSize = 30
        val gap = JBUI.scale(10)
        val padH = JBUI.scale(13)
        val padV = JBUI.scale(10)

        val bubbleOuter = if (isMercury) viewportWidth - JBUI.scale(avatarSize) - gap else (viewportWidth * 0.88).toInt()
        val textWidth = (bubbleOuter - 2 * padH - 2).coerceAtLeast(JBUI.scale(120))

        val body = JEditorPane()
        body.contentType = "text/html"
        body.isEditable = false
        body.isFocusable = false
        body.isOpaque = false
        body.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true)
        body.font = MercuryTheme.font(12f)
        body.foreground = MercuryTheme.text
        body.text = markdownToHtml(message.ifBlank { "…" })
        // Lay the message out at its real width, then use the measured height.
        body.setSize(Dimension(textWidth, 1_000_000))
        val measuredHeight = body.preferredSize.height
        body.preferredSize = Dimension(textWidth, maxOf(JBUI.scale(22), measuredHeight))

        val menu = JPopupMenu()
        val copy = JMenuItem(tr("Копировать", "Copy"))
        copy.addActionListener {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(message), null)
        }
        menu.add(copy)
        body.componentPopupMenu = menu

        val bubble = RoundedPanel(
            if (isMercury) MercuryTheme.bubble else MercuryTheme.userBubble,
            if (isMercury) MercuryTheme.border else MercuryTheme.mercuryLine,
            12,
            BorderLayout()
        )
        bubble.border = JBUI.Borders.empty(padV, padH, padV, padH)
        bubble.add(body, BorderLayout.CENTER)

        val row: JPanel
        if (isMercury) {
            val name = JLabel("Mercury")
            name.font = MercuryTheme.font(12f, Font.BOLD)
            name.foreground = MercuryTheme.text
            val role = JLabel(tr("Ассистент", "Assistant"))
            role.font = MercuryTheme.font(11.5f)
            role.foreground = MercuryTheme.muted
            val nameLine = JPanel(FlowLayout(FlowLayout.LEFT, JBUI.scale(8), 0))
            nameLine.isOpaque = false
            nameLine.add(name)
            nameLine.add(role)

            val bubbleSlot = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
            bubbleSlot.isOpaque = false
            bubbleSlot.add(bubble)

            val column = JPanel(BorderLayout(0, JBUI.scale(5)))
            column.isOpaque = false
            column.add(nameLine, BorderLayout.NORTH)
            column.add(bubbleSlot, BorderLayout.CENTER)

            val avatarSlot = JPanel(BorderLayout())
            avatarSlot.isOpaque = false
            avatarSlot.add(brandTile(avatarSize, 9), BorderLayout.NORTH)

            row = JPanel(BorderLayout(gap, 0))
            row.isOpaque = false
            row.add(avatarSlot, BorderLayout.WEST)
            row.add(column, BorderLayout.CENTER)
        } else {
            row = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0))
            row.isOpaque = false
            row.add(bubble)
        }
        row.alignmentX = Component.LEFT_ALIGNMENT
        row.maximumSize = Dimension(Int.MAX_VALUE, row.preferredSize.height)

        target.add(row)
        target.add(Box.createVerticalStrut(JBUI.scale(14)))
    }

    // ---------------------------------------------------------------------------------
    // Markdown -> HTML for message bodies (colors follow the design tokens)
    // ---------------------------------------------------------------------------------

    private fun markdownToHtml(markdown: String): String {
        val output = StringBuilder()
        val lines = markdown.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        var index = 0
        var inCode = false
        var codeLanguage = ""
        val code = StringBuilder()
        var inList = false

        fun closeList() {
            if (inList) {
                output.append("</ul>")
                inList = false
            }
        }

        fun appendCodeBlock() {
            val label = if (codeLanguage.isBlank()) "CODE" else escapeHtml(codeLanguage.uppercase())
            output.append("<div style='margin:7px 0 0 0;padding:4px 9px;background:#12141B;color:#9486E8;font-size:9px;font-weight:bold;border:1px solid #303440;'>")
            output.append(label)
            output.append("</div><pre style='margin:0 0 9px 0;padding:9px;background:#090B10;color:#E8EAF0;border:1px solid #303440;font-family:monospace;font-size:11px;white-space:pre-wrap;'>")
            output.append(escapeHtml(code.toString().trimEnd()))
            output.append("</pre>")
        }

        while (index < lines.size) {
            val line = lines[index]
            if (line.trimStart().startsWith("```")) {
                if (!inCode) {
                    closeList()
                    inCode = true
                    codeLanguage = line.trim().removePrefix("```").trim()
                    code.clear()
                } else {
                    appendCodeBlock()
                    inCode = false
                }
                index++
                continue
            }
            if (inCode) {
                code.append(line).append("\n")
                index++
                continue
            }

            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                closeList()
                index++
                continue
            }

            val heading = Regex("^(#{1,3})\\s+(.+)$").matchEntire(trimmed)
            val bullet = Regex("^[-*+]\\s+(.+)$").matchEntire(trimmed)
            val numbered = Regex("^\\d+[.)]\\s+(.+)$").matchEntire(trimmed)

            when {
                heading != null -> {
                    closeList()
                    val size = when (heading.groupValues[1].length) { 1 -> 16; 2 -> 14; else -> 13 }
                    output.append("<div style='margin:7px 0 4px 0;color:#E8EAF0;font-size:").append(size)
                        .append("px;font-weight:bold;'>")
                        .append(renderInlineMarkdown(heading.groupValues[2])).append("</div>")
                }
                bullet != null -> {
                    if (!inList) {
                        output.append("<ul style='margin:3px 0 5px 16px;padding:0;'>")
                        inList = true
                    }
                    output.append("<li style='margin:2px 0;'>")
                        .append(renderInlineMarkdown(bullet.groupValues[1])).append("</li>")
                }
                numbered != null -> {
                    closeList()
                    output.append("<div style='margin:2px 0 2px 8px;'>")
                        .append(renderInlineMarkdown(trimmed)).append("</div>")
                }
                trimmed.startsWith("> ") -> {
                    closeList()
                    output.append("<div style='margin:5px 0;padding:5px 8px;border-left:3px solid #9486E8;color:#89909F;background:#12141B;'>")
                        .append(renderInlineMarkdown(trimmed.removePrefix("> "))).append("</div>")
                }
                trimmed == "---" || trimmed == "***" -> {
                    closeList()
                    output.append("<hr style='border:0;border-top:1px solid #303440;margin:7px 0;'>")
                }
                else -> {
                    closeList()
                    output.append("<div style='margin:2px 0;'>")
                        .append(renderInlineMarkdown(trimmed)).append("</div>")
                }
            }
            index++
        }

        if (inCode) appendCodeBlock()
        closeList()
        return "<html><body style='margin:0;background:transparent;color:#E8EAF0;font-family:Dialog,Arial,sans-serif;font-size:12px;line-height:1.55;'>$output</body></html>"
    }

    private fun renderInlineMarkdown(value: String): String {
        var html = escapeHtml(value)
        html = Regex("\\*\\*(.+?)\\*\\*").replace(html, "<b>$1</b>")
        html = Regex("(?<!\\*)\\*([^*]+)\\*(?!\\*)").replace(html, "<i>$1</i>")
        html = Regex("`([^`]+)`").replace(
            html,
            "<code style='background:#232733;color:#C9C1F7;padding:2px 4px;font-family:monospace;'>$1</code>"
        )
        return html
    }

    private fun escapeHtml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    // ---------------------------------------------------------------------------------
    // Info and settings pages
    // ---------------------------------------------------------------------------------

    private fun pageTitleBlock(titleText: String, subtitleText: String): JPanel {
        val title = JLabel(titleText)
        title.font = MercuryTheme.font(19f, Font.BOLD)
        title.foreground = MercuryTheme.text
        val subtitle = JLabel("<html><div style='width:250px'>$subtitleText</div></html>")
        subtitle.font = MercuryTheme.font(12f)
        subtitle.foreground = MercuryTheme.muted
        return vstack(4, title, subtitle)
    }

    private fun createInfoPage(titleText: String, subtitleText: String, cardTitle: String, description: String): JPanel {
        val page = JPanel(BorderLayout())
        page.background = MercuryTheme.surface
        page.border = JBUI.Borders.empty(18, 16, 14, 16)
        page.add(vstack(16, pageTitleBlock(titleText, subtitleText), card(cardTitle, description)), BorderLayout.NORTH)
        return page
    }

    private fun createSettingsPage(): JPanel {
        val settings = MercurySettings.getInstance()
        val app = ApplicationManager.getApplication()
        var provider = settings.provider

        fun ui(block: () -> Unit) = app.invokeLater(Runnable { block() }, ModalityState.any())

        // Interface language (EN | RU)
        val languageControl = RoundedPanel(
            MercuryTheme.bubble, MercuryTheme.border, 10,
            FlowLayout(FlowLayout.LEFT, JBUI.scale(2), JBUI.scale(2))
        )
        listOf("EN" to false, "RU" to true).forEach { (label, isRussian) ->
            val button = MercuryButton(label, null, MercuryButton.Kind.NAV)
            button.forcedSize = Dimension(JBUI.scale(44), JBUI.scale(26))
            button.selected = russian == isRussian
            button.action = {
                russian = isRussian
                showPage(MercuryPage.SETTINGS)
            }
            languageControl.add(button)
        }
        val languageSlot = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
        languageSlot.isOpaque = false
        languageSlot.add(languageControl)

        // Provider fields
        val baseField = JTextField(settings.baseUrl)
        val modelField = JTextField(settings.model)
        val keyField = JPasswordField()
        val keyCaption = JLabel()
        fun keyCaptionText(saved: Boolean): String =
            if (saved) tr("API-ключ (сохранён — оставьте пустым, чтобы не менять)", "API key (saved — leave empty to keep it)")
            else tr("API-ключ", "API key")
        keyCaption.text = keyCaptionText(false)
        inBackground {
            val saved = try {
                !MercurySecrets.get().isNullOrEmpty()
            } catch (e: Exception) {
                false
            }
            ui { keyCaption.text = keyCaptionText(saved) }
        }

        // Provider selector
        val providerControl = RoundedPanel(
            MercuryTheme.bubble, MercuryTheme.border, 10,
            FlowLayout(FlowLayout.LEFT, JBUI.scale(2), JBUI.scale(2))
        )
        val providerButtons = mutableMapOf<MercuryProvider, MercuryButton>()
        fun selectProvider(next: MercuryProvider) {
            val previous = provider
            provider = next
            if (baseField.text.isBlank() || baseField.text.trim() == previous.defaultBaseUrl) baseField.text = next.defaultBaseUrl
            if (modelField.text.isBlank() || modelField.text.trim() == previous.defaultModel) modelField.text = next.defaultModel
            providerButtons.forEach { (key, button) -> button.selected = key == next }
        }
        MercuryProvider.values().forEach { option ->
            val button = MercuryButton(option.label, null, MercuryButton.Kind.NAV)
            button.selected = option == provider
            button.action = { selectProvider(option) }
            providerButtons[option] = button
            providerControl.add(button)
        }
        val providerSlot = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
        providerSlot.isOpaque = false
        providerSlot.add(providerControl)

        // Status
        val statusHost = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
        statusHost.isOpaque = false
        val statusDetail = JLabel()
        statusDetail.font = MercuryTheme.font(11f)
        statusDetail.foreground = MercuryTheme.muted
        fun setStatus(text: String, color: Color, detail: String = "") {
            statusHost.removeAll()
            statusHost.add(statusPill(text, color))
            statusDetail.text =
                if (detail.isBlank()) "" else "<html><div style='width:240px'>${escapeHtml(detail.take(240))}</div></html>"
            statusHost.revalidate()
            statusHost.repaint()
        }
        setStatus(tr("Не проверено", "Not tested"), MercuryTheme.muted)

        fun persistFields(): String {
            settings.provider = provider
            settings.baseUrl = baseField.text.trim()
            settings.model = modelField.text.trim()
            return String(keyField.password).trim()
        }

        // Buttons
        val save = MercuryButton(tr("Сохранить", "Save"), null, MercuryButton.Kind.PRIMARY)
        save.action = {
            val typed = persistFields()
            inBackground {
                if (typed.isNotEmpty()) MercurySecrets.set(typed)
                ui {
                    if (typed.isNotEmpty()) {
                        keyField.text = ""
                        keyCaption.text = keyCaptionText(true)
                    }
                    setStatus(tr("Сохранено", "Saved"), MercuryTheme.muted)
                }
            }
        }

        val test = MercuryButton(tr("Проверить подключение", "Test connection"), null, MercuryButton.Kind.SECONDARY)
        test.action = {
            val typed = persistFields()
            val selected = provider
            val base = baseField.text.trim().ifBlank { selected.defaultBaseUrl }
            val model = modelField.text.trim().ifBlank { selected.defaultModel }
            setStatus(tr("Проверка…", "Checking…"), MercuryTheme.warning)
            inBackground {
                if (typed.isNotEmpty()) {
                    MercurySecrets.set(typed)
                    ui {
                        keyField.text = ""
                        keyCaption.text = keyCaptionText(true)
                    }
                }
                val key = try {
                    MercurySecrets.get().orEmpty()
                } catch (e: Exception) {
                    ""
                }
                val config = ProviderConfig(selected, base, model, key)
                val problem = validateConfig(config, russian)
                if (problem != null) {
                    ui { setStatus(tr("Ошибка", "Error"), MercuryTheme.danger, problem) }
                } else {
                    val finished = AtomicBoolean(false)
                    val handle = StreamHandle()
                    fun report(text: String, color: Color, detail: String = "") {
                        if (finished.compareAndSet(false, true)) ui { setStatus(text, color, detail) }
                    }
                    MercuryAiClient.stream(
                        config,
                        "",
                        listOf(ChatTurn("user", "Reply with the single word OK.")),
                        object : StreamListener {
                            override fun onDelta(text: String) {
                                report(tr("Подключено", "Connected"), MercuryTheme.success)
                                handle.cancel()
                            }

                            override fun onDone() = report(tr("Подключено", "Connected"), MercuryTheme.success)
                            override fun onError(message: String) =
                                report(tr("Ошибка", "Error"), MercuryTheme.danger, message)
                        },
                        handle,
                        16
                    )
                }
            }
        }

        val forget = MercuryButton(tr("Удалить ключ", "Delete key"), null, MercuryButton.Kind.GHOST)
        forget.action = {
            inBackground {
                MercurySecrets.set(null)
                ui {
                    keyCaption.text = keyCaptionText(false)
                    setStatus(tr("Ключ удалён", "Key deleted"), MercuryTheme.muted)
                }
            }
        }

        val buttonsRow = JPanel(FlowWrapLayout(JBUI.scale(8), JBUI.scale(8)))
        buttonsRow.isOpaque = false
        buttonsRow.add(save)
        buttonsRow.add(test)
        buttonsRow.add(forget)

        val providerExtra = vstack(
            12,
            providerSlot,
            fieldBox(JLabel(tr("Базовый URL", "Base URL")), baseField),
            fieldBox(JLabel(tr("Модель", "Model")), modelField),
            fieldBox(keyCaption, keyField),
            buttonsRow,
            vstack(6, statusHost, statusDetail)
        )

        val content = JPanel(BorderLayout())
        content.isOpaque = false
        content.border = JBUI.Borders.empty(18, 16, 14, 16)
        content.add(
            vstack(
                16,
                pageTitleBlock(
                    tr("Настройки", "Settings"),
                    tr("Настройте работу Mercury в IDE.", "Control how Mercury works in your IDE.")
                ),
                card(
                    tr("Внешний вид и язык", "Appearance and language"),
                    tr("Тёмная тема активна. Выберите язык интерфейса.", "Dark theme is active. Choose the interface language."),
                    languageSlot
                ),
                card(
                    tr("ИИ-провайдер", "AI provider"),
                    tr(
                        "Открытый файл и выделенный фрагмент отправляются провайдеру вместе с запросом (файлы с секретами — .env, ключи — не отправляются). Ключ хранится в защищённом хранилище IDE.",
                        "The open file and selected fragment are sent to the provider with your request (secrets files such as .env and keys are never sent). The key is kept in the IDE's secure storage."
                    ),
                    providerExtra
                )
            ),
            BorderLayout.NORTH
        )

        val scroll = JBScrollPane(content)
        scroll.border = JBUI.Borders.empty()
        scroll.viewport.background = MercuryTheme.surface
        scroll.horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER

        val page = JPanel(BorderLayout())
        page.background = MercuryTheme.surface
        page.add(scroll, BorderLayout.CENTER)
        return page
    }

    private fun card(titleText: String, description: String, extra: Component? = null): RoundedPanel {
        val panel = RoundedPanel(MercuryTheme.raised, MercuryTheme.border, 12, BorderLayout())
        panel.border = JBUI.Borders.empty(14, 14, 14, 14)
        val title = JLabel(titleText)
        title.font = MercuryTheme.font(13f, Font.BOLD)
        title.foreground = MercuryTheme.text
        val body = JLabel("<html><div style='width:240px'>$description</div></html>")
        body.font = MercuryTheme.font(12f)
        body.foreground = MercuryTheme.muted
        val items = if (extra == null) arrayOf<Component>(title, body) else arrayOf(title, body, extra)
        panel.add(vstack(8, *items), BorderLayout.CENTER)
        return panel
    }

    private fun pageTitle(page: MercuryPage): String = when (page) {
        MercuryPage.CHAT -> tr("Чат", "Chat")
        MercuryPage.ANALYZE -> tr("Анализ", "Analyze")
        MercuryPage.FIX -> tr("Исправление", "Fix")
        MercuryPage.GENERATE -> tr("Генерация", "Generate")
        MercuryPage.CONTEXT -> tr("Контекст", "Context")
        MercuryPage.SETTINGS -> tr("Настройки", "Settings")
    }
}
