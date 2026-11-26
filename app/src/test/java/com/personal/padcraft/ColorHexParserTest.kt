package com.personal.padcraft

import com.personal.padcraft.data.storage.ColorHexParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ColorHexParserTest {

    @Test
    fun parsesArgbRgbAndShortHex() {
        assertEquals(0xFFBCE3FA.toInt(), ColorHexParser.parseOrNull("#FFBCE3FA"))
        assertEquals(0xCCFFFFFF.toInt(), ColorHexParser.parseOrNull("  #ccffffff "))
        assertEquals(0xFF3B4D6B.toInt(), ColorHexParser.parseOrNull("#3B4D6B"))
        assertEquals(0xFFFF8800.toInt(), ColorHexParser.parseOrNull("#F80"))
        assertEquals(0xFF112233.toInt(), ColorHexParser.parseOrNull("112233"))
    }

    @Test
    fun returnsNullAndFallbackForInvalidHex() {
        assertNull(ColorHexParser.parseOrNull(null))
        assertNull(ColorHexParser.parseOrNull(""))
        assertNull(ColorHexParser.parseOrNull("#12345"))
        assertNull(ColorHexParser.parseOrNull("#GGGGGG"))
        assertEquals(0xFF000000.toInt(), ColorHexParser.parse("invalid", 0xFF000000.toInt()))
    }

    @Test
    fun formatsArgbUppercase() {
        assertEquals("#CCFFFFFF", ColorHexParser.formatArgb(0xCCFFFFFF.toInt()))
        assertEquals("#00000000", ColorHexParser.formatArgb(0))
    }
}
