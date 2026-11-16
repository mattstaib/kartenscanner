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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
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
                "Sicherung gespeichert ✔"
            }.getOrElse { "Speichern hat nicht geklappt." }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()
            if (text == null) backupStatus = "Die Datei konnte nicht gelesen werden." else pendingImport = text
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Mehr", fontSize = 30.sp, fontWeight = FontWeight.Black)

        Section("Wer sammelt?") {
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
                            "${owned.sumOf { it.qty }} Karten · CHF ${money(model.chf(model.valueEur(owned)))}",
                            fontSize = 14.sp, color = InkSoft,
                        )
                    }
                    TextButton(onClick = { editing = p }) { Text("Ändern", fontSize = 15.sp) }
                    TextButton(onClick = { deleting = p }) { Text("🗑", fontSize = 18.sp) }
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { adding = true }) { Text("＋ Neue Person", fontSize = 16.sp) }
        }

        Section("Preise") {
            Text(
                "Die Preise kommen vom Marktplatz Cardmarket (Europa) und gelten für gut erhaltene Karten. " +
                    "Es sind Richtwerte – glitzernde Sonderversionen können mehr wert sein.",
                fontSize = 15.sp, color = InkSoft,
            )
            Spacer(Modifier.height(4.dp))
            val rateDate = if (model.data.eurChfAt > 0) {
                " (Stand " + SimpleDateFormat("d.M.yyyy", Locale.ROOT).format(Date(model.data.eurChfAt)) + ")"
            } else ""
            Text("Wechselkurs: 1 € = CHF ${String.format(Locale.ROOT, "%.3f", model.data.eurChf)}$rateDate", fontSize = 15.sp, color = InkSoft)
            Spacer(Modifier.height(8.dp))
            BigButton(if (refreshing) "Lädt …" else "Alle Preise auffrischen", enabled = !refreshing, onClick = {
                refreshing = true
                priceStatus = "Lädt …"
                scope.launch {
                    val failed = runCatching {
                        model.refreshPrices { done, total -> priceStatus = "$done von $total Karten …" }
                    }.getOrElse { -1 }
                    priceStatus = when {
                        failed < 0 -> "Das hat nicht geklappt. Ist das Internet an?"
                        failed == 0 -> "Alle Preise sind aktuell ✔"
                        else -> "Fertig – $failed Karten konnten nicht geladen werden."
                    }
                    refreshing = false
                }
            })
            priceStatus?.let { Text(it, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp)) }
        }

        Section("Sicherung") {
            Text(
                "Alle Sammlungen liegen nur auf diesem Handy. Mit einer Sicherung gehen sie nicht verloren, wenn das Handy kaputtgeht.",
                fontSize = 15.sp, color = InkSoft,
            )
            Spacer(Modifier.height(8.dp))
            Row {
                OutlinedButton(onClick = {
                    val day = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                    exporter.launch("kartensammlung-$day.json")
                }) { Text("Sichern", fontSize = 16.sp) }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }) {
                    Text("Wiederherstellen", fontSize = 16.sp)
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
            title = "${p.name} löschen?",
            text = if (count > 0) "Die Sammlung von ${p.name} mit $count Karten wird auch gelöscht." else "Das Profil wird gelöscht.",
            confirm = "Löschen",
            onConfirm = { model.deleteProfile(p.id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
    pendingImport?.let { text ->
        ConfirmDialog(
            title = "Sicherung einspielen?",
            text = "Alle jetzigen Profile und Sammlungen werden durch die Sicherung ersetzt.",
            confirm = "Ersetzen",
            onConfirm = {
                backupStatus = if (model.importJson(text)) "Sicherung eingespielt ✔" else "Das ist keine gültige Sicherung."
                pendingImport = null
            },
            onDismiss = { pendingImport = null },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(16.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(16.dp)) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        content()
    }
}
