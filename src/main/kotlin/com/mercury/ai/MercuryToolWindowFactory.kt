package com.mercury.ai

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridLayout
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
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
        val panel = MercuryChatPanel()
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        toolWindow.contentManager.addContent(content)
    }
}

private class MercuryChatPanel : JPanel(BorderLayout()) {
    private var russian = true
    private var activePage = MercuryPage.CHAT
    private val chatHistory = mutableListOf<Pair<String, String>>()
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
        root.border = BorderFactory.createEmptyBorder(15, 14, 12, 14)

        val top = JPanel(BorderLayout())
        top.isOpaque = false
        val title = JLabel(if (russian) "Чат" else "Chat")
        title.font = Font("Dialog", Font.BOLD, 17)
        title.foreground = MercuryTheme.text
        val newChat = JButton("+")
        styleButton(newChat, secondary = true)
        newChat.toolTipText = if (russian) "Новый чат" else "New chat"
        top.add(title, BorderLayout.WEST)
        top.add(newChat, BorderLayout.EAST)

        val conversation = JPanel()
        conversation.layout = BoxLayout(conversation, BoxLayout.Y_AXIS)
        conversation.background = MercuryTheme.background
        conversation.border = BorderFactory.createEmptyBorder(3, 0, 8, 0)
        val scroll = JScrollPane(conversation)
        scroll.border = BorderFactory.createEmptyBorder()
        scroll.viewport.background = MercuryTheme.background
        scroll.horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER

        fun renderHistory() {
            conversation.removeAll()
            if (chatHistory.isEmpty()) {
                chatHistory.add("Mercury" to if (russian)
                    "Привет! Я Mercury — ассистент разработчика. Чат готов. Пока работает демонстрационный режим без подключения внешнего ИИ."
                else
                    "Hi! I’m Mercury, your coding assistant. The chat is ready. Demo mode is active; no external AI is connected yet.")
            }
            chatHistory.forEach { (author, message) -> addMessage(conversation, author, message) }
            conversation.revalidate()
            conversation.repaint()
        }
        renderHistory()
        newChat.addActionListener {
            chatHistory.clear()
            chatHistory.add("Mercury" to if (russian)
                "Новый чат создан. Чем займёмся?"
            else
                "A new chat is ready. What would you like to work on?")
            renderHistory()
            SwingUtilities.invokeLater { scroll.verticalScrollBar.value = scroll.verticalScrollBar.maximum }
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
            chatHistory.add((if (russian) "Вы" else "You") to value)
            chatHistory.add("Mercury" to if (russian)
                "Я получил ваше сообщение. Сейчас чат работает в демонстрационном режиме: ответы ИИ появятся после подключения провайдера на финальном этапе."
            else
                "I received your message. The chat is currently in demo mode; AI-generated replies will be available after provider integration in the final stage.")
            renderHistory()
            input.text = ""
            SwingUtilities.invokeLater { scroll.verticalScrollBar.value = scroll.verticalScrollBar.maximum }
        }
        send.addActionListener { sendMessage() }
        input.addActionListener { sendMessage() }

        val inputRow = JPanel(BorderLayout(7, 0))
        inputRow.isOpaque = false
        inputRow.add(input, BorderLayout.CENTER)
        inputRow.add(send, BorderLayout.EAST)
        bottom.add(inputRow)
        bottom.add(Box.createVerticalStrut(7))
        val hint = JLabel(if (russian) "Enter — отправить · Shift + Enter — новая строка" else "Enter to send · Shift + Enter for a new line")
        hint.font = Font("Dialog", Font.PLAIN, 9)
        hint.foreground = MercuryTheme.muted
        bottom.add(hint)

        root.add(top, BorderLayout.NORTH)
        root.add(scroll, BorderLayout.CENTER)
        root.add(bottom, BorderLayout.SOUTH)
        return root
    }

    private fun addMessage(target: JPanel, author: String, message: String) {
        val card = JPanel(BorderLayout(0, 5))
        card.background = MercuryTheme.surface
        card.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(MercuryTheme.border),
            BorderFactory.createEmptyBorder(9, 10, 9, 10)
        )
        card.alignmentX = LEFT_ALIGNMENT
        val name = JLabel(author)
        name.font = Font("Dialog", Font.BOLD, 10)
        name.foreground = if (author == "Mercury") MercuryTheme.accentText else MercuryTheme.text
        val body = JTextArea(message)
        body.font = Font("Dialog", Font.PLAIN, 11)
        body.foreground = MercuryTheme.text
        body.background = MercuryTheme.surface
        body.lineWrap = true
        body.wrapStyleWord = true
        body.isEditable = false
        body.isFocusable = false
        body.border = BorderFactory.createEmptyBorder()
        card.add(name, BorderLayout.NORTH)
        card.add(body, BorderLayout.CENTER)
        card.maximumSize = Dimension(Int.MAX_VALUE, 180)
        target.add(card)
        target.add(Box.createVerticalStrut(9))
    }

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
