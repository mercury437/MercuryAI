package com.mercury.ai

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import java.nio.file.FileSystems
import java.nio.file.Path
import java.util.Locale

internal enum class ContextMode { NONE, SELECTION, CURRENT_FILE, PROJECT_FILES, WHOLE_PROJECT }

internal enum class SkipReason { FILTERED, UNREADABLE, BUDGET, NOT_REVIEWED }

internal data class SkippedFile(val path: String, val reason: SkipReason)

internal data class ProjectContext(
    val attachments: List<ContextAttachment>,
    val skipped: List<SkippedFile>,
    val omittedSkipCount: Int
)

internal data class ContextAttachment(
    val path: String,
    val text: String,
    val truncated: Boolean = false,
    val fileUrl: String = "",
    val startOffset: Int = -1,
    val endOffset: Int = -1,
    val firstLine: Int = 1
)

internal data class EditTarget(
    val file: VirtualFile,
    val document: Document,
    val attachment: ContextAttachment
)

internal class MercuryContext(private val project: Project) {
    companion object {
        const val MAX_CHARS = 15_000
        const val MAX_FILES = 8
        private const val MAX_FILE_BYTES = 256L * 1024
        private const val MAX_PROJECT_CHARS = 180_000
        private const val MAX_PROJECT_FILES = 150
    }

    private val files = linkedSetOf<VirtualFile>()
    private val fileDocuments = FileDocumentManager.getInstance()
    @Volatile
    var exclusions: List<String> = emptyList()

    fun currentPath(): String? = FileEditorManager.getInstance(project).selectedTextEditor
        ?.document?.let(fileDocuments::getFile)?.let(::eligiblePath)

    fun add(selected: List<VirtualFile>): Int {
        var skipped = 0
        for (file in selected) {
            if (file in files) continue
            if (files.size == MAX_FILES || eligiblePath(file) == null) skipped++ else files.add(file)
        }
        return skipped
    }

    fun entries(): List<Pair<VirtualFile, String>> = files.map { file ->
        file to (relativePath(file) ?: file.name)
    }

    fun remove(file: VirtualFile) {
        files.remove(file)
    }

    fun capture(mode: ContextMode, editor: Editor? = currentEditor()): List<ContextAttachment> {
        if (mode == ContextMode.NONE || mode == ContextMode.WHOLE_PROJECT) return emptyList()
        if (mode == ContextMode.PROJECT_FILES) return captureFiles()
        if (editor == null || editor.isDisposed) return emptyList()
        val document = editor.document
        val file = fileDocuments.getFile(document) ?: return emptyList()
        val path = eligiblePath(file) ?: return emptyList()
        val selection = editor.selectionModel
        val range = if (mode == ContextMode.SELECTION) {
            if (!selection.hasSelection()) return emptyList()
            TextRange(selection.selectionStart, selection.selectionEnd)
        } else null
        return listOf(attachment(file, path, document, range, MAX_CHARS))
    }

    fun currentEditor(): Editor? = FileEditorManager.getInstance(project).selectedTextEditor

    fun captureForCommand(editor: Editor? = currentEditor()): List<ContextAttachment> {
        val mode = if (editor?.selectionModel?.hasSelection() == true) ContextMode.SELECTION else ContextMode.CURRENT_FILE
        return capture(mode, editor)
    }

    fun canResend(original: List<ContextAttachment>): Boolean = original.all { previous ->
        val file = VirtualFileManager.getInstance().findFileByUrl(previous.fileUrl)
        file != null && eligiblePath(file) == previous.path
    }

    fun refreshAttachments(original: List<ContextAttachment>): List<ContextAttachment>? {
        if (!canResend(original)) return null
        var remaining = MAX_CHARS
        return original.mapIndexed { index, previous ->
            val file = VirtualFileManager.getInstance().findFileByUrl(previous.fileUrl) ?: return null
            val doc = fileDocuments.getDocument(file) ?: return null
            val editor = currentEditor()?.takeIf { it.document == doc }
            val selection = editor?.selectionModel
            val range = if (previous.startOffset < 0) null else if (selection?.hasSelection() == true) {
                TextRange(selection.selectionStart, selection.selectionEnd)
            } else {
                if (previous.endOffset > doc.textLength || previous.endOffset <= previous.startOffset) return null
                TextRange(previous.startOffset, previous.endOffset)
            }
            val item = attachment(file, previous.path, doc, range, remaining / (original.size - index))
            remaining -= item.text.length
            item
        }
    }

    private fun attachment(file: VirtualFile, path: String, document: Document, range: TextRange?, limit: Int): ContextAttachment {
        val start = range?.startOffset ?: 0
        val end = range?.endOffset ?: document.textLength
        val text = document.immutableCharSequence.subSequence(start, minOf(end, start + limit)).toString()
        return ContextAttachment(path, text, end - start > text.length, file.url, range?.startOffset ?: -1, range?.endOffset ?: -1,
            document.getLineNumber(start) + 1)
    }

    fun captureProject(cancelled: () -> Boolean): ProjectContext {
        val attachments = mutableListOf<ContextAttachment>()
        val skipped = mutableListOf<SkippedFile>()
        var omitted = 0
        var total = 0
        fun skip(path: String, reason: SkipReason) {
            if (skipped.size < 500) skipped.add(SkippedFile(path, reason)) else omitted++
        }
        ReadAction.run<RuntimeException> {
            if (project.isDisposed) return@run
            ProjectFileIndex.getInstance(project).iterateContent { file ->
                if (cancelled()) return@iterateContent false
                if (file.isDirectory) return@iterateContent true
                val path = relativePath(file) ?: file.name
                if (eligiblePath(file) == null) {
                    skip(path, SkipReason.FILTERED)
                    return@iterateContent true
                }
                val document = fileDocuments.getDocument(file)
                if (document == null) {
                    skip(path, SkipReason.UNREADABLE)
                    return@iterateContent true
                }
                if (attachments.size == MAX_PROJECT_FILES || total + document.textLength > MAX_PROJECT_CHARS) {
                    skip(path, SkipReason.BUDGET)
                    return@iterateContent true
                }
                total += document.textLength
                attachments.add(ContextAttachment(path, document.text, fileUrl = file.url))
                true
            }
        }
        return ProjectContext(attachments.sortedBy { it.path }, skipped.sortedBy { it.path }, omitted)
    }

    fun editTarget(editor: Editor? = currentEditor()): EditTarget? {
        if (editor == null || editor.isDisposed) return null
        val file = fileDocuments.getFile(editor.document) ?: return null
        return editTarget(file)
    }

    fun editTarget(file: VirtualFile): EditTarget? {
        val document = fileDocuments.getDocument(file) ?: return null
        val path = eligiblePath(file) ?: return null
        if (!document.isWritable || !file.isWritable || document.textLength > MAX_CHARS) return null
        return EditTarget(file, document, ContextAttachment(path, document.text, fileUrl = file.url))
    }

    fun canApply(target: EditTarget): Boolean =
        eligiblePath(target.file) == target.attachment.path && target.file.isWritable &&
            target.document.isWritable && fileDocuments.getFile(target.document) == target.file &&
            target.document.immutableCharSequence.toString() == target.attachment.text

    private fun captureFiles(): List<ContextAttachment> {
        val attachments = mutableListOf<ContextAttachment>()
        val eligible = files.mapNotNull { file ->
            val path = eligiblePath(file) ?: return@mapNotNull null
            val doc = fileDocuments.getDocument(file) ?: return@mapNotNull null
            Triple(file, path, doc)
        }
        var remaining = MAX_CHARS
        eligible.forEachIndexed { index, (file, path, document) ->
            // Reserve a share for the other selected files and carry forward unused space.
            val share = remaining / (eligible.size - index)
            val item = attachment(file, path, document, null, share)
            attachments.add(item)
            remaining -= item.text.length
        }
        return attachments
    }

    private fun relativePath(file: VirtualFile): String? {
        val root = ProjectFileIndex.getInstance(project).getContentRootForFile(file) ?: return null
        return relativePath(file, root)
    }

    private fun relativePath(file: VirtualFile, root: VirtualFile): String? {
        val projectRelative = project.guessProjectDir()?.let { VfsUtilCore.getRelativePath(file, it, '/') }
        return projectRelative ?: VfsUtilCore.getRelativePath(file, root, '/')?.let { "${root.name}/$it" }
    }

    private fun eligiblePath(file: VirtualFile): String? {
        if (!file.isValid || !file.isInLocalFileSystem || file.isDirectory || file.length > MAX_FILE_BYTES ||
            file.fileType.isBinary || FileTypeManager.getInstance().isFileIgnored(file)
        ) return null
        // Do not follow links outside the project or links whose labels hide sensitive files.
        if (file.canonicalFile != file) return null
        val root = ProjectFileIndex.getInstance(project).getContentRootForFile(file) ?: return null
        val path = relativePath(file, root) ?: return null
        val rootRelative = VfsUtilCore.getRelativePath(file, root, '/') ?: return null
        return path.takeUnless {
            isExcludedPath(it, exclusions) || (rootRelative != it && isExcludedPath(rootRelative, exclusions))
        }
    }

}

internal fun isExcludedPath(path: String, exclusions: List<String>): Boolean {
    val lower = path.lowercase(Locale.ROOT)
    val entries = lower.split('/')
    val name = entries.last()
    if (entries.any { it in setOf(".git", ".idea", ".ssh", ".aws", ".gnupg", ".venv", "node_modules") }) return true
    if (name.startsWith(".env") || name.startsWith("id_rsa") || name.startsWith("id_ed25519")) return true
    if (name in setOf(".npmrc", ".pypirc", ".netrc", "credentials", "credentials.json", "secrets.json")) return true
    if (listOf(".pem", ".key", ".p12", ".pfx", ".keystore", ".kdbx").any(name::endsWith)) return true
    val relative = Path.of(path)
    return exclusions.any { expression ->
        fun matches(glob: String): Boolean =
            FileSystems.getDefault().getPathMatcher("glob:$glob").matches(relative)
        matches(expression) || (expression.startsWith("**/") && matches(expression.removePrefix("**/")))
    }
}

internal fun invalidContextGlob(expressions: List<String>): String? = expressions.firstOrNull {
    runCatching { isExcludedPath("main.py", listOf(it)) }.isFailure
}

internal fun batchProjectContext(attachments: List<ContextAttachment>): List<List<ContextAttachment>> {
    val batches = mutableListOf<MutableList<ContextAttachment>>()
    var used = 0
    val partLimit = MercuryContext.MAX_CHARS - 256
    for (attachment in attachments) {
        val parts = attachment.text.chunked(partLimit).ifEmpty { listOf("") }
        var firstLine = attachment.firstLine
        for (text in parts) {
            val cost = text.length + attachment.path.length + 32
            if (batches.isEmpty() || used + cost > MercuryContext.MAX_CHARS) {
                batches.add(mutableListOf())
                used = 0
            }
            batches.last().add(attachment.copy(text = text, firstLine = firstLine))
            firstLine += text.count { it == '\n' }
            used += cost
        }
    }
    return batches
}
