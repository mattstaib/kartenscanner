package io.github.mattstaib.kartenscanner

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

val Cream = Color(0xFFFFF7E8)
val Ink = Color(0xFF1F2340)
val InkSoft = Color(0xFF6B6F8A)
val Brand = Color(0xFF3E63DD)
val Gold = Color(0xFFFFB224)
val Danger = Color(0xFFD93D42)
val Night = Color(0xFF14172B)

val ProfileColors = listOf(
    Color(0xFFE5484D), Color(0xFFF76B15), Color(0xFFDDA000), Color(0xFF30A46C),
    Color(0xFF12A594), Color(0xFF3E63DD), Color(0xFF8E4EC6), Color(0xFFD6409F),
)
val Avatars = listOf(
    "🦊", "🐱", "🐉", "🦄", "🐢", "🦋", "🐰", "🐼",
    "🦁", "🐸", "⚡", "🔥", "💧", "🌿", "⭐", "🌙",
)

val Profile.tint: Color get() = ProfileColors[color.mod(ProfileColors.size)]

/** "3 cards" in the app language. */
@Composable
fun cardsText(n: Int): String = pluralStringResource(R.plurals.cards_count, n, n)

/** A card counts as a "treasure" from this value (CHF) upwards. */
const val TREASURE_CHF = 5.0

@Composable
fun KartenTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Brand,
            onPrimary = Color.White,
            secondary = Gold,
            background = Cream,
            onBackground = Ink,
            surface = Color.White,
            onSurface = Ink,
            surfaceVariant = Color(0xFFF1E9D8),
            onSurfaceVariant = InkSoft,
            surfaceContainer = Color.White,
            surfaceContainerHigh = Color.White,
            surfaceContainerLow = Color.White,
            error = Danger,
        ),
        content = content,
    )
}

/** The row of collectors. One tap switches who the app is working for. */
@Composable
fun ProfileBar(model: AppModel, modifier: Modifier = Modifier, badge: (Profile) -> String? = { null }) {
    val active = model.activeProfile
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        model.data.profiles.forEach { p ->
            val on = p.id == active?.id
            Surface(
                shape = RoundedCornerShape(50),
                color = if (on) p.tint else Color.White,
                border = if (on) null else BorderStroke(2.dp, p.tint.copy(alpha = 0.45f)),
                shadowElevation = if (on) 4.dp else 0.dp,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { model.setActive(p.id) },
            ) {
                Row(
                    Modifier.padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarDot(p, 40.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        p.name,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (on) Color.White else Ink,
                        maxLines = 1,
                    )
                    badge(p)?.let {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .background(if (on) Color.White else p.tint, CircleShape)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(it, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) p.tint else Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AvatarDot(p: Profile, size: Dp) {
    Box(
        Modifier.size(size).background(Color.White, CircleShape).border(2.dp, p.tint, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(p.avatar, fontSize = (size.value * 0.55f).sp)
    }
}

/** Card picture in the real card proportions, with a readable placeholder when there is no image. */
@Composable
fun CardImage(
    url: String?,
    name: String,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    corner: Dp = 8.dp,
) {
    Box(
        modifier
            .aspectRatio(63f / 88f)
            .clip(RoundedCornerShape(corner))
            .background(Color(0xFFE6E0D2)),
        contentAlignment = Alignment.Center,
    ) {
        // The name is a stand-in for a missing picture; under a faded picture it would show through.
        if (url == null || !dimmed) {
            Text(
                name,
                fontSize = 11.sp,
                color = InkSoft,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(4.dp),
            )
        }
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                colorFilter = if (dimmed) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null,
                modifier = Modifier.fillMaxSize().alpha(if (dimmed) 0.35f else 1f),
            )
        }
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, textColor: Color = Color.White) {
    Box(modifier.background(color, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp)) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1)
    }
}

/** Optional switch: "this copy glitters", which swaps in the glitter price. */
@Composable
fun GlitterToggle(on: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (on) Gold else Color.White)
            .border(2.dp, Gold, RoundedCornerShape(50))
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(stringResource(if (on) R.string.glitter_on else R.string.glitter_off), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
    }
}

/** Two or three big choices in one rounded bar. */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(
        modifier
            .background(Color(0xFFF1E9D8), RoundedCornerShape(50))
            .padding(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Ink else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Ink)
            }
        }
    }
}

@Composable
fun BigButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Brand,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(54.dp),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** A dialog that covers the whole screen, drawn edge to edge like the main screens. */
@Composable
fun FullScreenDialog(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        SideEffect {
            // Dark status bar icons on the cream background, as in the activity window.
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                val insets = WindowCompat.getInsetsController(window, view)
                insets.isAppearanceLightStatusBars = true
                insets.isAppearanceLightNavigationBars = true
            }
        }
        Surface(Modifier.fillMaxSize(), color = Cream) {
            Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) { content() }
        }
    }
}

@Composable
fun DialogHeader(title: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Black, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        TextButton(onClick = onClose) { Text("✕", fontSize = 26.sp, color = Ink) }
    }
}

/** Create or edit a collector: name, avatar, colour. */
@Composable
fun ProfileEditor(model: AppModel, existing: Profile?, onDone: () -> Unit, canCancel: Boolean = true) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var avatar by remember { mutableStateOf(existing?.avatar ?: Avatars[model.data.profiles.size % Avatars.size]) }
    var color by remember { mutableIntStateOf(existing?.color ?: (model.data.profiles.size % ProfileColors.size)) }
    AlertDialog(
        onDismissRequest = { if (canCancel) onDone() },
        title = { Text(stringResource(if (existing == null) R.string.profile_new_title else R.string.profile_edit_title), fontWeight = FontWeight.Black) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(14) },
                    label = { Text(stringResource(R.string.profile_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.profile_avatar), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Avatars.chunked(8).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { a ->
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (a == avatar) ProfileColors[color].copy(alpha = 0.3f) else Color.Transparent)
                                    .clickable { avatar = a },
                                contentAlignment = Alignment.Center,
                            ) { Text(a, fontSize = 22.sp) }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.profile_color), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ProfileColors.forEachIndexed { i, c ->
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(if (i == color) 4.dp else 0.dp, if (i == color) Ink else Color.Transparent, CircleShape)
                                .clickable { color = i },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    model.saveProfile(existing?.id, name.trim(), color, avatar)
                    onDone()
                },
            ) { Text(stringResource(R.string.save), fontSize = 17.sp) }
        },
        dismissButton = if (canCancel) {
            { TextButton(onClick = onDone) { Text(stringResource(R.string.cancel), fontSize = 17.sp) } }
        } else null,
    )
}

/** Type a card name, pick the right picture. The fallback when the camera cannot read a card. */
@Composable
fun SearchDialog(model: AppModel, onClose: () -> Unit, onPick: (Card) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Brief>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val nothingFound = stringResource(R.string.search_nothing)
    val offline = stringResource(R.string.error_offline)
    val loadFailed = stringResource(R.string.search_load_failed)

    fun search() {
        val q = query.trim()
        if (q.length < 2 || busy) return
        // Dropping the focus is what reliably closes the keyboard inside a dialog.
        focus.clearFocus()
        keyboard?.hide()
        busy = true
        message = null
        scope.launch {
            try {
                val valid = model.recognizer.ensureSets().ids
                val found = coroutineScope {
                    cardLanguages().map { lang -> async { Tcgdex.searchByName(lang, q) } }.awaitAll().flatten()
                }
                val merged = found.distinctBy { it.id }
                    .filter { it.id.substringBeforeLast('-') in valid }
                    .sortedByDescending { it.image != null }
                    .take(90)
                results = merged
                if (merged.isEmpty()) message = nothingFound
            } catch (e: Exception) {
                message = offline
            } finally {
                busy = false
            }
        }
    }

    FullScreenDialog(onClose) {
        Column(Modifier.fillMaxSize()) {
            DialogHeader(stringResource(R.string.search_title), onClose)
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, capitalization = KeyboardCapitalization.Words),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                BigButton("🔎", onClick = { search() }, enabled = !busy)
            }
            when {
                busy -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                message != null -> Text(message!!, fontSize = 18.sp, modifier = Modifier.padding(24.dp))
                results == null -> Text(stringResource(R.string.search_hint), fontSize = 18.sp, color = InkSoft, modifier = Modifier.padding(24.dp))
            }
            results?.let { list ->
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(list, key = { it.id }) { b ->
                        Column(
                            Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !busy) {
                                busy = true
                                scope.launch {
                                    try {
                                        val card = model.fetchFull(b)
                                        if (card != null) onPick(card) else message = loadFailed
                                    } catch (e: Exception) {
                                        message = offline
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CardImage(b.image?.let { "$it/low.webp" }, b.name)
                            Text(b.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(b.id, fontSize = 11.sp, color = InkSoft, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** A burst of gold sparkles, played once per [trigger] change. */
@Composable
fun Sparkles(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger == 0) return
    val progress = remember(trigger) { Animatable(0f) }
    val particles = remember(trigger) {
        val rnd = Random(trigger)
        List(46) {
            floatArrayOf(
                rnd.nextFloat() * 2f * PI.toFloat(), // direction
                0.35f + rnd.nextFloat() * 0.75f,     // distance
                3f + rnd.nextFloat() * 7f,           // size
                rnd.nextFloat() * 0.25f,             // delay
            )
        }
    }
    LaunchedEffect(trigger) { progress.animateTo(1f, tween(1500, easing = LinearEasing)) }
    val t = progress.value
    if (t >= 1f) return
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val reach = size.minDimension * 0.6f
        particles.forEachIndexed { i, p ->
            val local = ((t - p[3]) / (1f - p[3])).coerceIn(0f, 1f)
            if (local <= 0f) return@forEachIndexed
            val eased = 1f - (1f - local) * (1f - local)
            val pos = Offset(
                center.x + cos(p[0]) * reach * p[1] * eased,
                center.y + sin(p[0]) * reach * p[1] * eased + local * local * reach * 0.25f,
            )
            val fade = (1f - local).coerceIn(0f, 1f)
            val r = p[2] * density * (0.6f + 0.4f * fade)
            val color = if (i % 3 == 0) Color.White else Gold
            // four-pointed star: two crossed strokes plus a dot
            drawLine(color.copy(alpha = fade), Offset(pos.x - r, pos.y), Offset(pos.x + r, pos.y), strokeWidth = r * 0.45f)
            drawLine(color.copy(alpha = fade), Offset(pos.x, pos.y - r), Offset(pos.x, pos.y + r), strokeWidth = r * 0.45f)
            drawCircle(color.copy(alpha = fade), r * 0.4f, pos)
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Black) },
        text = { Text(text, fontSize = 17.sp) },
        confirmButton = {
            Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = Danger)) {
                Text(confirm, fontSize = 17.sp)
            }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), fontSize = 17.sp) } },
    )
}
