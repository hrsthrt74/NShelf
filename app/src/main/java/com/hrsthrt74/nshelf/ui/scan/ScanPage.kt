package com.hrsthrt74.nshelf.ui.scan

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.hrsthrt74.nshelf.data.WifiCredentials
import com.hrsthrt74.nshelf.data.WifiQrParser
import com.hrsthrt74.nshelf.data.hasLocalNetworkAccess
import com.hrsthrt74.nshelf.data.requiresLocalNetworkPermission
import kotlinx.coroutines.suspendCancellableCoroutine
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 扫码面板。
 *
 * 做成半屏 sheet 而不是推一个页面：扫码是一次短动作，扫完就关，
 * 不该在返回栈里留一层，也不用管转场。
 */
@Composable
fun ScanSheet(
    sheet: MochiSheetState,
    onScanned: (WifiCredentials) -> Unit,
    onOpenWifiSettings: () -> Unit,
) {
    MochiSheet(sheet) {
        MochiSheetHeader(
            title = "扫码连接",
            navigationIcon = {
                MochiBarIconButton(onClick = { sheet.hide() }) {
                    MochiIonicon("close", contentDescription = "关闭")
                }
            },
            actions = {
                MochiBarButton("手动连接", onClick = { onOpenWifiSettings() } )
            },
        )
        MochiSheetContent {
            ScannerBody(onScanned = onScanned, onOpenWifiSettings = onOpenWifiSettings)
        }
    }
}

@Composable
private fun ScannerBody(
    onScanned: (WifiCredentials) -> Unit,
    onOpenWifiSettings: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scheme = MochiTheme.colorScheme

    var hasCamera by remember { mutableStateOf(context.hasPermission(Manifest.permission.CAMERA)) }
    var hasNearbyWifi by remember {
        mutableStateOf(context.hasPermission(Manifest.permission.NEARBY_WIFI_DEVICES))
    }
    // Android 17 起访问 192.168.x.x 这种局域网地址要单独授权，没有它连 SYN 都发不出去。
    // 更老的系统里这个权限不存在，hasLocalNetworkAccess 会直接返回 true。
    var hasLocalNetwork by remember { mutableStateOf(hasLocalNetworkAccess(context)) }
    var hint by remember { mutableStateOf<String?>(null) }
    var handled by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        hasCamera = granted[Manifest.permission.CAMERA] == true
        hasNearbyWifi = granted[Manifest.permission.NEARBY_WIFI_DEVICES] == true
        hasLocalNetwork = hasLocalNetworkAccess(context)
    }

    // 「授予权限」把人送去系统设置后，remember 的初始值不会自己变；
    // 回来时重新读一次，否则明明开了权限还停在「授予权限」那一步。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasCamera = context.hasPermission(Manifest.permission.CAMERA)
        hasNearbyWifi = context.hasPermission(Manifest.permission.NEARBY_WIFI_DEVICES)
        hasLocalNetwork = hasLocalNetworkAccess(context)
    }

    LaunchedEffect(Unit) {
        // 权限就在这一刻问：面板是用户点了「扫码连接」才拉起来的，
        // 也就是「要开始传输了」。App 启动时不问、不检测 —— 没打算传东西没必要打扰。
        // 三种权限缺任何一种都要重新申请，「附近的设备」漏了会让系统安静地不给你连 WLAN。
        if (!hasCamera || !hasNearbyWifi || !hasLocalNetwork) {
            // 只在系统真有这个权限时才申请，否则 16 上会白弹一个空请求
            val wanted = buildList {
                add(Manifest.permission.CAMERA)
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                if (requiresLocalNetworkPermission()) add(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }
            permissionLauncher.launch(wanted.toTypedArray())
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

    // 相机区域
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth(0.8f)
                .aspectRatio(1f)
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
                    modifier = Modifier.padding(16.dp),
                ) {
                    MochiIonicon("qr-code", size = 36.dp, tint = scheme.onSurfaceVariant)
                    MochiButton(
                        onClick = {
                            // 点了「不再询问」之后系统不会再弹框，launch 会直接返回 denied，
                            // 表现就是「点了没反应」——这种情况直接把人送到设置页
                            if (context.canRequestPermission(Manifest.permission.CAMERA)) {
                                permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                            } else {
                                context.openAppSettings()
                            }
                        },
                    ) {
                        Text("授予权限")
                    }
                }
            }
        }
    }

    // 下方的文字提示
    // 半屏高度固定，提示只占一行：扫码错误 > 缺本地网络 > 缺附近设备 > 正常引导
    val caption = hint ?: if (!hasLocalNetwork) {
        "请授予「本地网络」权限"
    } else if (!hasNearbyWifi) {
        "请授予「附近的设备」权限"
    } else {
        "扫描第一张二维码"
    }
    Text(
        caption,
        style = MochiTheme.textStyles.footnote.copy(textAlign = TextAlign.Center),
        color = if (hint != null) scheme.error else scheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    )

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

/**
 * 系统还会不会再弹这个权限的框。
 *
 * 用户在弹框里选了「不再询问」之后会返回 false —— 此时再调 [ActivityResultContracts]
 * 的 launch 不会弹任何东西，只会立刻回调 denied，看上去就是「点了没反应」。
 * 这种情况必须改走设置页。
 */
private fun Context.canRequestPermission(permission: String): Boolean {
    val activity = findActivity() ?: return true
    return ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.openAppSettings() {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData(Uri.fromParts("package", packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
}
