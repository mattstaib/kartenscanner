package io.github.mattstaib.kartenscanner

import java.text.Normalizer

/**
 * A collector number read off a card.
 * [total] is the printed set size ("045/198" -> 198); null when the card has none.
 * [directIds] are database ids to try as-is (promo cards carry their set in the number).
 */
data class NumberHit(
    val key: String,
    val localId: String,
    val total: Int?,
    val directIds: List<String> = emptyList(),
)

/** One line of OCR text and how tall it was printed, in image pixels. */
data class OcrLine(val text: String, val height: Int)

/** Pure text logic for turning OCR output into card lookups. No Android dependencies. */
object OcrParser {
    /** Words in the big print at the top of a card that are not part of the name. */
    private val NOT_NAME_WORDS = setOf(
        "kp", "hp", "pv", "ps", "basis", "basic", "base", "básico", "basico", "phase", "stage", "niveau",
        "fase", "livello", "pokémon", "pokemon", "trainer", "dresseur", "allenatore", "entrenador",
        "item", "objet", "oggetto", "objeto", "energie", "energy", "énergie", "energia", "energía",
        "unterstützer", "supporter", "supporto", "partisan", "partidario", "stadion", "stadium", "stade", "stadio", "estadio",
    )

    /** Print found only in the top strip of a card, next to the name: hit points, stage, card kind. */
    private val TOP_MARKER = Regex(
        """(?<![\p{L}])(?:(?:KP|HP|PV|PS)\s?\d{2,3}|\d{2,3}\s?(?:KP|HP|PV|PS)|Basis|Basic|Base|Básico|Phase\s?[12]|Stage\s?[12]|""" +
            """Niveau\s?[12]|Fase\s?[12]|Livello\s?[12]|Trainer|Dresseur|Allenatore|Entrenador|Item|Objet|Oggetto|Objeto|""" +
            """Unterstützer|Supporter|Supporto|Partisan|Partidario|Stadion|Stadium|Stade|Stadio|Estadio)(?![\p{L}])""",
        RegexOption.IGNORE_CASE,
    )

    /** Print from the lower part of a card; a line with it is never the name. */
    private val BOTTOM_WORDS = Regex(
        """Illus|Schwäche|Resistenz|Rückzug|Weakness|Resistance|Retreat|Faiblesse|Résistance|Retraite|""" +
            """Debolezza|Resistenza|Ritirata|Debilidad|Resistencia|Retirada|Nintendo|Pokémon-ex|Regel""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * The card name, guessed as the tallest line of mostly letters: the name is the biggest
     * print on a card. Hit points and labels like "Basis" are dropped. Only answers when the
     * top strip of a card is in view (hit points, stage or card kind), so an attack name read
     * up close at the bottom is never taken for the name. Null when no line fits.
     */
    fun nameGuess(lines: List<OcrLine>): String? {
        if (lines.none { TOP_MARKER.containsMatchIn(it.text) }) return null
        return tallestName(lines.filterNot { BOTTOM_WORDS.containsMatchIn(it.text) })
    }

    private fun tallestName(lines: List<OcrLine>): String? = lines
        .mapNotNull { line ->
            val words = line.text.split(Regex("""\s+""")).filter { w ->
                w.isNotBlank() && w.any { it.isLetter() } && w.lowercase().trim('.', ':') !in NOT_NAME_WORDS
            }
            val name = words.joinToString(" ")
            val letters = name.count { it.isLetter() }
            if (words.size in 1..4 && letters >= 3 && letters >= name.length * 0.7) name to line.height else null
        }
        .maxByOrNull { it.second }
        ?.first

    private val SLASH =
        Regex("""(?<![0-9])([0-9OoIl]{1,3})\s?/\s?([0-9OoIl]{1,3})(?![0-9])""")
    private val GALLERY = Regex("""\b((?:TG|GG)\d{2})\s?/\s?(?:TG|GG)\d{2}\b""")
    // OCR often glues the regulation mark and language code onto the set code ("GSVPEN O01").
    private val PROMO_SV = Regex("""(SVP|MEP)\s?(?:(?:DE|EN|FR|IT|ES)\s?)?([0-9Oo]{3})(?![0-9])""")
    private val PROMO_SWSH = Regex("""\bSWSH\s?(\d{3})\b""")
    private val PROMO_SM = Regex("""\bSM\s?(\d{2,3})\b""")

    /** Words printed on every card of a language (HP label, weakness, retreat, ...). */
    private val LANGUAGE_WORDS = mapOf(
        "de" to Regex("""\b(KP|Schwäche|Rückzug|Resistenz|Basis|Phase|Fähigkeit|Entwickelt|Schadenspunkte|Gegners)\b"""),
        "en" to Regex("""\b(HP|Weakness|Retreat|Resistance|Basic|Stage|Ability|Evolves|damage|opponent)\b""", RegexOption.IGNORE_CASE),
        "fr" to Regex("""\b(PV|Faiblesse|Retraite|Résistance|Niveau|Talent|Évolue|dégâts|adversaire)\b""", RegexOption.IGNORE_CASE),
        "it" to Regex("""\b(PS|Debolezza|Ritirata|Resistenza|Abilità|Si evolve|danni|avversario)\b""", RegexOption.IGNORE_CASE),
        "es" to Regex("""\b(PS|Debilidad|Retirada|Resistencia|Básico|Habilidad|Evoluciona|daño|rival)\b""", RegexOption.IGNORE_CASE),
    )

    private fun fixDigits(s: String) = s.map {
        when (it) {
            'O', 'o' -> '0'
            'I', 'l' -> '1'
            else -> it
        }
    }.joinToString("")

    /** All collector numbers found in [text], most trustworthy pattern first. */
    fun hits(text: String): List<NumberHit> {
        val out = ArrayList<NumberHit>()
        for (m in SLASH.findAll(text)) {
            val rawA = m.groupValues[1]
            val rawB = m.groupValues[2]
            // Pure letter runs like "Il/lO" are words, not numbers.
            if (rawA.none { it.isDigit() } || rawB.none { it.isDigit() }) continue
            val local = fixDigits(rawA)
            if (local.toInt() == 0) continue
            // The rarity symbol printed right after the number is often read as a letter "O".
            // Try the number without it first; a real zero is normally read as a digit.
            val totals = ArrayList<String>()
            if (rawB.length > 1 && rawB.last() in "Oo") totals += rawB.dropLast(1)
            totals += rawB
            for (raw in totals) {
                if (raw.none { it.isDigit() }) continue
                val total = fixDigits(raw).toInt()
                if (total > 0) out += NumberHit("$local/$total", local, total)
            }
        }
        for (m in GALLERY.findAll(text)) {
            val local = m.groupValues[1]
            out += NumberHit(local, local, null)
        }
        for (m in PROMO_SV.findAll(text)) {
            val set = m.groupValues[1].lowercase()
            val n = fixDigits(m.groupValues[2])
            out += NumberHit("$set-$n", n, null, listOf("$set-$n"))
        }
        for (m in PROMO_SWSH.findAll(text)) {
            val id = "swshp-SWSH${m.groupValues[1]}"
            out += NumberHit(id, "SWSH${m.groupValues[1]}", null, listOf(id))
        }
        for (m in PROMO_SM.findAll(text)) {
            val n = m.groupValues[1]
            val id = "smp-SM$n"
            out += NumberHit(id, "SM$n", null, listOf(id, "smp-SM${n.trimStart('0')}"))
        }
        return out.distinctBy { it.key }
    }

    /** Ways the database may spell a printed number: as printed, without and with zero padding. */
    fun localVariants(printed: String): List<String> {
        if (printed.any { !it.isDigit() }) return listOf(printed)
        val bare = printed.trimStart('0').ifEmpty { "0" }
        return listOf(printed, bare, bare.padStart(3, '0')).distinct()
    }

    /** Lowercase letters and digits only, accents folded, so OCR spacing does not matter. */
    fun normalize(s: String): String {
        val folded = Normalizer.normalize(s.replace("ß", "ss"), Normalizer.Form.NFD)
        val sb = StringBuilder(folded.length)
        for (c in folded) {
            if (c.isLetterOrDigit()) sb.append(c.lowercaseChar())
        }
        return sb.toString()
    }

    /** The language the card text is printed in, or null when its words do not decide it. */
    fun detectLanguage(text: String): String? {
        val counts = LANGUAGE_WORDS.mapValues { (_, words) -> words.findAll(text).count() }
        val best = counts.values.max()
        if (best == 0) return null
        return counts.filterValues { it == best }.keys.singleOrNull()
    }

    /**
     * How well [name] appears somewhere in [ocrNorm] (already normalized), 0..1.
     * 1.0 is an exact occurrence; lower values allow for a few misread letters.
     */
    fun nameScore(ocrNorm: String, name: String): Double {
        val needle = normalize(name)
        if (needle.isEmpty() || ocrNorm.isEmpty()) return 0.0
        if (ocrNorm.contains(needle)) return 1.0
        if (needle.length < 4) return 0.0
        // Approximate substring match (Sellers): fewest edits to find needle anywhere in the text.
        var prev = IntArray(needle.length + 1) { it }
        var cur = IntArray(needle.length + 1)
        var best = needle.length
        for (ch in ocrNorm) {
            cur[0] = 0
            for (j in 1..needle.length) {
                val cost = if (needle[j - 1] == ch) 0 else 1
                cur[j] = minOf(prev[j - 1] + cost, prev[j] + 1, cur[j - 1] + 1)
            }
            if (cur[needle.length] < best) best = cur[needle.length]
            val t = prev; prev = cur; cur = t
        }
        return 1.0 - best.toDouble() / needle.length
    }
}
