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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
fun TradeScreen(model: AppModel) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Segmented(
            listOf(stringResource(R.string.trade_check), stringResource(R.string.compare)),
            view,
            Modifier.padding(horizontal = Gutter, vertical = Space.m),
        ) { view = it }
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

    val give = model.total(model.tradeGive)
    val get = model.total(model.tradeGet)
    val empty = model.tradeGive.isEmpty() && model.tradeGet.isEmpty()

    Column(Modifier.fillMaxSize()) {
        ScannerView(
            engine,
            if (side == 0) GiveColor else GetColor,
            Modifier.fillMaxWidth().weight(1f),
            frameWidth = 0.6f,
        )
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 12.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.m)) {
                Verdict(model, give, get)
                Spacer(Modifier.height(Space.m))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                    TradeSide(stringResource(R.string.trade_give), GiveColor, side == 0, model.label(give), model.tradeGive, Modifier.weight(1f)) { side = 0 }
                    TradeSide(stringResource(R.string.trade_get), GetColor, side == 1, model.label(get), model.tradeGet, Modifier.weight(1f)) { side = 1 }
                }
                Spacer(Modifier.height(Space.s))
                // Actions of this panel: add to the selected side, or start over.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f).height(48.dp)) {
                        IconLabel(Icons.Filled.Add, stringResource(R.string.trade_from_collection))
                    }
                    Spacer(Modifier.width(Space.s))
                    TextButton(
                        enabled = !empty,
                        onClick = {
                            model.tradeGive.clear()
                            model.tradeGet.clear()
                            engine.reset()
                        },
                        modifier = Modifier.height(48.dp),
                    ) { IconLabel(Icons.Filled.Refresh, stringResource(R.string.trade_reset)) }
                }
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
    val unpriced = (model.tradeGive + model.tradeGet).any { model.price(it) == null }
    val (text, color) = when {
        empty -> stringResource(R.string.verdict_empty) to MaterialTheme.colorScheme.onSurfaceVariant
        abs(diff) <= tolerance -> stringResource(R.string.verdict_fair) to GetColor
        diff > 0 -> stringResource(R.string.verdict_get_more, model.label(diff)) to GetColor
        else -> stringResource(R.string.verdict_give_more, model.label(-diff)) to GiveColor
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text,
            style = if (empty) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleLarge,
            color = color,
            textAlign = TextAlign.Center,
        )
        if (unpriced && !empty) {
            Text(stringResource(R.string.verdict_unpriced), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One side of the trade. Tap it to scan for this side; tap a card (with the ✕) to take it out. */
@Composable
private fun TradeSide(
    title: String,
    color: Color,
    active: Boolean,
    sum: String,
    cards: SnapshotStateList<Card>,
    modifier: Modifier,
    onSelect: () -> Unit,
) {
    val removeLabel = stringResource(R.string.trade_remove)
    Column(
        modifier
            .clip(MaterialTheme.shapes.large)
            .background(if (active) color.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .border(3.dp, if (active) color else Color.Transparent, MaterialTheme.shapes.large)
            .clickable(onClick = onSelect)
            .padding(Space.m),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = color)
        Text(sum, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        LazyRow(Modifier.height(70.dp), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            itemsIndexed(cards) { i, card ->
                Box(
                    Modifier
                        .clickable { cards.removeAt(i) }
                        .semantics { contentDescription = removeLabel },
                ) {
                    CardImage(card.thumbUrl, card.name, Modifier.height(70.dp), shape = MaterialTheme.shapes.extraSmall)
                    Icon(
                        Icons.Filled.Close, contentDescription = null, tint = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(16.dp).background(CameraScrim, CircleShape).padding(2.dp),
                    )
                }
            }
        }
        Text(
            stringResource(if (active) R.string.trade_side_active else R.string.trade_side_tap),
            style = MaterialTheme.typography.labelSmall,
            color = if (active) color else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PickFromCollection(model: AppModel, onClose: () -> Unit, onPick: (Card) -> Unit) {
    val profile = model.activeProfile ?: return
    val owned = model.ownedBy(profile.id).sortedByDescending { model.price(it.card) ?: -1.0 }
    FullScreenDialog(stringResource(R.string.pick_title), onClose) {
        ProfileBar(model)
        if (owned.isEmpty()) {
            Text(
                stringResource(R.string.pick_empty, profile.name),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(Space.xl),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(horizontal = Gutter, vertical = Space.m),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
            modifier = Modifier.weight(1f),
        ) {
            items(owned, key = { it.card.key }) { o ->
                Column(
                    Modifier.clip(MaterialTheme.shapes.small).clickable { onPick(o.card) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CardImage(o.card.thumbUrl, o.card.name)
                    Text(model.priceLabel(o.card), style = MaterialTheme.typography.labelMedium)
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
        EmptyState("👭", null, stringResource(R.string.compare_need_two))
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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.xl)) {
        if (profiles.size > 2) {
            item {
                Column(Modifier.padding(horizontal = Gutter)) {
                    Picker(stringResource(R.string.compare_who), profiles, a.id) { aId = it }
                    Picker(stringResource(R.string.compare_with), profiles.filter { it.id != a.id }, b.id) { bId = it }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                Score(model, a, ownA, Modifier.weight(1f))
                Score(model, b, ownB, Modifier.weight(1f))
            }
        }
        item { CompareRow(model, stringResource(R.string.compare_gives, a.name, b.name), a.tint, aCanGive, stringResource(R.string.compare_no_doubles)) }
        item { CompareRow(model, stringResource(R.string.compare_gives, b.name, a.name), b.tint, bCanGive, stringResource(R.string.compare_no_doubles)) }
        item { CompareRow(model, stringResource(R.string.compare_both), Ink, both, stringResource(R.string.compare_no_same)) }
        item { CompareRow(model, stringResource(R.string.compare_only, a.name), a.tint, onlyA, "–") }
        item { CompareRow(model, stringResource(R.string.compare_only, b.name), b.tint, onlyB, "–") }
    }
}

@Composable
private fun Picker(label: String, profiles: List<Profile>, selected: String, onSelect: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(84.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(profiles.size) { i ->
                val p = profiles[i]
                ChoiceChip("${p.avatar} ${p.name}", p.id == selected) { onSelect(p.id) }
            }
        }
    }
}

@Composable
private fun Score(model: AppModel, p: Profile, owned: List<Owned>, modifier: Modifier) {
    Column(
        modifier.clip(MaterialTheme.shapes.large).background(p.tint).padding(Space.m + 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${p.avatar} ${p.name}", style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(cardsText(owned.sumOf { it.qty }), style = MaterialTheme.typography.bodyMedium, color = Color.White)
        Text(model.label(model.totalOwned(owned)), style = MaterialTheme.typography.titleLarge, color = Color.White)
    }
}

@Composable
private fun CompareRow(model: AppModel, title: String, color: Color, cards: List<Card>, emptyText: String) {
    Column(Modifier.fillMaxWidth().padding(top = Space.m)) {
        Row(Modifier.padding(horizontal = Gutter), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = color, modifier = Modifier.weight(1f))
            if (cards.isNotEmpty()) Pill("${cards.size}", color)
        }
        if (cards.isEmpty()) {
            Text(
                emptyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Gutter, vertical = Space.xs),
            )
        } else {
            LazyRow(contentPadding = PaddingValues(horizontal = Gutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                items(cards.size) { i ->
                    val c = cards[i]
                    Column(Modifier.width(86.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CardImage(c.thumbUrl, c.name, shape = MaterialTheme.shapes.extraSmall)
                        Text(model.priceLabel(c), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
