package io.github.mattstaib.kartenscanner

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

/** Card languages the app can recognise. */
private val CARD_LANGUAGES = setOf("de", "en", "fr", "it", "es")

/**
 * Languages a scanned card is looked up in, the most likely first: the phone's language
 * (when cards exist in it), then German and English. English covers every set.
 */
fun cardLanguages(): List<String> {
    val phone = Locale.getDefault().language
    return (listOf(phone).filter { it in CARD_LANGUAGES } + listOf("de", "en")).distinct()
}

/** The phone's language when cards are printed in it, else English. */
fun preferredCardLanguage(): String = Locale.getDefault().language.takeIf { it in CARD_LANGUAGES } ?: "en"

/** Client for the free TCGdex card database (cards, sets, Cardmarket prices). */
object Tcgdex {
    private const val BASE = "https://api.tcgdex.net/v2"
    val json = Json { ignoreUnknownKeys = true }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Body of a GET, or null on 404. Throws IOException for anything else that fails. */
    suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000
            c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/json")
            val code = c.responseCode
            when {
                code == 404 -> null
                code !in 200..299 -> throw IOException("HTTP $code")
                else -> c.inputStream.bufferedReader().use { it.readText() }
            }
        } finally {
            c.disconnect()
        }
    }

    private val NORMAL_PRICE = listOf("trend", "avg7", "avg30", "avg", "trend-holo", "avg30-holo", "avg-holo")
    private val FOIL_PRICE = listOf("trend-holo", "avg7-holo", "avg30-holo", "avg-holo")

    private fun price(o: JsonObject, keys: List<String>): Double? {
        val cm = o.obj("pricing")?.obj("cardmarket") ?: return null
        for (k in keys) {
            val v = (cm[k] as? JsonPrimitive)?.doubleOrNull
            if (v != null && v > 0.0) return v
        }
        return null
    }

    /** TCGplayer lists each print as a variant; this is the order to look for the normal one. */
    private val TCGPLAYER_NORMAL = listOf("normal", "holofoil", "1stEditionNormal", "1stEditionHolofoil", "unlimitedHolofoil")

    private fun usd(variant: JsonObject?): Double? {
        variant ?: return null
        for (k in listOf("marketPrice", "midPrice")) {
            val v = (variant[k] as? JsonPrimitive)?.doubleOrNull
            if (v != null && v > 0.0) return v
        }
        return null
    }

    /** TCGplayer prices in USD: (normal, reverse holo). */
    private fun tcgplayer(o: JsonObject): Pair<Double?, Double?> {
        val tp = o.obj("pricing")?.obj("tcgplayer") ?: return null to null
        val normal = TCGPLAYER_NORMAL.firstNotNullOfOrNull { usd(tp.obj(it)) }
        val foil = usd(tp.obj("reverse-holofoil"))
        // A card printed only as reverse holo has no separate glitter choice.
        return if (normal == null) foil to null else normal to foil?.takeIf { it != normal }
    }

    fun parseCard(o: JsonObject, lang: String): Card? {
        val id = o.str("id") ?: return null
        val normal = price(o, NORMAL_PRICE)
        // Only a separate glitter price is worth offering as a choice.
        val foil = price(o, FOIL_PRICE)?.takeIf { it != normal }
        val (usd, usdFoil) = tcgplayer(o)
        val set = o.obj("set")
        val count = set?.obj("cardCount")
        return Card(
            id = id,
            lang = lang,
            name = o.str("name") ?: "?",
            localId = o.str("localId") ?: "",
            setId = set?.str("id") ?: id.substringBeforeLast('-'),
            setName = set?.str("name") ?: "",
            setOfficial = count?.int("official") ?: 0,
            setTotal = count?.int("total") ?: 0,
            setLogo = set?.str("logo"),
            image = o.str("image"),
            rarity = o.str("rarity"),
            category = o.str("category"),
            hp = o.int("hp"),
            types = (o["types"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
            stage = o.str("stage"),
            illustrator = o.str("illustrator"),
            priceEur = normal,
            priceFoilEur = foil,
            priceUsd = usd,
            priceFoilUsd = usdFoil,
            usdKnown = true,
            priceAt = System.currentTimeMillis(),
        )
    }

    suspend fun card(lang: String, id: String): Card? {
        val body = get("$BASE/$lang/cards/${enc(id)}") ?: return null
        return parseCard(json.parseToJsonElement(body).jsonObject, lang)
    }

    private fun briefs(body: String?, lang: String): List<Brief> {
        body ?: return emptyList()
        return json.parseToJsonElement(body).jsonArray.mapNotNull {
            val o = it as? JsonObject ?: return@mapNotNull null
            Brief(o.str("id") ?: return@mapNotNull null, o.str("name") ?: "?", o.str("image"), lang)
        }
    }

    suspend fun searchByName(lang: String, name: String): List<Brief> =
        briefs(get("$BASE/$lang/cards?name=${enc(name)}"), lang)

    suspend fun searchByLocalId(lang: String, localId: String): List<Brief> =
        briefs(get("$BASE/$lang/cards?localId=eq:${enc(localId)}"), lang)

    /** All cards of a set in print order. */
    suspend fun setCards(lang: String, setId: String): List<Brief>? {
        val body = get("$BASE/$lang/sets/${enc(setId)}") ?: return null
        val cards = json.parseToJsonElement(body).jsonObject["cards"] as? JsonArray ?: return emptyList()
        return cards.mapNotNull {
            val o = it as? JsonObject ?: return@mapNotNull null
            Brief(o.str("id") ?: return@mapNotNull null, o.str("name") ?: "?", o.str("image"), lang)
        }
    }

    @Serializable
    data class SetEntry(val id: String, val official: Int, val total: Int)

    /** Physical sets only: the digital "TCG Pocket" series is left out. */
    suspend fun physicalSets(): List<SetEntry> {
        val all = get("$BASE/en/sets") ?: throw IOException("no sets")
        val pocket = get("$BASE/en/series/tcgp")
        val pocketIds = pocket?.let { body ->
            (json.parseToJsonElement(body).jsonObject["sets"] as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.str("id") }?.toSet()
        } ?: emptySet()
        return json.parseToJsonElement(all).jsonArray.mapNotNull {
            val o = it as? JsonObject ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            if (id in pocketIds) return@mapNotNull null
            val count = o.obj("cardCount")
            SetEntry(id, count?.int("official") ?: 0, count?.int("total") ?: 0)
        }
    }

    /** 1 EUR in CHF and in USD: reference rates of the European Central Bank via frankfurter.dev. */
    suspend fun eurRates(): Pair<Double, Double>? {
        val body = get("https://api.frankfurter.dev/v1/latest?base=EUR&symbols=CHF,USD") ?: return null
        val rates = json.parseToJsonElement(body).jsonObject.obj("rates") ?: return null
        val chf = (rates["CHF"] as? JsonPrimitive)?.doubleOrNull ?: return null
        val usd = (rates["USD"] as? JsonPrimitive)?.doubleOrNull ?: return null
        // Guard against a broken answer turning every price into nonsense.
        if (chf !in 0.3..3.0 || usd !in 0.3..3.0) return null
        return chf to usd
    }
}

/** What the scanner believes a card is. [unsure] means the name could not be confirmed. */
data class ScanResult(val card: Card, val alternatives: List<Card>, val unsure: Boolean)

/** Turns a collector number plus the card's OCR text into a database card. */
class Recognizer(private val cacheFile: File) {
    class SetIndex(entries: List<Tcgdex.SetEntry>) {
        val ids: Set<String> = entries.map { it.id }.toSet()
        val byOfficial: Map<Int, List<String>> = entries.groupBy({ it.official }, { it.id })
        val byTotal: Map<Int, List<String>> = entries.groupBy({ it.total }, { it.id })
        fun knows(total: Int) = byOfficial.containsKey(total) || byTotal.containsKey(total)
    }

    @Serializable
    private data class SetCache(val at: Long, val sets: List<Tcgdex.SetEntry>)

    /** One database card in every language it was found in, keyed by language. */
    private class Candidate(val prints: Map<String, Card>)

    @Volatile
    var sets: SetIndex? = null
        private set
    private val setsLock = Mutex()
    private val candidates = HashMap<String, List<Candidate>>()

    /** Loads the set list (cached on disk for a week). Throws IOException when offline without cache. */
    suspend fun ensureSets(): SetIndex {
        sets?.let { return it }
        return setsLock.withLock {
            sets?.let { return it }
            val cached = withContext(Dispatchers.IO) {
                runCatching { Tcgdex.json.decodeFromString<SetCache>(cacheFile.readText()) }.getOrNull()
            }
            val fresh = cached != null && System.currentTimeMillis() - cached.at < 7L * 24 * 3600 * 1000
            val entries = if (fresh) cached!!.sets else try {
                Tcgdex.physicalSets().also { list ->
                    withContext(Dispatchers.IO) {
                        runCatching {
                            cacheFile.writeText(Tcgdex.json.encodeToString(SetCache(System.currentTimeMillis(), list)))
                        }
                    }
                }
            } catch (e: IOException) {
                cached?.sets ?: throw e
            }
            SetIndex(entries).also { sets = it }
        }
    }

    private suspend fun fetchPrints(idVariants: List<String>): Candidate? {
        for (id in idVariants) {
            // English covers every set; the other languages only some of them.
            val en = Tcgdex.card("en", id) ?: continue
            val others = coroutineScope {
                cardLanguages().filter { it != "en" }.map { lang -> async { Tcgdex.card(lang, id) } }.awaitAll()
            }
            val prints = others.filterNotNull().map { if (it.image == null) it.copy(image = en.image) else it } + en
            return Candidate(prints.associateBy { it.lang })
        }
        return null
    }

    private suspend fun fetchCandidates(hit: NumberHit, index: SetIndex): List<Candidate> {
        val idGroups: List<List<String>> = when {
            hit.directIds.isNotEmpty() -> listOf(hit.directIds)
            hit.total != null -> {
                val setIds = index.byOfficial[hit.total] ?: index.byTotal[hit.total] ?: emptyList()
                setIds.map { set -> OcrParser.localVariants(hit.localId).map { "$set-$it" } }
            }
            else -> Tcgdex.searchByLocalId("en", hit.localId)
                .filter { it.id.substringBeforeLast('-') in index.ids }
                .map { listOf(it.id) }
        }
        return coroutineScope {
            idGroups.map { group -> async { fetchPrints(group) } }.awaitAll().filterNotNull()
        }
    }

    private class Scored(val card: Card, val name: Double, val total: Double)

    /**
     * Ranks candidates by name first; printed number format, illustrator and HP then separate
     * same-named cards that share a number across sets (a reprint and a rare old original).
     */
    private fun rank(list: List<Candidate>, hit: NumberHit, ocr: String, text: String): List<Scored> {
        // When several languages spell the name alike ("Pikachu"), the card's own words decide,
        // then the phone's language, then English.
        val order = listOfNotNull(OcrParser.detectLanguage(text)) + preferredCardLanguage() + "en"
        return list.map { c ->
            val scores = c.prints.mapValues { (_, card) -> OcrParser.nameScore(ocr, card.name) }
            val name = scores.values.max()
            val near = scores.filterValues { it >= name - 0.05 }.keys
            val lang = order.firstOrNull { it in near } ?: scores.maxBy { it.value }.key
            val card = c.prints.getValue(lang)
            Scored(card, name, name + evidence(card, hit, ocr, text))
        }.sortedByDescending { it.total }
    }

    /**
     * Best database match for [hit] given the full OCR [text] of the card. [fails] is how often
     * this number has already failed: later attempts widen the search and finally settle for an
     * unconfirmed guess. Returns null when nothing convincing is found yet.
     */
    suspend fun identify(hit: NumberHit, text: String, fails: Int): ScanResult? {
        val index = ensureSets()
        val list = candidates[hit.key] ?: fetchCandidates(hit, index).also {
            if (it.isNotEmpty()) candidates[hit.key] = it
        }
        val ocr = OcrParser.normalize(text)
        val scored = rank(list, hit, ocr, text)
        val best = scored.firstOrNull()
        val others = scored.drop(1).map { it.card }
        if (best != null && best.name >= 0.7) {
            val rival = scored.getOrNull(1)
            val ambiguous = rival != null && rival.name >= 0.7 && best.total - rival.total < 0.1
            return ScanResult(best.card, others, unsure = ambiguous)
        }
        if (fails >= 1 && hit.total != null) {
            bySetAndName(hit, index, ocr, text)?.let { return it }
        }
        if (fails >= 4 && best != null) return ScanResult(best.card, others, unsure = true)
        return null
    }

    private val setLists = HashMap<String, List<Brief>>()

    private suspend fun setList(lang: String, setId: String): List<Brief> =
        setLists["$lang/$setId"] ?: (Tcgdex.setCards(lang, setId) ?: emptyList()).also { setLists["$lang/$setId"] = it }

    /** How far a (possibly misread) printed number is from a database number; 0 = same. */
    private fun numberDistance(read: String, actual: String): Int {
        val a = read.trimStart('0')
        val b = actual.trimStart('0')
        return if (a.endsWith(b) || b.endsWith(a)) kotlin.math.abs(a.length - b.length) else 10
    }

    /**
     * Fallback for a misread card number: the set size is usually still right, so look through
     * the sets of that size for a card whose name stands on the card.
     */
    private suspend fun bySetAndName(hit: NumberHit, index: SetIndex, ocr: String, text: String): ScanResult? {
        val setIds = (index.byOfficial[hit.total] ?: return null).take(6)
        val named = ArrayList<Brief>()
        for (set in setIds) {
            for (lang in cardLanguages()) {
                for (b in setList(lang, set)) {
                    if (OcrParser.normalize(b.name).length >= 4 && OcrParser.nameScore(ocr, b.name) >= 0.85) named += b
                }
            }
        }
        if (named.isEmpty()) return null
        // "Pikachu" is also found inside "Pikachu ex": longer names first, then the closest number.
        val ids = named
            .sortedWith(
                compareByDescending<Brief> { OcrParser.normalize(it.name).length }
                    .thenBy { numberDistance(hit.localId, it.id.substringAfterLast('-')) }
            )
            .map { it.id }.distinct().take(5)
        val fetched = coroutineScope { ids.map { id -> async { fetchPrints(listOf(id)) } }.awaitAll().filterNotNull() }
        val scored = rank(fetched, hit, ocr, text)
        val best = scored.firstOrNull() ?: return null
        if (best.name < 0.7) return null
        // The number did not match, so only a name that is unique in the set counts as certain.
        return ScanResult(best.card, scored.drop(1).map { it.card }, unsure = ids.size > 1)
    }

    /** Extra evidence, beyond the name, that the card in view is exactly [card]. */
    private fun evidence(card: Card, hit: NumberHit, ocr: String, text: String): Double {
        var e = 0.0
        if (card.localId == hit.localId) e += 0.15
        val artist = card.illustrator
        if (artist != null && artist.length >= 5 && OcrParser.nameScore(ocr, artist) >= 0.75) e += 0.25
        val hp = card.hp
        if (hp != null && Regex("(?<![0-9])$hp(?![0-9])").containsMatchIn(text)) e += 0.1
        return e
    }
}
