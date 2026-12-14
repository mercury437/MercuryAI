package com.mercury.ai

import com.google.gson.JsonParser
import com.intellij.diff.DiffContentFactory
import com.intellij.diff.DiffManager
import com.intellij.diff.comparison.ComparisonManager
import com.intellij.diff.comparison.ComparisonPolicy
import com.intellij.diff.comparison.DiffTooBigException
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.openapi.progress.EmptyProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBScrollPane
import java.awt.BorderLayout
import java.awt.Dimension
import javax.swing.BoxLayout
import javax.swing.JCheckBox
import javax.swing.JLabel
import javax.swing.JPanel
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

internal data class FixHunk(val start: Int, val end: Int, val replacement: String, val firstLine: Int, val lastLine: Int)

internal fun applyFixHunks(original: String, hunks: List<FixHunk>): String = buildString {
    var offset = 0
    for (hunk in hunks) {
        append(original, offset, hunk.start)
        append(hunk.replacement)
        offset = hunk.end
    }
    append(original, offset, original.length)
}

internal fun fixHunks(original: String, replacement: String): List<FixHunk> {
    if (original == replacement) return emptyList()
    try {
        val fragments = ComparisonManager.getInstance().compareLines(
            original, replacement, ComparisonPolicy.DEFAULT, EmptyProgressIndicator()
        )
        val hunks = fragments.map {
            FixHunk(
                it.startOffset1, it.endOffset1, replacement.substring(it.startOffset2, it.endOffset2),
                it.startLine1 + 1, maxOf(it.startLine1 + 1, it.endLine1)
            )
        }
        if (applyFixHunks(original, hunks) == replacement) return hunks
    } catch (_: DiffTooBigException) {
        // A very large proposal can still be reviewed as one change.
    }
    return listOf(FixHunk(0, original.length, replacement, 1, original.count { it == '\n' } + 1))
}

internal class MercuryFixDialog(
    private val project: Project,
    private val target: EditTarget,
    replacement: String,
    titleText: String,
    private val currentText: String,
    private val proposedText: String,
    applyText: String,
    dismissText: String,
    private val russian: Boolean
) : DialogWrapper(project) {
    private val diff = DiffManager.getInstance().createRequestPanel(project, disposable, null)
    private val original = target.attachment.text
    private val hunks = fixHunks(original, replacement)
    private val choices = hunks.mapIndexed { index, hunk ->
        val range = if (hunk.firstLine == hunk.lastLine) "${hunk.firstLine}" else "${hunk.firstLine}–${hunk.lastLine}"
        JCheckBox(if (russian) "${index + 1}. Строки $range" else "${index + 1}. Lines $range", true)
    }
    private val panel = JPanel(BorderLayout(12, 0))

    val selectedReplacement: String
        get() = applyFixHunks(original, hunks.filterIndexed { index, _ -> choices[index].isSelected })

    init {
        title = titleText
        setOKButtonText(applyText)
        setCancelButtonText(dismissText)
        val help = JLabel(if (russian) "Фрагменты для применения" else "Hunks to apply")
        val list = JPanel()
        list.layout = BoxLayout(list, BoxLayout.Y_AXIS)
        choices.forEach { choice ->
            list.add(choice)
            choice.addActionListener { refreshDiff() }
        }
        val selection = JPanel(BorderLayout(0, 6)).apply {
            add(help, BorderLayout.NORTH)
            add(JBScrollPane(list), BorderLayout.CENTER)
        }
        panel.add(selection, BorderLayout.WEST)
        panel.add(diff.component, BorderLayout.CENTER)
        panel.preferredSize = Dimension(1050, 580)
        init()
        refreshDiff()
    }

    private fun refreshDiff() {
        val factory = DiffContentFactory.getInstance()
        diff.setRequest(
            SimpleDiffRequest(
                target.attachment.path,
                factory.create(project, original, target.file.fileType),
                factory.create(project, selectedReplacement, target.file.fileType),
                currentText, proposedText
            )
        )
        isOKActionEnabled = choices.any { it.isSelected }
    }

    override fun createCenterPanel(): JComponent = panel
}
