package io.github.mattstaib.kartenscanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is always light (cream), also when the phone is in dark mode.
        val clear = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.light(clear, clear), SystemBarStyle.light(clear, clear))
        super.onCreate(savedInstanceState)
        // Scanning a pile of cards takes a while: the screen must not switch off meanwhile.
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val testImage = intent.getStringExtra("testImage")
        val testWidth = intent.getIntExtra("testWidth", 0)
        setContent {
            KartenTheme {
                val model: AppModel = viewModel()
                LaunchedEffect(testImage) {
                    if (testImage != null) model.debugRecognize(testImage, testWidth)
                }
                App(model)
            }
        }
    }
}

private val Tabs = listOf("📷" to R.string.tab_scan, "🃏" to R.string.tab_collection, "🔁" to R.string.tab_trade, "⚙️" to R.string.tab_more)

@Composable
fun App(model: AppModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    if (model.data.profiles.isEmpty()) {
        Scaffold(containerColor = Cream) { pad ->
            Column(
                Modifier.fillMaxSize().padding(pad).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("🃏✨", fontSize = 72.sp)
                Text(stringResource(R.string.app_name), fontSize = 34.sp, fontWeight = FontWeight.Black, color = Ink)
                Text(
                    stringResource(R.string.welcome_text),
                    fontSize = 18.sp, color = InkSoft, textAlign = TextAlign.Center,
                )
            }
        }
        ProfileEditor(model, null, onDone = {}, canCancel = false)
        return
    }

    Scaffold(
        containerColor = Cream,
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                Tabs.forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(icon, fontSize = 24.sp) },
                        label = { Text(stringResource(label), fontSize = 14.sp, fontWeight = if (tab == i) FontWeight.Black else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Color(0xFFFFE3A3)),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (tab) {
                0 -> ScanScreen(model)
                1 -> CollectionScreen(model)
                2 -> TradeScreen(model)
                else -> MoreScreen(model)
            }
        }
    }
}
