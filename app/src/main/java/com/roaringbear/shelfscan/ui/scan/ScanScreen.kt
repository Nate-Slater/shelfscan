package com.roaringbear.shelfscan.ui.scan

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.roaringbear.shelfscan.metadata.Isbn
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Live camera scanner.
 *
 * Strategy: barcode first (an ISBN is read almost instantly and is exact), and
 * when the frame has no barcode, fall back to on-device OCR of the cover. Both
 * run on the analysis executor; the UI is only notified from the main thread.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    isWorking: Boolean,
    message: String?,
    onBarcode: (String) -> Unit,
    onOcrText: (String) -> Unit,
    onManualEntry: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan a book") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    !hasPermission -> Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "ShelfScan needs the camera to read book barcodes and covers.",
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("Allow camera")
                        }
                    }

                    else -> CameraScanner(
                        onBarcode = onBarcode,
                        onOcrText = onOcrText
                    )
                }

                if (isWorking) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                }
            }

            Text(
                "Point the camera at the barcode on the back cover. If there is no barcode, " +
                    "fill the frame with the title and hold still — ShelfScan will read the text.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (message != null) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onManualEntry,
                    modifier = Modifier.weight(1f)
                ) { Text("Enter manually") }
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.weight(1f)
                ) { Text("Done") }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CameraScanner(
    onBarcode: (String) -> Unit,
    onOcrText: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val barcodeClient = remember { BarcodeScanning.getClient() }
    val textClient = remember {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    val locked = remember { AtomicBoolean(false) }
    var torchOn by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }

    // The frame loop is stateful across recompositions.
    val scanner = remember {
        FrameScanner(
            onIsbn = { isbn ->
                if (locked.compareAndSet(false, true)) onBarcode(isbn)
            },
            onText = { text ->
                if (locked.compareAndSet(false, true)) onOcrText(text)
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            locked.set(true)
            barcodeClient.close()
            textClient.close()
            executor.shutdown()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }
                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                providerFuture.addListener({
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { useCase ->
                            useCase.setAnalyzer(executor) { proxy ->
                                scanner.analyze(proxy, barcodeClient, textClient)
                            }
                        }
                    runCatching {
                        provider.unbindAll()
                        camera = provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    }.onFailure { error ->
                        Log.w("ShelfScan", "Camera bind failed", error)
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            }
        )

        TextButton(
            onClick = {
                torchOn = !torchOn
                camera?.cameraControl?.enableTorch(torchOn)
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            Text(if (torchOn) "Light off" else "Light on", color = Color.White)
        }
    }
}

/**
 * Frame handler. Barcodes are attempted on every frame; OCR is rate limited
 * because it is much more expensive and the user needs time to aim.
 */
private class FrameScanner(
    private val onIsbn: (String) -> Unit,
    private val onText: (String) -> Unit
) {
    private var lastOcrAt = 0L
    private var ocrAttempts = 0

    fun analyze(proxy: ImageProxy, barcodeClient: com.google.mlkit.vision.barcode.BarcodeScanner, textClient: com.google.mlkit.vision.text.TextRecognizer) {
        val mediaImage = proxy.image
        if (mediaImage == null) {
            proxy.close()
            return
        }
        val rotation = proxy.imageInfo.rotationDegrees
        val image = InputImage.fromMediaImage(mediaImage, rotation)

        fun attemptOcr() {
            val now = System.currentTimeMillis()
            if (now - lastOcrAt < OCR_INTERVAL_MS || ocrAttempts >= MAX_OCR_ATTEMPTS) {
                proxy.close()
                return
            }
            lastOcrAt = now
            ocrAttempts++
            textClient.process(image)
                .addOnSuccessListener { result ->
                    val text = result.text
                    if (text.contains(Regex("[A-Za-z]{3,}"))) onText(text)
                }
                .addOnCompleteListener { proxy.close() }
        }

        barcodeClient.process(image)
            .addOnSuccessListener { barcodes ->
                val isbn = barcodes.asSequence()
                    .mapNotNull(Barcode::getRawValue)
                    .mapNotNull(Isbn::toIsbn13)
                    .firstOrNull()
                if (isbn != null) {
                    proxy.close()
                    onIsbn(isbn)
                } else {
                    attemptOcr()
                }
            }
            .addOnFailureListener { attemptOcr() }
    }

    private companion object {
        const val OCR_INTERVAL_MS = 1_400L
        const val MAX_OCR_ATTEMPTS = 6
    }
}
