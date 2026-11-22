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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@Composable
fun CollectionScreen(model: AppModel, onScan: () -> Unit) {
    val profile = model.activeProfile ?: return
    val owned = model.ownedBy(profile.id)
    var view by rememberSaveable { mutableIntStateOf(0) }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var openSet by remember { mutableStateOf<SetProgress?>(null) }

    Column(Modifier.fillMaxSize()) {
        ProfileBar(model) { p -> model.ownedBy(p.id).sumOf { it.qty }.takeIf { it > 0 }?.toString() }
        if (owned.isEmpty()) {
            EmptyState(
                "🃏",
                stringResource(R.string.no_cards_title),
                stringResource(R.string.no_cards_text, profile.name),
            ) {
                PrimaryButton(stringResource(R.string.tab_scan), color = profile.tint, onClick = onScan)
            }
            return@Column
        }
        Segmented(
            listOf(stringResource(R.string.view_cards), stringResource(R.string.view_sets)),
            view,
            Modifier.padding(horizontal = Gutter, vertical = Space.xs),
        ) { view = it }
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
                1 -> list.sortedByDescending { model.price(it.card) ?: -1.0 }
                2 -> list.sortedBy { it.card.name.lowercase() }
                else -> list.sortedByDescending { it.addedAt }
            }
        }
    val top = owned.filter { model.price(it.card) != null }.sortedByDescending { model.price(it.card) }.take(3)

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = Gutter, end = Gutter, top = Space.s, bottom = Space.xl),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.m),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                // Summary: what the whole collection is worth.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(profile.tint)
                        .padding(horizontal = Space.l + 2.dp, vertical = Space.m + 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.collection_worth), style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.9f))
                        val total = model.totalOwned(owned)
                        Text(model.label(total), style = MaterialTheme.typography.displaySmall, color = Color.White)
                        val original = model.sourceLabel(total)
                        if (original.isNotEmpty()) Text(original, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val count = owned.sumOf { it.qty }
                        Text("$count", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        Text(pluralStringResource(R.plurals.cards_word, count), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
                    }
                }
                if (top.isNotEmpty()) {
                    Spacer(Modifier.height(Space.l))
                    Text(stringResource(R.string.treasure_chest), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(Space.s))
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                        top.forEachIndexed { i, o ->
                            Column(
                                Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable { onOpen(o.card.key) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(contentAlignment = Alignment.TopStart) {
                                    CardImage(o.card.thumbUrl, o.card.name)
                                    Text(listOf("🥇", "🥈", "🥉")[i], fontSize = 24.sp)
                                }
                                Text(model.priceLabel(o.card), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        repeat(3 - top.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Spacer(Modifier.height(Space.l))
                // Sorting on the left, the favourites filter on the right.
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(R.string.sort_newest, R.string.sort_value, R.string.sort_name).map { stringResource(it) }.forEachIndexed { i, label ->
                        ChoiceChip(label, sort == i) { sort = i }
                    }
                    Spacer(Modifier.weight(1f))
                    FilterChip(
                        selected = onlyFavorites,
                        onClick = { onlyFavorites = !onlyFavorites },
                        label = {
                            Icon(
                                if (onlyFavorites) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                stringResource(R.string.favorite),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                }
            }
        }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.no_favorites),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Space.l),
                )
            }
        }
        items(shown, key = { it.card.key }) { o ->
            Column(
                Modifier.clip(MaterialTheme.shapes.small).clickable { onOpen(o.card.key) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    CardImage(o.card.thumbUrl, o.card.name)
                    if (o.qty > 1) {
                        Pill("${o.qty}×", Ink, Modifier.align(Alignment.TopEnd).padding(Space.xs))
                    }
                    if (o.card.foil) {
                        Text("✨", fontSize = 18.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(end = Space.xs, bottom = 2.dp))
                    }
                    if (o.favorite) {
                        Icon(
                            Icons.Filled.Favorite, stringResource(R.string.favorite),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.align(Alignment.BottomStart).padding(Space.xs).size(20.dp),
                        )
                    }
                }
                Text(
                    model.priceLabel(o.card),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (model.price(o.card) == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** One card of the collection. Its actions (favourite, delete) sit in the top bar. */
@Composable
fun CardDetailDialog(model: AppModel, profile: Profile, owned: Owned, onKeyChange: (String) -> Unit, onClose: () -> Unit) {
    val card = owned.card
    var confirmRemove by remember { mutableStateOf(false) }
    FullScreenDialog(
        title = card.name,
        onClose = onClose,
        actions = {
            IconButton(onClick = { model.toggleFavorite(profile.id, card.key) }) {
                Icon(
                    if (owned.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    stringResource(R.string.favorite),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
            IconButton(onClick = { confirmRemove = true }) {
                Icon(Icons.Filled.Delete, stringResource(R.string.remove_from_collection))
            }
        },
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Gutter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CardImage(card.largeUrl ?: card.thumbUrl, card.name, Modifier.fillMaxWidth(0.72f), shape = MaterialTheme.shapes.medium)
            Spacer(Modifier.height(Space.m))
            val price = model.price(card)
            Text(
                model.label(price),
                style = if (price == null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.displaySmall,
            )
            if (price != null) {
                // "€ 11.20 · Cardmarket price of 19.11.26"; without the first part when no conversion happens.
                val line = stringResource(R.string.price_from, model.sourceLabel(price), model.source.title, shortDate(card.priceAt))
                Text(line.removePrefix(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (owned.qty > 1) {
                    Text(stringResource(R.string.qty_total, owned.qty, model.label(price * owned.qty)), style = MaterialTheme.typography.titleSmall)
                }
            } else {
                Text(stringResource(R.string.no_market_price), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (model.canGlitter(card)) {
                Spacer(Modifier.height(Space.s))
                GlitterToggle(card.foil) { onKeyChange(model.setFoil(profile.id, card.key, !card.foil)) }
                Text(
                    stringResource(R.string.glitter_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(Space.l))
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.quantity), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    FilledTonalIconButton(onClick = { model.setQty(profile.id, card.key, owned.qty - 1) }, enabled = owned.qty > 1) {
                        Icon(AppIcons.Minus, stringResource(R.string.qty_less))
                    }
                    Text(
                        "${owned.qty}",
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(56.dp),
                    )
                    FilledTonalIconButton(onClick = { model.setQty(profile.id, card.key, owned.qty + 1) }) {
                        Icon(Icons.Filled.Add, stringResource(R.string.qty_more))
                    }
                }
            }
            Spacer(Modifier.height(Space.m))
            Panel {
                Fact(stringResource(R.string.fact_set), card.setName)
                Fact(stringResource(R.string.fact_number), card.numberLabel)
                card.rarity?.let { Fact(stringResource(R.string.fact_rarity), it) }
                card.category?.let { Fact(stringResource(R.string.fact_category), it) }
                if (card.types.isNotEmpty()) Fact(stringResource(R.string.fact_type), card.types.joinToString(", "))
                card.hp?.let { Fact(stringResource(R.string.fact_hp), it.toString()) }
                card.stage?.let { Fact(stringResource(R.string.fact_stage), it) }
                card.illustrator?.let { Fact(stringResource(R.string.fact_illustrator), it) }
            }
            Spacer(Modifier.height(Space.xl))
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
    Row(Modifier.fillMaxWidth().padding(vertical = Space.xs)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = MaterialTheme.typography.titleMedium.fontWeight))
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
    LazyColumn(
        contentPadding = PaddingValues(horizontal = Gutter, vertical = Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.m),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(sets, key = { it.setId }) { s ->
            Panel(onClick = { onOpen(s) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (s.logo != null) {
                        AsyncImage("${s.logo}.webp", s.name, Modifier.height(34.dp).width(84.dp))
                        Spacer(Modifier.width(Space.m))
                    }
                    Text(s.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(Space.s))
                val fraction = if (s.total > 0) s.ownedIds.size.toFloat() / s.total else 0f
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(CircleShape),
                    color = model.activeProfile?.tint ?: MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (s.total > 0) stringResource(R.string.set_progress, s.ownedIds.size, s.total) else cardsText(s.ownedIds.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    FullScreenDialog(set.name, onClose) {
        val list = cards
        when {
            failed -> EmptyState("📡", null, stringResource(R.string.set_load_failed), Modifier.weight(1f)) {
                OutlinedButton(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
            }
            list == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> {
                val have = list.count { it.id in set.ownedIds }
                Text(
                    stringResource(R.string.set_have, have, list.size, list.size - have),
                    style = MaterialTheme.typography.titleMedium, color = profile.tint,
                    modifier = Modifier.padding(horizontal = Gutter, vertical = Space.xs),
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(Space.m),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.s),
                    modifier = Modifier.weight(1f),
                ) {
                    items(list, key = { it.id }) { b ->
                        val mine = b.id in set.ownedIds
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CardImage(b.image?.let { "$it/low.webp" }, b.name, dimmed = !mine, shape = MaterialTheme.shapes.extraSmall)
                            Text(
                                b.id.substringAfterLast('-'),
                                style = if (mine) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
                                color = if (mine) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
