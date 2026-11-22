package io.github.mattstaib.kartenscanner

import android.app.LocaleManager
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MoreScreen(model: AppModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Profile?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Profile?>(null) }
    var priceStatus by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<String?>(null) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            backupStatus = runCatching {
                context.contentResolver.openOutputStream(uri)!!.use { it.write(model.exportJson().toByteArray()) }
                context.getString(R.string.backup_saved)
            }.getOrElse { context.getString(R.string.backup_save_failed) }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()
            if (text == null) backupStatus = context.getString(R.string.backup_read_failed) else pendingImport = text
        }
    }

    fun refreshPrices() {
        if (refreshing) return
        refreshing = true
        priceStatus = context.getString(R.string.loading)
        scope.launch {
            val failed = runCatching {
                model.refreshPrices { done, total -> priceStatus = context.getString(R.string.refresh_progress, done, total) }
            }.getOrElse { -1 }
            priceStatus = when {
                failed < 0 -> context.getString(R.string.error_offline)
                failed == 0 -> context.getString(R.string.prices_current)
                else -> context.resources.getQuantityString(R.plurals.prices_failed, failed, failed)
            }
            refreshing = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = Space.l)) {
        Text(stringResource(R.string.more_title), style = MaterialTheme.typography.headlineMedium)

        // People: tap a row to edit it, the bin deletes it, the button below adds one.
        Section(stringResource(R.string.profile_new_title)) {
            model.data.profiles.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { editing = p }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarDot(p, 44.dp)
                    Spacer(Modifier.width(Space.m))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        val owned = model.ownedBy(p.id)
                        Text(
                            owned.sumOf { it.qty }.let { n ->
                                pluralStringResource(R.plurals.profile_summary, n, n, model.label(model.totalOwned(owned)))
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { deleting = p }) {
                        Icon(Icons.Filled.Delete, stringResource(R.string.delete_profile_title, p.name), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(Space.s))
            OutlinedButton(onClick = { adding = true }) { IconLabel(Icons.Filled.Add, stringResource(R.string.add_person)) }
        }

        Section(stringResource(R.string.section_settings)) {
            LanguageSetting()
            Setting(stringResource(R.string.setting_currency)) {
                Currency.entries.forEach { c -> ChoiceChip(c.symbol, model.currency == c) { model.setCurrency(c) } }
            }
            Setting(stringResource(R.string.setting_source)) {
                PriceSource.entries.forEach { s ->
                    ChoiceChip(s.title, model.source == s) {
                        model.setSource(s)
                        // Cards saved before TCGplayer was read have no USD price yet: fetch them now.
                        if (model.needsPriceRefresh) refreshPrices()
                    }
                }
            }
            if (model.source == PriceSource.Tcgplayer) {
                Hint(stringResource(R.string.source_hint_tcgplayer))
            }
        }

        Section(stringResource(R.string.section_prices)) {
            Hint(
                stringResource(
                    if (model.source == PriceSource.Tcgplayer) R.string.prices_info_tcgplayer else R.string.prices_info_cardmarket
                ),
            )
            model.rateLabel()?.let { rate ->
                Spacer(Modifier.height(Space.xs))
                Hint(
                    if (model.data.eurChfAt > 0) {
                        stringResource(R.string.exchange_rate_date, rate, shortDate(model.data.eurChfAt))
                    } else {
                        stringResource(R.string.exchange_rate, rate)
                    },
                )
            }
            Spacer(Modifier.height(Space.m))
            OutlinedButton(enabled = !refreshing, onClick = { refreshPrices() }) {
                IconLabel(Icons.Filled.Refresh, stringResource(if (refreshing) R.string.loading else R.string.refresh_prices))
            }
            priceStatus?.let { Status(it) }
        }

        Section(stringResource(R.string.section_backup)) {
            Hint(stringResource(R.string.backup_info))
            Spacer(Modifier.height(Space.m))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedButton(onClick = {
                    val day = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                    exporter.launch(context.getString(R.string.backup_filename, day))
                }) { Text(stringResource(R.string.backup_export)) }
                OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }) {
                    Text(stringResource(R.string.backup_import))
                }
            }
            backupStatus?.let { Status(it) }
        }
    }

    if (adding) ProfileEditor(model, null, onDone = { adding = false })
    editing?.let { p -> ProfileEditor(model, p, onDone = { editing = null }) }
    deleting?.let { p ->
        val count = model.ownedBy(p.id).sumOf { it.qty }
        ConfirmDialog(
            title = stringResource(R.string.delete_profile_title, p.name),
            text = if (count > 0) {
                pluralStringResource(R.plurals.delete_profile_with_cards, count, p.name, count)
            } else {
                stringResource(R.string.delete_profile_empty)
            },
            confirm = stringResource(R.string.delete),
            onConfirm = { model.deleteProfile(p.id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
    pendingImport?.let { text ->
        ConfirmDialog(
            title = stringResource(R.string.import_title),
            text = stringResource(R.string.import_text),
            confirm = stringResource(R.string.replace),
            onConfirm = {
                backupStatus = context.getString(if (model.importJson(text)) R.string.import_done else R.string.import_invalid)
                pendingImport = null
            },
            onDismiss = { pendingImport = null },
        )
    }
}

/** A date the way people write it in the app language, e.g. 19.11.26 or 11/19/26. */
fun shortDate(millis: Long): String = DateFormat.getDateInstance(DateFormat.SHORT).format(Date(millis))

/** One setting: a label and a row of choices that scrolls when it does not fit. */
@Composable
private fun Setting(label: String, choices: @Composable () -> Unit) {
    Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Space.s))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        choices()
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The result of the section's action, right under its button. */
@Composable
private fun Status(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Space.s))
}

/** Language names as people know them in their own language, so anyone finds theirs. */
private val LANGUAGES = listOf("de" to "Deutsch", "en" to "English", "fr" to "Français", "it" to "Italiano", "es" to "Español")

/**
 * The app's own language, independent of the phone's (Android 13 and newer; older phones
 * follow the phone's language). Choosing one restarts the screen in that language.
 */
@Composable
private fun LanguageSetting() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val manager = context.getSystemService(LocaleManager::class.java) ?: return
    val current = manager.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language
    fun choose(lang: String?) {
        manager.applicationLocales = if (lang == null) {
            LocaleList.getEmptyLocaleList()
        } else {
            // Keep the phone's region, so dates and the default currency stay as they were.
            val region = Resources.getSystem().configuration.locales[0].country
            LocaleList.forLanguageTags(if (region.isEmpty()) lang else "$lang-$region")
        }
    }
    Setting(stringResource(R.string.setting_language)) {
        ChoiceChip(stringResource(R.string.language_system), current == null) { choose(null) }
        LANGUAGES.forEach { (code, name) -> ChoiceChip(name, current == code) { choose(code) } }
    }
}

/** A group on the More screen: title, content, and the group's own button at the end. */
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(Space.l))
    Panel {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(Space.s))
        content()
    }
}
