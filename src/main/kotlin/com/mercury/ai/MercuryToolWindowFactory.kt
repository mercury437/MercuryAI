package com.mercury.ai

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import java.awt.BorderLayout
import java.awt.Dimension
import javax.swing.BorderFactory
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.JButton
import javax.swing.SwingConstants

class MercuryToolWindowFactory : ToolWindowFactory {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = MercuryChatPanel()
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        toolWindow.contentManager.addContent(content)
    }
}

private class MercuryChatPanel : JPanel(BorderLayout(8, 8)) {

    init {
        border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
        preferredSize = Dimension(340, 500)

        val header = JLabel("MERCURY AI", SwingConstants.LEFT)
        header.border = BorderFactory.createEmptyBorder(4, 2, 10, 2)
        add(header, BorderLayout.NORTH)

        val conversation = JTextArea().apply {
            isEditable = false
            lineWrap = true
            wrapStyleWord = true
            text = "Welcome to Mercury AI!\n\nYour coding assistant is ready.\n"
            border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
        }
        add(JScrollPane(conversation), BorderLayout.CENTER)

        val input = JTextField().apply {
            toolTipText = "Ask Mercury AI..."
        }
        val sendButton = JButton("Send").apply {
            addActionListener {
                val message = input.text.trim()
                if (message.isNotEmpty()) {
                    conversation.append("\nYou: $message\n")
                    conversation.append("Mercury: AI connection will be added in the next step.\n")
                    input.text = ""
                }
            }
        }

        val bottom = JPanel(BorderLayout(6, 0))
        bottom.add(input, BorderLayout.CENTER)
        bottom.add(sendButton, BorderLayout.EAST)
        add(bottom, BorderLayout.SOUTH)
    }
}
