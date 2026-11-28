package io.github.mattstaib.kartenscanner

import android.os.SystemClock
import android.util.Log
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.annotation.StringRes
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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

enum class ScanStatus(@StringRes val label: Int) {
    Idle(R.string.status_idle),
    /** The whole card does not work out: go close to the name. */
    Closer(R.string.status_closer),
    Reading(R.string.status_reading),
    NotFound(R.string.status_not_found),
    Offline(R.string.status_offline),
    /** The name is collected, the number is missing. */
    NeedNumber(R.string.status_need_number),
    /** The number is collected, the name is missing. */
    NeedName(R.string.status_need_name),
}

/** How long text is kept, so the name read from afar and the number read up close add up. */
private const val MEMORY_MS = 5000L

/** How long a collected name or number is kept while the other one is still missing. */
private const val KEEP_MS = 20_000L

/**
 * Decides when the text seen by the camera is a new card and looks it up.
 *
 * The name (top of the card) and the number (bottom) are collected separately, from whatever
 * distance they are readable: in bad light a child can go close to one and then the other, in
 * any order. As soon as both are known the card is looked up.
 * All methods run on the main thread.
 */
class ScanEngine(private val recognizer: Recognizer, private val scope: CoroutineScope) {
    var status by mutableStateOf(ScanStatus.Idle)
        private set
    var onFound: (ScanResult) -> Unit = {}

    /** While true (a dialog is open) the camera keeps running but nothing is scanned. */
    var paused = false

    /** Whether the camera has a flashlight; set by [CameraScanner]. */
    var hasTorch by mutableStateOf(false)

    /** Flashlight on or off; [CameraScanner] switches the camera to match. */
    var torch by mutableStateOf(false)

    /** The collected name, shown to the child; null while not read. */
    var nameRead by mutableStateOf<String?>(null)
        private set

    /** The collected number ("025/165"), shown to the child; null while not read. */
    var numberRead by mutableStateOf<String?>(null)
        private set

    /**
     * True once a name or number has been collected but the card is still not recognized after
     * a moment: then the collected parts and what is missing are shown. A whole card read in one
     * go never gets there, so normal scanning shows nothing extra.
     */
    var guiding by mutableStateOf(false)
        private set

    private var collectedAt = 0L
    private var acceptedKey: String? = null

    /** Normalized name of the accepted card: while it is readable, that card is still in view. */
    private var acceptedName: String? = null

    /** True once a frame without any card text came after the accepted card was last seen. */
    private var emptySinceHit = false
    private var pendingKey: String? = null
    private var pendingCount = 0
    private var lastHitAt = 0L
    private var busy = false
    private val failures = HashMap<String, Int>()
    private var lastFailAt = 0L
    private var troubleSince = 0L
    private var emptySince = 0L

    /** Full text of the frame the name was read from. */
    private var nameText = ""
    private var nameAt = 0L
    private var lastGuess: String? = null
    private var numberHit: NumberHit? = null
    private var numberAt = 0L

    /** Text of the last few frames, for a card seen whole or almost whole. */
    private val recent = ArrayDeque<Pair<Long, String>>()

    /** Forget the card in view, so showing it again counts as a new scan. */
    fun reset() {
        acceptedKey = null
        acceptedName = null
        pendingKey = null
        pendingCount = 0
        forgetCard()
    }

    /** Drops everything collected about the card in view. */
    private fun forgetCard() {
        recent.clear()
        nameRead = null
        nameText = ""
        lastGuess = null
        numberHit = null
        numberRead = null
        troubleSince = 0L
        collectedAt = 0L
        guiding = false
    }

    private fun keepText(now: Long, text: String) {
        if (text.length < 15) return
        recent.addLast(now to text)
        while (recent.size > 30 || now - recent.first().first > MEMORY_MS) recent.removeFirst()
    }

    /** [name] is the card name guessed from the frame ([OcrParser.nameGuess]). */
    fun onText(text: String, name: String? = null) {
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

        // Nothing in view for a while: the card is gone, what was collected belongs to it.
        if (text.length < 15) {
            if (emptySince == 0L) emptySince = now
            if (now - emptySince > 4000) forgetCard()
        } else {
            emptySince = 0L
        }
        if (nameRead != null && now - nameAt > KEEP_MS) {
            nameRead = null
            nameText = ""
        }
        if (numberHit != null && now - numberAt > KEEP_MS) {
            numberHit = null
            numberRead = null
        }
        keepText(now, text)

        // The same name in two frames in a row, so a blurry misreading is not collected.
        var newName = false
        if (name != null && OcrParser.normalize(name) == lastGuess?.let(OcrParser::normalize)) {
            newName = OcrParser.normalize(name) != nameRead?.let(OcrParser::normalize)
            nameRead = name
            nameText = text
            nameAt = now
        }
        lastGuess = name

        val hit = OcrParser.hits(text).firstOrNull { it.total == null || index.knows(it.total) }
        if (nameRead == null && numberHit == null) collectedAt = 0L else if (collectedAt == 0L) collectedAt = now
        guiding = collectedAt != 0L && now - collectedAt > 1500
        if (hit == null) {
            pendingKey = null
            pendingCount = 0
            // The number is unreadable for a moment (glare, refocusing) while the accepted card's
            // name is still in view: it is the same card, not a new one. Without this, a card held
            // still was counted twice.
            val name = acceptedName
            if (acceptedKey != null && name != null && OcrParser.normalize(text).contains(name)) {
                lastHitAt = now
                emptySinceHit = false
            }
            if (text.length < 15) emptySinceHit = true
            // The card left the frame: the next card may be the same one again. Wobbling blurs the
            // number (and often the name) for a while; only an empty frame shows that the card was
            // really taken away, otherwise it takes much longer before the same card counts again.
            if (now - lastHitAt > if (emptySinceHit) 1200 else 4000) {
                acceptedKey = null
                acceptedName = null
            }
            // A number read up close earlier, and now the name too: look the card up.
            val number = numberHit
            if (newName && number != null && number.key != acceptedKey && !busy) {
                lookup(number)
                return
            }
            // Lots of text but no number: the number is too blurry or too dark to read.
            if (text.length <= 60) troubleSince = 0L else if (troubleSince == 0L) troubleSince = now
            if (!busy) status = when {
                guiding && nameRead != null && numberHit == null -> ScanStatus.NeedNumber
                guiding && numberHit != null && nameRead == null -> ScanStatus.NeedName
                troubleSince != 0L && now - troubleSince > 2000 -> ScanStatus.Closer
                else -> ScanStatus.Idle
            }
            return
        }
        lastHitAt = now
        emptySinceHit = false
        troubleSince = 0L
        if (hit.key == acceptedKey) {
            // Still the card we already have: nothing of it may leak into the next card.
            forgetCard()
            return
        }
        if (busy) return
        // Two frames in a row must agree before we trust the number.
        if (hit.key != pendingKey) {
            pendingKey = hit.key
            pendingCount = 1
            return
        }
        if (++pendingCount < 2) return
        numberHit = hit
        numberRead = hit.key
        numberAt = now
        lookup(hit)
    }

    private fun lookup(hit: NumberHit) {
        busy = true
        status = ScanStatus.Reading
        val haveName = nameText.isNotEmpty()
        val seen = (listOf(nameText) + recent.map { it.second }).filter { it.isNotEmpty() }.joinToString("\n")
        scope.launch {
            try {
                val fails = failures[hit.key] ?: 0
                val result = recognizer.identify(hit, seen, fails)
                val now = SystemClock.elapsedRealtime()
                if (result != null) {
                    acceptedKey = hit.key
                    // Short names ("Mew") could turn up in any card's text, so they do not count.
                    acceptedName = OcrParser.normalize(result.card.name).takeIf { it.length >= 4 }
                    forgetCard()
                    failures.remove(hit.key)
                    status = ScanStatus.Idle
                    onFound(result)
                } else {
                    // Without a name, give the child time to show it before falling back to a
                    // guess from the number alone: count at most one failure every few seconds.
                    if (haveName || now - lastFailAt > 2500) {
                        failures[hit.key] = fails + 1
                        lastFailAt = now
                    }
                    status = when {
                        !haveName && guiding -> ScanStatus.NeedName
                        fails >= 2 -> ScanStatus.NotFound
                        else -> ScanStatus.Reading
                    }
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
        .addOnSuccessListener { result -> // main thread
            val lines = result.textBlocks.flatMap { it.lines }.map { OcrLine(it.text, it.boundingBox?.height() ?: 0) }
            engine.onText(result.text, OcrParser.nameGuess(lines))
        }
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
    var camera by remember { mutableStateOf<Camera?>(null) }
    LaunchedEffect(camera, engine.torch) {
        camera?.let { c -> if (c.cameraInfo.hasFlashUnit()) c.cameraControl.enableTorch(engine.torch) }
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
                val c = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                camera = c
                engine.hasTorch = c.cameraInfo.hasFlashUnit()
            } catch (e: Exception) {
                Log.e("Karten", "camera start failed", e)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            camera = null
            // Unbinding switches the light off, so the button must show it off too.
            engine.torch = false
            provider?.unbindAll()
            executor.shutdown()
            ocr.close()
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}
