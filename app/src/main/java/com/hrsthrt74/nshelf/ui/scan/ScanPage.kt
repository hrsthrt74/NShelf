package com.hrsthrt74.nshelf.ui.scan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.ViewGroup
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.hrsthrt74.nshelf.data.WifiCredentials
import com.hrsthrt74.nshelf.data.WifiQrParser
import com.hrsthrt74.nshelf.data.openWifiSettings
import kotlinx.coroutines.suspendCancellableCoroutine
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
fun ScanPage(onScanned: (WifiCredentials) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scheme = MochiTheme.colorScheme

    var hasCamera by remember { mutableStateOf(context.hasPermission(Manifest.permission.CAMERA)) }
    var hasNearbyWifi by remember {
        mutableStateOf(context.hasPermission(Manifest.permission.NEARBY_WIFI_DEVICES))
    }
    var hint by remember { mutableStateOf<String?>(null) }
    var handled by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        hasCamera = granted[Manifest.permission.CAMERA] == true
        hasNearbyWifi = granted[Manifest.permission.NEARBY_WIFI_DEVICES] == true
        if (!hasCamera) hint = "没有相机权限，扫不了码"
    }

    LaunchedEffect(Unit) {
        if (!hasCamera) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.NEARBY_WIFI_DEVICES),
            )
        }
    }

    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build(),
        )
    }
    DisposableEffect(scanner) {
        onDispose { scanner.close() }
    }

    MochiCompactTitleScaffold(
        title = "扫码连接",
        subtitle = "对准 Switch 屏幕上的第一张二维码",
        navigationIcon = { MochiBackButton() },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (hasCamera) {
                CameraPreview(
                    lifecycleOwner = lifecycleOwner,
                    scanner = scanner,
                    modifier = Modifier.fillMaxSize(),
                    onRawValue = { raw ->
                        if (!handled) {
                            Log.d("NShelfScan", "二维码原始内容：$raw")
                            val credentials = WifiQrParser.parse(raw)
                            if (credentials != null) {
                                Log.i(
                                    "NShelfScan",
                                    "解析出 ssid=${credentials.ssid}, 密码长度=${credentials.password.length}",
                                )
                                handled = true
                                onScanned(credentials)
                            } else {
                                hint = if (raw.startsWith("http", ignoreCase = true)) {
                                    "这是第二张码（网页地址），请扫第一张 Wi-Fi 码"
                                } else {
                                    "没认出这个二维码，确保扫的是第一张"
                                }
                            }
                        }
                    },
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    MochiIonicon("qr-code", size = 40.dp, tint = scheme.onSurfaceVariant)
                    Text("需要相机权限才能扫码", style = MochiTheme.textStyles.titleSmall)
                    MochiButton(
                        onClick = {
                            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                        },
                    ) {
                        Text("授予权限")
                    }
                    MochiButton(
                        onClick = { context.openAppSettings() },
                        style = MochiButtonStyle.Text,
                    ) {
                        Text("去系统设置")
                    }
                }
            }
        }

        if (hint != null) {
            MochiEmptyState(
                title = "扫不到",
                message = hint,
            )
        }

        if (!hasNearbyWifi) {
            // 这条权限是公开的运行时权限（Android 13+ 的「附近的设备」），不是系统私有权限
            MochiEmptyState(
                title = "缺「附近的设备」权限",
                message = "没有它 App 无法自己连上 switch_ 热点，只能扫完码后跳系统 Wi-Fi 设置手动连。",
                action = {
                    MochiButton(onClick = { context.openAppSettings() }) {
                        Text("去系统设置授予")
                    }
                },
            )
        }

        Text(
            "扫不上也可以直接去系统 Wi-Fi 里连 switch_ 开头的热点。",
            style = MochiTheme.textStyles.footnote,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        MochiButton(
            onClick = { openWifiSettings(context) },
            modifier = Modifier.fillMaxWidth(),
            style = MochiButtonStyle.Tonal,
        ) {
            Text("打开系统 Wi-Fi 设置")
        }
    }
}

@Composable
private fun CameraPreview(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    scanner: BarcodeScanner,
    modifier: Modifier,
    onRawValue: (String) -> Unit,
) {
    val context = LocalContext.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            provider?.unbindAll()
            executor.shutdown()
        }
    }

    LaunchedEffect(lifecycleOwner) {
        val cameraProvider = context.cameraProvider()
        provider = cameraProvider
        val preview = Preview.Builder().build().apply {
            surfaceProvider = previewView.surfaceProvider
        }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .apply { setAnalyzer(executor, QrAnalyzer(scanner, onRawValue)) }

        runCatching {
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis,
            )
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

private class QrAnalyzer(
    private val scanner: BarcodeScanner,
    private val onRawValue: (String) -> Unit,
) : ImageAnalysis.Analyzer {

    private var processing = false

    override fun analyze(image: ImageProxy) {
        if (processing) {
            image.close()
            return
        }
        val mediaImage = image.image
        if (mediaImage == null) {
            image.close()
            return
        }
        processing = true
        val input = InputImage.fromMediaImage(mediaImage, image.imageInfo.rotationDegrees)
        scanner.process(input)
            .addOnSuccessListener { barcodes ->
                barcodes.firstOrNull()?.rawValue?.takeIf(String::isNotBlank)?.let(onRawValue)
            }
            .addOnCompleteListener {
                processing = false
                image.close()
            }
    }
}

private suspend fun Context.cameraProvider(): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { continuation.resume(it) }
                    .onFailure { continuation.resumeWithException(it) }
            },
            ContextCompat.getMainExecutor(this),
        )
    }

private fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData(Uri.fromParts("package", packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
}
