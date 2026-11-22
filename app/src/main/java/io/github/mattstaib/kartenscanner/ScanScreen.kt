@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.mattstaib.kartenscanner

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

fun vibrate(context: Context, treasure: Boolean) {
    val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
    if (Build.VERSION.SDK_INT < 26) return
    val effect = if (treasure) {
        VibrationEffect.createWaveform(longArrayOf(0, 60, 70, 60, 70, 160), -1)
    } else {
        VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE)
    }
    runCatching { v.vibrate(effect) }
}

/** Asks for the camera once and shows [content] when it is allowed. */
@Composable
fun WithCamera(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    Box(modifier.background(Night), contentAlignment = Alignment.Center) {
        if (granted) content() else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(Space.xl)) {
            Text("📷", fontSize = 48.sp)
            Text(
                stringResource(R.string.camera_needed),
                style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Space.l))
            PrimaryButton(stringResource(R.string.camera_allow), onClick = { launcher.launch(Manifest.permission.CAMERA) })
        }
    }
}

/** Height of the bar over the camera picture: status on the left, camera tools on the right. */
private val CAMERA_BAR = 60.dp

/**
 * Camera with a card-shaped frame in [tint]. The status line and the camera tools (torch, and
 * search when [onSearch] is given) sit in one bar above the frame, so the frame can use all the rest.
 */
@Composable
fun ScannerView(
    engine: ScanEngine,
    tint: Color,
    modifier: Modifier = Modifier,
    frameWidth: Float = 0.9f,
    onSearch: (() -> Unit)? = null,
) {
    // Clipped: the preview must never draw over its neighbours while the layout settles.
    WithCamera(modifier.clipToBounds()) {
        CameraScanner(engine, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val top = CAMERA_BAR.toPx()
            val bottom = Space.m.toPx()
            val maxHeight = size.height - top - bottom
            var w = size.width * frameWidth
            var h = w * 88f / 63f
            if (h > maxHeight) {
                h = maxHeight
                w = h * 63f / 88f
            }
            val topLeft = Offset((size.width - w) / 2f, top + (maxHeight - h) / 2f)
            val radius = CornerRadius(w * 0.05f)
            drawRoundRect(Color.Black.copy(alpha = 0.35f), topLeft, Size(w, h), radius, style = Stroke(9.dp.toPx()))
            drawRoundRect(tint, topLeft, Size(w, h), radius, style = Stroke(5.dp.toPx()))
        }
        // The camera box centres its children; this bar belongs at the top.
        Row(
            Modifier.fillMaxSize().wrapContentHeight(Alignment.Top).height(CAMERA_BAR).padding(horizontal = Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Text(
                stringResource(engine.status.label),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .background(CameraScrim, RoundedCornerShape(Space.l))
                    .padding(horizontal = Space.m, vertical = 6.dp),
            )
            if (engine.hasTorch) {
                CameraButton(
                    onClick = { engine.torch = !engine.torch },
                    active = engine.torch,
                ) { Icon(AppIcons.Torch, stringResource(R.string.torch)) }
            }
            if (onSearch != null) {
                CameraButton(onClick = onSearch) {
                    Row(Modifier.padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically) {
                        IconLabel(Icons.Filled.Search, stringResource(R.string.search_button))
                    }
                }
            }
        }
        // What has been collected so far, while the card is not recognized yet.
        val name = engine.nameRead
        val number = engine.numberRead
        if (engine.guiding && (name != null || number != null)) {
            Box(Modifier.fillMaxSize().padding(bottom = Space.l), contentAlignment = Alignment.BottomCenter) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    CollectedChip(name, stringResource(R.string.collected_name))
                    CollectedChip(number, stringResource(R.string.collected_number))
                }
            }
        }
    }
}

/** A round tool button on the camera picture: dark so it reads on any background, gold when on. */
@Composable
private fun CameraButton(onClick: () -> Unit, active: Boolean = false, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) Gold else CameraScrim,
        contentColor = if (active) Ink else Color.White,
        modifier = Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/** "✓ Pikachu" once read, "? Name" while missing. */
@Composable
private fun CollectedChip(value: String?, missing: String) {
    Text(
        if (value != null) "✓ $value" else "? $missing",
        style = MaterialTheme.typography.titleSmall,
        color = if (value != null) Ink else Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(max = 180.dp)
            .background(if (value != null) Gold else CameraScrim, CircleShape)
            .padding(horizontal = Space.m, vertical = 6.dp),
    )
}

/** Height of the result panel under the camera, the same with and without a scanned card. */
private val PANEL_HEIGHT = 220.dp

@Composable
fun ScanScreen(model: AppModel) {
    val profile = model.activeProfile ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { ScanEngine(model.recognizer, scope) }
    val stack = model.stackOf(profile.id)

    // Alternatives offered when a scan was wrong, per stack item.
    val alternatives = remember { mutableStateMapOf<Long, List<Card>>() }
    var unsure by remember { mutableStateOf<ScanResult?>(null) }
    var fixing by remember { mutableStateOf<StackItem?>(null) }
    var searching by remember { mutableStateOf<StackItem?>(null) }
    var searchNew by remember { mutableStateOf(false) }
    var reviewing by remember { mutableStateOf(false) }
    var sparkle by remember { mutableIntStateOf(0) }

    fun accept(card: Card, others: List<Card>) {
        val target = model.activeProfile ?: return
        val item = model.pushStack(target.id, card)
        if (others.isNotEmpty()) alternatives[item.uid] = others
        val treasure = model.isTreasure(card)
        vibrate(context, treasure)
        if (treasure) sparkle++
    }

    engine.onFound = { result ->
        if (result.unsure) unsure = result else accept(result.card, result.alternatives)
    }

    engine.paused = unsure != null || fixing != null || searching != null || searchNew || reviewing

    Column(Modifier.fillMaxSize()) {
        ProfileBar(model) { p -> model.stackOf(p.id).size.takeIf { it > 0 }?.toString() }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            ScannerView(engine, profile.tint, Modifier.fillMaxSize(), onSearch = { searchNew = true })
            Sparkles(sparkle, Modifier.fillMaxSize())
        }

        Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 12.dp) {
            // Fixed height: the camera above must not jump when the first card appears.
            Column(Modifier.fillMaxWidth().height(PANEL_HEIGHT).padding(horizontal = Space.m, vertical = Space.m)) {
                val latest = stack.firstOrNull()
                if (latest == null) {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(stringResource(R.string.scan_for, profile.name), style = MaterialTheme.typography.titleLarge, color = profile.tint)
                        Text(
                            stringResource(R.string.scan_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LatestCard(
                        model, profile, latest,
                        onGlitter = { model.replaceInStack(profile.id, latest.uid, latest.card.copy(foil = !latest.card.foil)) },
                        onOpen = { fixing = latest },
                        // No engine.reset(): the card is usually still in view and would come straight back.
                        onRemove = { model.removeFromStack(profile.id, latest.uid) },
                    )
                    Spacer(Modifier.weight(1f))
                    // The pile so far and the one main action: finish the round.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LazyRow(Modifier.weight(1f).height(56.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(stack.drop(1), key = { it.uid }) { item ->
                                CardImage(
                                    item.card.thumbUrl, item.card.name, shape = MaterialTheme.shapes.extraSmall,
                                    modifier = Modifier.height(56.dp).clickable { fixing = item },
                                )
                            }
                        }
                        Spacer(Modifier.width(Space.m))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                cardsText(stack.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(model.label(model.total(stack.map { it.card })), style = MaterialTheme.typography.titleLarge)
                        }
                        Spacer(Modifier.width(Space.m))
                        PrimaryButton(stringResource(R.string.done), color = profile.tint, onClick = { reviewing = true })
                    }
                }
            }
        }
    }

    unsure?.let { result ->
        AlertDialog(
            onDismissRequest = { unsure = null },
            title = { Text(stringResource(R.string.unsure_title)) },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    CardImage(result.card.largeUrl, result.card.name, Modifier.width(170.dp))
                    Spacer(Modifier.height(Space.s))
                    Text(result.card.name, style = MaterialTheme.typography.titleLarge)
                    Text("${result.card.setName} · ${result.card.numberLabel}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = { accept(result.card, result.alternatives); unsure = null }) { Text(stringResource(R.string.yes)) }
            },
            dismissButton = { TextButton(onClick = { unsure = null }) { Text(stringResource(R.string.no)) } },
        )
    }

    fixing?.let { item ->
        FixSheet(
            model = model,
            item = item,
            others = alternatives[item.uid] ?: emptyList(),
            onClose = { fixing = null },
            onReplace = { card ->
                model.replaceInStack(profile.id, item.uid, card)
                fixing = null
            },
            onGlitter = { model.replaceInStack(profile.id, item.uid, item.card.copy(foil = !item.card.foil)) },
            onSearch = { searching = item; fixing = null },
            onRemove = {
                model.removeFromStack(profile.id, item.uid)
                engine.reset()
                fixing = null
            },
        )
    }

    searching?.let { item ->
        SearchDialog(model, onClose = { searching = null }) { card ->
            model.replaceInStack(profile.id, item.uid, card)
            searching = null
        }
    }
    if (searchNew) {
        SearchDialog(model, onClose = { searchNew = false }) { card ->
            accept(card, emptyList())
            searchNew = false
        }
    }

    if (reviewing) {
        ReviewDialog(model, profile, onClose = { reviewing = false })
    }
}

/** The card just scanned. Tapping it opens the sheet to correct it; the bin takes it off the pile. */
@Composable
private fun LatestCard(
    model: AppModel,
    profile: Profile,
    item: StackItem,
    onGlitter: () -> Unit,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val card = item.card
    val owned = model.ownedQty(profile.id, card.id)
    val treasure = model.isTreasure(card)
    val price = model.price(card)
    Row(verticalAlignment = Alignment.Top) {
        Row(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(onClick = onOpen)) {
            CardImage(card.thumbUrl, card.name, Modifier.height(112.dp))
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                Text(card.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${card.setName} · ${card.numberLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        model.label(price),
                        style = if (price == null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                        color = if (treasure) GoldText else MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.width(Space.s))
                    Text(
                        model.sourceLabel(price),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Short labels: this row shares the width with the glitter switch.
                    if (model.canGlitter(card)) GlitterToggle(card.foil, onToggle = onGlitter)
                    if (treasure) Pill("🏆", Gold, textColor = Ink)
                    if (owned > 0) Pill(stringResource(R.string.owned_count, owned), profile.tint)
                }
            }
        }
        // The card's own actions, always on the right edge.
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Delete, stringResource(R.string.remove_card), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onOpen, contentPadding = PaddingValues(horizontal = Space.s)) {
                Text(stringResource(R.string.wrong), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Correct a scanned card: glitter, one of the look-alikes, search by name, or take it off the pile. */
@Composable
private fun FixSheet(
    model: AppModel,
    item: StackItem,
    others: List<Card>,
    onClose: () -> Unit,
    onReplace: (Card) -> Unit,
    onGlitter: () -> Unit,
    onSearch: () -> Unit,
    onRemove: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = Gutter).padding(bottom = Space.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardImage(item.card.thumbUrl, item.card.name, Modifier.width(90.dp))
                Spacer(Modifier.width(Space.m))
                Column {
                    Text(item.card.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${item.card.setName} · ${item.card.numberLabel}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(model.priceLabel(item.card), style = MaterialTheme.typography.headlineSmall)
                    if (model.canGlitter(item.card)) GlitterToggle(item.card.foil, onToggle = onGlitter)
                }
            }
            if (others.isNotEmpty()) {
                Spacer(Modifier.height(Space.l))
                Text(stringResource(R.string.fix_others), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Space.s))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    items(others, key = { it.id + it.lang }) { c ->
                        Column(
                            Modifier.width(84.dp).clip(MaterialTheme.shapes.small).clickable { onReplace(c) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CardImage(c.thumbUrl, c.name)
                            Text(c.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Spacer(Modifier.height(Space.xl))
            OutlinedButton(onClick = onSearch, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                IconLabel(Icons.Filled.Search, stringResource(R.string.fix_search))
            }
            Spacer(Modifier.height(Space.s))
            TextButton(
                onClick = onRemove,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                IconLabel(Icons.Filled.Delete, stringResource(R.string.fix_remove))
            }
        }
    }
}

/** End of a scan round: decide which cards go into the collection. */
@Composable
private fun ReviewDialog(model: AppModel, profile: Profile, onClose: () -> Unit) {
    val stack = model.stackOf(profile.id)
    // Cards the child already owns start unticked, so re-scanning for the price adds nothing.
    val checked = remember {
        mutableStateMapOf<Long, Boolean>().apply {
            stack.forEach { put(it.uid, model.ownedQty(profile.id, it.card.id) == 0) }
        }
    }
    val chosen = stack.filter { checked[it.uid] == true }
    FullScreenDialog(stringResource(R.string.review_title, profile.name), onClose) {
        Row(Modifier.padding(horizontal = Gutter), verticalAlignment = Alignment.Bottom) {
            Text(
                model.label(model.total(stack.map { it.card })),
                style = MaterialTheme.typography.displaySmall, color = profile.tint,
            )
            Spacer(Modifier.width(Space.s))
            Text(
                pluralStringResource(R.plurals.review_for_cards, stack.size, stack.size),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Text(
            stringResource(R.string.review_question),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = Gutter, end = Gutter, top = Space.m, bottom = Space.xs),
        )
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            items(stack, key = { it.uid }) { item ->
                val on = checked[item.uid] == true
                val owned = model.ownedQty(profile.id, item.card.id)
                Panel(shape = MaterialTheme.shapes.medium, onClick = { checked[item.uid] = !on }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CardImage(item.card.thumbUrl, item.card.name, Modifier.height(76.dp), shape = MaterialTheme.shapes.extraSmall)
                        Spacer(Modifier.width(Space.m))
                        Column(Modifier.weight(1f)) {
                            Text(item.card.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                model.priceLabel(item.card) + if (item.card.foil) stringResource(R.string.glitter_suffix) else "",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            if (owned > 0) Pill(stringResource(R.string.owned_already, owned), profile.tint.copy(alpha = 0.85f))
                        }
                        Checkbox(checked = on, onCheckedChange = { checked[item.uid] = it })
                    }
                }
            }
        }
        // Bottom action bar: the main action, and below it the way out without saving.
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 8.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = Space.m)) {
                PrimaryButton(
                    if (chosen.isEmpty()) {
                        stringResource(R.string.review_none)
                    } else {
                        pluralStringResource(R.plurals.review_add, chosen.size, chosen.size)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    color = profile.tint,
                    enabled = chosen.isNotEmpty(),
                    onClick = {
                        model.addToCollection(profile.id, chosen.reversed().map { it.card })
                        model.clearStack(profile.id)
                        onClose()
                    },
                )
                Spacer(Modifier.height(Space.xs))
                TextButton(
                    onClick = { model.clearStack(profile.id); onClose() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text(stringResource(R.string.review_discard), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
