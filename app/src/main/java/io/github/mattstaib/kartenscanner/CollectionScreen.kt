package io.github.mattstaib.kartenscanner

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@Composable
fun CollectionScreen(model: AppModel) {
    val profile = model.activeProfile ?: return
    val owned = model.ownedBy(profile.id)
    var view by rememberSaveable { mutableIntStateOf(0) }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var openSet by remember { mutableStateOf<SetProgress?>(null) }

    Column(Modifier.fillMaxSize()) {
        ProfileBar(model) { p -> model.ownedBy(p.id).sumOf { it.qty }.takeIf { it > 0 }?.toString() }
        if (owned.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("🃏", fontSize = 64.sp)
                Text(stringResource(R.string.no_cards_title), fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text(
                    stringResource(R.string.no_cards_text, profile.name),
                    fontSize = 17.sp, color = InkSoft, textAlign = TextAlign.Center,
                )
            }
            return@Column
        }
        Segmented(listOf(stringResource(R.string.view_cards), stringResource(R.string.view_sets)), view, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { view = it }
        if (view == 0) CardsGrid(model, profile, owned) { detailId = it } else SetsList(model, owned) { openSet = it }
    }

    val detail = owned.firstOrNull { it.card.key == detailId }
    if (detail != null) {
        CardDetailDialog(model, profile, detail, onKeyChange = { detailId = it }) { detailId = null }
    }
    openSet?.let { set ->
        SetDialog(model, profile, set) { openSet = null }
    }
}

@Composable
private fun CardsGrid(model: AppModel, profile: Profile, owned: List<Owned>, onOpen: (String) -> Unit) {
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var onlyFavorites by rememberSaveable { mutableStateOf(false) }
    val shown = owned
        .filter { !onlyFavorites || it.favorite }
        .let { list ->
            when (sort) {
                1 -> list.sortedByDescending { it.card.value ?: -1.0 }
                2 -> list.sortedBy { it.card.name.lowercase() }
                else -> list.sortedByDescending { it.addedAt }
            }
        }
    val top = owned.filter { it.card.value != null }.sortedByDescending { it.card.value }.take(3)

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(profile.tint)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.collection_worth), fontSize = 15.sp, color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.Bold)
                        Text("CHF " + money(model.chf(model.valueEur(owned))), fontSize = 36.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Text("€ " + money(model.valueEur(owned)), fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val count = owned.sumOf { it.qty }
                        Text("$count", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Text(pluralStringResource(R.plurals.cards_word, count), fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f))
                    }
                }
                if (top.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.treasure_chest), fontSize = 19.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        top.forEachIndexed { i, o ->
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onOpen(o.card.key) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(contentAlignment = Alignment.TopStart) {
                                    CardImage(o.card.thumbUrl, o.card.name)
                                    Text(listOf("🥇", "🥈", "🥉")[i], fontSize = 24.sp)
                                }
                                Text(model.chfLabel(o.card.value), fontSize = 15.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        repeat(3 - top.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(R.string.sort_newest, R.string.sort_value, R.string.sort_name).map { stringResource(it) }.forEachIndexed { i, label ->
                        Chip(label, sort == i) { sort = i }
                    }
                    Spacer(Modifier.weight(1f))
                    Chip("♥", onlyFavorites, Danger) { onlyFavorites = !onlyFavorites }
                }
            }
        }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.no_favorites),
                    fontSize = 16.sp, color = InkSoft, modifier = Modifier.padding(16.dp),
                )
            }
        }
        items(shown, key = { it.card.key }) { o ->
            Column(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable { onOpen(o.card.key) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    CardImage(o.card.thumbUrl, o.card.name)
                    if (o.qty > 1) {
                        Pill("${o.qty}×", Ink, Modifier.align(Alignment.TopEnd).padding(4.dp))
                    }
                    if (o.card.foil) {
                        Text("✨", fontSize = 18.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp))
                    }
                    if (o.favorite) {
                        Text("♥", fontSize = 20.sp, color = Danger, modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 2.dp))
                    }
                }
                Text(
                    model.chfLabel(o.card.value),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (o.card.value == null) InkSoft else Ink,
                )
            }
        }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, color: Color = Ink, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) color else Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else Ink)
    }
}

@Composable
fun CardDetailDialog(model: AppModel, profile: Profile, owned: Owned, onKeyChange: (String) -> Unit, onClose: () -> Unit) {
    val card = owned.card
    var confirmRemove by remember { mutableStateOf(false) }
    FullScreenDialog(onClose) {
        Column(Modifier.fillMaxSize()) {
            DialogHeader(card.name, onClose)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    CardImage(card.largeUrl ?: card.thumbUrl, card.name, Modifier.fillMaxWidth(0.72f), corner = 14.dp)
                    Box(
                        Modifier
                            .padding(6.dp)
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { model.toggleFavorite(profile.id, card.key) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (owned.favorite) "♥" else "♡", fontSize = 30.sp, color = Danger)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(model.chfLabel(card.value), fontSize = if (card.value == null) 24.sp else 40.sp, fontWeight = FontWeight.Black, color = Ink)
                if (card.value != null) {
                    Text(stringResource(R.string.price_from, model.eurLabel(card.value), shortDate(card.priceAt)), fontSize = 14.sp, color = InkSoft)
                    if (owned.qty > 1) {
                        Text(stringResource(R.string.qty_total, owned.qty, money(model.chf(card.value ?: 0.0) * owned.qty)), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(stringResource(R.string.no_market_price), fontSize = 14.sp, color = InkSoft)
                }
                if (card.canGlitter) {
                    Spacer(Modifier.height(8.dp))
                    GlitterToggle(card.foil) { onKeyChange(model.setFoil(profile.id, card.key, !card.foil)) }
                    Text(
                        stringResource(R.string.glitter_hint),
                        fontSize = 13.sp, color = InkSoft, textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Fact(stringResource(R.string.fact_set), card.setName)
                    Fact(stringResource(R.string.fact_number), card.numberLabel)
                    card.rarity?.let { Fact(stringResource(R.string.fact_rarity), it) }
                    card.category?.let { Fact(stringResource(R.string.fact_category), it) }
                    if (card.types.isNotEmpty()) Fact(stringResource(R.string.fact_type), card.types.joinToString(", "))
                    card.hp?.let { Fact(stringResource(R.string.fact_hp), it.toString()) }
                    card.stage?.let { Fact(stringResource(R.string.fact_stage), it) }
                    card.illustrator?.let { Fact(stringResource(R.string.fact_illustrator), it) }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.quantity), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(16.dp))
                    RoundButton("−", enabled = owned.qty > 1) { model.setQty(profile.id, card.key, owned.qty - 1) }
                    Text("${owned.qty}", fontSize = 26.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(56.dp), textAlign = TextAlign.Center)
                    RoundButton("+") { model.setQty(profile.id, card.key, owned.qty + 1) }
                }
                Spacer(Modifier.height(18.dp))
                OutlinedButton(onClick = { confirmRemove = true }) {
                    Text(stringResource(R.string.remove_from_collection), fontSize = 16.sp, color = Danger)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (confirmRemove) {
        ConfirmDialog(
            title = stringResource(R.string.remove_title),
            text = stringResource(R.string.remove_text, card.name, profile.name),
            confirm = stringResource(R.string.remove),
            onConfirm = {
                confirmRemove = false
                onClose()
                model.removeOwned(profile.id, card.key)
            },
            onDismiss = { confirmRemove = false },
        )
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, fontSize = 16.sp, color = InkSoft, modifier = Modifier.width(110.dp))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}

@Composable
private fun RoundButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (enabled) Ink else Color(0xFFD9D4C7))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 26.sp, fontWeight = FontWeight.Black, color = Color.White)
    }
}

// ---- Sets ----

data class SetProgress(
    val setId: String,
    val name: String,
    val logo: String?,
    val lang: String,
    val total: Int,
    val ownedIds: Set<String>,
)

private fun setProgress(owned: List<Owned>): List<SetProgress> =
    owned.groupBy { it.card.setId }.map { (setId, items) ->
        val first = items.first().card
        SetProgress(
            setId = setId,
            name = first.setName,
            logo = items.firstNotNullOfOrNull { it.card.setLogo },
            lang = first.lang,
            total = items.maxOf { maxOf(it.card.setTotal, it.card.setOfficial) },
            ownedIds = items.map { it.card.id }.toSet(),
        )
    }.sortedByDescending { it.ownedIds.size }

@Composable
private fun SetsList(model: AppModel, owned: List<Owned>, onOpen: (SetProgress) -> Unit) {
    val sets = setProgress(owned)
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        items(sets, key = { it.setId }) { s ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
                    .clickable { onOpen(s) }
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (s.logo != null) {
                        AsyncImage("${s.logo}.webp", s.name, Modifier.height(34.dp).width(84.dp))
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(s.name, fontSize = 19.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("›", fontSize = 28.sp, color = InkSoft)
                }
                Spacer(Modifier.height(8.dp))
                val fraction = if (s.total > 0) s.ownedIds.size.toFloat() / s.total else 0f
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50)),
                    color = model.activeProfile?.tint ?: Brand,
                    trackColor = Color(0xFFF1E9D8),
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (s.total > 0) stringResource(R.string.set_progress, s.ownedIds.size, s.total) else cardsText(s.ownedIds.size),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = InkSoft,
                )
            }
        }
    }
}

/** Every card of one set: the collected ones in colour, the missing ones greyed out. */
@Composable
private fun SetDialog(model: AppModel, profile: Profile, set: SetProgress, onClose: () -> Unit) {
    var cards by remember { mutableStateOf<List<Brief>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        failed = false
        try {
            cards = Tcgdex.setCards(set.lang, set.setId) ?: Tcgdex.setCards("en", set.setId) ?: emptyList()
        } catch (e: Exception) {
            failed = true
        }
    }
    FullScreenDialog(onClose) {
        Column(Modifier.fillMaxSize()) {
            DialogHeader(set.name, onClose)
            val list = cards
            when {
                failed -> Column(Modifier.padding(24.dp)) {
                    Text(stringResource(R.string.set_load_failed), fontSize = 17.sp)
                    TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.retry), fontSize = 17.sp) }
                }
                list == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> {
                    val have = list.count { it.id in set.ownedIds }
                    Text(
                        stringResource(R.string.set_have, have, list.size, list.size - have),
                        fontSize = 17.sp, fontWeight = FontWeight.Bold, color = profile.tint,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(list, key = { it.id }) { b ->
                            val mine = b.id in set.ownedIds
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CardImage(b.image?.let { "$it/low.webp" }, b.name, dimmed = !mine, corner = 5.dp)
                                Text(
                                    b.id.substringAfterLast('-'),
                                    fontSize = 11.sp,
                                    color = if (mine) Ink else InkSoft,
                                    fontWeight = if (mine) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
