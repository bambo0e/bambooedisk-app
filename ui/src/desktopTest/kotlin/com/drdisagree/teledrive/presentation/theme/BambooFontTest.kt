package com.drdisagree.teledrive.presentation.theme

import java.awt.Font
import java.awt.font.FontRenderContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BambooFontTest {
    private fun font(suffix: String) = requireNotNull(javaClass.getResourceAsStream(
        "/composeResources/com.drdisagree.teledrive.resources/font/bamboo_display$suffix.ttf"
    )).use { Font.createFont(Font.TRUETYPE_FONT, it).deriveFont(1000f) }

    @Test fun facesCoverBothCasesWithoutFallback() {
        val alphabet = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯЄІЇҐABCDEFGHIJKLMNOPQRSTUVWXYZ"
        for (face in listOf(font("_regular"), font("_semibold"))) {
            assertEquals(-1, face.canDisplayUpTo(alphabet + alphabet.lowercase() + " 0123456789 · «»—…₽/:-"))
            val glyphs = face.createGlyphVector(FontRenderContext(null, true, true), "Оо")
            assertTrue(glyphs.getGlyphOutline(1).bounds.height < glyphs.getGlyphOutline(0).bounds.height)
        }
    }

    @Test fun stemIsLighterEvenAtTheSameCapHeight() {
        fun stemRatio(font: Font): Double {
            val shape = font.createGlyphVector(FontRenderContext(null, true, true), "Н").outline
            val bounds = shape.bounds
            val y = bounds.y + bounds.height * 0.25
            val ink = (bounds.x until bounds.x + bounds.width).count { shape.contains(it + 0.5, y) }
            return ink / (2.0 * bounds.height)
        }

        val regular = stemRatio(font("_regular"))
        val semiBold = stemRatio(font("_semibold"))
        val original = stemRatio(font(""))
        assertTrue(regular > 0 && regular < semiBold && semiBold < original)
    }
}
