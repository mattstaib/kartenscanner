package io.github.mattstaib.kartenscanner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private val GiveColor = Color(0xFFF76B15)
private val GetColor = Color(0xFF30A46C)

@Composable
fun TradeScreen(model: AppModel) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Segmented(listOf("Tausch-Check", "Vergleich"), view, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { view = it }
        if (view == 0) TradeCheck(model) else CompareView(model)
    }
}

/** Scan what you give and what you get, and see whether the swap is roughly fair. */
@Composable
private fun TradeCheck(model: AppModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { ScanEngine(model.recognizer, scope) }
    var side by rememberSaveable { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }

    engine.onFound = { result ->
        (if (side == 0) model.tradeGive else model.tradeGet).add(result.card)
        vibrate(context, false)
    }
    engine.paused = picking

    val give = model.chf(model.tradeGive.sumOf { it.value ?: 0.0 })
    val get = model.chf(model.tradeGet.sumOf { it.value ?: 0.0 })

    Column(Modifier.fillMaxSize()) {
        ScannerView(
            engine,
            if (side == 0) GiveColor else GetColor,
            Modifier.fillMaxWidth().weight(1f),
            frameWidth = 0.5f,
        )
        Column(Modifier.fillMaxWidth().background(Color.White).padding(12.dp)) {
            Verdict(model, give, get)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TradeSide("Ich gebe", GiveColor, side == 0, give, model.tradeGive, Modifier.weight(1f)) { side = 0 }
                TradeSide("Ich bekomme", GetColor, side == 1, get, model.tradeGet, Modifier.weight(1f)) { side = 1 }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { picking = true }) { Text("＋ Aus der Sammlung", fontSize = 16.sp) }
                TextButton(onClick = {
                    model.tradeGive.clear()
                    model.tradeGet.clear()
                    engine.reset()
                }) { Text("Neu anfangen", fontSize = 16.sp, color = InkSoft) }
            }
        }
    }

    if (picking) {
        PickFromCollection(model, onClose = { picking = false }) { card ->
            (if (side == 0) model.tradeGive else model.tradeGet).add(card)
            picking = false
        }
    }
}

@Composable
private fun Verdict(model: AppModel, give: Double, get: Double) {
    val empty = model.tradeGive.isEmpty() || model.tradeGet.isEmpty()
    val diff = get - give
    val tolerance = maxOf(0.5, 0.15 * maxOf(give, get))
    val unpriced = (model.tradeGive + model.tradeGet).any { it.value == null }
    val (text, color) = when {
        empty -> "Tippe auf eine Seite und scanne die Karten dafür." to InkSoft
        abs(diff) <= tolerance -> "👍 Fairer Tausch!" to GetColor
        diff > 0 -> "🙂 Du bekommst CHF ${money(diff)} mehr" to GetColor
        else -> "🤔 Du gibst CHF ${money(-diff)} mehr her" to GiveColor
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, fontSize = if (empty) 16.sp else 22.sp, fontWeight = FontWeight.Black, color = color, textAlign = TextAlign.Center)
        if (unpriced && !empty) {
            Text("Achtung: Für eine Karte ist kein Preis bekannt.", fontSize = 13.sp, color = InkSoft)
        }
    }
}

@Composable
private fun TradeSide(
    title: String,
    color: Color,
    active: Boolean,
    sumChf: Double,
    cards: SnapshotStateList<Card>,
    modifier: Modifier,
    onSelect: () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) color.copy(alpha = 0.14f) else Color(0xFFF6F2E8))
            .border(3.dp, if (active) color else Color.Transparent, RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .padding(10.dp),
    ) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Black, color = color)
        Text("CHF " + money(sumChf), fontSize = 22.sp, fontWeight = FontWeight.Black, color = Ink)
        Spacer(Modifier.height(6.dp))
        LazyRow(Modifier.height(70.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            itemsIndexed(cards) { i, card ->
                // Tap a card to take it out again.
                CardImage(card.thumbUrl, card.name, Modifier.height(70.dp).clickable { cards.removeAt(i) }, corner = 4.dp)
            }
        }
        Text(
            if (active) "● scannt hierhin" else "antippen zum Scannen",
            fontSize = 12.sp, color = if (active) color else InkSoft, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun PickFromCollection(model: AppModel, onClose: () -> Unit, onPick: (Card) -> Unit) {
    val profile = model.activeProfile ?: return
    val owned = model.ownedBy(profile.id).sortedByDescending { it.card.value ?: -1.0 }
    FullScreenDialog(onClose) {
        Column(Modifier.fillMaxSize()) {
            DialogHeader("Karte wählen", onClose)
            ProfileBar(model)
            if (owned.isEmpty()) {
                Text("${profile.name} hat noch keine Karten in der Sammlung.", fontSize = 17.sp, color = InkSoft, modifier = Modifier.padding(24.dp))
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(owned, key = { it.card.key }) { o ->
                    Column(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable { onPick(o.card) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CardImage(o.card.thumbUrl, o.card.name)
                        Text(model.chfLabel(o.card.value), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ---- Compare two collections ----

@Composable
private fun CompareView(model: AppModel) {
    val profiles = model.data.profiles
    if (profiles.size < 2) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("👭", fontSize = 56.sp)
            Text(
                "Zum Vergleichen braucht es zwei Sammlerinnen. Lege unter «Mehr» ein zweites Profil an.",
                fontSize = 17.sp, color = InkSoft, textAlign = TextAlign.Center,
            )
        }
        return
    }
    var aId by rememberSaveable { mutableStateOf(profiles[0].id) }
    var bId by rememberSaveable { mutableStateOf(profiles[1].id) }
    val a = model.profile(aId) ?: profiles[0]
    val b = model.profile(bId)?.takeIf { it.id != a.id } ?: profiles.first { it.id != a.id }

    val ownA = model.ownedBy(a.id)
    val ownB = model.ownedBy(b.id)
    val idsA = ownA.map { it.card.id }.toSet()
    val idsB = ownB.map { it.card.id }.toSet()
    val aCanGive = ownA.filter { it.qty > 1 && it.card.id !in idsB }.map { it.card }
    val bCanGive = ownB.filter { it.qty > 1 && it.card.id !in idsA }.map { it.card }
    val both = ownA.filter { it.card.id in idsB }.map { it.card }
    val onlyA = ownA.filter { it.card.id !in idsB }.map { it.card }
    val onlyB = ownB.filter { it.card.id !in idsA }.map { it.card }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (profiles.size > 2) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Picker("Wer?", profiles, a.id) { aId = it }
                    Picker("Mit wem?", profiles.filter { it.id != a.id }, b.id) { bId = it }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Score(model, a, ownA, Modifier.weight(1f))
                Score(model, b, ownB, Modifier.weight(1f))
            }
        }
        item { CompareRow(model, "🎁 ${a.name} hat doppelt – fehlt ${b.name}", a.tint, aCanGive, "Keine passenden Doppelten.") }
        item { CompareRow(model, "🎁 ${b.name} hat doppelt – fehlt ${a.name}", b.tint, bCanGive, "Keine passenden Doppelten.") }
        item { CompareRow(model, "🤝 Habt ihr beide", Ink, both, "Noch keine gleichen Karten.") }
        item { CompareRow(model, "Nur ${a.name} hat", a.tint, onlyA, "–") }
        item { CompareRow(model, "Nur ${b.name} hat", b.tint, onlyB, "–") }
    }
}

@Composable
private fun Picker(label: String, profiles: List<Profile>, selected: String, onSelect: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkSoft, modifier = Modifier.width(84.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(profiles.size) { i ->
                val p = profiles[i]
                Chip("${p.avatar} ${p.name}", p.id == selected, p.tint) { onSelect(p.id) }
            }
        }
    }
}

@Composable
private fun Score(model: AppModel, p: Profile, owned: List<Owned>, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(p.tint).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${p.avatar} ${p.name}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${owned.sumOf { it.qty }} Karten", fontSize = 15.sp, color = Color.White)
        Text("CHF " + money(model.chf(model.valueEur(owned))), fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
    }
}

@Composable
private fun CompareRow(model: AppModel, title: String, color: Color, cards: List<Card>, emptyText: String) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Black, color = color, modifier = Modifier.weight(1f))
            if (cards.isNotEmpty()) Pill("${cards.size}", color)
        }
        if (cards.isEmpty()) {
            Text(emptyText, fontSize = 15.sp, color = InkSoft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        } else {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(cards.size) { i ->
                    val c = cards[i]
                    Column(Modifier.width(86.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CardImage(c.thumbUrl, c.name, corner = 6.dp)
                        Text(model.chfLabel(c.value), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
