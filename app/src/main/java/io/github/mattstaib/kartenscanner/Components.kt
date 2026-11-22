@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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

// ---- Buttons ----

/** The one main action of a screen or panel: filled, full height, usually at the bottom. */
@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(PrimaryButtonHeight),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = Space.xl),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 18.sp), maxLines = 1)
    }
}

/** Icon and label inside a button. */
@Composable
fun RowScope.IconLabel(icon: ImageVector, text: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** One choice out of a few, or an on/off filter. */
@Composable
fun ChoiceChip(label: String, selected: Boolean, leadingIcon: ImageVector? = null, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        leadingIcon = (leadingIcon ?: if (selected) Icons.Filled.Check else null)?.let { icon ->
            { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
        },
    )
}

/** Optional switch: "this copy glitters", which swaps in the glitter price. */
@Composable
fun GlitterToggle(on: Boolean, onToggle: () -> Unit) {
    ChoiceChip(stringResource(if (on) R.string.glitter_on else R.string.glitter_off), on, onClick = onToggle)
}

/** Two or three views of the same screen. */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
            ) { Text(label, maxLines = 1) }
        }
    }
}

// ---- Content blocks ----

/** A white block on the cream background: a group of settings, a list row, a summary. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(Space.l),
            content = content,
        )
    }
}

/** What a screen shows when there is nothing yet, with the action that changes that. */
@Composable
fun EmptyState(
    emoji: String,
    title: String?,
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxSize().padding(Space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(emoji, fontSize = 64.sp)
        Spacer(Modifier.height(Space.s))
        if (title != null) Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(Space.xl))
            action()
        }
    }
}

/** Small coloured label: a count, "you have 2×", a trophy. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, textColor: Color = Color.White) {
    Box(modifier.background(color, CircleShape).padding(horizontal = Space.s + 2.dp, vertical = 2.dp)) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = textColor, maxLines = 1)
    }
}

// ---- Profiles ----

/** The row of collectors. One tap switches who the app is working for. */
@Composable
fun ProfileBar(model: AppModel, modifier: Modifier = Modifier, badge: (Profile) -> String? = { null }) {
    val active = model.activeProfile
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Space.m, vertical = Space.s),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        model.data.profiles.forEach { p ->
            val on = p.id == active?.id
            Surface(
                onClick = { model.setActive(p.id) },
                shape = CircleShape,
                color = if (on) p.tint else MaterialTheme.colorScheme.surfaceContainerLowest,
                border = if (on) null else BorderStroke(2.dp, p.tint.copy(alpha = 0.45f)),
                shadowElevation = if (on) 3.dp else 0.dp,
            ) {
                Row(
                    Modifier.padding(start = 6.dp, end = Space.l, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarDot(p, 40.dp)
                    Spacer(Modifier.width(Space.s))
                    Text(
                        p.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (on) Color.White else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    badge(p)?.let {
                        Spacer(Modifier.width(Space.s))
                        Pill(it, if (on) Color.White else p.tint, textColor = if (on) p.tint else Color.White)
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
    shape: Shape = MaterialTheme.shapes.small,
) {
    Box(
        modifier
            .aspectRatio(63f / 88f)
            .clip(shape)
            .background(CardPlaceholder),
        contentAlignment = Alignment.Center,
    ) {
        // The name is a stand-in for a missing picture; under a faded picture it would show through.
        if (url == null || !dimmed) {
            Text(
                name,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(Space.xs),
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

// ---- Dialogs ----

/**
 * A dialog that covers the whole screen, drawn edge to edge like the main screens.
 * Close sits top left, the dialog's own actions (favourite, delete) top right.
 */
@Composable
fun FullScreenDialog(
    title: String,
    onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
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
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                TopAppBar(
                    title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.close)) }
                    },
                    actions = actions,
                    windowInsets = WindowInsets(0),
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
                content()
            }
        }
    }
}

/** Asks before something is deleted or replaced. The confirming button is red. */
@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            TextButton(onClick = onConfirm, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text(confirm)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Create or edit a collector: name, avatar, colour. */
@Composable
fun ProfileEditor(model: AppModel, existing: Profile?, onDone: () -> Unit, canCancel: Boolean = true) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var avatar by remember { mutableStateOf(existing?.avatar ?: Avatars[model.data.profiles.size % Avatars.size]) }
    var color by remember { mutableIntStateOf(existing?.color ?: (model.data.profiles.size % ProfileColors.size)) }
    AlertDialog(
        onDismissRequest = { if (canCancel) onDone() },
        title = { Text(stringResource(if (existing == null) R.string.profile_new_title else R.string.profile_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(14) },
                    label = { Text(stringResource(R.string.profile_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Space.l))
                Text(stringResource(R.string.profile_avatar), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(Space.xs))
                // 48 dp per choice, four in a row: big enough for small fingers.
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, maxItemsInEachRow = 4) {
                    Avatars.forEach { a ->
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (a == avatar) ProfileColors[color].copy(alpha = 0.3f) else Color.Transparent)
                                .clickable { avatar = a },
                            contentAlignment = Alignment.Center,
                        ) { Text(a, fontSize = 26.sp) }
                    }
                }
                Spacer(Modifier.height(Space.l))
                Text(stringResource(R.string.profile_color), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(Space.xs))
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, maxItemsInEachRow = 4) {
                    ProfileColors.forEachIndexed { i, c ->
                        Box(Modifier.size(48.dp).clickable { color = i }, contentAlignment = Alignment.Center) {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(if (i == color) 4.dp else 0.dp, if (i == color) Ink else Color.Transparent, CircleShape),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    model.saveProfile(existing?.id, name.trim(), color, avatar)
                    onDone()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = if (canCancel) {
            { TextButton(onClick = onDone) { Text(stringResource(R.string.cancel)) } }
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

    FullScreenDialog(stringResource(R.string.search_title), onClose) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.search_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, capitalization = KeyboardCapitalization.Words),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            trailingIcon = {
                IconButton(onClick = { search() }, enabled = !busy) {
                    Icon(Icons.Filled.Search, stringResource(R.string.search_button))
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = Space.s),
        )
        when {
            busy -> Box(Modifier.fillMaxWidth().padding(Space.xxl), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            message != null -> Text(message!!, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(Space.xl))
            results == null -> Text(
                stringResource(R.string.search_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(Space.xl),
            )
        }
        results?.let { list ->
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(Space.m),
                horizontalArrangement = Arrangement.spacedBy(Space.m),
                verticalArrangement = Arrangement.spacedBy(Space.m),
                modifier = Modifier.weight(1f),
            ) {
                items(list, key = { it.id }) { b ->
                    Column(
                        Modifier.clip(MaterialTheme.shapes.small).clickable(enabled = !busy) {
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
                        Text(b.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(b.id, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

// ---- Effects ----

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
