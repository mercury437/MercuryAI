package com.mercury.ai

import com.google.gson.JsonParser
import com.intellij.diff.DiffContentFactory
import com.intellij.diff.DiffManager
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import java.awt.Dimension
import javax.swing.JComponent

internal fun parseReplacement(response: String): String? {
    val source = response.trim()
    val json = if (source.startsWith("```json\n") && source.endsWith("\n```")) {
        source.removePrefix("```json\n").removeSuffix("\n```")
    } else {
        source
    }
    return runCatching {
        val fields = JsonParser.parseString(json).asJsonObject
        val replacement = fields["replacement"]
        if (fields.size() == 1 && replacement?.isJsonPrimitive == true && replacement.asJsonPrimitive.isString) {
            replacement.asString.replace("\r\n", "\n").replace('\r', '\n').takeUnless { '\u0000' in it }
        } else {
            null
        }
    }.getOrNull()
}

internal class MercuryFixDialog(
    project: Project,
    target: EditTarget,
    replacement: String,
    titleText: String,
    currentText: String,
    proposedText: String,
    applyText: String,
    dismissText: String
) : DialogWrapper(project) {
    private val diff = DiffManager.getInstance().createRequestPanel(project, disposable, null)

    init {
        title = titleText
        setOKButtonText(applyText)
        setCancelButtonText(dismissText)
        val factory = DiffContentFactory.getInstance()
        diff.setRequest(
            SimpleDiffRequest(
                target.attachment.path,
                factory.create(project, target.attachment.text, target.file.fileType),
                factory.create(project, replacement, target.file.fileType),
                currentText,
                proposedText
            )
        )
        init()
    }

    override fun createCenterPanel(): JComponent = diff.component.apply {
        preferredSize = Dimension(970, 580)
    }
}
