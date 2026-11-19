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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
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
        if (granted) content() else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text("📷", fontSize = 48.sp)
            Text(
                stringResource(R.string.camera_needed),
                color = Color.White, fontSize = 19.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            BigButton(stringResource(R.string.camera_allow), onClick = { launcher.launch(Manifest.permission.CAMERA) })
        }
    }
}

/**
 * Camera with a card-shaped frame in [tint]. The status line (and the search button, when
 * [onSearch] is given) sit in one row above the frame, so the frame can use all the rest.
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
            val top = 58.dp.toPx()
            val bottom = 12.dp.toPx()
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
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Row(
                Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(engine.status.label),
                        color = Color.White,
                        fontSize = 15.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                if (onSearch != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.search_button),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable(onClick = onSearch)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** Height of the result panel under the camera, the same with and without a scanned card. */
private val PANEL_HEIGHT = 212.dp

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
        val treasure = card.value?.let { model.chf(it) >= TREASURE_CHF } == true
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

        Surface(color = Color.White, shadowElevation = 12.dp) {
            // Fixed height: the camera above must not jump when the first card appears.
            Column(Modifier.fillMaxWidth().height(PANEL_HEIGHT).padding(horizontal = 12.dp, vertical = 10.dp)) {
                val latest = stack.firstOrNull()
                if (latest == null) {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(stringResource(R.string.scan_for, profile.name), fontSize = 21.sp, fontWeight = FontWeight.Black, color = profile.tint)
                        Text(
                            stringResource(R.string.scan_hint),
                            fontSize = 16.sp, color = InkSoft, textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LatestCard(
                        model, profile, latest,
                        onGlitter = { model.replaceInStack(profile.id, latest.uid, latest.card.copy(foil = !latest.card.foil)) },
                        onWrong = { fixing = latest },
                    )
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LazyRow(Modifier.weight(1f).height(54.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(stack.drop(1), key = { it.uid }) { item ->
                                CardImage(
                                    item.card.thumbUrl, item.card.name, corner = 4.dp,
                                    modifier = Modifier.height(54.dp).clickable { fixing = item },
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                cardsText(stack.size),
                                fontSize = 14.sp, color = InkSoft, fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "CHF " + money(model.chf(stack.sumOf { it.card.value ?: 0.0 })),
                                fontSize = 20.sp, fontWeight = FontWeight.Black, color = Ink,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        BigButton(stringResource(R.string.done), color = profile.tint, onClick = { reviewing = true })
                    }
                }
            }
        }
    }

    unsure?.let { result ->
        AlertDialog(
            onDismissRequest = { unsure = null },
            title = { Text(stringResource(R.string.unsure_title), fontWeight = FontWeight.Black) },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    CardImage(result.card.largeUrl, result.card.name, Modifier.width(170.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(result.card.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("${result.card.setName} · ${result.card.numberLabel}", color = InkSoft)
                }
            },
            confirmButton = {
                Button(onClick = { accept(result.card, result.alternatives); unsure = null }) { Text(stringResource(R.string.yes), fontSize = 18.sp) }
            },
            dismissButton = { OutlinedButton(onClick = { unsure = null }) { Text(stringResource(R.string.no), fontSize = 18.sp) } },
        )
    }

    fixing?.let { item ->
        FixDialog(
            model = model,
            item = item,
            others = alternatives[item.uid] ?: emptyList(),
            onClose = { fixing = null },
            onReplace = { card ->
                model.replaceInStack(profile.id, item.uid, card)
                fixing = null
            },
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

@Composable
private fun LatestCard(model: AppModel, profile: Profile, item: StackItem, onGlitter: () -> Unit, onWrong: () -> Unit) {
    val card = item.card
    val owned = model.ownedQty(profile.id, card.id)
    val treasure = card.value?.let { model.chf(it) >= TREASURE_CHF } == true
    Row(verticalAlignment = Alignment.CenterVertically) {
        CardImage(card.thumbUrl, card.name, Modifier.height(116.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(card.name, fontSize = 22.sp, fontWeight = FontWeight.Black, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${card.setName} · ${card.numberLabel}", fontSize = 14.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    model.chfLabel(card.value),
                    fontSize = if (card.value == null) 20.sp else 30.sp,
                    fontWeight = FontWeight.Black,
                    color = if (treasure) Color(0xFFC77800) else Ink,
                )
                Spacer(Modifier.width(8.dp))
                Text(model.eurLabel(card.value), fontSize = 14.sp, color = InkSoft, modifier = Modifier.padding(bottom = 5.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                // Short labels: this row shares the width with the glitter switch.
                if (card.canGlitter) GlitterToggle(card.foil, onToggle = onGlitter)
                if (treasure) Pill("🏆", Gold, textColor = Ink)
                if (owned > 0) Pill(stringResource(R.string.owned_count, owned), profile.tint)
            }
        }
        TextButton(onClick = onWrong) { Text(stringResource(R.string.wrong), fontSize = 16.sp, color = InkSoft) }
    }
}

@Composable
private fun FixDialog(
    model: AppModel,
    item: StackItem,
    others: List<Card>,
    onClose: () -> Unit,
    onReplace: (Card) -> Unit,
    onSearch: () -> Unit,
    onRemove: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(item.card.name, fontWeight = FontWeight.Black) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CardImage(item.card.thumbUrl, item.card.name, Modifier.width(90.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("${item.card.setName} · ${item.card.numberLabel}", color = InkSoft)
                        Text(model.chfLabel(item.card.value), fontSize = 22.sp, fontWeight = FontWeight.Black)
                        if (item.card.canGlitter) {
                            Spacer(Modifier.height(4.dp))
                            GlitterToggle(item.card.foil) { onReplace(item.card.copy(foil = !item.card.foil)) }
                        }
                    }
                }
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.fix_others), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(others, key = { it.id + it.lang }) { c ->
                            Column(
                                Modifier.width(84.dp).clip(RoundedCornerShape(8.dp)).clickable { onReplace(c) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CardImage(c.thumbUrl, c.name)
                                Text(c.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedButton(onClick = onSearch, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.fix_search), fontSize = 16.sp) }
                OutlinedButton(onClick = onRemove, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.fix_remove), fontSize = 16.sp, color = Danger) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.back), fontSize = 17.sp) } },
    )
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
    FullScreenDialog(onClose) {
        Column(Modifier.fillMaxSize()) {
            DialogHeader(stringResource(R.string.review_title, profile.name), onClose)
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.Bottom) {
                Text(
                    "CHF " + money(model.chf(stack.sumOf { it.card.value ?: 0.0 })),
                    fontSize = 34.sp, fontWeight = FontWeight.Black, color = profile.tint,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    pluralStringResource(R.plurals.review_for_cards, stack.size, stack.size),
                    fontSize = 17.sp, color = InkSoft, modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Text(
                stringResource(R.string.review_question),
                fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp),
            )
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                items(stack, key = { it.uid }) { item ->
                    val on = checked[item.uid] == true
                    val owned = model.ownedQty(profile.id, item.card.id)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .clickable { checked[item.uid] = !on }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CardImage(item.card.thumbUrl, item.card.name, Modifier.height(76.dp), corner = 5.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.card.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                model.chfLabel(item.card.value) + if (item.card.foil) stringResource(R.string.glitter_suffix) else "",
                                fontSize = 17.sp, color = Ink,
                            )
                            if (owned > 0) Pill(stringResource(R.string.owned_already, owned), profile.tint.copy(alpha = 0.85f))
                        }
                        Checkbox(checked = on, onCheckedChange = { checked[item.uid] = it })
                    }
                }
            }
            Column(Modifier.fillMaxWidth().background(Color.White).padding(14.dp)) {
                BigButton(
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
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = { model.clearStack(profile.id); onClose() },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.review_discard), fontSize = 17.sp, color = InkSoft) }
            }
        }
    }
}
