package com.aniko.app.feature.pairing

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aniko.player.isAndroidTv
import com.aniko.ui.i18n.LocalStrings
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

actual fun isPhoneTvPairingSupported(): Boolean = !isAndroidTv()

@Composable
actual fun TvPairingCameraContent(
    onQrCodeScanned: (String) -> Unit,
    onCameraError: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result -> granted = result }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }

    if (granted) {
        CameraPreview(onQrCodeScanned, onCameraError, modifier)
    } else {
        Column(
            modifier = modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(strings.phonePairingCameraPermission)
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                Text(strings.phonePairingCameraPermissionAction)
            }
        }
    }
}

@Composable
private fun CameraPreview(
    onQrCodeScanned: (String) -> Unit,
    onCameraError: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnScanned by rememberUpdatedState(onQrCodeScanned)
    val currentOnError by rememberUpdatedState(onCameraError)
    val binding = remember(context, lifecycleOwner) { CameraScannerBinding(context, lifecycleOwner) }
    binding.onScanned = { currentOnScanned(it) }
    binding.onError = { currentOnError() }

    AndroidView(
        modifier = modifier,
        factory = { PreviewView(context).also(binding::attach) },
    )
    DisposableEffect(binding) {
        onDispose(binding::close)
    }
}

/** Владеет CameraX/ML Kit ресурсами ровно пока виден scanner; кадры закрываются после каждого анализа. */
private class CameraScannerBinding(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
) {
    var onScanned: (String) -> Unit = {}
    var onError: () -> Unit = {}

    private val executor = Executors.newSingleThreadExecutor()
    private val delivered = AtomicBoolean(false)
    private val scanner =
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build(),
        )
    private val providerFuture = ProcessCameraProvider.getInstance(context)
    private var provider: ProcessCameraProvider? = null

    @Suppress("TooGenericExceptionCaught") // Любой отказ CameraX показывается как typed unavailable, без лога URI.
    fun attach(previewView: PreviewView) {
        providerFuture.addListener(
            {
                try {
                    val cameraProvider = providerFuture.get()
                    provider = cameraProvider
                    val preview =
                        Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                    val analysis =
                        ImageAnalysis
                            .Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                    analysis.setAnalyzer(executor, ::analyze)
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                } catch (_: Exception) {
                    onError()
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        scanner
            .process(InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees))
            .addOnSuccessListener { barcodes ->
                val value = barcodes.firstNotNullOfOrNull { it.rawValue }
                if (value != null && delivered.compareAndSet(false, true)) onScanned(value)
            }.addOnCompleteListener { imageProxy.close() }
    }

    fun close() {
        provider?.unbindAll()
        scanner.close()
        executor.shutdown()
    }
}
