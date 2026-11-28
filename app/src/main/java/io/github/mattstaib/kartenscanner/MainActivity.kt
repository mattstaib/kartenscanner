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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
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
        val testImage = if (BuildConfig.TEST_HOOKS) intent.getStringExtra("testImage") else null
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

private val Tabs = listOf(
    AppIcons.Camera to R.string.tab_scan,
    AppIcons.Cards to R.string.tab_collection,
    AppIcons.Trade to R.string.tab_trade,
    Icons.Filled.Settings to R.string.tab_more,
)

@Composable
fun App(model: AppModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    if (model.data.profiles.isEmpty()) {
        Scaffold { pad ->
            Column(
                Modifier.fillMaxSize().padding(pad).padding(Space.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("🃏✨", fontSize = 72.sp)
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                Text(
                    stringResource(R.string.welcome_text),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        ProfileEditor(model, null, onDone = {}, canCancel = false)
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tabs.forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (tab) {
                0 -> ScanScreen(model)
                1 -> CollectionScreen(model, onScan = { tab = 0 })
                2 -> TradeScreen(model)
                else -> MoreScreen(model)
            }
        }
    }
}
