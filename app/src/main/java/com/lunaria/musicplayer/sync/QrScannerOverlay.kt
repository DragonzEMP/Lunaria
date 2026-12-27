package com.lunaria.musicplayer.sync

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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.gson.JsonParser
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.lunaria.musicplayer.ui.theme.BackgroundDark
import com.lunaria.musicplayer.ui.theme.MetallicMuted
import com.lunaria.musicplayer.ui.theme.MetallicText
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class LunariaQrPayload(
    val host: String,
    val port: Int,
    val pin: String,
)

fun parseLunariaQr(raw: String): Result<LunariaQrPayload> = runCatching {
    val obj = JsonParser.parseString(raw.trim()).asJsonObject
    val app = obj.get("app")?.asString?.trim().orEmpty()
    if (!app.equals("lunaria", ignoreCase = true)) {
        error("That QR isn’t a Lunaria pairing code")
    }
    val host = obj.get("host")?.asString?.trim().orEmpty()
    val portEl = obj.get("port")
    val port = when {
        portEl == null || portEl.isJsonNull -> SyncRepository.DEFAULT_PORT
        portEl.isJsonPrimitive && portEl.asJsonPrimitive.isNumber -> portEl.asInt
        else -> portEl.asString.toIntOrNull() ?: SyncRepository.DEFAULT_PORT
    }
    val pin = obj.get("pin")?.asString?.filter { it.isDigit() }.orEmpty()
    if (host.isEmpty()) error("QR is missing the Desktop IP")
    if (pin.length != 4) error("QR PIN must be 4 digits")
    LunariaQrPayload(host = host, port = port, pin = pin)
}.recoverCatching { e ->
    if (e.message?.contains("Lunaria", true) == true ||
        e.message?.contains("PIN", true) == true ||
        e.message?.contains("IP", true) == true
    ) {
        throw e
    }
    error("That QR isn’t a Lunaria pairing code")
}

@Composable
fun rememberCameraPermissionLauncher(
    onGranted: () -> Unit,
    onDenied: () -> Unit,
) = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) onGranted() else onDenied()
}

fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
fun QrScannerOverlay(
    onClose: () -> Unit,
    onPayload: (LunariaQrPayload) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hint by remember { mutableStateOf("Point the camera at the Desktop QR") }
    val handled = remember { AtomicBoolean(false) }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val reader = MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true,
                ),
            )
        }
        cameraProviderFuture.addListener(
            {
                val cameraProvider = runCatching { cameraProviderFuture.get() }.getOrNull() ?: return@addListener
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { image ->
                    if (handled.get()) {
                        image.close()
                        return@setAnalyzer
                    }
                    val text = decodeQr(image, reader)
                    image.close()
                    if (!text.isNullOrBlank() && handled.compareAndSet(false, true)) {
                        parseLunariaQr(text).fold(
                            onSuccess = { payload ->
                                previewView.post { onPayload(payload) }
                            },
                            onFailure = { err ->
                                handled.set(false)
                                previewView.post {
                                    hint = err.message ?: "That QR isn’t a Lunaria pairing code"
                                }
                            },
                        )
                    }
                }
                runCatching {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                }.onFailure {
                    previewView.post { hint = "Couldn’t start camera" }
                }
            },
            mainExecutor,
        )
        onDispose {
            runCatching { cameraProviderFuture.get().unbindAll() }
            analysisExecutor.shutdown()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundDark),
    ) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Close scanner", tint = MetallicText)
            }
            Text(hint, color = MetallicMuted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
        }
    }
}

private fun decodeQr(image: ImageProxy, reader: MultiFormatReader): String? {
    return try {
        val yBuffer = image.planes[0].buffer
        val bytes = ByteArray(yBuffer.remaining())
        yBuffer.get(bytes)
        val source = PlanarYUVLuminanceSource(
            bytes,
            image.width,
            image.height,
            0,
            0,
            image.width,
            image.height,
            false,
        )
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        reader.decodeWithState(bitmap).text
    } catch (_: NotFoundException) {
        null
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}
