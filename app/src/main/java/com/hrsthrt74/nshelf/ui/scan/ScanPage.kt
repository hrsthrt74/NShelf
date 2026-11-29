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
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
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
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 取景框本体，由 [com.hrsthrt74.nshelf.ui.transfer.TransferSheet] 嵌进面板里。
 *
 * 这里只负责「看着相机、认出一张 Wi-Fi 码」，开不开面板、扫完去哪一步都不归它管 ——
 * 面板只有一个，扫码和传输状态共用它，所以取景框不能自己成一张 sheet。
 * 面板把相机区换掉（比如换成本次内容的扇形相片堆）时，这里的相机预览会随组合一起解绑。
 */
@Composable
fun ScanBody(
    onScanned: (WifiCredentials) -> Unit,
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
    // 面板只有半屏，提示只占一行：扫码错误 > 缺本地网络 > 缺附近设备 > 正常引导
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
        // 和取景框之间的空隙自己带：取景框会被塞进各种容器（比如面板里跨淡的那一层），
        // 不能指望外面替它留段间距
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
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
    val scheme = MochiTheme.colorScheme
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
    // 相机本体要 bind 完才拿得到，变焦得从它身上走
    var camera by remember { mutableStateOf<Camera?>(null) }
    // 当前倍数（1 = 没放大）。这个数自己记着，不去读相机的 zoomRatio：
    // setZoomRatio 是异步的，紧跟的两帧捏合都去读相机那个还没跟上的值，手指张开了画面却不动
    var zoom by remember { mutableFloatStateOf(1f) }
    // 这台机器能放到几倍、能不能低于 1 倍，bind 完才知道；没拿到之前锁在 1 倍，捏了也不动
    var zoomRange by remember { mutableStateOf(1f..1f) }

    DisposableEffect(Unit) {
        onDispose {
            provider?.unbindAll()
            executor.shutdown()
        }
    }

    // 每台机器支持的变焦范围不一样（有的能到 8 倍，有的只有 2 倍），有些机型切镜头时还会变，
    // 所以跟着 zoomState 走，拿到什么就只允许捏到什么
    DisposableEffect(camera) {
        val bound = camera ?: return@DisposableEffect onDispose { }
        val zoomState = bound.cameraInfo.zoomState
        val observer = Observer<ZoomState> { state ->
            zoomRange = state.minZoomRatio..state.maxZoomRatio
        }
        // 先直接读一次现成的值（多数机型 bind 完就有了），再挂观察等后续变化
        zoomState.value?.let { zoomRange = it.minZoomRatio..it.maxZoomRatio }
        // 用 observeForever 而不是 observe(lifecycleOwner)：面板宿主窗口的生命周期不好猜，
        // 观察者一旦被判成「没启动」就永远收不到值，表现就是捏半天相机不动
        zoomState.observeForever(observer)
        onDispose { zoomState.removeObserver(observer) }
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
        }.onSuccess { bound ->
            // 每次重新绑定都从 1 倍起步：面板收起再打开，不该记得上一次捏到几倍
            zoom = 1f
            camera = bound
        }
    }

    // 手势挂在这一层，不挂在 AndroidView 上：取景框下面就是底部面板，
    // 单指下拉要留给面板收起，这里只认双指。
    Box(
        modifier.pinchZoom(
            range = { zoomRange },
            zoom = { zoom },
            onZoom = { next ->
                zoom = next
                camera?.cameraControl?.setZoomRatio(next)
            },
        ),
    ) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        // 缩放过才报倍数：1 倍时这一块应该干净得只剩画面。
        // 有它才看得出来「画面怪怪的」是自己还停在 3 倍上，而不是相机坏了
        //
        // 显隐交给 mochi 的模糊淡入淡出：它内部是 MochiBlurCrossfade，targetState 收的是这个布尔值，
        // 所以捏合过程中倍数一直在变也不会重播过渡 —— 只有「有没有」这一下会糊一下。
        // 倍数本身的跳动不参与过渡：宁可数字硬跳，也别让角标一直在糊、一直在弹
        MochiBlurVisibility(
            visible = zoom > 1.02f,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            // 过渡期间占位宽度会从 0 长到胶囊那么宽，而占位本身钉在右上角、只往左长。
            // 内容若按默认的 Center 摆，前几帧会被"半个身子"顶着往左滑，看上去像从右上角飘出来；
            // 钉成 TopEnd 之后胶囊的右上角（以及中心）全程不动，缩放就只剩从中心展开
            contentAlignment = Alignment.TopEnd,
        ) {
            Text(
                text = "%.1f×".format(zoom),
                style = MochiTheme.textStyles.footnote,
                color = scheme.onSurface,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(scheme.surfaceContainerHigh.copy(alpha = 0.92f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * 取景框上的双指缩放。
 *
 * 只在两根手指都落到屏幕之后才接管：
 * - 单指全程不消费 —— 取景框长在底部面板里，单指下拉是「收起面板」；
 *   这里要是把它吃掉，用户想关面板就会变成相机乱缩。
 * - 一旦进入双指状态，就一直消费到这一轮手指全部抬起：捏到一半松开一根手指，
 *   剩下那根也不会被面板当成下拉把面板拽走。
 *
 * [range] / [zoom] 用 lambda 传：pointerInput 的协程体只启动一次，包里捕获的是调用当帧的实例，
 * 传值会让手势永远停在第一帧的数字上。
 */
private fun Modifier.pinchZoom(
    range: () -> ClosedFloatingPointRange<Float>,
    zoom: () -> Float,
    onZoom: (Float) -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        // 第一根手指按下。requireUnconsumed = false：面板的下拉也要看到这次按下
        awaitFirstDown(requireUnconsumed = false)

        var zooming = false
        do {
            val event = awaitPointerEvent()
            if (!zooming && event.changes.count { it.pressed } >= 2) zooming = true
            if (zooming) {
                // calculateZoom 给的是相对上一帧的比例，乘在当前倍数上才是新倍数；
                // 第二根手指刚落下那帧它返回 1，正好当成「只登记不改倍数」
                val factor = event.calculateZoom()
                if (factor != 1f) {
                    val bounds = range()
                    onZoom((zoom() * factor).coerceIn(bounds.start, bounds.endInclusive))
                }
                // 双指期间的位移全部吃掉，面板不会跟着手指一起往下滑
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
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
