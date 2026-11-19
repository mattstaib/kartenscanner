package io.github.mattstaib.kartenscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrParserTest {
    @Test
    fun readsPlainNumber() {
        val h = OcrParser.hits("Pikachu KP 60\nMEW DE 025/165\n©2023 Pokémon").single()
        assertEquals("025", h.localId)
        assertEquals(165, h.total)
    }

    @Test
    fun repairsLetterDigitMixups() {
        val h = OcrParser.hits("O45 / l98").single()
        assertEquals("045", h.localId)
        assertEquals(198, h.total)
    }

    @Test
    fun raritySymbolReadAsLetterDoesNotHideTheNumber() {
        val h = OcrParser.hits("GMEW DE 025/165O")
        assertEquals(listOf("025/165"), h.map { it.key })
        // Two-digit set size: the symbol-free reading comes first, the literal one second.
        assertEquals(listOf("12/30", "12/300"), OcrParser.hits("12/30O").map { it.key })
        assertEquals("025/165", OcrParser.hits("DE025/165").single().key)
    }

    @Test
    fun ignoresWordsAndZeroes() {
        assertTrue(OcrParser.hits("Il/lO und 000/000").isEmpty())
        assertTrue(OcrParser.hits("Schaden 30 und 2x").isEmpty())
    }

    @Test
    fun readsSecretRareAboveSetSize() {
        val h = OcrParser.hits("199/165").single()
        assertEquals("199", h.localId)
        assertEquals(165, h.total)
    }

    @Test
    fun readsGalleryAndPromoNumbers() {
        assertEquals("TG12", OcrParser.hits("TG12/TG30").single().localId)
        assertEquals(listOf("svp-045"), OcrParser.hits("SVP DE 045").single().directIds)
        assertEquals(listOf("svp-001"), OcrParser.hits("GSVPEN O01").single().directIds)
        assertEquals(listOf("swshp-SWSH123"), OcrParser.hits("SWSH123").single().directIds)
    }

    @Test
    fun localVariantsCoverPadding() {
        assertEquals(listOf("025", "25"), OcrParser.localVariants("025"))
        assertEquals(listOf("5", "005"), OcrParser.localVariants("5"))
        assertEquals(listOf("TG12"), OcrParser.localVariants("TG12"))
    }

    @Test
    fun nameScoreToleratesOcrNoise() {
        val ocr = OcrParser.normalize("BASIS\nGlurak ex KP 330\nFlammenwurf")
        assertEquals(1.0, OcrParser.nameScore(ocr, "Glurak-ex"), 0.0)
        assertTrue(OcrParser.nameScore(OcrParser.normalize("Bisaknosq KP 100"), "Bisaknosp") > 0.8)
        // A different six-letter name must stay below the 0.7 acceptance threshold.
        assertTrue(OcrParser.nameScore(ocr, "Turtok") < 0.7)
    }

    @Test
    fun detectsLanguage() {
        assertEquals("de", OcrParser.detectLanguage("Pikachu KP 60 Schwäche Rückzug"))
        assertEquals("en", OcrParser.detectLanguage("Pikachu HP 60 Weakness Retreat"))
        assertEquals("fr", OcrParser.detectLanguage("Pikachu PV 60 Faiblesse Résistance Retraite"))
        assertEquals("it", OcrParser.detectLanguage("Pikachu PS 60 Debolezza Resistenza Ritirata"))
        assertEquals("es", OcrParser.detectLanguage("Pikachu PS 60 Debilidad Resistencia Retirada"))
        // "PS" alone is Italian and Spanish alike, and a bare name says nothing.
        assertNull(OcrParser.detectLanguage("Pikachu PS 60"))
        assertNull(OcrParser.detectLanguage("Pikachu 025/165"))
    }

    @Test
    fun readsPromoNumbersWithAnyLanguageCode() {
        assertEquals(listOf("svp-045"), OcrParser.hits("SVP FR 045").single().directIds)
        assertEquals(listOf("svp-045"), OcrParser.hits("SVPIT 045").single().directIds)
    }
}
