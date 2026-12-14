package com.mercury.ai

import com.intellij.openapi.application.ApplicationManager
import com.intellij.util.ui.GraphicsUtil
import com.intellij.util.ui.JBUI
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import java.awt.LayoutManager
import java.awt.Rectangle
import java.awt.event.ActionEvent
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.geom.Arc2D
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import javax.accessibility.Accessible
import javax.accessibility.AccessibleContext
import javax.accessibility.AccessibleRole
import javax.swing.AbstractAction
import javax.swing.DefaultListCellRenderer
import javax.swing.Icon
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.KeyStroke
import javax.swing.JButton
import javax.swing.JList
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.plaf.basic.BasicArrowButton
import javax.swing.plaf.basic.BasicComboBoxUI
import javax.swing.text.JTextComponent
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// ------------------------------------------------------------------------------------
// Icons
// ------------------------------------------------------------------------------------

internal enum class Glyph { CHAT, SCAN, WRENCH, CODE, DOC, GEAR, PLUS, SEND, STOP, FOLDER, CHEVRON, BRAND }

/** Line icons drawn on a 24x24 grid with Java2D, so they scale with the IDE and take any color. */
internal class GlyphIcon(
    private val glyph: Glyph,
    private val size: Int,
    private val color: Color
) : Icon {
    override fun getIconWidth(): Int = JBUI.scale(size)
    override fun getIconHeight(): Int = JBUI.scale(size)

    override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
        val g2 = g.create() as Graphics2D
        try {
            GraphicsUtil.setupAAPainting(g2)
            val px = JBUI.scale(size)
            g2.translate(x, y)
            val s = px / 24.0
            g2.scale(s, s)
            g2.color = color
            g2.stroke = BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            draw(g2)
        } finally {
            g2.dispose()
        }
    }

    private fun line(g: Graphics2D, x1: Double, y1: Double, x2: Double, y2: Double) {
        g.draw(Line2D.Double(x1, y1, x2, y2))
    }

    private fun draw(g: Graphics2D) {
        when (glyph) {
            Glyph.CHAT -> {
                g.draw(RoundRectangle2D.Double(3.0, 4.0, 18.0, 13.0, 7.0, 7.0))
                val tail = Path2D.Double()
                tail.moveTo(8.0, 17.0)
                tail.lineTo(8.0, 21.0)
                tail.lineTo(12.5, 17.0)
                g.draw(tail)
                line(g, 8.0, 9.5, 16.0, 9.5)
                line(g, 8.0, 12.5, 13.0, 12.5)
            }
            Glyph.SCAN -> {
                val p = Path2D.Double()
                p.moveTo(3.5, 8.5); p.lineTo(3.5, 5.5); p.quadTo(3.5, 3.5, 5.5, 3.5); p.lineTo(8.5, 3.5)
                p.moveTo(15.5, 3.5); p.lineTo(18.5, 3.5); p.quadTo(20.5, 3.5, 20.5, 5.5); p.lineTo(20.5, 8.5)
                p.moveTo(20.5, 15.5); p.lineTo(20.5, 18.5); p.quadTo(20.5, 20.5, 18.5, 20.5); p.lineTo(15.5, 20.5)
                p.moveTo(8.5, 20.5); p.lineTo(5.5, 20.5); p.quadTo(3.5, 20.5, 3.5, 18.5); p.lineTo(3.5, 15.5)
                g.draw(p)
                line(g, 12.0, 9.5, 12.0, 14.5)
                line(g, 9.5, 12.0, 14.5, 12.0)
            }
            Glyph.WRENCH -> {
                line(g, 4.5, 19.5, 12.9, 11.1)
                g.draw(Arc2D.Double(11.5, 3.0, 9.5, 9.5, 100.0, 270.0, Arc2D.OPEN))
            }
            Glyph.CODE -> {
                val l = Path2D.Double()
                l.moveTo(8.0, 7.0); l.lineTo(3.0, 12.0); l.lineTo(8.0, 17.0)
                l.moveTo(16.0, 7.0); l.lineTo(21.0, 12.0); l.lineTo(16.0, 17.0)
                g.draw(l)
                line(g, 14.0, 5.0, 10.0, 19.0)
            }
            Glyph.DOC -> {
                g.draw(RoundRectangle2D.Double(5.0, 3.0, 14.0, 18.0, 3.0, 3.0))
                line(g, 8.5, 9.5, 15.5, 9.5)
                line(g, 8.5, 13.0, 15.5, 13.0)
                line(g, 8.5, 16.5, 12.5, 16.5)
            }
            Glyph.GEAR -> {
                g.draw(Ellipse2D.Double(5.8, 5.8, 12.4, 12.4))
                g.draw(Ellipse2D.Double(9.4, 9.4, 5.2, 5.2))
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    line(g, 12 + cos(a) * 6.2, 12 + sin(a) * 6.2, 12 + cos(a) * 9.0, 12 + sin(a) * 9.0)
                }
            }
            Glyph.PLUS -> {
                line(g, 12.0, 5.0, 12.0, 19.0)
                line(g, 5.0, 12.0, 19.0, 12.0)
            }
            Glyph.SEND -> {
                val p = Path2D.Double()
                p.moveTo(21.0, 3.0); p.lineTo(14.0, 21.0); p.lineTo(10.5, 13.5); p.lineTo(3.0, 10.0); p.closePath()
                g.draw(p)
                line(g, 21.0, 3.0, 10.5, 13.5)
            }
            Glyph.STOP -> g.fill(RoundRectangle2D.Double(6.0, 6.0, 12.0, 12.0, 3.0, 3.0))
            Glyph.FOLDER -> {
                val p = Path2D.Double()
                p.moveTo(3.0, 6.5); p.lineTo(9.0, 6.5); p.lineTo(11.0, 9.0); p.lineTo(21.0, 9.0)
                p.lineTo(21.0, 18.5); p.lineTo(3.0, 18.5); p.closePath()
                g.draw(p)
            }
            Glyph.CHEVRON -> {
                val p = Path2D.Double()
                p.moveTo(7.0, 10.0); p.lineTo(12.0, 15.0); p.lineTo(17.0, 10.0)
                g.draw(p)
            }
            Glyph.BRAND -> {
                // Flat geometric mark built from simple segments (approximation of the kit's mark).
                val shape = Path2D.Double(Path2D.WIND_EVEN_ODD)
                shape.moveTo(4.0, 4.0); shape.lineTo(20.0, 4.0); shape.lineTo(20.0, 10.0)
                shape.lineTo(14.0, 10.0); shape.lineTo(14.0, 20.0); shape.lineTo(4.0, 20.0); shape.closePath()
                shape.moveTo(8.0, 12.5); shape.lineTo(10.5, 12.5); shape.lineTo(10.5, 15.5)
                shape.lineTo(8.0, 15.5); shape.closePath()
                g.fill(shape)
            }
        }
    }
}

internal class DotIcon(private val color: Color, private val diameter: Int = 7) : Icon {
    override fun getIconWidth(): Int = JBUI.scale(diameter)
    override fun getIconHeight(): Int = JBUI.scale(diameter)

    override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
        val g2 = g.create() as Graphics2D
        try {
            GraphicsUtil.setupAAPainting(g2)
            g2.color = color
            val d = JBUI.scale(diameter).toDouble()
            g2.fill(Ellipse2D.Double(x.toDouble(), y.toDouble(), d, d))
        } finally {
            g2.dispose()
        }
    }
}

// ------------------------------------------------------------------------------------
// Containers
// ------------------------------------------------------------------------------------

/** Panel with a rounded fill and a 1px rounded border. */
internal class RoundedPanel(
    var fill: Color?,
    var line: Color?,
    private val arc: Int,
    layout: LayoutManager = BorderLayout()
) : JPanel(layout) {
    init {
        isOpaque = false
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            GraphicsUtil.setupAAPainting(g2)
            val a = minOf(JBUI.scale(arc), minOf(width, height)).toDouble()
            val shape = RoundRectangle2D.Double(0.5, 0.5, width - 1.0, height - 1.0, a, a)
            fill?.let { g2.color = it; g2.fill(shape) }
            line?.let { g2.color = it; g2.draw(shape) }
        } finally {
            g2.dispose()
        }
        super.paintComponent(g)
    }
}

/** Stacks components vertically at full width; each keeps its preferred height. */
internal fun vstack(gap: Int, vararg items: Component): JPanel {
    val panel = JPanel(GridBagLayout())
    panel.isOpaque = false
    items.forEachIndexed { index, component ->
        val c = GridBagConstraints()
        c.gridx = 0
        c.gridy = index
        c.weightx = 1.0
        c.fill = GridBagConstraints.HORIZONTAL
        c.anchor = GridBagConstraints.NORTH
        c.insets = Insets(if (index == 0) 0 else JBUI.scale(gap), 0, 0, 0)
        panel.add(component, c)
    }
    val filler = GridBagConstraints()
    filler.gridx = 0
    filler.gridy = items.size
    filler.weighty = 1.0
    filler.fill = GridBagConstraints.BOTH
    panel.add(JPanel().also { it.isOpaque = false }, filler)
    return panel
}

/** Keeps a component at its preferred size, centered, inside a stretching parent slot. */
internal fun centered(component: Component): JPanel {
    val panel = JPanel(GridBagLayout())
    panel.isOpaque = false
    panel.add(component)
    return panel
}

internal fun divider(): JPanel {
    val d = JPanel()
    d.background = MercuryTheme.border
    d.preferredSize = Dimension(1, 1)
    d.minimumSize = Dimension(1, 1)
    return d
}

internal fun brandTile(size: Int, arc: Int = 10): RoundedPanel {
    val tile = RoundedPanel(MercuryTheme.mercurySoft, MercuryTheme.mercuryLine, arc, BorderLayout())
    val d = Dimension(JBUI.scale(size), JBUI.scale(size))
    tile.preferredSize = d
    tile.minimumSize = d
    tile.maximumSize = d
    tile.add(
        JLabel(GlyphIcon(Glyph.BRAND, (size * 0.56).toInt(), MercuryTheme.mercury), SwingConstants.CENTER),
        BorderLayout.CENTER
    )
    return tile
}

internal fun pill(text: String, dotColor: Color?, fill: Color?, line: Color?, textColor: Color): RoundedPanel {
    val panel = RoundedPanel(fill, line, 999)
    val label = JLabel(text, dotColor?.let { DotIcon(it) }, SwingConstants.LEFT)
    label.font = MercuryTheme.font(10.5f)
    label.foreground = textColor
    label.iconTextGap = JBUI.scale(6)
    label.border = JBUI.Borders.empty(3, 10, 3, 10)
    panel.add(label, BorderLayout.CENTER)
    return panel
}

/** Status pill from the kit: Connected / Needs review / Idle / Error. */
internal fun statusPill(text: String, color: Color): RoundedPanel =
    pill(text, null, MercuryTheme.alpha(color, 28), MercuryTheme.alpha(color, 110), color)

// ------------------------------------------------------------------------------------
// Button
// ------------------------------------------------------------------------------------

internal class MercuryButton(
    label: String? = null,
    glyph: Glyph? = null,
    private val kind: Kind = Kind.SECONDARY,
    private val glyphSize: Int = 16
) : JComponent(), Accessible {
    enum class Kind { PRIMARY, SECONDARY, GHOST, CHIP, NAV }

    var label: String? = label
        set(value) {
            field = value
            revalidate()
            repaint()
        }
    var glyph: Glyph? = glyph
        set(value) {
            field = value
            revalidate()
            repaint()
        }
    var selected: Boolean = false
        set(value) {
            field = value
            repaint()
        }
    var action: () -> Unit = {}
    var forcedSize: Dimension? = null
    var textColor: Color? = null
    private var hover = false

    init {
        isOpaque = false
        isFocusable = true
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "mercury-activate")
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "mercury-activate")
        actionMap.put("mercury-activate", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) {
                if (isEnabled) action()
            }
        })
        addFocusListener(object : FocusAdapter() {
            override fun focusGained(e: FocusEvent) = repaint()
            override fun focusLost(e: FocusEvent) = repaint()
        })
        font = MercuryTheme.font(12f, if (kind == Kind.PRIMARY || kind == Kind.NAV) Font.BOLD else Font.PLAIN)
        addMouseListener(object : MouseAdapter() {
            override fun mouseEntered(e: MouseEvent) {
                hover = true
                repaint()
            }

            override fun mouseExited(e: MouseEvent) {
                hover = false
                repaint()
            }

            override fun mouseReleased(e: MouseEvent) {
                if (isEnabled && contains(e.point) && SwingUtilities.isLeftMouseButton(e)) {
                    requestFocusInWindow()
                    action()
                }
            }
        })
    }

    override fun getAccessibleContext(): AccessibleContext {
        if (accessibleContext == null) {
            accessibleContext = object : AccessibleJComponent() {
                override fun getAccessibleRole(): AccessibleRole = AccessibleRole.PUSH_BUTTON
                override fun getAccessibleName(): String? = super.getAccessibleName() ?: label ?: toolTipText
            }
        }
        return accessibleContext
    }

    override fun getPreferredSize(): Dimension {
        forcedSize?.let { return it }
        val fm = getFontMetrics(font)
        val gs = if (glyph != null) JBUI.scale(glyphSize) else 0
        val tw = label?.let { fm.stringWidth(it) } ?: 0
        val gap = if (gs > 0 && tw > 0) JBUI.scale(7) else 0
        val (padH, padV) = when (kind) {
            Kind.PRIMARY -> 14 to 8
            Kind.CHIP -> 13 to 6
            Kind.GHOST -> 8 to 5
            else -> 12 to 7
        }
        return Dimension(JBUI.scale(padH) * 2 + gs + gap + tw, JBUI.scale(padV) * 2 + max(gs, fm.height))
    }

    override fun getMinimumSize(): Dimension = preferredSize
    override fun getMaximumSize(): Dimension = preferredSize

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            GraphicsUtil.setupAAPainting(g2)
            val t = MercuryTheme
            var fill: Color? = null
            var line: Color? = null
            var fg: Color = t.text
            when (kind) {
                Kind.PRIMARY -> if (isEnabled) {
                    fill = if (hover) t.mercuryHover else t.mercury
                    fg = Color.WHITE
                } else {
                    fill = t.sendIdle
                    fg = t.sendIdleText
                }
                Kind.SECONDARY -> {
                    fill = if (hover) t.raisedHover else t.raised
                    line = t.border
                }
                Kind.GHOST -> {
                    fill = if (hover) t.raised else null
                    fg = if (hover) t.text else t.muted
                }
                Kind.CHIP -> {
                    fill = if (hover) t.raised else t.bubble
                    line = t.border
                }
                Kind.NAV -> {
                    fill = if (selected) t.mercurySoft else if (hover) t.raised else null
                    fg = if (selected) t.mercury else if (hover) t.text else t.muted
                }
            }
            textColor?.let { fg = it }

            val arcPx = if (kind == Kind.CHIP) height.toDouble() else JBUI.scale(10).toDouble()
            val shape = RoundRectangle2D.Double(0.5, 0.5, width - 1.0, height - 1.0, arcPx, arcPx)
            fill?.let { g2.color = it; g2.fill(shape) }
            line?.let { g2.color = it; g2.draw(shape) }
            if (hasFocus()) {
                g2.color = if (kind == Kind.PRIMARY) Color.WHITE else t.mercury
                g2.draw(RoundRectangle2D.Double(2.5, 2.5, width - 5.0, height - 5.0, arcPx, arcPx))
            }

            g2.font = font
            val fm = g2.fontMetrics
            val gs = if (glyph != null) JBUI.scale(glyphSize) else 0
            val tw = label?.let { fm.stringWidth(it) } ?: 0
            val gap = if (gs > 0 && tw > 0) JBUI.scale(7) else 0
            var x = (width - (gs + gap + tw)) / 2
            val currentGlyph = glyph
            if (currentGlyph != null) {
                GlyphIcon(currentGlyph, glyphSize, fg).paintIcon(this, g2, x, (height - gs) / 2)
                x += gs + gap
            }
            label?.let {
                g2.color = fg
                g2.drawString(it, x, (height - fm.height) / 2 + fm.ascent)
            }
        } finally {
            g2.dispose()
        }
    }
}

// ------------------------------------------------------------------------------------
// Input
// ------------------------------------------------------------------------------------

/** Multi-line prompt field with a placeholder. Styling comes from the kit's "Prompt field". */
internal class PromptArea(private val hint: () -> String) : JTextArea() {
    init {
        isOpaque = false
        lineWrap = true
        wrapStyleWord = true
        rows = 2
        font = MercuryTheme.font(12.5f)
        foreground = MercuryTheme.text
        caretColor = MercuryTheme.text
        border = JBUI.Borders.empty()
    }

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        if (text.isEmpty()) {
            val g2 = g.create() as Graphics2D
            try {
                GraphicsUtil.setupAAPainting(g2)
                g2.color = MercuryTheme.placeholder
                g2.font = font
                g2.drawString(hint(), insets.left, insets.top + g2.fontMetrics.ascent)
            } finally {
                g2.dispose()
            }
        }
    }
}

// ------------------------------------------------------------------------------------
// Wrapping row of chips (no outer padding, so chips align with the input box edge)
// ------------------------------------------------------------------------------------

internal class FlowWrapLayout(private val hgap: Int, private val vgap: Int) : LayoutManager {
    private var reportedHeight = -1

    override fun addLayoutComponent(name: String?, comp: Component?) {}
    override fun removeLayoutComponent(comp: Component?) {}

    override fun preferredLayoutSize(parent: Container): Dimension {
        val size = measure(parent, widthHint(parent))
        reportedHeight = size.height
        return size
    }

    override fun minimumLayoutSize(parent: Container): Dimension =
        Dimension(0, measure(parent, widthHint(parent)).height)

    override fun layoutContainer(parent: Container) {
        val ins = parent.insets
        val maxWidth = parent.width - ins.left - ins.right
        var x = ins.left
        var y = ins.top
        var rowHeight = 0
        for (c in parent.components) {
            if (!c.isVisible) continue
            val d = c.preferredSize
            if (x > ins.left && x - ins.left + d.width > maxWidth) {
                x = ins.left
                y += rowHeight + vgap
                rowHeight = 0
            }
            c.setBounds(x, y, d.width, d.height)
            x += d.width + hgap
            rowHeight = max(rowHeight, d.height)
        }
        val needed = measure(parent, parent.width).height
        if (reportedHeight != needed) {
            reportedHeight = needed
            parent.invalidate()
            SwingUtilities.invokeLater { parent.revalidate() }
        }
    }

    private fun widthHint(parent: Container): Int {
        var c: Container? = parent
        while (c != null && c.width == 0) c = c.parent
        return c?.width ?: 0
    }

    private fun measure(parent: Container, widthHint: Int): Dimension {
        val ins = parent.insets
        val maxWidth = if (widthHint > 0) widthHint - ins.left - ins.right else Int.MAX_VALUE / 2
        var x = 0
        var rowHeight = 0
        var total = 0
        var widest = 0
        var rows = 0
        for (c in parent.components) {
            if (!c.isVisible) continue
            val d = c.preferredSize
            if (x > 0 && x + d.width > maxWidth) {
                total += rowHeight + vgap
                widest = max(widest, x - hgap)
                x = 0
                rowHeight = 0
            }
            x += d.width + hgap
            rowHeight = max(rowHeight, d.height)
            rows++
        }
        if (rows > 0) {
            total += rowHeight
            widest = max(widest, x - hgap)
        }
        return Dimension(widest + ins.left + ins.right, total + ins.top + ins.bottom)
    }
}

/** Labeled single-line field styled like the kit's "Prompt field". */
internal fun fieldBox(caption: JLabel, field: JTextField): JPanel {
    caption.font = MercuryTheme.font(11f)
    caption.foreground = MercuryTheme.muted
    field.isOpaque = false
    field.border = JBUI.Borders.empty()
    field.font = MercuryTheme.font(12.5f)
    field.foreground = MercuryTheme.text
    field.caretColor = MercuryTheme.text
    val box = RoundedPanel(MercuryTheme.inputFill, MercuryTheme.border, 10, BorderLayout())
    box.border = JBUI.Borders.empty(9, 12, 9, 12)
    box.add(field, BorderLayout.CENTER)
    field.addFocusListener(object : FocusAdapter() {
        override fun focusGained(e: FocusEvent?) {
            box.line = MercuryTheme.mercuryLine
            box.repaint()
        }

        override fun focusLost(e: FocusEvent?) {
            box.line = MercuryTheme.border
            box.repaint()
        }
    })
    return vstack(5, caption, box)
}

/** Runs [block] on a pooled background thread. */
internal fun inBackground(block: () -> Unit) {
    ApplicationManager.getApplication().executeOnPooledThread(Runnable { block() })
}

internal fun JTextComponent.useMercuryColors() {
    background = MercuryTheme.inputFill
    foreground = MercuryTheme.text
    selectedTextColor = MercuryTheme.text
    selectionColor = MercuryTheme.mercuryLine
    caretColor = MercuryTheme.text
    font = MercuryTheme.font(12f)
    border = JBUI.Borders.empty(7, 9)
}

internal fun JComboBox<String>.useMercuryColors() {
    background = MercuryTheme.inputFill
    foreground = MercuryTheme.text
    font = MercuryTheme.font(12f)
    setUI(object : BasicComboBoxUI() {
        override fun createArrowButton(): JButton =
            BasicArrowButton(SwingConstants.SOUTH, MercuryTheme.inputFill, MercuryTheme.border, MercuryTheme.muted, MercuryTheme.inputFill)

        override fun paintCurrentValueBackground(g: Graphics, bounds: Rectangle, hasFocus: Boolean) {
            g.color = if (hasFocus) MercuryTheme.mercuryLine else MercuryTheme.inputFill
            g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height)
        }

        override fun paintCurrentValue(g: Graphics, bounds: Rectangle, hasFocus: Boolean) {
            val value = comboBox.renderer.getListCellRendererComponent(listBox, comboBox.selectedItem, -1, hasFocus, false)
            currentValuePane.paintComponent(g, value, comboBox, bounds.x, bounds.y, bounds.width, bounds.height, true)
        }
    })
    background = MercuryTheme.inputFill
    foreground = MercuryTheme.text
    border = JBUI.Borders.customLine(MercuryTheme.border)
    renderer = object : DefaultListCellRenderer() {
        override fun getListCellRendererComponent(
            list: JList<*>?, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean
        ): Component {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)
            foreground = MercuryTheme.text
            background = if (isSelected) MercuryTheme.mercuryLine else MercuryTheme.inputFill
            border = JBUI.Borders.empty(5, 8)
            return this
        }
    }
}
