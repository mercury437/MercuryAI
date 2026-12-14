package com.mercury.ai

import com.intellij.ui.scale.JBUIScale
import com.intellij.util.ui.JBUI
import java.awt.Color
import java.awt.Font

/**
 * Design tokens from "Mercury AI / Design system" (UI kit v0.1).
 * Values marked "derived" are not in the kit; they are tuned to the main-interface mockup.
 */
internal object MercuryTheme {
    // --- Color tokens from the kit -------------------------------------------------
    val canvas = Color(0x09, 0x0B, 0x10)      // main background
    val surface = Color(0x15, 0x17, 0x1E)     // panels and windows
    val raised = Color(0x1D, 0x20, 0x29)      // cards and fields
    val border = Color(0x30, 0x34, 0x40)      // borders and dividers
    val text = Color(0xE8, 0xEA, 0xF0)        // primary text
    val muted = Color(0x89, 0x90, 0x9F)       // secondary text
    val mercury = Color(0x94, 0x86, 0xE8)     // accent
    val success = Color(0x79, 0xC9, 0x9A)     // success states

    // --- Status colors (Connected / Needs review / Idle / Error) -------------------
    val warning = Color(0xE0, 0xC0, 0x5C)     // derived
    val danger = Color(0xE8, 0x7C, 0x7C)      // derived

    // --- Derived from the main-interface mockup ------------------------------------
    val rail = Color(0x12, 0x14, 0x1A)
    val bubble = Color(0x19, 0x1C, 0x24)
    val inputFill = Color(0x17, 0x19, 0x21)
    val raisedHover = Color(0x25, 0x29, 0x34)
    val placeholder = Color(0x6B, 0x72, 0x82)
    val mercurySoft = Color(0x2A, 0x25, 0x40)  // brand tile, selected nav item
    val mercuryLine = Color(0x47, 0x40, 0x62)
    val mercuryHover = Color(0xA3, 0x97, 0xEE)
    val userBubble = Color(0x25, 0x21, 0x38)
    val sendIdle = Color(0x3F, 0x39, 0x6B)
    val sendIdleText = Color(0xB4, 0xAC, 0xE8)

    // --- Typography (kit: display 24, section 16, body 13, code 12) ----------------
    fun font(size: Float, style: Int = Font.PLAIN): Font =
        JBUI.Fonts.label().deriveFont(style, JBUIScale.scale(size))

    fun alpha(color: Color, alpha: Int): Color = Color(color.red, color.green, color.blue, alpha)
}
