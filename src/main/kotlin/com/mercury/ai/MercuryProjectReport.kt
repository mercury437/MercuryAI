package com.mercury.ai

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.ui.components.JBScrollPane
import java.awt.BorderLayout
import java.awt.Dimension
import javax.swing.DefaultListCellRenderer
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.JTabbedPane
import javax.swing.JTextArea
import javax.swing.ListSelectionModel

internal enum class FindingPriority { CRITICAL, HIGH, MEDIUM, LOW }

internal data class ProjectFinding(
    val priority: FindingPriority,
    val path: String,
    val fileUrl: String,
    val line: Int,
    val title: String,
    val detail: String
)

internal fun parseProjectFindings(answer: String, sources: List<ContextAttachment>): List<ProjectFinding>? {
    val body = answer.trim().removePrefix("```json").removeSuffix("```").trim()
    val root = runCatching { JsonParser.parseString(body) }.getOrNull() ?: return null
    if (!root.isJsonObject) return null
    val entries = root.asJsonObject.get("findings")?.takeIf(JsonElement::isJsonArray)?.asJsonArray ?: return null
    return entries.take(40).mapNotNull { item ->
        if (!item.isJsonObject) return@mapNotNull null
        val finding = item.asJsonObject
        fun string(name: String): String? =
            finding.get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
        val path = string("path") ?: return@mapNotNull null
        val line = finding.get("line")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.asString?.toIntOrNull() ?: return@mapNotNull null
        val source = sources.firstOrNull {
            it.path == path && it.fileUrl.isNotBlank() && line in it.firstLine..(it.firstLine + it.text.count { char -> char == '\n' })
        } ?: return@mapNotNull null
        val priority = FindingPriority.entries.firstOrNull { it.name.equals(string("priority"), true) } ?: return@mapNotNull null
        val title = string("title")?.trim()?.take(160)?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
        val detail = string("detail")?.trim()?.take(2000).orEmpty()
        ProjectFinding(priority, path, source.fileUrl, line, title, detail)
    }
}

internal fun sortedFindings(findings: List<ProjectFinding>): List<ProjectFinding> =
    findings.sortedWith(compareBy(ProjectFinding::priority, ProjectFinding::path, ProjectFinding::line, ProjectFinding::title))
        .distinctBy { listOf(it.fileUrl, it.line.toString(), it.title.lowercase()) }

internal class MercuryProjectReport(
    private val project: Project,
    report: List<ProjectFinding>,
    private val scanned: Int,
    private val skipped: List<SkippedFile>,
    private val omitted: Int,
    private val russian: Boolean
) : DialogWrapper(project) {
    private val findings = sortedFindings(report)
    private val list = JList(findings.toTypedArray())
    private val openFile = MercuryButton(tr("Перейти к строке", "Go to line"), null, MercuryButton.Kind.PRIMARY)
    private val preview = JTextArea(8, 52).apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        useMercuryColors()
    }

    private fun tr(ru: String, en: String): String = if (russian) ru else en

    init {
        title = tr("Отчёт по проекту", "Project report")
        setOKButtonText(tr("Закрыть", "Close"))
        list.selectionMode = ListSelectionModel.SINGLE_SELECTION
        list.accessibleContext.accessibleName = tr("Находки", "Findings")
        list.cellRenderer = object : DefaultListCellRenderer() {
            override fun getListCellRendererComponent(
                list: JList<*>?, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean
            ): java.awt.Component {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)
                if (value is ProjectFinding) {
                    text = "${priorityLabel(value.priority)}  ·  ${value.path}:${value.line}  ·  ${value.title}"
                    foreground = when (value.priority) {
                        FindingPriority.CRITICAL, FindingPriority.HIGH -> MercuryTheme.danger
                        FindingPriority.MEDIUM -> MercuryTheme.mercury
                        FindingPriority.LOW -> MercuryTheme.text
                    }
                    background = if (isSelected) MercuryTheme.mercurySoft else MercuryTheme.inputFill
                }
                return this
            }
        }
        list.addListSelectionListener {
            val selected = list.selectedValue
            preview.text = selected?.detail.orEmpty()
            preview.caretPosition = 0
            openFile.isEnabled = selected != null
        }
        openFile.action = {
            val finding = list.selectedValue
            val file = finding?.let { VirtualFileManager.getInstance().findFileByUrl(it.fileUrl) }
            if (finding != null && file?.isValid == true) {
                close(OK_EXIT_CODE)
                OpenFileDescriptor(project, file, finding.line - 1, 0).navigate(true)
            } else {
                preview.text = tr("Файл больше недоступен.", "This file is no longer available.")
            }
        }
        openFile.isEnabled = findings.isNotEmpty()
        if (findings.isNotEmpty()) list.selectedIndex = 0
        init()
    }

    override fun createActions(): Array<javax.swing.Action> = arrayOf(okAction)

    override fun createCenterPanel(): JComponent {
        val skippedText = skipped.joinToString("\n") { "${it.path}  ·  ${skipLabel(it.reason)}" }
        val suffix = if (omitted == 0) "" else tr("\n… и ещё $omitted", "\n… plus $omitted more")
        val skipPanel = JTextArea((skippedText + suffix).ifBlank { tr("Нет пропущенных файлов в области проекта.", "No files skipped within project content.") }).apply {
            isEditable = false
            useMercuryColors()
        }
        val findingPanel = JPanel(BorderLayout(0, 7)).apply {
            add(
                if (findings.isEmpty()) JLabel(tr("Провайдер не вернул подтверждённых находок.", "The provider returned no valid findings."))
                else JBScrollPane(list), BorderLayout.CENTER
            )
            add(vstack(6, JBScrollPane(preview), openFile), BorderLayout.SOUTH)
        }
        return JPanel(BorderLayout(0, 8)).apply {
            preferredSize = Dimension(790, 510)
            add(JLabel(tr("Проверено файлов: $scanned · Находки: ${findings.size}", "Files reviewed: $scanned · Findings: ${findings.size}")), BorderLayout.NORTH)
            add(JTabbedPane().apply {
                addTab(tr("Находки", "Findings"), findingPanel)
                addTab(tr("Пропущено: ${skipped.size + omitted}", "Skipped: ${skipped.size + omitted}"), JBScrollPane(skipPanel))
            }, BorderLayout.CENTER)
        }
    }

    private fun priorityLabel(priority: FindingPriority): String = when (priority) {
        FindingPriority.CRITICAL -> tr("Критичная", "Critical")
        FindingPriority.HIGH -> tr("Высокая", "High")
        FindingPriority.MEDIUM -> tr("Средняя", "Medium")
        FindingPriority.LOW -> tr("Низкая", "Low")
    }

    private fun skipLabel(reason: SkipReason): String = when (reason) {
        SkipReason.FILTERED -> tr("Исключён, двоичный, слишком большой или ссылка", "Excluded, binary, oversized, or a link")
        SkipReason.UNREADABLE -> tr("Не удалось прочитать", "Unreadable")
        SkipReason.BUDGET -> tr("Лимит файлов или размера", "Project file or size limit")
        SkipReason.NOT_REVIEWED -> tr("Анализ не завершён", "Analysis incomplete")
    }
}
