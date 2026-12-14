package com.mercury.ai

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.wm.ToolWindowManager

internal enum class EditorCommand(val russianTitle: String, val englishTitle: String, val russianPrompt: String, val englishPrompt: String) {
    EXPLAIN("Объяснить код", "Explain code", "Объясни приложенный код и его назначение.", "Explain the attached code and what it does."),
    REVIEW("Найти потенциальные ошибки", "Find potential bugs", "Найди потенциальные ошибки в приложенном коде.", "Find potential bugs in the attached code."),
    TESTS("Написать тесты", "Write tests", "Напиши unit-тесты для приложенного кода.", "Write unit tests for the attached code."),
    REFACTOR("Предложить рефакторинг", "Suggest refactoring", "", "")
}

abstract class MercuryEditorAction internal constructor(private val command: EditorCommand) : AnAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        val project = event.project
        event.presentation.isEnabledAndVisible = project != null && event.getData(CommonDataKeys.EDITOR) != null
        event.presentation.text = if (project != null && MercurySettings.getInstance().russian) command.russianTitle else command.englishTitle
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val editor = event.getData(CommonDataKeys.EDITOR) ?: return
        val window = ToolWindowManager.getInstance(project).getToolWindow("Mercury AI") ?: return
        window.activate {
            (window.contentManager.selectedContent?.component as? MercuryChatPanel)?.runEditorAction(command, editor)
        }
    }

    class Explain : MercuryEditorAction(EditorCommand.EXPLAIN)
    class Review : MercuryEditorAction(EditorCommand.REVIEW)
    class Tests : MercuryEditorAction(EditorCommand.TESTS)
    class Refactor : MercuryEditorAction(EditorCommand.REFACTOR)
}
