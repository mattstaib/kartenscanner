package io.github.mattstaib.kartenscanner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(stringResource(R.string.more_title), fontSize = 30.sp, fontWeight = FontWeight.Black)

        Section(stringResource(R.string.profile_new_title)) {
            model.data.profiles.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { editing = p }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarDot(p, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        val owned = model.ownedBy(p.id)
                        Text(
                            owned.sumOf { it.qty }.let { n ->
                                pluralStringResource(R.plurals.profile_summary, n, n, money(model.chf(model.valueEur(owned))))
                            },
                            fontSize = 14.sp, color = InkSoft,
                        )
                    }
                    TextButton(onClick = { editing = p }) { Text(stringResource(R.string.edit), fontSize = 15.sp) }
                    TextButton(onClick = { deleting = p }) { Text("🗑", fontSize = 18.sp) }
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { adding = true }) { Text(stringResource(R.string.add_person), fontSize = 16.sp) }
        }

        Section(stringResource(R.string.section_prices)) {
            Text(
                stringResource(R.string.prices_info),
                fontSize = 15.sp, color = InkSoft,
            )
            Spacer(Modifier.height(4.dp))
            val rate = String.format(Locale.ROOT, "%.3f", model.data.eurChf)
            Text(
                if (model.data.eurChfAt > 0) {
                    stringResource(R.string.exchange_rate_date, rate, shortDate(model.data.eurChfAt))
                } else {
                    stringResource(R.string.exchange_rate, rate)
                },
                fontSize = 15.sp, color = InkSoft,
            )
            Spacer(Modifier.height(8.dp))
            BigButton(stringResource(if (refreshing) R.string.loading else R.string.refresh_prices), enabled = !refreshing, onClick = {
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
            })
            priceStatus?.let { Text(it, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp)) }
        }

        Section(stringResource(R.string.section_backup)) {
            Text(
                stringResource(R.string.backup_info),
                fontSize = 15.sp, color = InkSoft,
            )
            Spacer(Modifier.height(8.dp))
            Row {
                OutlinedButton(onClick = {
                    val day = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                    exporter.launch(context.getString(R.string.backup_filename, day))
                }) { Text(stringResource(R.string.backup_export), fontSize = 16.sp) }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }) {
                    Text(stringResource(R.string.backup_import), fontSize = 16.sp)
                }
            }
            backupStatus?.let { Text(it, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
        Spacer(Modifier.height(24.dp))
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

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(16.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(16.dp)) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        content()
    }
}
