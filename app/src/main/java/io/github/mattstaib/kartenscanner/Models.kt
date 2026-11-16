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
    /** True when this copy is the glittering print; chosen by the user, the camera cannot tell. */
    val foil: Boolean = false,
    val priceAt: Long = 0,
) {
    /** What this copy is worth: the glitter price for a glitter copy, else the normal price. */
    val value: Double? get() = if (foil) priceFoilEur ?: priceEur else priceEur
    val canGlitter: Boolean get() = priceFoilEur != null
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
    val eurChf: Double = 0.93,
    val eurChfAt: Long = 0,
)

/** A card that was scanned but not (yet) saved to a collection. */
data class StackItem(val uid: Long, val card: Card)

/** Search hit: enough to show a picture and fetch the full card. */
data class Brief(val id: String, val name: String, val image: String?, val lang: String)

fun money(v: Double): String = String.format(Locale.ROOT, "%.2f", v)
