package io.github.mattstaib.kartenscanner

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class Profile(
    val id: String,
    val name: String,
    val color: Int,
    val avatar: String,
)

/** Currencies prices can be shown in. */
enum class Currency(val symbol: String) {
    CHF("CHF"), EUR("€"), USD("$");

    fun format(amount: Double): String = "$symbol ${money(amount)}"
}

/** Marketplaces the card database has prices from, each in its own currency. */
enum class PriceSource(val id: String, val title: String, val currency: Currency) {
    Cardmarket("cardmarket", "Cardmarket", Currency.EUR),
    Tcgplayer("tcgplayer", "TCGplayer", Currency.USD);

    companion object {
        fun of(id: String?): PriceSource? = entries.firstOrNull { it.id == id }
    }
}

/** One printed card, as returned by the card database (TCGdex). */
@Serializable
data class Card(
    val id: String,
    val lang: String,
    val name: String,
    val localId: String,
    val setId: String,
    val setName: String,
    val setOfficial: Int = 0,
    val setTotal: Int = 0,
    val setLogo: String? = null,
    val image: String? = null,
    val rarity: String? = null,
    val category: String? = null,
    val hp: Int? = null,
    val types: List<String> = emptyList(),
    val stage: String? = null,
    val illustrator: String? = null,
    /** Cardmarket trend price in EUR, null when the market has no price. */
    val priceEur: Double? = null,
    /** Cardmarket price of the glittering (reverse holo) print, when the market lists one. */
    val priceFoilEur: Double? = null,
    /** TCGplayer market price in USD, null when the market has no price. */
    val priceUsd: Double? = null,
    /** TCGplayer price of the reverse holo print, when the market lists one. */
    val priceFoilUsd: Double? = null,
    /** False for cards saved before TCGplayer prices were read: their USD prices are unknown, not missing. */
    val usdKnown: Boolean = false,
    /** True when this copy is the glittering print; chosen by the user, the camera cannot tell. */
    val foil: Boolean = false,
    val priceAt: Long = 0,
) {
    /** What this copy is worth at [source], in the source's own currency: the glitter price for a glitter copy. */
    fun price(source: PriceSource): Double? = when (source) {
        PriceSource.Cardmarket -> if (foil) priceFoilEur ?: priceEur else priceEur
        PriceSource.Tcgplayer -> if (foil) priceFoilUsd ?: priceUsd else priceUsd
    }

    /** True when [source] lists a separate glitter price, so the choice matters. */
    fun canGlitter(source: PriceSource): Boolean = when (source) {
        PriceSource.Cardmarket -> priceFoilEur != null
        PriceSource.Tcgplayer -> priceFoilUsd != null
    }

    /** Identity inside a collection: the normal and the glitter print are kept apart. */
    val key: String get() = if (foil) "$id*" else id

    val thumbUrl: String? get() = image?.let { "$it/low.webp" }
    val largeUrl: String? get() = image?.let { "$it/high.webp" }
    val numberLabel: String get() = if (setOfficial > 0) "$localId/$setOfficial" else localId
}

@Serializable
data class Owned(
    val profileId: String,
    val card: Card,
    val qty: Int = 1,
    val favorite: Boolean = false,
    val addedAt: Long = 0,
)

@Serializable
data class AppData(
    val profiles: List<Profile> = emptyList(),
    val owned: List<Owned> = emptyList(),
    val activeProfileId: String? = null,
    /** Exchange rates: 1 EUR in CHF and in USD. */
    val eurChf: Double = 0.93,
    val eurUsd: Double = 1.10,
    /** When the exchange rates were last fetched. */
    val eurChfAt: Long = 0,
    /** Chosen price source ([PriceSource.id]) and currency; null = chosen by the phone's region. */
    val source: String? = null,
    val currency: String? = null,
)

/** A card that was scanned but not (yet) saved to a collection. */
data class StackItem(val uid: Long, val card: Card)

/** Search hit: enough to show a picture and fetch the full card. */
data class Brief(val id: String, val name: String, val image: String?, val lang: String)

fun money(v: Double): String = String.format(Locale.ROOT, "%.2f", v)
