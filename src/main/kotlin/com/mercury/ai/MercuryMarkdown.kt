package com.mercury.ai

import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.editor.colors.EditorColorsManager
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Node
import org.commonmark.parser.Parser
import org.commonmark.renderer.NodeRenderer
import org.commonmark.renderer.html.HtmlRenderer

internal data class RenderedMarkdown(val html: String, val codeBlocks: List<String>)

internal object MercuryMarkdown {
    private val extensions = listOf(TablesExtension.create(), StrikethroughExtension.create())
    private val parser = Parser.builder().extensions(extensions).build()
    private val extensionAliases = mapOf(
        "python" to "py", "python3" to "py", "kotlin" to "kt", "javascript" to "js",
        "typescript" to "ts", "bash" to "sh", "shell" to "sh", "markdown" to "md",
        "yaml" to "yml", "c++" to "cpp", "csharp" to "cs"
    )

    fun render(markdown: String, project: Project): RenderedMarkdown {
        val codeBlocks = mutableListOf<String>()
        val renderer = HtmlRenderer.builder()
            .extensions(extensions)
            .escapeHtml(true)
            .sanitizeUrls(true)
            .nodeRendererFactory { context ->
                object : NodeRenderer {
                    override fun getNodeTypes(): Set<Class<out Node>> =
                        setOf(FencedCodeBlock::class.java, IndentedCodeBlock::class.java, Image::class.java)

                    override fun render(node: Node) {
                        val writer = context.writer
                        if (node is Image) {
                            // Swing would fetch image URLs while displaying provider output.
                            var child = node.firstChild
                            while (child != null) {
                                context.render(child)
                                child = child.next
                            }
                            return
                        }
                        val code = if (node is FencedCodeBlock) node.literal else (node as IndentedCodeBlock).literal
                        val language = (node as? FencedCodeBlock)?.info.orEmpty().trim().substringBefore(' ').lowercase()
                        codeBlocks.add(code.removeSuffix("\n"))
                        if (language.isNotBlank()) {
                            writer.tag("div", mapOf("class" to "language"))
                            writer.text(language.uppercase())
                            writer.tag("/div")
                        }
                        writer.tag("pre")
                        writer.raw(highlight(code, language, project))
                        writer.tag("/pre")
                    }
                }
            }.build()
        val content = renderer.render(parser.parse(markdown))
        val html = """
            <html><head><style>
            body { color:#E8EAF0; font-size:12px; font-family:Dialog; margin:0; }
            p { margin:3px 0 7px 0; } h1,h2,h3 { color:#F2EFFF; margin:8px 0 5px 0; }
            blockquote { color:#A0A9BF; margin:5px 0; padding:4px 8px; background:#151923; }
            code { color:#D5C9FF; font-family:monospace; background:#24283A; }
            pre { color:#E8EAF0; font-family:monospace; padding:8px; margin:0 0 8px 0; background:#11141C; }
            .language { color:#B6A9FF; background:#202438; font-size:9px; padding:4px 8px; }
            table { border:1px solid #444B62; } th,td { padding:3px 6px; border:1px solid #444B62; }
            a { color:#BAAFFF; }
            </style></head><body>$content</body></html>
        """.trimIndent()
        return RenderedMarkdown(html, codeBlocks)
    }

    private fun highlight(code: String, language: String, project: Project): String {
        if (language.isBlank() || code.length > 30_000) return escapeHtml(code)
        val type = FileTypeManager.getInstance().getFileTypeByExtension(extensionAliases[language] ?: language)
        val highlighter = SyntaxHighlighterFactory.getSyntaxHighlighter(type, project, null) ?: return escapeHtml(code)
        val scheme = EditorColorsManager.getInstance().getScheme("Darcula")
            ?: EditorColorsManager.getInstance().globalScheme
        val lexer = highlighter.highlightingLexer
        lexer.start(code)
        return buildString {
            while (lexer.tokenType != null) {
                val token = escapeHtml(code.substring(lexer.tokenStart, lexer.tokenEnd))
                val color = highlighter.getTokenHighlights(lexer.tokenType).reversed()
                    .firstNotNullOfOrNull { scheme.getAttributes(it)?.foregroundColor }
                if (color == null) append(token) else {
                    append("<span style='color:#%06X'>".format(color.rgb and 0xFFFFFF))
                    append(token)
                    append("</span>")
                }
                lexer.advance()
            }
        }
    }
}

internal fun escapeHtml(value: String): String = value
    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
