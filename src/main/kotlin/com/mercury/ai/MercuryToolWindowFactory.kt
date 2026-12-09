package com.mercury.ai

import com.intellij.openapi.project.Project
import javax.swing.JComboBox
import javax.swing.JOptionPane
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import java.awt.BorderLayout
import java.awt.Color
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Rectangle
import java.awt.GridLayout
import java.awt.Toolkit
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JEditorPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.Scrollable
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingConstants
import javax.swing.SwingUtilities

private object MercuryTheme {
    val background = Color(0x15, 0x17, 0x1E)
    val sidebar = Color(0x12, 0x14, 0x1A)
    val surface = Color(0x1B, 0x1E, 0x26)
    val surfaceRaised = Color(0x21, 0x1E, 0x29)
    val border = Color(0x30, 0x33, 0x3E)
    val text = Color(0xE5, 0xE7, 0xEB)
    val muted = Color(0x8B, 0x91, 0xA1)
    val accent = Color(0x76, 0x66, 0xD6)
    val accentSoft = Color(0x2D, 0x28, 0x40)
    val accentText = Color(0xC5, 0xBC, 0xFF)
}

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
    private val pageHost = JPanel(BorderLayout())
    private val navButtons = mutableMapOf<MercuryPage, JButton>()

    init {
        background = MercuryTheme.background
        preferredSize = Dimension(390, 650)
        add(createNavigation(), BorderLayout.WEST)

        val content = JPanel(BorderLayout())
        content.background = MercuryTheme.background
        content.add(createHeader(), BorderLayout.NORTH)
        pageHost.background = MercuryTheme.background
        content.add(pageHost, BorderLayout.CENTER)
        add(content, BorderLayout.CENTER)

        showPage(MercuryPage.CHAT)
    }

    private fun createNavigation(): JPanel {
        val nav = JPanel()
        nav.layout = BoxLayout(nav, BoxLayout.Y_AXIS)
        nav.background = MercuryTheme.sidebar
        nav.border = BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 0, 1, MercuryTheme.border),
            BorderFactory.createEmptyBorder(14, 8, 12, 8)
        )
        nav.preferredSize = Dimension(58, 0)

        val brand = JLabel("M", SwingConstants.CENTER)
        brand.font = Font("Dialog", Font.BOLD, 18)
        brand.foreground = MercuryTheme.accentText
        brand.background = MercuryTheme.accentSoft
        brand.isOpaque = true
        brand.border = BorderFactory.createLineBorder(Color(0x47, 0x40, 0x62))
        brand.preferredSize = Dimension(34, 34)
        brand.maximumSize = Dimension(34, 34)
        nav.add(brand)
        nav.add(Box.createVerticalStrut(24))

        listOf(
            MercuryPage.CHAT to "◌",
            MercuryPage.ANALYZE to "⌕",
            MercuryPage.FIX to "⌁",
            MercuryPage.GENERATE to "</>",
            MercuryPage.CONTEXT to "▤"
        ).forEach { (page, icon) ->
            val button = navButton(icon, page)
            navButtons[page] = button
            nav.add(button)
            nav.add(Box.createVerticalStrut(7))
        }

        nav.add(Box.createVerticalGlue())
        val settings = navButton("⚙", MercuryPage.SETTINGS)
        navButtons[MercuryPage.SETTINGS] = settings
        nav.add(settings)
        nav.add(Box.createVerticalStrut(10))

        val language = JButton("RU")
        language.font = Font("Dialog", Font.BOLD, 10)
        language.foreground = MercuryTheme.accentText
        language.background = MercuryTheme.accentSoft
        language.isFocusPainted = false
        language.border = BorderFactory.createEmptyBorder(7, 8, 7, 8)
        language.toolTipText = "Переключить язык / Switch language"
        language.addActionListener {
            russian = !russian
            language.text = if (russian) "RU" else "EN"
            showPage(activePage)
        }
        nav.add(language)
        return nav
    }

    private fun navButton(label: String, page: MercuryPage): JButton {
        val button = JButton(label)
        button.font = Font("Dialog", Font.PLAIN, 15)
        button.foreground = MercuryTheme.muted
        button.background = MercuryTheme.sidebar
        button.isFocusPainted = false
        button.isBorderPainted = false
        button.preferredSize = Dimension(38, 36)
        button.maximumSize = Dimension(38, 36)
        button.toolTipText = pageTitle(page)
        button.addActionListener { showPage(page) }
        return button
    }

    private fun createHeader(): JPanel {
        val header = JPanel(BorderLayout())
        header.background = MercuryTheme.background
        header.border = BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, MercuryTheme.border),
            BorderFactory.createEmptyBorder(12, 15, 11, 12)
        )
        val title = JLabel("Mercury AI")
        title.font = Font("Dialog", Font.BOLD, 14)
        title.foreground = MercuryTheme.text
        val subtitle = JLabel(if (russian) "Ассистент разработчика" else "Developer assistant")
        subtitle.font = Font("Dialog", Font.PLAIN, 10)
        subtitle.foreground = MercuryTheme.muted
        val labels = JPanel()
        labels.layout = BoxLayout(labels, BoxLayout.Y_AXIS)
        labels.isOpaque = false
        labels.add(title)
        labels.add(Box.createVerticalStrut(3))
        labels.add(subtitle)
        header.add(labels, BorderLayout.WEST)
        val status = JLabel(if (russian) "● ПРЕДПРОСМОТР" else "● PREVIEW")
        status.font = Font("Dialog", Font.BOLD, 9)
        status.foreground = MercuryTheme.accentText
        header.add(status, BorderLayout.EAST)
        return header
    }

    private fun showPage(page: MercuryPage) {
        activePage = page
        navButtons.forEach { (key, button) ->
            button.background = if (key == page) MercuryTheme.accentSoft else MercuryTheme.sidebar
            button.foreground = if (key == page) MercuryTheme.accentText else MercuryTheme.muted
            button.isOpaque = key == page
        }
        pageHost.removeAll()
        pageHost.add(when (page) {
            MercuryPage.CHAT -> createChatPage()
            MercuryPage.ANALYZE -> createInfoPage(
                pageTitle(page),
                if (russian) "Изучение структуры, зависимостей и качества кода." else "Understand structure, dependencies and code quality.",
                if (russian) "Обзор проекта" else "Project overview",
                if (russian) "Здесь появится анализ модулей, архитектуры и потенциальных проблем проекта." else "Project modules, architecture and potential issues will be reviewed here."
            )
            MercuryPage.FIX -> createInfoPage(
                pageTitle(page),
                if (russian) "Проверяйте предлагаемые исправления перед применением." else "Review suggested fixes before applying changes.",
                if (russian) "Безопасное исправление" else "Safe fixes",
                if (russian) "Mercury покажет проблему и предложит diff. Изменения будут применяться только после вашего подтверждения." else "Mercury will explain the issue and prepare a diff. Changes will only be applied after your approval."
            )
            MercuryPage.GENERATE -> createInfoPage(
                pageTitle(page),
                if (russian) "Опишите задачу, а затем проверьте результат." else "Describe a task, then review the result.",
                if (russian) "Генерация кода" else "Code generation",
                if (russian) "Создание классов, функций, тестов и документации появится на следующем этапе." else "Class, function, test and documentation generation will be added in the next stage."
            )
            MercuryPage.CONTEXT -> createInfoPage(
                pageTitle(page),
                if (russian) "Файлы и информация, доступные Mercury." else "Files and information available to Mercury.",
                if (russian) "Контекст проекта" else "Project context",
                if (russian) "На следующем этапе Mercury научится безопасно читать структуру проекта и выбранные файлы." else "In the next stage, Mercury will safely read the project structure and selected files."
            )
            MercuryPage.SETTINGS -> createSettingsPage()
        }, BorderLayout.CENTER)
        pageHost.revalidate()
        pageHost.repaint()
    }

    private fun createChatPage(): JPanel {
        val root = JPanel(BorderLayout(0, 10))
        root.background = MercuryTheme.background
        root.border = BorderFactory.createEmptyBorder(12, 10, 10, 10)

        val top = JPanel(BorderLayout(6, 6))
        top.isOpaque = false
        val title = JLabel(if (russian) "Чаты" else "Chats")
        title.font = Font("Dialog", Font.BOLD, 16)
        title.foreground = MercuryTheme.text

        val chatPicker = JComboBox<String>()
        chatPicker.font = Font("Dialog", Font.PLAIN, 10)
        chatPicker.background = MercuryTheme.surface
        chatPicker.foreground = MercuryTheme.text
        chatPicker.maximumRowCount = 12

        val newChat = JButton("+")
        styleButton(newChat, secondary = true)
        newChat.toolTipText = if (russian) "Новый чат" else "New chat"
        val renameChat = JButton(if (russian) "Переим." else "Rename")
        styleButton(renameChat, secondary = true)
        val deleteChat = JButton(if (russian) "Удалить" else "Delete")
        styleButton(deleteChat, secondary = true)

        val titleRow = JPanel(BorderLayout(6, 0))
        titleRow.isOpaque = false
        titleRow.add(title, BorderLayout.WEST)
        titleRow.add(newChat, BorderLayout.EAST)

        val actions = JPanel(BorderLayout(5, 0))
        actions.isOpaque = false
        actions.add(chatPicker, BorderLayout.CENTER)
        val actionButtons = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0))
        actionButtons.isOpaque = false
        actionButtons.add(renameChat)
        actionButtons.add(deleteChat)
        actions.add(actionButtons, BorderLayout.EAST)

        val topContent = JPanel()
        topContent.layout = BoxLayout(topContent, BoxLayout.Y_AXIS)
        topContent.isOpaque = false
        topContent.add(titleRow)
        topContent.add(Box.createVerticalStrut(8))
        topContent.add(actions)
        top.add(topContent, BorderLayout.CENTER)

        val conversation = object : JPanel(), Scrollable {
            init {
                layout = BoxLayout(this, BoxLayout.Y_AXIS)
                background = MercuryTheme.background
                border = BorderFactory.createEmptyBorder(3, 0, 8, 0)
            }

            // Keep the message column exactly as wide as the visible viewport.
            // Without this, JScrollPane may retain the panel's preferred width
            // and clip the right side of message cards.
            override fun getPreferredScrollableViewportSize(): Dimension = preferredSize
            override fun getScrollableUnitIncrement(visibleRect: Rectangle, orientation: Int, direction: Int): Int = 16
            override fun getScrollableBlockIncrement(visibleRect: Rectangle, orientation: Int, direction: Int): Int =
                if (orientation == SwingConstants.VERTICAL) (visibleRect.height - 16).coerceAtLeast(16)
                else (visibleRect.width - 16).coerceAtLeast(16)
            override fun getScrollableTracksViewportWidth(): Boolean = true
            override fun getScrollableTracksViewportHeight(): Boolean = false
        }
        val scroll = JScrollPane(conversation)
        scroll.border = BorderFactory.createEmptyBorder()
        scroll.viewport.background = MercuryTheme.background
        scroll.horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER

        fun currentChat(): MercuryChatStore.Chat? = chatStore.activeChat()
        fun renderMessages() {
            conversation.removeAll()
            val chat = currentChat()
            if (chat != null) {
                chat.messages.forEach { message -> addMessage(conversation, message.author, message.text) }
            }
            conversation.revalidate()
            conversation.repaint()
            SwingUtilities.invokeLater { scroll.verticalScrollBar.value = scroll.verticalScrollBar.maximum }
        }
        scroll.viewport.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(event: ComponentEvent?) {
                SwingUtilities.invokeLater {
                    renderMessages()
                    conversation.revalidate()
                }
            }
        })

        fun refreshChatPicker() {
            val chats = chatStore.chats()
            chatPicker.removeAllItems()
            chats.forEach { chat -> chatPicker.addItem(chat.title) }
            val selectedIndex = chats.indexOfFirst { it.id == chatStore.activeChatId() }
            if (selectedIndex >= 0) chatPicker.selectedIndex = selectedIndex
            renameChat.isEnabled = chats.isNotEmpty()
            deleteChat.isEnabled = chats.size > 1
        }

        chatStore.ensureChat(
            if (russian) "Новый чат" else "New chat",
            if (russian) "Привет! Я Mercury — ассистент разработчика. Здесь будут храниться отдельные диалоги." else "Hi! I’m Mercury, your coding assistant. Your conversations will be stored separately here."
        )
        refreshChatPicker()
        renderMessages()

        chatPicker.addActionListener {
            val index = chatPicker.selectedIndex
            val chats = chatStore.chats()
            if (index in chats.indices) {
                chatStore.setActiveChat(chats[index].id)
                renderMessages()
            }
        }
        newChat.addActionListener {
            chatStore.createChat(
                if (russian) "Новый чат" else "New chat",
                if (russian) "Новый диалог создан. Чем займёмся?" else "A new conversation is ready. What would you like to work on?"
            )
            refreshChatPicker()
            renderMessages()
        }
        renameChat.addActionListener {
            val chat = currentChat() ?: return@addActionListener
            val newTitle = JOptionPane.showInputDialog(
                this,
                if (russian) "Название чата:" else "Chat name:",
                chat.title
            )?.trim()
            if (!newTitle.isNullOrEmpty()) {
                chatStore.renameChat(chat.id, newTitle)
                refreshChatPicker()
            }
        }
        deleteChat.addActionListener {
            val chat = currentChat() ?: return@addActionListener
            val answer = JOptionPane.showConfirmDialog(
                this,
                if (russian) "Удалить чат «${chat.title}»?" else "Delete chat “${chat.title}”?",
                if (russian) "Удаление чата" else "Delete chat",
                JOptionPane.YES_NO_OPTION
            )
            if (answer == JOptionPane.YES_OPTION) {
                chatStore.deleteChat(chat.id)
                refreshChatPicker()
                renderMessages()
            }
        }

        val bottom = JPanel()
        bottom.layout = BoxLayout(bottom, BoxLayout.Y_AXIS)
        bottom.isOpaque = false
        val context = JLabel(if (russian) "▣  Контекст проекта" else "▣  Project context")
        context.font = Font("Dialog", Font.PLAIN, 10)
        context.foreground = MercuryTheme.muted
        context.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(MercuryTheme.border),
            BorderFactory.createEmptyBorder(8, 9, 8, 9)
        )
        context.alignmentX = LEFT_ALIGNMENT
        bottom.add(context)
        bottom.add(Box.createVerticalStrut(8))

        val input = JTextField()
        input.font = Font("Dialog", Font.PLAIN, 12)
        input.foreground = MercuryTheme.text
        input.background = MercuryTheme.surface
        input.caretColor = MercuryTheme.text
        input.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Color(0x45, 0x40, 0x52)),
            BorderFactory.createEmptyBorder(9, 9, 9, 9)
        )
        input.toolTipText = if (russian) "Напишите сообщение Mercury AI..." else "Message Mercury AI..."
        val send = JButton(if (russian) "Отправить" else "Send")
        styleButton(send, secondary = false)

        fun sendMessage() {
            val value = input.text.trim()
            if (value.isEmpty()) return
            val chat = currentChat() ?: return
            chatStore.addMessage(chat.id, if (russian) "Вы" else "You", value)
            chatStore.addMessage(
                chat.id,
                "Mercury",
                if (russian) "Я получил ваше сообщение. Сейчас чат работает в демонстрационном режиме: ответы ИИ появятся после подключения провайдера на финальном этапе."
                else "I received your message. The chat is currently in demo mode; AI-generated replies will be available after provider integration in the final stage."
            )
            if (chat.title == (if (russian) "Новый чат" else "New chat")) {
                chatStore.renameChat(chat.id, value.take(28))
                refreshChatPicker()
            }
            renderMessages()
            input.text = ""
        }
        send.addActionListener { sendMessage() }
        input.addActionListener { sendMessage() }

        val inputRow = JPanel(BorderLayout(7, 0))
        inputRow.isOpaque = false
        inputRow.add(input, BorderLayout.CENTER)
        inputRow.add(send, BorderLayout.EAST)
        bottom.add(inputRow)
        bottom.add(Box.createVerticalStrut(7))
        val hint = JLabel(if (russian) "Enter — отправить · История сохраняется в проекте" else "Enter to send · Chats are saved with the project")
        hint.font = Font("Dialog", Font.PLAIN, 9)
        hint.foreground = MercuryTheme.muted
        bottom.add(hint)

        root.add(top, BorderLayout.NORTH)
        root.add(scroll, BorderLayout.CENTER)
        root.add(bottom, BorderLayout.SOUTH)
        return root
    }

    private fun addMessage(target: JPanel, author: String, message: String) {
        val isMercury = author == "Mercury"
        val row = JPanel(FlowLayout(if (isMercury) FlowLayout.LEFT else FlowLayout.RIGHT, 0, 0))
        row.background = MercuryTheme.background
        row.alignmentX = LEFT_ALIGNMENT
        row.maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)

        val card = JPanel(BorderLayout(0, 8))
        card.background = if (isMercury) MercuryTheme.surface else MercuryTheme.surfaceRaised
        card.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(if (isMercury) MercuryTheme.border else Color(0x4A, 0x40, 0x68)),
            BorderFactory.createEmptyBorder(10, 11, 10, 11)
        )
        card.preferredSize = Dimension(310, 100)
        card.maximumSize = Dimension(310, Int.MAX_VALUE)

        val header = JPanel(BorderLayout(8, 0))
        header.isOpaque = false
        val name = JLabel(author)
        name.font = Font("Dialog", Font.BOLD, 10)
        name.foreground = if (isMercury) MercuryTheme.accentText else MercuryTheme.text
        header.add(name, BorderLayout.WEST)

        val copy = JButton(if (russian) "Копировать" else "Copy")
        copy.font = Font("Dialog", Font.PLAIN, 9)
        copy.foreground = MercuryTheme.muted
        copy.background = card.background
        copy.isFocusPainted = false
        copy.border = BorderFactory.createEmptyBorder(2, 5, 2, 5)
        copy.addActionListener {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(message), null)
            copy.text = if (russian) "Скопировано" else "Copied"
        }
        header.add(copy, BorderLayout.EAST)

        val body = JEditorPane()
        body.contentType = "text/html"
        body.isEditable = false
        body.isFocusable = false
        body.isOpaque = false
        body.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true)
        body.font = Font("Dialog", Font.PLAIN, 11)
        body.foreground = MercuryTheme.text
        body.text = markdownToHtml(message)
        // Ask Swing's HTML renderer to lay out the message at the card's
        // actual content width, then use the measured height. A character-count
        // estimate clips long lines and mismeasures wrapped Markdown/code.
        body.setSize(Dimension(286, 1_000_000))
        val measuredHeight = body.preferredSize.height
        body.preferredSize = Dimension(286, maxOf(28, measuredHeight))

        card.add(header, BorderLayout.NORTH)
        card.add(body, BorderLayout.CENTER)
        row.add(card)
        target.add(row)
        target.add(Box.createVerticalStrut(9))
    }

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

        while (index < lines.size) {
            val line = lines[index]
            if (line.trimStart().startsWith("```")) {
                if (!inCode) {
                    closeList()
                    inCode = true
                    codeLanguage = line.trim().removePrefix("```").trim()
                    code.clear()
                } else {
                    val label = if (codeLanguage.isBlank()) "CODE" else escapeHtml(codeLanguage.uppercase())
                    output.append("<div style='margin:7px 0 3px 0;padding:4px 8px;background:#191722;color:#A99BF2;font-size:9px;font-weight:bold;'>")
                    output.append(label)
                    output.append("</div><pre style='margin:0 0 9px 0;padding:9px;background:#101219;color:#D9D5F5;border:1px solid #383342;font-family:monospace;font-size:10px;white-space:pre-wrap;'>")
                    output.append(escapeHtml(code.toString().trimEnd()))
                    output.append("</pre>")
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
                    val level = heading.groupValues[1].length
                    val size = when (level) { 1 -> 15; 2 -> 13; else -> 12 }
                    output.append("<div style='margin:7px 0 4px 0;color:#C5BCFF;font-size:")
                        .append(size).append("px;font-weight:bold;'>")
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
                    output.append("<div style='margin:5px 0;padding:5px 8px;border-left:3px solid #7666D6;color:#AEB2C0;background:#191722;'>")
                        .append(renderInlineMarkdown(trimmed.removePrefix("> "))).append("</div>")
                }
                trimmed == "---" || trimmed == "***" -> {
                    closeList()
                    output.append("<hr style='border:0;border-top:1px solid #383342;margin:7px 0;'>")
                }
                else -> {
                    closeList()
                    output.append("<div style='margin:2px 0;'>")
                        .append(renderInlineMarkdown(trimmed)).append("</div>")
                }
            }
            index++
        }

        if (inCode) {
            output.append("<pre style='margin:0 0 9px 0;padding:9px;background:#101219;color:#D9D5F5;border:1px solid #383342;font-family:monospace;font-size:10px;white-space:pre-wrap;'>")
            output.append(escapeHtml(code.toString().trimEnd()))
            output.append("</pre>")
        }
        closeList()
        return "<html><body style='margin:0;background:transparent;color:#E5E7EB;font-family:Dialog,Arial,sans-serif;font-size:11px;line-height:1.55;'>$output</body></html>"
    }

    private fun renderInlineMarkdown(value: String): String {
        var html = escapeHtml(value)
        html = Regex("\\*\\*(.+?)\\*\\*").replace(html, "<b>$1</b>")
        html = Regex("(?<!\\*)\\*([^*]+)\\*(?!\\*)").replace(html, "<i>$1</i>")
        html = Regex("`([^`]+)`").replace(html,
            "<code style='background:#302B3D;color:#D0C7FF;padding:2px 4px;font-family:monospace;'>$1</code>")
        return html
    }

    private fun escapeHtml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun createInfoPage(titleText: String, subtitleText: String, cardTitle: String, description: String): JPanel {
        val panel = JPanel()
        panel.layout = BoxLayout(panel, BoxLayout.Y_AXIS)
        panel.background = MercuryTheme.background
        panel.border = BorderFactory.createEmptyBorder(17, 14, 14, 14)
        val title = JLabel(titleText)
        title.font = Font("Dialog", Font.BOLD, 17)
        title.foreground = MercuryTheme.text
        val subtitle = JLabel("<html><div style='width:250px'>$subtitleText</div></html>")
        subtitle.font = Font("Dialog", Font.PLAIN, 10)
        subtitle.foreground = MercuryTheme.muted
        panel.add(title)
        panel.add(Box.createVerticalStrut(5))
        panel.add(subtitle)
        panel.add(Box.createVerticalStrut(18))
        panel.add(card(cardTitle, description))
        return panel
    }

    private fun createSettingsPage(): JPanel {
        val panel = JPanel()
        panel.layout = BoxLayout(panel, BoxLayout.Y_AXIS)
        panel.background = MercuryTheme.background
        panel.border = BorderFactory.createEmptyBorder(17, 14, 14, 14)
        val title = JLabel(if (russian) "Настройки" else "Settings")
        title.font = Font("Dialog", Font.BOLD, 17)
        title.foreground = MercuryTheme.text
        panel.add(title)
        panel.add(Box.createVerticalStrut(5))
        val subtitle = JLabel(if (russian) "Настройте работу Mercury в IDE." else "Control how Mercury works in your IDE.")
        subtitle.font = Font("Dialog", Font.PLAIN, 10)
        subtitle.foreground = MercuryTheme.muted
        panel.add(subtitle)
        panel.add(Box.createVerticalStrut(16))
        panel.add(card(if (russian) "Внешний вид и язык" else "Appearance and language",
            if (russian) "Тёмная тема активна. Переключение RU / EN находится в нижней части панели." else "Dark theme is active. Use the RU / EN switch at the bottom of the navigation bar."))
        panel.add(Box.createVerticalStrut(10))
        panel.add(card(if (russian) "ИИ-провайдер" else "AI provider",
            if (russian) "Не подключён. Интеграцию API оставляем на финальный этап разработки." else "Not connected. API integration is reserved for the final development stage."))
        return panel
    }

    private fun card(titleText: String, description: String): JPanel {
        val panel = JPanel()
        panel.layout = BoxLayout(panel, BoxLayout.Y_AXIS)
        panel.background = MercuryTheme.surface
        panel.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(MercuryTheme.border),
            BorderFactory.createEmptyBorder(12, 12, 12, 12)
        )
        val title = JLabel(titleText)
        title.font = Font("Dialog", Font.BOLD, 12)
        title.foreground = MercuryTheme.accentText
        val body = JLabel("<html><div style='width:260px; color:#A0A5B2'>$description</div></html>")
        body.font = Font("Dialog", Font.PLAIN, 10)
        panel.add(title)
        panel.add(Box.createVerticalStrut(8))
        panel.add(body)
        panel.alignmentX = LEFT_ALIGNMENT
        panel.maximumSize = Dimension(Int.MAX_VALUE, 180)
        return panel
    }

    private fun styleButton(button: JButton, secondary: Boolean) {
        button.font = Font("Dialog", Font.BOLD, 10)
        button.foreground = if (secondary) MercuryTheme.accentText else Color.WHITE
        button.background = if (secondary) MercuryTheme.surfaceRaised else MercuryTheme.accent
        button.isFocusPainted = false
        button.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(if (secondary) MercuryTheme.border else MercuryTheme.accent),
            BorderFactory.createEmptyBorder(7, 10, 7, 10)
        )
    }

    private fun pageTitle(page: MercuryPage): String = when (page) {
        MercuryPage.CHAT -> if (russian) "Чат" else "Chat"
        MercuryPage.ANALYZE -> if (russian) "Анализ" else "Analyze"
        MercuryPage.FIX -> if (russian) "Исправление" else "Fix"
        MercuryPage.GENERATE -> if (russian) "Генерация" else "Generate"
        MercuryPage.CONTEXT -> if (russian) "Контекст" else "Context"
        MercuryPage.SETTINGS -> if (russian) "Настройки" else "Settings"
    }
}
