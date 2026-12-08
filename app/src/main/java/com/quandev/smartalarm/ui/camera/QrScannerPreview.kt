package com.quandev.smartalarm.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

private const val TAG = "QrScannerPreview"

/** Re-reporting the very same code within this window is treated as one single scan. */
private const val SAME_CODE_WINDOW_MS = 1500L

/**
 * CameraX preview that feeds every frame to ML Kit and reports each recognized code through
 * [onCodeScanned] (always on the main thread).
 *
 * The pipeline binds to the host lifecycle only while it is RESUMED and tears everything down
 * when it leaves composition: torch off, use cases unbound, analyzer executor shut down and the
 * ML Kit scanner closed. Analysis keeps running after a hit so a caller (e.g. the wake screen)
 * can reject wrong codes and keep scanning.
 *
 * @param torchEnabled Turns the flashlight on as soon as the camera is bound, to light up the
 * code the user has to scan in a dark room.
 */
@Composable
fun QrScannerPreview(
    modifier: Modifier = Modifier,
    torchEnabled: Boolean = true,
    onCodeScanned: (String) -> Unit,
): Unit {
    val context = LocalContext.current
    // Every host of this composable (MainActivity, WakeActivity) is a ComponentActivity.
    val lifecycleOwner = context as? LifecycleOwner
    val latestCallback = rememberUpdatedState(onCodeScanned)
    val latestTorchEnabled = rememberUpdatedState(torchEnabled)

    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            // FIT_CENTER keeps the whole code visible instead of cropping it to the frame.
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
    }

    if (lifecycleOwner != null) {
        DisposableEffect(lifecycleOwner) {
            val executor: ExecutorService = Executors.newSingleThreadExecutor()
            val scanner: BarcodeScanner = BarcodeScanning.getClient()
            val mainExecutor = ContextCompat.getMainExecutor(context)

            var camera: Camera? = null
            var provider: ProcessCameraProvider? = null
            var binding = false
            var disposed = false
            var lastValue: String? = null
            var lastAtMillis = 0L

            // Runs on the analyzer thread, hands the code over to the main thread, then drops
            // repeats of the same value that arrive while the frame is still on screen.
            fun emit(value: String) {
                mainExecutor.execute {
                    val now = SystemClock.elapsedRealtime()
                    if (value == lastValue && now - lastAtMillis < SAME_CODE_WINDOW_MS) {
                        return@execute
                    }
                    lastValue = value
                    lastAtMillis = now
                    latestCallback.value(value)
                }
            }

            fun analyze(imageProxy: ImageProxy) {
                val mediaImage = imageProxy.image
                if (mediaImage == null) {
                    imageProxy.close()
                    return
                }
                val inputImage = InputImage.fromMediaImage(
                    mediaImage,
                    imageProxy.imageInfo.rotationDegrees,
                )
                scanner.process(inputImage)
                    .addOnSuccessListener { barcodes ->
                        val value = barcodes.firstOrNull()?.rawValue
                        if (!value.isNullOrBlank()) emit(value)
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Barcode analysis failed: ${e.message}")
                    }
                    // Every terminal path must release the frame or the analyzer backs up.
                    .addOnCompleteListener { imageProxy.close() }
            }

            fun startCamera() {
                if (disposed || binding || camera != null) return
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    Log.w(TAG, "Camera permission missing, preview stays dark")
                    return
                }
                binding = true
                runCatching {
                    val providerFuture = ProcessCameraProvider.getInstance(context)
                    providerFuture.addListener({
                        binding = false
                        if (!disposed) {
                            runCatching {
                                val cameraProvider = providerFuture.get()
                                provider = cameraProvider
                                cameraProvider.unbindAll()

                                val previewUseCase = Preview.Builder().build().also {
                                    it.setSurfaceProvider(previewView.surfaceProvider)
                                }
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                    .also { imageAnalysis ->
                                        imageAnalysis.setAnalyzer(executor) { frame -> analyze(frame) }
                                    }
                                camera = cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    previewUseCase,
                                    analysis,
                                )
                                if (latestTorchEnabled.value && camera?.cameraInfo?.hasFlashUnit() == true) {
                                    runCatching { camera?.cameraControl?.enableTorch(true) }
                                        .onFailure { Log.w(TAG, "Torch could not be enabled: ${it.message}") }
                                }
                                Log.d(TAG, "Camera bound in state ${lifecycleOwner.lifecycle.currentState}")
                            }.onFailure { e ->
                                Log.e(TAG, "Unable to bind camera use cases: ${e.message}")
                            }
                        }
                    }, mainExecutor)
                }.onFailure { e ->
                    binding = false
                    Log.e(TAG, "Camera provider unavailable: ${e.message}")
                }
            }

            val observer = object : LifecycleEventObserver {
                override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                    if (event == Lifecycle.Event.ON_RESUME) startCamera()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)

            onDispose {
                disposed = true
                lifecycleOwner.lifecycle.removeObserver(observer)
                runCatching { camera?.cameraControl?.enableTorch(false) }
                    .onFailure { Log.w(TAG, "Torch could not be disabled: ${it.message}") }
                runCatching { provider?.unbindAll() }
                    .onFailure { Log.w(TAG, "Camera unbind failed: ${it.message}") }
                executor.shutdown()
                scanner.close()
            }
        }
    } else {
        Log.w(TAG, "Host has no LifecycleOwner, camera preview disabled")
    }
}
