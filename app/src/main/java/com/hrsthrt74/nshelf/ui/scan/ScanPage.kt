/*
 * NShelf
 * Copyright (C) 2026 hrsthrt74 <193000961@qq.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.hrsthrt74.nshelf.ui.scan

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.net.Uri
import android.os.SystemClock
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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
import com.hrsthrt74.nshelf.data.ViewfinderZoomPreset
import com.hrsthrt74.nshelf.data.WifiCredentials
import com.hrsthrt74.nshelf.data.WifiQrParser
import com.hrsthrt74.nshelf.data.hasLocalNetworkAccess
import com.hrsthrt74.nshelf.data.requiresLocalNetworkPermission
import com.hrsthrt74.nshelf.ui.rememberRotation
import com.hrsthrt74.nshelf.ui.switchGradient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.shadow.drawMochiShadow
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiConcentric
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiShadowLevel
import ui.feice.mochi.theme.MochiTheme
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.PI
import kotlin.math.sin

/**
 * 取景框本体，由 [com.hrsthrt74.nshelf.ui.transfer.TransferSheet] 嵌进面板里。
 *
 * 这里只负责「看着相机、认出一张 Wi-Fi 码」，开不开面板、扫完去哪一步都不归它管 ——
 * 面板只有一个，扫码和传输状态共用它，所以取景框不能自己成一张 sheet。
 * 面板把相机区换掉（比如换成本次内容的扇形相片堆）时，这里的相机预览会随组合一起解绑。
 */
@Composable
fun ScanBody(
    /** 半屏面板能容纳的最大正方形边长，包含两圈描边。 */
    maxFrameSide: Dp,
    /** 取景框用哪套缩放档位；设置 → 传输里换预设时，这里会跟着换档 */
    zoomPreset: ViewfinderZoomPreset,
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
    // 这几秒里要不要把 hint 说出来。和 hint 分开是必须的，见下面 activeHint 那里的说明
    var hintShown by remember { mutableStateOf(false) }
    // 上一次真在取景框里看到码的时刻（uptimeMillis）。码离开够久就靠它判断「走了」
    var lastSeenAt by remember { mutableLongStateOf(0L) }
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

    // 取景框的形状用 mochi 的连续曲率圆角（G2）：直边到圆角曲率连续，比普通圆弧「顺着」得多
    val frameRadius = 20.dp
    // 边框是「两条同宽的线」摞起来的：外圈渐变、内圈最低表面层级的实色。
    // 描边都是贴着边界往里画的，两圈合起来正好占掉 2 × 线宽，
    // 所以画面按这个总厚度往里收 —— 里面那圈实色就直接贴着画面，中间不再留空当。
    // 5dp 一圈：两圈加起来 10dp，视觉上够「实」，也和原来「一圈线 + 一段空当」占的 9dp 差不多，
    // 取景框和画面的比例不会因为加厚而突然变小
    val frameStroke = 5.dp
    val frameInset = frameStroke * 2

    val frameShape = MochiRoundedRectangle(frameRadius)
    // 圆角同心：画面比边框往里收了 frameInset，内圈圆角就得减掉同样的量。
    // 不减的话两条弧不是同一个圆心画的，四个角上的空当会比四条边宽，看着就是「角上胖出来一块」
    val contentShape = MochiRoundedRectangle(MochiConcentric.inner(frameRadius, frameInset))

    // 取景框那一圈 Switch 渐变顺时针转：时长、方向、减弱动态效果的处理都在通用函数里，
    // 别处要转圈也直接用它（见 rememberRotation）
    val gradientTurn = rememberRotation()

    // 取景框整体浮在面板上一层的淡淡影子。档位取 raised（常驻浮动栏那一档，环境影只有 8% 左右，很淡）；
    // 深浅色的系数在档位里分开配，深色背景上会自动加重一点才看得出
    val frameShadow = MochiTheme.shadows.raised

    // 相机区域
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // 保留两侧各 12.5% 的基本留白。半屏高度不足时等量加大左右边距，预览仍为正方形。
        // 尚未授权时要给图标、按钮和它们的间距留够高度，极矮分屏可上拉面板操作。
        val limit = if (hasCamera) maxFrameSide else maxFrameSide.coerceAtLeast(128.dp)
        val side = minOf(maxWidth * 0.75f, limit)
        Box(
            Modifier
                .size(side)
                // 只有拿到相机权限才画这圈框：没权限时这儿是一张「授予权限」的卡片，
                // 套个镜头框反而像是相机已经开着了
                .then(
                    if (hasCamera) {
                        Modifier
                            // 阴影垫在框的外面（画在框之前，框连同两圈描边随后整体盖上去），
                            // 所以它只会从边缘往外散，不会糊住画面
                            .mochiFrameShadow(
                                cornerRadius = frameRadius,
                                level = frameShadow,
                                dark = scheme.isDark,
                                color = scheme.shadow,
                            )
                            // 两圈描边是自己算的几何路径，不用 Modifier.border：连续圆角的轮廓是任意路径，
                            // border 会拿 clipPath 把内侧挖掉，而 Android 的 clipPath 不做抗锯齿，
                            // 圆角那一圈会出锯齿台阶；这里是直接填充算出来的环带，边线是干净的。
                            // 画两圈：外圈渐变，内圈最低表面层级的实色，同宽首尾相接（没有间隙）。
                            // 它只是绘制，不参与命中测试，双指缩放照样穿过去
                            .mochiGradientBorder(
                                width = frameStroke,
                                shape = frameShape,
                                innerColor = scheme.surfaceContainerLowest,
                                brush = {
                                    // 进度在绘制阶段读，触发重绘但不重组：相机预览和识别器不会跟着一遍遍重建
                                    switchGradient(gradientTurn.value)
                                },
                            )
                            // 把画面往里收，让出两圈描边占掉的厚度
                            .padding(frameInset)
                    } else {
                        Modifier
                    },
                )
                .clip(if (hasCamera) contentShape else frameShape)
                .background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (hasCamera) {
                CameraPreview(
                    lifecycleOwner = lifecycleOwner,
                    scanner = scanner,
                    zoomPreset = zoomPreset,
                    modifier = Modifier.fillMaxSize(),
                    onRawValue = { raw ->
                        if (raw == null) {
                            // 这一帧里没有码。码离开取景框够久，就把上一次的错误忘掉 ——
                            // 忘掉之后同一张错码再对回来，才算「新的一次失败」，才会重新变红、重新摇。
                            // 不能漏一帧就忘：ML Kit 偶尔会漏检，那样摇动会闪成抽搐
                            if (hint != null && SystemClock.uptimeMillis() - lastSeenAt > 800) {
                                hint = null
                            }
                        } else {
                            lastSeenAt = SystemClock.uptimeMillis()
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
                                    // 分析器是逐帧跑的：镜头一直对着同一张错码，这里每秒会被叫好几次。
                                    // 直接赋值就好 —— 值没变时 MutableState 不会触发重组，
                                    // 下面挂在 hint 上的摇动也不会重启；只有这句提示真的换了才摇一次
                                    hint = if (raw.startsWith("http", ignoreCase = true)) {
                                        "这是第二张码（网页地址），请扫第一张 Wi-Fi 码"
                                    } else {
                                        "没认出这个二维码，确保扫的是第一张"
                                    }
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
                    MochiLucideIcon("qr-code", size = 36.dp, tint = scheme.onSurfaceVariant)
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
    //
    // hint 是「最近一次失败的原因」，hintShown 是「现在要不要把它说出来」。
    // 之所以不直接把 hint 清掉：镜头可能一直怼着同一张错码，清空之后分析器下一帧就会重新报同一条，
    // 于是每隔三秒摇一次、闪一次 —— 又变成鬼畜。留着 hint，同一段内容再报上来就不算变化，
    // 只有真换了另一种错误才会重新亮起来
    val activeHint = hint.takeIf { hintShown }
    val waitingForCode = activeHint == null && hasLocalNetwork && hasNearbyWifi
    val caption = activeHint ?: if (!hasLocalNetwork) {
        "请授予「本地网络」权限"
    } else if (!hasNearbyWifi) {
        "请授予「附近的设备」权限"
    } else {
        "扫描第一张二维码"
    }

    // 报错只亮三秒：它占着「扫描第一张二维码」的位置，一直不走会让人以为卡在错误上了。
    // 到点只是不再显示，hint 留着（理由见上）
    LaunchedEffect(hint) {
        if (hint == null) return@LaunchedEffect
        hintShown = true
        delay(3_000)
        hintShown = false
    }

    // 只有「扫描第一张二维码」这一句会呼吸：它是叫用户动手的引导，闪一闪比干等着显眼。
    // 权限提示和扫码报错是要读的内容，一直闪反而看不完，所以那几句一动不动。
    // 系统开了「减弱动态效果」就不呼吸了 —— 一直明暗往复对前庭敏感的人不友好。
    // 取景框那圈渐变也读这个开关停转（在 rememberRotation 里），一处设置管住所有动效。
    val reduceMotion = mochiReduceMotion()
    val waiting = waitingForCode && !reduceMotion

    // 扫错时左右摇一下（iOS 输错密码那个感觉）：提示只占一行、又压在相机画面下面，
    // 光把字染红很容易被略过去，动一下才像「这里刚刚否决了你」。
    // 摇的是整行文字的位移，颜色还是原来那个 error，不掺和
    //
    // 挂在 hint 上而不是「每次扫错」上：镜头一直怼着同一张错码时，分析器每帧都会报同一个错，
    // 按次数触发就会把摇动一遍遍从 0 重启，看着像在抖筛子。同一句话不重播，换了别的错才重摇
    val shake = remember { Animatable(0f) }
    LaunchedEffect(hint) {
        // hint 为 null 是「没出错」，没有要摇的东西
        if (hint == null || reduceMotion) return@LaunchedEffect
        shake.snapTo(0f)
        // 进度匀速走完，位移交给下面那个 sin 自己算：曲线形状和时长就能分开调
        shake.animateTo(1f, tween(560, easing = LinearEasing))
    }

    // 呼吸：一个 Animatable 自己在两条 tween 之间来回。比 rememberInfiniteTransition 多控一头 ——
    // 报错进来时能从眼下的明暗平滑淡回 1.0，而不是「啪」一下跳到全不透明把旧字闪一下；
    // 也正好接上「每次重新等码，都从 100% 起步」：waiting 变真的那一帧才起循环，循环第一段就是 1 → 0.35
    val breath = remember { Animatable(1f) }
    LaunchedEffect(waiting) {
        if (!waiting) {
            // 权限提示 / 报错 / 减弱动效：不动，只负责把透明度收回满
            breath.animateTo(1f, tween(180))
            return@LaunchedEffect
        }
        // 单程 2 秒，来回 4 秒一个周期：慢到像呼吸，不会让人盯着催。
        // 两段都走 ease-in-out-sine，接缝处速度都是 0，来回换向看不出折点
        while (true) {
            breath.animateTo(0.35f, tween(2000, easing = BreathEasing))
            breath.animateTo(1f, tween(2000, easing = BreathEasing))
        }
    }

    // 换句（报错出现 / 三秒后退回引导）走 mochi 的文字模糊替换：一句话直接硬切太生硬。
    // 这里用 Subtle 而不是默认的 Replace —— 报错那句最长时是两行，两行字叠在一起做 8dp 模糊加 0.9 缩放，
    // 能看出「两坨字糊在一块」；Subtle 只有 3dp、几乎只靠淡，长短不同的两句换起来才干净
    MochiBlurText(
        text = caption,
        style = MochiTheme.textStyles.footnote.copy(textAlign = TextAlign.Center),
        color = if (activeHint != null) scheme.error else scheme.onSurfaceVariant,
        transition = MochiBlurTransitions.Subtle,
        // 平时是一行短句，会被量成自身宽度；居中摆，不然会贴到左边
        contentAlignment = Alignment.Center,
        // 和取景框之间的空隙自己带：取景框会被塞进各种容器（比如面板里跨淡的那一层），
        // 不能指望外面替它留段间距
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            // 透明度只改明暗、不动颜色，文字还是那个颜色，只是会淡下去再回来。
            // 读在绘制层（graphicsLayer）里而不是组合里：这个值每帧都在变，
            // 在组合里读会让整段文字每帧重组一次，读在这里只重绘
            .graphicsLayer {
                alpha = breath.value
                // 摇动 = 阻尼正弦：sin 走三个来回，幅度按「剩下的进度」线性收到 0。
                // 这样起点和终点都正好是原位（sin(0) = sin(6π) = 0，末帧再乘个 0），
                // 不用额外补一帧归零，也不会看到「摇完突然弹回去」
                translationX = sin(shake.value * 2f * PI.toFloat() * 3f) *
                    (1f - shake.value) * 8.dp.toPx()
            },
    )

}

@Composable
private fun CameraPreview(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    scanner: BarcodeScanner,
    /** 决定起步倍数和双击档位；换预设时会把倍数重置到新预设的第一档 */
    zoomPreset: ViewfinderZoomPreset,
    modifier: Modifier,
    /** 每帧一次：认出码是内容，没认出是 null —— 见 [QrAnalyzer] */
    onRawValue: (String?) -> Unit,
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
    // 当前倍数。这个数自己记着，不去读相机的 zoomRatio：
    // setZoomRatio 是异步的，紧跟的两帧捏合都去读相机那个还没跟上的值，手指张开了画面却不动。
    // 起步是预设的第一档（便携 1、TV 1.5），真正写到相机上在下面那个 effect 里
    var zoom by remember { mutableFloatStateOf(zoomPreset.initialZoom) }
    // 这台机器能放到几倍、能不能低于 1 倍，bind 完才知道；没拿到之前锁在 1 倍，捏了也不动
    var zoomRange by remember { mutableStateOf(1f..1f) }
    // 双击换档时那一小段过渡动画。手指捏合要抢回控制权，所以得能随时取消
    val zoomScope = rememberCoroutineScope()
    var zoomAnimation by remember { mutableStateOf<Job?>(null) }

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
            val bounds = state.minZoomRatio..state.maxZoomRatio
            zoomRange = bounds
            // setZoomRatio 传超上限的值时相机会悄悄夹回去，本地记的数也得跟着夹：
            // 不然角标写着 1.5×、画面却还停在 1×（TV 的 6× 在不少机型上同样会超）
            val clamped = zoom.coerceIn(bounds)
            if (clamped != zoom) {
                zoom = clamped
                bound.cameraControl.setZoomRatio(clamped)
            }
        }
        // 先直接喂一次现成的值（多数机型 bind 完就有了），再挂观察等后续变化
        zoomState.value?.let { observer.onChanged(it) }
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
            camera = bound
        }
    }

    // 相机绑好、或者用户在设置里换了预设：把倍数落到这一档的起步值。
    // 面板收起再打开时相机是重新 bind 的，这里也会跟着重跑，所以不会记着上一次捏到的倍数。
    LaunchedEffect(camera, zoomPreset) {
        val bound = camera ?: return@LaunchedEffect
        // 有的机型 zoomState 一 bind 就有范围：先按它夹一次，免得预设的 1.5× 落到只支持 1× 的机器上；
        // 还没拿到范围时就按预设写下去，后面 observer 拿到真值会把显示的倍数夹回来。
        val bounds = bound.cameraInfo.zoomState.value?.let { it.minZoomRatio..it.maxZoomRatio }
        val initial = if (bounds != null) {
            zoomPreset.initialZoom.coerceIn(bounds)
        } else {
            zoomPreset.initialZoom
        }
        // 换预设那一刻若还有双击动画在跑，先让路：两条控制链同时往相机塞倍数会打架
        zoomAnimation?.cancel()
        zoom = initial
        bound.cameraControl.setZoomRatio(initial)
    }

    // 手势挂在这一层，不挂在 AndroidView 上：取景框下面就是底部面板，
    // 单指下拉要留给面板收起，捏合只认双指；双击是点击，不跟这两种抢
    Box(
        modifier
            .doubleTapZoom {
                val bounds = zoomRange
                val steps = zoomPreset.zoomSteps
                // 下一档取「比现在大的第一档」；已经到头、或者这台机器到不了那么远，就绕回预设第一档。
                // 便携是 1 → 2 → 5 → 1，TV 是 1.5 → 3 → 6 → 1.5；
                // 捏到 3.4 这种中间值也会往上进下一档
                val next = steps.firstOrNull { it > zoom + 0.01f && it <= bounds.endInclusive }
                    ?: steps.first()
                // 双击是「按下去就该动」，可硬切会让画面猛地一跳、连是推近还是拉远都看不清。
                // 240ms 的缓动既跟得上手，又看得清方向
                zoomAnimation?.cancel()
                zoomAnimation = zoomScope.launch {
                    animate(
                        initialValue = zoom,
                        targetValue = next.coerceIn(bounds.start, bounds.endInclusive),
                        animationSpec = tween(240),
                    ) { value, _ ->
                        zoom = value
                        camera?.cameraControl?.setZoomRatio(value)
                    }
                }
            }
            .pinchZoom(
                range = { zoomRange },
                zoom = { zoom },
                onZoom = { next ->
                    // 手指一动就把双击那段过渡让出去：两条控制链一起往相机塞倍数会打架
                    zoomAnimation?.cancel()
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

/**
 * 取景框上的双击换档。
 *
 * 没有用 `detectTapGestures(onDoubleTap = ...)`：它一按下就把 down 吃掉，
 * 而取景框长在底部面板里，单指按下还要留给面板判断「下拉收起」，被吃掉就再也收不到了。
 * 这里全程不消费，只有认出第二下时才吃掉那一次 down。
 *
 * 第二下「按下」就触发，不等抬手：双击放大要的就是马上有反应，等抬手白白多出上百毫秒。
 * 抬手指之后这一轮剩下的手势不消费，交给 [awaitEachGesture] 自己等结束 ——
 * 万一第二下按久了又拖起来，面板那边照样能接手。
 */
private fun Modifier.doubleTapZoom(onDoubleTap: () -> Unit): Modifier = pointerInput(Unit) {
    val timeout = viewConfiguration.doubleTapTimeoutMillis
    // 落点容错比拖动宽松得多：连着敲两下，落点差十几 dp 很正常，
    // 用 touchSlop（8dp 上下）当阈值会经常认不出来
    val slop = 48.dp.toPx()
    // 上一击抬手的时间与位置；time 为 0 表示目前没有候选（上一击太慢 / 被别的组件接走了）
    var lastUpTime = 0L
    var lastUpPosition = Offset.Zero

    awaitEachGesture {
        // requireUnconsumed = false：面板自己的点击处理已经把 down 吃过了
        val down = awaitFirstDown(requireUnconsumed = false)
        val isDoubleTap = lastUpTime != 0L &&
            down.uptimeMillis - lastUpTime <= timeout &&
            (down.position - lastUpPosition).getDistance() <= slop
        // 不管这次算不算，候选都作废：双击只能是「一下接一下」，接不上就重新数
        lastUpTime = 0L

        if (isDoubleTap) {
            down.consume()
            onDoubleTap()
            return@awaitEachGesture
        }

        // 不是双击：这一下如果原地上抬（没被面板当成拖动接走），就记成候选的第一击。
        // 被消费说明手指已经在拖面板了，那不算点击
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        if ((up.position - down.position).getDistance() <= slop) {
            lastUpTime = up.uptimeMillis
            lastUpPosition = up.position
        }
    }
}

/**
 * 逐帧认码。
 *
 * [onRawValue] 每认完一帧叫一次：认出码就是那段内容，**一帧里没有码就传 null**。
 * 上层需要这个 null ——「码还在不在取景框里」是判断「又扫了一次」和「一直对着同一张」
 * 之间唯一的区别，没有它就只能靠计时猜。
 */
private class QrAnalyzer(
    private val scanner: BarcodeScanner,
    private val onRawValue: (String?) -> Unit,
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
                val raw = barcodes.firstOrNull()?.rawValue?.takeIf(String::isNotBlank)
                // 认不出就把 null 报上去：上层据此知道这一帧里没码
                onRawValue(raw)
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

/**
 * 给整块取景框垫一层柔和的阴影。
 *
 * 用 mochi 的阴影档位（[MochiShadowLevel]）：往里收、半径大的环境影 + 很小很淡的接触影，
 * 边缘是高斯模糊、没有 Material 来源阴影那种发硬的过渡。
 *
 * 形状按圆角矩形画而不是走连续曲率的路径版本：阴影已经糊开了，看不出 G2 和圆弧的差别；
 * 而圆角矩形这条路在 Android 13+ 是着色器解析着画的，不给每个形状生成模糊遮罩纹理，也不会留着不释放。
 *
 * 绘制顺序是先阴影后内容 —— 框（背景 + 两圈描边）会完整盖住阴影的内侧，
 * 所以只在框外留一圈淡淡的晕，不会把画面压暗。
 */
private fun Modifier.mochiFrameShadow(
    /** 圆角半径，和取景框的 G2 圆角取同一个值，阴影的转角才跟得上 */
    cornerRadius: Dp,
    /** 用哪一档阴影（见 MochiTheme.shadows） */
    level: MochiShadowLevel,
    /** 深色主题下档位里的系数会换一套，得告诉它现在是哪套 */
    dark: Boolean,
    color: Color,
): Modifier = drawWithCache {
    // 换算成像素参数：这里在绘制域里，密度直接从 CacheDrawScope 拿；尺寸/档位不变就不会重算
    val shadow = level.resolve(this, dark)
    val radius = cornerRadius.toPx()
    val box = Rect(Offset.Zero, size)
    onDrawWithContent {
        drawMochiShadow(box, radius, shadow, color)
        drawContent()
    }
}

/**
 * 沿轮廓画两圈同宽的环带：外圈渐变、内圈实色。
 *
 * 不用「画一条描边」的办法：描边的粗细写在轮廓路径上，而两条各自按同心圆角缩进去的形状
 * 并不是彼此的平行曲线 —— 直边上正好差一个线宽，转到圆角处间距就变了，
 * 两圈叠在一起时外圈会显得胖、内圈显得瘦（G2 连续曲率圆角尤其明显）。
 *
 * 这里改成几何上等距：先拿形状外轮廓，用「描边环带」把边缘啃掉 d 得到严格内缩的形状
 * （`Path.op` 求差集，纯几何运算、不做 clip，所以渲染时照常有抗锯齿），
 * 再让两圈各占一层差集 —— 外圈 `形状 − 内缩 w`、内圈 `内缩 w − 内缩 2w`。
 * 这样直边和圆角处两圈的厚度都精确等于 w。
 *
 * [brush] 在绘制阶段调用，里面读到的动画状态只会重绘这一圈线，不会触发重组。
 * 这一点要紧：取景框里挂着相机预览和逐帧识别器，重组它们代价太大。
 */
private fun Modifier.mochiGradientBorder(
    /** 每一圈的厚度；两圈同宽，总厚度是它的两倍 */
    width: Dp,
    /** 外轮廓的形状；MochiRoundedRectangle 给的是 Outline.Generic，正好能拿路径出来算 */
    shape: Shape,
    /** 内圈的实色：取景框用最低表面层级，好让画面和渐变之间隔一层「实体」 */
    innerColor: Color,
    brush: () -> Brush,
): Modifier = drawWithCache {
    val w = width.toPx().coerceAtLeast(0f)
    // 形状外轮廓。G2 圆角是任意路径，所以这里拿到的一定是 Outline.Generic
    val outline = (shape.createOutline(size, layoutDirection, this) as Outline.Generic).path
    val src = outline.asAndroidPath()

    // 只用来把轮廓「两侧各撑开 d」：strokeWidth 给 2d，getFillPath 得到的就是那条环带，
    // 形状减去环带就剩往里收了 d 的轮廓。转角用圆接头，免得以后换成直角形状时撑出尖刺
    val pen = AndroidPaint().apply {
        style = AndroidPaint.Style.STROKE
        strokeJoin = AndroidPaint.Join.ROUND
        strokeCap = AndroidPaint.Cap.ROUND
    }

    /** 形状往里收 d 的结果（严格等距；曲线段由 Skia 数值求偏移，误差远小于一像素） */
    fun insetBy(d: Float): AndroidPath {
        val band = AndroidPath()
        pen.strokeWidth = 2f * d
        pen.getFillPath(src, band)
        // 环带是「外圈 + 内圈」两条嵌套轮廓，用奇偶填充保证中间那个洞真的被挖掉；
        // 这样 op 求差时减掉的才是这一圈，而不是整块
        band.fillType = AndroidPath.FillType.EVEN_ODD
        return AndroidPath().apply { op(src, band, AndroidPath.Op.DIFFERENCE) }
    }

    // 两条分界：往里一个线宽是「渐变 / 实色」的界线，两个线宽是实色和画面的交界
    val edge = insetBy(w)
    val inside = insetBy(2f * w)
    // 两圈环带各自是两条线之间的那个窄条
    val gradientBand = AndroidPath().apply { op(src, edge, AndroidPath.Op.DIFFERENCE) }
    val innerBand = AndroidPath().apply { op(edge, inside, AndroidPath.Op.DIFFERENCE) }
    // 环带路径只在尺寸/形状变了才要重算，缓存在这里是必要的：Path.op 不便宜
    val gradientPath = gradientBand.asComposePath()
    val innerPath = innerBand.asComposePath()

    onDrawWithContent {
        drawContent()
        if (w > 0f) {
            // 两圈严丝合缝、不重叠，先后无所谓。渐变的 brush 按整个绘制区域铺开（和原来 drawOutline 一致），
            // 所以旋转的 Switch 渐变看起来还是绕框走一圈，不会因为换成路径填充而变形
            drawPath(gradientPath, brush())
            drawPath(innerPath, innerColor)
        }
    }
}

/**
 * 提示文字呼吸用的缓动：ease-in-out-sine（0.37, 0, 0.63, 1）。
 *
 * 两头几乎是平的，到极值那一下没有「咔」的停顿，明暗换向像自己拐回去的。
 * 去程回程用同一条，接缝处速度都是 0，来回不会看出折点。
 */
private val BreathEasing = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)
