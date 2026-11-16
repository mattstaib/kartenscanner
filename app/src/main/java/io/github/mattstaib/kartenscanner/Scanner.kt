package io.github.mattstaib.kartenscanner

import android.os.SystemClock
import android.util.Log
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.Executors

enum class ScanStatus(val label: String) {
    Idle("Halte eine Karte in den Rahmen"),
    Closer("Näher ran – die kleine Nummer unten muss scharf sein"),
    Reading("Ich schaue nach …"),
    NotFound("Diese Karte kenne ich nicht – versuch es nochmal"),
    Offline("Kein Internet – Scannen braucht Internet"),
}

/**
 * Decides when the text seen by the camera is a new card and looks it up.
 * All methods run on the main thread.
 */
class ScanEngine(private val recognizer: Recognizer, private val scope: CoroutineScope) {
    var status by mutableStateOf(ScanStatus.Idle)
        private set
    var onFound: (ScanResult) -> Unit = {}

    /** While true (a dialog is open) the camera keeps running but nothing is scanned. */
    var paused = false

    private var acceptedKey: String? = null
    private var pendingKey: String? = null
    private var pendingCount = 0
    private var lastHitAt = 0L
    private var busy = false
    private val failures = HashMap<String, Int>()

    /** Forget the card in view, so showing it again counts as a new scan. */
    fun reset() {
        acceptedKey = null
        pendingKey = null
        pendingCount = 0
    }

    fun onText(text: String) {
        if (paused) return
        val now = SystemClock.elapsedRealtime()
        val index = recognizer.sets
        if (index == null) {
            if (!busy) {
                busy = true
                scope.launch {
                    try {
                        recognizer.ensureSets()
                        status = ScanStatus.Idle
                    } catch (e: IOException) {
                        status = ScanStatus.Offline
                    } finally {
                        busy = false
                    }
                }
            }
            return
        }
        val hit = OcrParser.hits(text).firstOrNull { it.total == null || index.knows(it.total) }
        if (hit == null) {
            pendingKey = null
            pendingCount = 0
            // The card left the frame: the next card may be the same one again.
            if (now - lastHitAt > 1200) acceptedKey = null
            if (!busy) status = if (text.length > 60) ScanStatus.Closer else ScanStatus.Idle
            return
        }
        lastHitAt = now
        if (hit.key == acceptedKey || busy) return
        // Two frames in a row must agree before we trust the number.
        if (hit.key != pendingKey) {
            pendingKey = hit.key
            pendingCount = 1
            return
        }
        if (++pendingCount < 2) return
        busy = true
        status = ScanStatus.Reading
        scope.launch {
            try {
                val fails = failures[hit.key] ?: 0
                val result = recognizer.identify(hit, text, fails)
                if (result != null) {
                    acceptedKey = hit.key
                    failures.remove(hit.key)
                    status = ScanStatus.Idle
                    onFound(result)
                } else {
                    failures[hit.key] = fails + 1
                    status = if (fails >= 2) ScanStatus.NotFound else ScanStatus.Reading
                }
            } catch (e: IOException) {
                status = ScanStatus.Offline
            } catch (e: Exception) {
                Log.e("Karten", "lookup failed", e)
                status = ScanStatus.NotFound
            } finally {
                busy = false
            }
        }
    }
}

@OptIn(ExperimentalGetImage::class)
private fun analyze(proxy: ImageProxy, ocr: TextRecognizer, engine: ScanEngine) {
    val media = proxy.image
    if (media == null) {
        proxy.close()
        return
    }
    ocr.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
        .addOnSuccessListener { engine.onText(it.text) } // main thread
        .addOnCompleteListener { proxy.close() }
}

/** Live camera preview that feeds everything it reads into [engine]. Needs the camera permission. */
@Composable
fun CameraScanner(engine: ScanEngine, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    DisposableEffect(owner, engine) {
        val executor = Executors.newSingleThreadExecutor()
        val ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        future.addListener({
            if (disposed) return@addListener
            try {
                val p = future.get()
                provider = p
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                // The collector number is tiny, so analyse at a high resolution.
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder().setResolutionStrategy(
                            ResolutionStrategy(Size(2560, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                        ).build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                var lastFrame = 0L
                analysis.setAnalyzer(executor) { proxy ->
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastFrame < 200) {
                        proxy.close()
                    } else {
                        lastFrame = now
                        analyze(proxy, ocr, engine)
                    }
                }
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (e: Exception) {
                Log.e("Karten", "camera start failed", e)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            provider?.unbindAll()
            executor.shutdown()
            ocr.close()
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}
