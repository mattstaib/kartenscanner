package io.github.mattstaib.kartenscanner

import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PricesTest {
    private fun card(pricing: String): Card =
        Tcgdex.parseCard(Tcgdex.json.parseToJsonElement("""{"id":"x-1","name":"X","pricing":$pricing}""").jsonObject, "en")!!

    @Test
    fun readsBothMarketplaces() {
        // Shape of a real TCGdex answer (sv03.5-025, November 2026).
        val c = card(
            """{"cardmarket":{"unit":"EUR","trend":0.15,"trend-holo":0.64},
                "tcgplayer":{"unit":"USD","reverse-holofoil":{"marketPrice":0.81,"midPrice":0.77},
                             "normal":{"marketPrice":0.25,"midPrice":0.29}}}"""
        )
        assertEquals(0.15, c.priceEur!!, 0.0)
        assertEquals(0.64, c.priceFoilEur!!, 0.0)
        assertEquals(0.25, c.priceUsd!!, 0.0)
        assertEquals(0.81, c.priceFoilUsd!!, 0.0)
        assertTrue(c.usdKnown)
        assertEquals(0.81, c.copy(foil = true).price(PriceSource.Tcgplayer)!!, 0.0)
        assertEquals(0.15, c.price(PriceSource.Cardmarket)!!, 0.0)
    }

    @Test
    fun holoRareCountsAsTheNormalPrint() {
        val c = card("""{"tcgplayer":{"holofoil":{"marketPrice":6.6}}}""")
        assertEquals(6.6, c.priceUsd!!, 0.0)
        assertFalse(c.canGlitter(PriceSource.Tcgplayer))
        assertNull(c.priceEur)
    }

    @Test
    fun fallsBackToMidPriceAndSkipsZero() {
        val c = card("""{"tcgplayer":{"normal":{"marketPrice":0,"midPrice":7}}}""")
        assertEquals(7.0, c.priceUsd!!, 0.0)
    }

    @Test
    fun oldSavedCardsHaveUnknownUsd() {
        val old = Tcgdex.json.decodeFromString<Card>(
            """{"id":"x-1","lang":"de","name":"X","localId":"1","setId":"x","setName":"X","priceEur":2.0}"""
        )
        assertFalse(old.usdKnown)
        assertNull(old.price(PriceSource.Tcgplayer))
    }

    @Test
    fun formatsCurrencies() {
        assertEquals("CHF 12.50", Currency.CHF.format(12.5))
        assertEquals("€ 0.15", Currency.EUR.format(0.15))
        assertEquals("$ 8.03", Currency.USD.format(8.03))
    }
}
