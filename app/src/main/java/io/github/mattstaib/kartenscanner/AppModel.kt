package io.github.mattstaib.kartenscanner

import android.app.Application
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.util.UUID
import kotlin.coroutines.resume

/** Countries where Cardmarket (and so EUR) is the natural default; Switzerland and Liechtenstein show CHF. */
private val EUROPE = setOf(
    "CH", "LI", "DE", "AT", "FR", "IT", "ES", "PT", "BE", "NL", "LU", "IE", "FI", "GR", "SK", "SI", "EE", "LV",
    "LT", "MT", "CY", "HR", "PL", "CZ", "HU", "RO", "BG", "DK", "SE", "NO", "IS", "GB", "MC", "SM", "AD", "VA",
)

/** The phone's region (not the app language, which can be set per app): "CH", "US", ... */
private val region: String get() = Resources.getSystem().configuration.locales[0].country
private val inEurope: Boolean get() = region in EUROPE

/** App state: profiles, collections (persisted as one JSON file) and the unsaved scan stacks. */
class AppModel(app: Application) : AndroidViewModel(app) {
    private val file = File(app.filesDir, "sammlung.json")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val writer = Dispatchers.IO.limitedParallelism(1)

    var data by mutableStateOf(load())
        private set

    val recognizer = Recognizer(File(app.filesDir, "sets_cache.json"))

    /** Scanned-but-unsaved cards per profile id, newest first. */
    val stacks = mutableStateMapOf<String, List<StackItem>>()
    val tradeGive = mutableStateListOf<Card>()
    val tradeGet = mutableStateListOf<Card>()
    private var nextUid = 1L

    init {
        viewModelScope.launch { runCatching { recognizer.ensureSets() } }
        if (System.currentTimeMillis() - data.eurChfAt > 12L * 3600 * 1000) {
            viewModelScope.launch { refreshRates() }
        }
    }

    private suspend fun refreshRates() {
        val (chf, usd) = runCatching { Tcgdex.eurRates() }.getOrNull() ?: return
        update { it.copy(eurChf = chf, eurUsd = usd, eurChfAt = System.currentTimeMillis()) }
    }

    private fun load(): AppData =
        runCatching { Tcgdex.json.decodeFromString<AppData>(file.readText()) }.getOrElse { AppData() }

    private fun update(change: (AppData) -> AppData) {
        val next = change(data)
        data = next
        viewModelScope.launch(writer) {
            runCatching {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(Tcgdex.json.encodeToString(next))
                if (!tmp.renameTo(file)) {
                    file.writeText(tmp.readText())
                    tmp.delete()
                }
            }.onFailure { Log.e("Karten", "save failed", it) }
        }
    }

    // ---- Profiles ----

    val activeProfile: Profile?
        get() = data.profiles.firstOrNull { it.id == data.activeProfileId } ?: data.profiles.firstOrNull()

    fun profile(id: String): Profile? = data.profiles.firstOrNull { it.id == id }

    fun setActive(id: String) = update { it.copy(activeProfileId = id) }

    fun saveProfile(id: String?, name: String, color: Int, avatar: String) = update { d ->
        if (id == null) {
            val p = Profile(UUID.randomUUID().toString(), name, color, avatar)
            d.copy(profiles = d.profiles + p, activeProfileId = p.id)
        } else {
            d.copy(profiles = d.profiles.map { if (it.id == id) it.copy(name = name, color = color, avatar = avatar) else it })
        }
    }

    fun deleteProfile(id: String) {
        stacks.remove(id)
        update { d ->
            val rest = d.profiles.filter { it.id != id }
            d.copy(
                profiles = rest,
                owned = d.owned.filter { it.profileId != id },
                activeProfileId = if (d.activeProfileId == id) rest.firstOrNull()?.id else d.activeProfileId,
            )
        }
    }

    // ---- Money ----

    /** Where prices come from: chosen in the settings, else by the phone's region. */
    val source: PriceSource
        get() = PriceSource.of(data.source) ?: if (inEurope) PriceSource.Cardmarket else PriceSource.Tcgplayer

    /** What prices are shown in: chosen in the settings, else by the phone's region. */
    val currency: Currency
        get() = data.currency?.let { c -> Currency.entries.firstOrNull { it.name == c } } ?: when (region) {
            "CH", "LI" -> Currency.CHF
            in EUROPE -> Currency.EUR
            else -> Currency.USD
        }

    fun setSource(s: PriceSource) = update { it.copy(source = s.id) }
    fun setCurrency(c: Currency) = update { it.copy(currency = c.name) }

    /** True when the chosen source has no USD prices yet for some cards saved before TCGplayer was read. */
    val needsPriceRefresh: Boolean
        get() = source == PriceSource.Tcgplayer && data.owned.any { !it.card.usdKnown }

    /** 1 EUR in [c]. */
    private fun perEur(c: Currency): Double = when (c) {
        Currency.EUR -> 1.0
        Currency.CHF -> data.eurChf
        Currency.USD -> data.eurUsd
    }

    fun convert(amount: Double, from: Currency, to: Currency): Double = amount / perEur(from) * perEur(to)

    /** What this copy is worth in the chosen currency; null when the source has no price. */
    fun price(card: Card): Double? = card.price(source)?.let { convert(it, source.currency, currency) }

    fun canGlitter(card: Card): Boolean = card.canGlitter(source)

    /** A card counts as a "treasure" from CHF 5 upwards, whatever the currency shown. */
    fun isTreasure(card: Card): Boolean =
        card.price(source)?.let { convert(it, source.currency, Currency.CHF) >= TREASURE_CHF } == true

    fun total(cards: List<Card>): Double = cards.sumOf { price(it) ?: 0.0 }
    fun totalOwned(items: List<Owned>): Double = items.sumOf { (price(it.card) ?: 0.0) * it.qty }

    /** "CHF 12.50", or "no price". */
    fun label(amount: Double?): String =
        if (amount == null) getApplication<Application>().getString(R.string.no_price) else currency.format(amount)

    fun priceLabel(card: Card): String = label(price(card))

    /** The same amount in the marketplace's own currency ("€ 11.20"), or "" when that is the shown currency. */
    fun sourceLabel(amount: Double?): String =
        if (amount == null || source.currency == currency) "" else source.currency.format(convert(amount, currency, source.currency))

    /** "1 € = CHF 0.924", or null when no conversion happens. */
    fun rateLabel(): String? {
        if (source.currency == currency) return null
        val rate = String.format(java.util.Locale.ROOT, "%.3f", convert(1.0, source.currency, currency))
        return "1 ${source.currency.symbol} = ${currency.symbol} $rate"
    }

    // ---- Collections ----

    fun ownedBy(profileId: String): List<Owned> = data.owned.filter { it.profileId == profileId }

    fun ownedQty(profileId: String, cardId: String): Int =
        data.owned.filter { it.profileId == profileId && it.card.id == cardId }.sumOf { it.qty }


    fun addToCollection(profileId: String, cards: List<Card>) = update { d ->
        var owned = d.owned
        val now = System.currentTimeMillis()
        for (card in cards) {
            val i = owned.indexOfFirst { it.profileId == profileId && it.card.key == card.key }
            owned = if (i >= 0) {
                owned.toMutableList().also { it[i] = it[i].copy(qty = it[i].qty + 1, card = card) }
            } else {
                owned + Owned(profileId, card, 1, false, now)
            }
        }
        d.copy(owned = owned)
    }

    private fun change(profileId: String, cardKey: String, f: (Owned) -> Owned?) = update { d ->
        d.copy(owned = d.owned.mapNotNull { if (it.profileId == profileId && it.card.key == cardKey) f(it) else it })
    }

    /**
     * Marks a collected card as the glitter print (or back). Returns the card's new key.
     * If that print is already in the collection, the two entries are merged.
     */
    fun setFoil(profileId: String, cardKey: String, foil: Boolean): String {
        val entry = data.owned.firstOrNull { it.profileId == profileId && it.card.key == cardKey } ?: return cardKey
        val changed = entry.card.copy(foil = foil)
        if (changed.key == cardKey) return cardKey
        update { d ->
            val twin = d.owned.firstOrNull { it.profileId == profileId && it.card.key == changed.key }
            d.copy(owned = d.owned.mapNotNull {
                when {
                    it === twin -> null
                    it === entry -> it.copy(card = changed, qty = it.qty + (twin?.qty ?: 0), favorite = it.favorite || twin?.favorite == true)
                    else -> it
                }
            })
        }
        return changed.key
    }

    fun setQty(profileId: String, cardKey: String, qty: Int) =
        change(profileId, cardKey) { if (qty <= 0) null else it.copy(qty = qty) }

    fun removeOwned(profileId: String, cardKey: String) = change(profileId, cardKey) { null }

    fun toggleFavorite(profileId: String, cardKey: String) =
        change(profileId, cardKey) { it.copy(favorite = !it.favorite) }

    /** Re-fetches every card's price. Returns how many cards could not be refreshed. */
    suspend fun refreshPrices(onProgress: (done: Int, total: Int) -> Unit): Int {
        val keys = data.owned.map { it.card.lang to it.card.id }.distinct()
        var done = 0
        var failed = 0
        val gate = Semaphore(4)
        val fresh: Map<String, Card> = coroutineScope {
            keys.map { (lang, id) ->
                async {
                    val card = gate.withPermit { runCatching { Tcgdex.card(lang, id) }.getOrNull() }
                    withContext(Dispatchers.Main) {
                        done++
                        if (card == null) failed++
                        onProgress(done, keys.size)
                    }
                    card
                }
            }.awaitAll().filterNotNull().associateBy { it.id }
        }
        update { d ->
            d.copy(owned = d.owned.map { o ->
                val f = fresh[o.card.id] ?: return@map o
                o.copy(
                    card = o.card.copy(
                        priceEur = f.priceEur, priceFoilEur = f.priceFoilEur,
                        priceUsd = f.priceUsd, priceFoilUsd = f.priceFoilUsd, usdKnown = true,
                        priceAt = f.priceAt,
                    )
                )
            })
        }
        refreshRates()
        return failed
    }

    // ---- Backup ----

    fun exportJson(): String = Tcgdex.json.encodeToString(data)

    /** Replaces everything with a backup. Returns false when the text is not a valid backup. */
    fun importJson(text: String): Boolean {
        val parsed = runCatching { Tcgdex.json.decodeFromString<AppData>(text) }.getOrNull() ?: return false
        if (parsed.profiles.isEmpty()) return false
        stacks.clear()
        update { parsed }
        return true
    }

    // ---- Scan stacks ----

    fun stackOf(profileId: String): List<StackItem> = stacks[profileId] ?: emptyList()

    fun pushStack(profileId: String, card: Card): StackItem {
        val item = StackItem(nextUid++, card)
        stacks[profileId] = listOf(item) + stackOf(profileId)
        return item
    }

    fun replaceInStack(profileId: String, uid: Long, card: Card) {
        stacks[profileId] = stackOf(profileId).map { if (it.uid == uid) it.copy(card = card) else it }
    }

    fun removeFromStack(profileId: String, uid: Long) {
        stacks[profileId] = stackOf(profileId).filter { it.uid != uid }
    }

    fun clearStack(profileId: String) {
        stacks.remove(profileId)
    }

    /** Full card for a search hit, in its own language with English as fallback. */
    suspend fun fetchFull(brief: Brief): Card? {
        val own = Tcgdex.card(brief.lang, brief.id)
        if (own != null && own.image != null) return own
        val en = if (brief.lang == "en") null else Tcgdex.card("en", brief.id)
        return own?.copy(image = en?.image) ?: en
    }

    /**
     * Self-test without a camera: runs the real OCR + lookup on a picture from a URL and logs
     * the outcome under the tag "KartenTest". Started with the intent extra "testImage".
     */
    fun debugRecognize(url: String, width: Int) {
        viewModelScope.launch {
            try {
                val bmp = withContext(Dispatchers.IO) {
                    val raw = URL(url).openStream().use { BitmapFactory.decodeStream(it) }
                    if (width > 0) Bitmap.createScaledBitmap(raw, width, raw.height * width / raw.width, true) else raw
                }
                val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val text = suspendCancellableCoroutine { cont ->
                    client.process(InputImage.fromBitmap(bmp, 0))
                        .addOnSuccessListener { cont.resume(it.text) }
                        .addOnFailureListener { cont.resume("") }
                }
                client.close()
                val hits = OcrParser.hits(text)
                Log.i("KartenTest", "size=${bmp.width}x${bmp.height} hits=${hits.map { it.key }} text=${text.replace('\n', '|')}")
                val index = recognizer.ensureSets()
                val hit = hits.firstOrNull { it.total == null || index.knows(it.total) }
                val result = hit?.let { recognizer.identify(it, text, fails = 1) }
                Log.i(
                    "KartenTest",
                    "RESULT url=$url -> " + (result?.let {
                        "${it.card.id} [${it.card.lang}] ${it.card.name} eur=${it.card.priceEur} usd=${it.card.priceUsd} unsure=${it.unsure} alt=${it.alternatives.map { a -> a.id }}"
                    } ?: "none (hit=${hit?.key})"),
                )
            } catch (e: Exception) {
                Log.e("KartenTest", "RESULT url=$url -> error $e")
            }
        }
    }
}
