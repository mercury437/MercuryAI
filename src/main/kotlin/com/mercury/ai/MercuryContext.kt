package com.mercury.ai

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import java.nio.file.FileSystems
import java.nio.file.Path
import java.util.Locale

internal enum class ContextMode { NONE, SELECTION, CURRENT_FILE, PROJECT_FILES, WHOLE_PROJECT }

internal data class ProjectContext(
    val attachments: List<ContextAttachment>,
    val exceedsLimit: Boolean
)

internal data class ContextAttachment(
    val path: String,
    val text: String,
    val truncated: Boolean = false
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

    fun capture(mode: ContextMode): List<ContextAttachment> {
        if (mode == ContextMode.NONE || mode == ContextMode.WHOLE_PROJECT) return emptyList()
        if (mode == ContextMode.PROJECT_FILES) return captureFiles()

        val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return emptyList()
        val path = fileDocuments.getFile(editor.document)?.let(::eligiblePath) ?: return emptyList()
        val text = when (mode) {
            ContextMode.SELECTION -> editor.selectionModel.selectedText
            else -> editor.document.immutableCharSequence.take(MAX_CHARS + 1).toString()
        } ?: return emptyList()
        return listOf(ContextAttachment(path, text.take(MAX_CHARS), text.length > MAX_CHARS))
    }

    fun captureProject(cancelled: () -> Boolean): ProjectContext {
        val attachments = mutableListOf<ContextAttachment>()
        var total = 0
        var tooLarge = false
        ReadAction.run<RuntimeException> {
            if (project.isDisposed) return@run
            ProjectFileIndex.getInstance(project).iterateContent { file ->
                if (cancelled()) return@iterateContent false
                val path = eligiblePath(file) ?: return@iterateContent true
                val document = fileDocuments.getDocument(file) ?: return@iterateContent true
                if (attachments.size == MAX_PROJECT_FILES || total + document.textLength > MAX_PROJECT_CHARS) {
                    tooLarge = true
                    return@iterateContent false
                }
                total += document.textLength
                attachments.add(ContextAttachment(path, document.text))
                true
            }
        }
        return ProjectContext(attachments.sortedBy { it.path }, tooLarge)
    }

    fun editTarget(): EditTarget? {
        val document = FileEditorManager.getInstance(project).selectedTextEditor?.document ?: return null
        val file = fileDocuments.getFile(document) ?: return null
        val path = eligiblePath(file) ?: return null
        if (!document.isWritable || !file.isWritable || document.textLength > MAX_CHARS) return null
        return EditTarget(file, document, ContextAttachment(path, document.text))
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
            path to doc
        }
        var remaining = MAX_CHARS
        eligible.forEachIndexed { index, (path, document) ->
            // Reserve a share for the other selected files and carry forward unused space.
            val share = remaining / (eligible.size - index)
            val chars = document.immutableCharSequence
            val text = chars.take(share).toString()
            attachments.add(ContextAttachment(path, text, chars.length > text.length))
            remaining -= text.length
        }
        return attachments
    }

    private fun relativePath(file: VirtualFile): String? {
        val root = ProjectFileIndex.getInstance(project).getContentRootForFile(file) ?: return null
        return VfsUtilCore.getRelativePath(file, root, '/')
    }

    private fun eligiblePath(file: VirtualFile): String? {
        if (!file.isValid || !file.isInLocalFileSystem || file.isDirectory || file.length > MAX_FILE_BYTES ||
            file.fileType.isBinary || FileTypeManager.getInstance().isFileIgnored(file)
        ) return null
        // Do not follow links outside the project or links whose labels hide sensitive files.
        if (file.canonicalFile != file) return null
        val path = relativePath(file) ?: return null
        return path.takeUnless { isExcludedPath(it, exclusions) }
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
        for ((index, text) in parts.withIndex()) {
            val label = if (parts.size == 1) attachment.path else "${attachment.path} (${index + 1}/${parts.size})"
            val cost = text.length + label.length + 32
            if (batches.isEmpty() || used + cost > MercuryContext.MAX_CHARS) {
                batches.add(mutableListOf())
                used = 0
            }
            batches.last().add(ContextAttachment(label, text))
            used += cost
        }
    }
    return batches
}
