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

package com.hrsthrt74.nshelf

import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.rememberMochiBarBackdrop
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.LocalActivity
import com.microsoft.clarity.Clarity
import com.microsoft.clarity.ClarityConfig
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hrsthrt74.nshelf.data.AppAppearance
import com.hrsthrt74.nshelf.data.AppSettings
import com.hrsthrt74.nshelf.data.DuplicateCleaner
import com.hrsthrt74.nshelf.data.IconManager
import com.hrsthrt74.nshelf.data.MEDIA_READ_PERMISSIONS
import com.hrsthrt74.nshelf.data.MediaUsageReader
import com.hrsthrt74.nshelf.data.GameIconLoader
import com.hrsthrt74.nshelf.data.SettingsRepository
import com.hrsthrt74.nshelf.data.SwitchApi
import com.hrsthrt74.nshelf.data.ViewfinderZoomPreset
import com.hrsthrt74.nshelf.data.hasMediaReadPermission
import com.hrsthrt74.nshelf.data.openWifiSettings
import com.hrsthrt74.nshelf.ui.gallery.GalleryPreviewState
import com.hrsthrt74.nshelf.ui.gallery.OTHER_KEY
import com.hrsthrt74.nshelf.ui.gallery.GalleryEditBar
import ui.feice.mochi.effect.content.MochiBlurVisibility
import com.hrsthrt74.nshelf.ui.gallery.GalleryPage
import com.hrsthrt74.nshelf.ui.gallery.OtherCategoryTipDialog
import com.hrsthrt74.nshelf.ui.gallery.GalleryViewModel
import com.hrsthrt74.nshelf.ui.gallery.PreviewPage
import com.hrsthrt74.nshelf.ui.settings.HelpCenterSheet
import com.hrsthrt74.nshelf.ui.settings.HelpSheet
import com.hrsthrt74.nshelf.ui.settings.SettingsSheet
import com.hrsthrt74.nshelf.ui.transfer.LinkPhase
import com.hrsthrt74.nshelf.ui.transfer.ScanRisk
import com.hrsthrt74.nshelf.ui.transfer.ScanRiskDialog
import com.hrsthrt74.nshelf.ui.transfer.TransferPage
import com.hrsthrt74.nshelf.ui.transfer.TransferSheet
import com.hrsthrt74.nshelf.ui.transfer.TransferViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiMotionTokens
import ui.feice.mochi.basic.LocalMochiSheetPresentation
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetPresentation
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.mochiSheetBackdrop
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiTabScaffold
import ui.feice.mochi.navigation.MochiTabScaffoldDefaults
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.navigation.rememberMochiTabScaffoldState
import ui.feice.mochi.ios.IosPalette
import ui.feice.mochi.ios.LocalIosPalette
import ui.feice.mochi.ios.iosColorScheme
import ui.feice.mochi.ios.iosControlPalette
import ui.feice.mochi.ios.iosMaterials
import ui.feice.mochi.theme.ColorSchemeMode
import ui.feice.mochi.theme.LocalMochiControlPalette
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiMaterials
import ui.feice.mochi.theme.mochiGlassMaterials
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.ThemeController
import ui.feice.mochi.theme.animateMochiColorScheme
import ui.feice.mochi.theme.isDark

private const val RouteRoot = "root"

// Clarity 在进程内共享，旋转屏幕重建 Activity 时只重新遮罩窗口，避免重复初始化。
private var analyticsStarted = false

private fun updateAnalytics(activity: android.app.Activity, enabled: Boolean) {
    // 调试包只验证界面和本地设置，不向正式项目发送测试数据。
    if (activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) return
    if (!enabled) {
        // 从未同意时不调用 SDK。撤回时先暂停采集，再撤回存储授权。
        if (analyticsStarted) {
            Clarity.pause()
            Clarity.consent(false, false)
        }
        return
    }

    if (!analyticsStarted) {
        analyticsStarted = Clarity.initialize(activity, ClarityConfig("zwdt0h3lk3")) == true
        if (!analyticsStarted) return
    }
    // 相册和扫码共用主窗口，统一遮罩，不依赖每个新页面单独声明。
    Clarity.maskView(activity.window.decorView)
    Clarity.consent(false, true)
    if (Clarity.isPaused() == true) Clarity.resume()
}

/**
 * 从系统 WLAN / 互联网面板回到 App 之后，等这么久再接着做事。
 *
 * 面板关闭时 Activity 才刚 RESUMED，系统那一层的退场动画还在跑：
 * 这时候立刻弹 Dialog（VPN 提醒）会被盖在动画底下，甚至干脆不显示；
 * 立刻拉底部面板也会和窗口切换撞在一起。等它收完再弹，用户看到的才是干净的一次。
 */
private const val PANEL_RETURN_SETTLE_MS = 400L

/**
 * 用户被我们送去系统 WLAN 面板之后，回到 App 时该做什么。
 *
 * 只有「是我们请他去开的」那一次才记着：普通回前台什么都没记，
 * 于是也就不会自动弹面板、自动连 Switch。现在只剩扫码这一个入口
 * （手动连接那颗按钮已经换成「帮助」），所以就是一个布尔。
 */
@Composable
fun NShelfApp(appReady: MutableState<Boolean>) {
    val context = LocalContext.current
    // 设置：DataStore 进程单例，仓库 remember 一下；订阅后写设置会自动把新值推回来
    val settingsRepo = remember(context) { SettingsRepository(context) }

    // 设置的三态：null = 还没从 DataStore 读出来。
    //
    // 不能用 initialValue = AppSettings() 那种「先当默认值」的写法：
    // 默认配色是 MonetSystem（跟随系统），用户「系统深色 + 手动浅色」时，
    // 首帧会按深色画一遍，等真实设置到了再跳成浅色 —— 那一下突变就是从这来的。
    val loadedSettings by settingsRepo.settings
        .map<AppSettings, AppSettings?> { it }
        .collectAsStateWithLifecycle(initialValue = null)
    // 还没读出来就什么都不组合：启动画面继续盖着（见 MainActivity 的
    // setKeepOnScreenCondition），用户看不到任何「临时配色」。
    // DataStore 首次读取通常只有几毫秒，不会让人觉得卡在 logo 上。
    val settings = loadedSettings ?: return
    // 等本地授权读取完成再初始化。用户可能在 Activity 已启动后才选择加入。
    val activity = LocalActivity.current
    LaunchedEffect(activity, settings.analyticsEnabled) {
        if (activity != null) updateAnalytics(activity, settings.analyticsEnabled)
    }

    // 清理重复文件的工具：无状态、只依赖 ContentResolver，remember 一下复用
    val duplicateCleaner = remember(context) { DuplicateCleaner(context) }
    // 数据管理页的占用统计：同样无状态，每次进页面读一遍
    val mediaUsageReader = remember(context) { MediaUsageReader(context) }
    val scope = rememberCoroutineScope()

    // 当前用的桌面图标。真相在系统里（哪个 activity-alias 是 enabled），这里只是快照，
    // 不进 DataStore——两处都存的话，系统重置 component 状态时会对不上，UI 显示的和桌面上的不一致。
    var currentIcon by remember { mutableStateOf(IconManager.current(context)) }

    // 主题控制器直接用**已经读出来的**设置构造，而不是先 new 一个默认值再靠 LaunchedEffect 改：
    // 后者等于「先按默认配色画一帧，下一帧再换」，冷启动就是一次可见的颜色跳动。
    // colors 动画（animateMochiColorScheme）首帧就是从目标配色起步，所以这一帧已经是最终颜色。
    val controller = remember {
        ThemeController(settings.colorSchemeMode).apply {
            // 还没挑过种子色就留着控制器的默认值（mochi 的青绿）
            settings.keyColor?.let { keyColor = Color(it) }
            paletteStyle = settings.paletteStyle
        }
    }
    // 构造之后设置再变（用户在设置页改），把新值同步进控制器，改了界面自己重组
    LaunchedEffect(settings.colorSchemeMode, settings.keyColor, settings.paletteStyle) {
        controller.colorSchemeMode = settings.colorSchemeMode
        controller.paletteStyle = settings.paletteStyle
        settings.keyColor?.let { controller.keyColor = Color(it) }
    }
    // 下载限速同样是「设置 → 下载器」的单向同步：设置变了立刻生效，正在下的那一批从下一块起就变速
    LaunchedEffect(settings.downloadThrottleBytesPerSecond) {
        SwitchApi.throttleBytesPerSecond = settings.downloadThrottleBytesPerSecond
    }

    // iOS 外观不收 ThemeController，明暗得自己从同一个设置里算出来：
    // 「跟随系统」那几档读系统当前值，「浅 / 深」按用户选的来。库里有这个扩展，直接用
    val iosDark = settings.colorSchemeMode.isDark(isSystemInDarkTheme())
    AppTheme(
        appearance = settings.appearance,
        liquidGlass = settings.liquidGlass,
        controller = controller,
        isDark = iosDark,
    ) {
        // 走到这里说明：设置读完了、主题按用户选择装好了。
        // 等这一帧真正画出去之后再放行启动画面 —— 提前放行的话，撤掉 logo 的那一帧
        // 屏幕上可能还只有窗口底色（系统那层），看起来就是「闪一下」。
        LaunchedEffect(Unit) {
            withFrameNanos { }
            appReady.value = true
        }
        ProvideMochiOverscroll {
            val nav = rememberMochiNavigator(RouteRoot)
            val toast = rememberMochiToastState()
            val tabState = rememberMochiTabScaffoldState()
            // 传输面板：扫码、状态、本次内容全在这一个半屏 sheet 里。
            // 保留 Medium / Large 两档，状态和相片堆放不下时用户可以自己往上拖
            val transferSheet = rememberMochiSheetState(
                detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
                initial = MochiSheetDetent.Medium,
            )
            // 设置用全屏 sheet：只有 Large 一档，拉起来就是整页，不用再往上滑一次
            val settingsSheet = rememberMochiSheetState(
                detents = listOf(MochiSheetDetent.Large),
                initial = MochiSheetDetent.Large,
            )
            // 每次打开时指定起始页，避免从帮助直达图库后，首页的设置按钮也跳过目录。
            var startInGallerySettings by rememberSaveable { mutableStateOf(false) }
            fun openSettings(inGallery: Boolean) {
                startInGallerySettings = inGallery
                settingsSheet.show()
            }
            // 「如何发送截图」面板：全屏，只由传输面板（取景框顶栏那颗「帮助」）打开。
            // 首页那颗「帮助」改开下面的帮助中心了，这里只留一条直达四步流程的路
            val helpSheet = rememberMochiSheetState(
                detents = listOf(MochiSheetDetent.Large),
                initial = MochiSheetDetent.Large,
            )
            // 首页的帮助中心包含常见问题快捷入口和分类目录。
            // 里面点「扫码连接」要先收起它自己，再走 requestScan
            val helpCenterSheet = rememberMochiSheetState(
                detents = listOf(MochiSheetDetent.Large),
                initial = MochiSheetDetent.Large,
            )
            val transfer: TransferViewModel = viewModel()
            val gallery: GalleryViewModel = viewModel()
            // 预览和图库叠在同一层导航里，只有图片参与缩放。恢复时只保存页码，格子位置由新布局提供。
            val preview = rememberSaveable(saver = GalleryPreviewState.Saver) { GalleryPreviewState() }

            // ---------- 「显示以前的图片」的权限回执 ----------
            // 这个权限只在用户主动打开那个开关时才会请求，启动时一概不问：
            // 不打开它也一切正常（自己的文件本来就看得见），没必要一上来就吓人一跳。
            //
            // 回调里不看 result 这个 map，而是回头问系统最终状态（hasMediaReadPermission）：
            // 部分 ROM 对「全部允许」也是逐条回调，还可能在两次回调之间补齐，
            // 统一入口判断一次最省心。
            val mediaPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions(),
            ) {
                if (hasMediaReadPermission(context)) {
                    scope.launch { settingsRepo.setShowHistoricalMedia(true) }
                    // 权限到手还不够：旧文件常常在 MediaStore 里连记录都没了（卸载时被清掉），
                    // 必须让系统按磁盘现状补扫一遍，图库才真的会多出东西
                    gallery.refreshWithRescan()
                    toast.show(
                        title = "已打开",
                        subtitle = "正在把以前的内容读进图库",
                        icon = { tint -> MochiLucideIcon("images", tint = tint) },
                    )
                } else {
                    // 用户拒绝了。开关保持关着（设置里没被写 true），也不再弹第二次——
                    // Android 已经不允许同一个权限反复弹，再弹只会跳到系统设置，
                    // 所以这里只把「还能怎么办」说清楚，去不去由他
                    toast.show(
                        title = "没有获得相册权限",
                        subtitle = "需要的话可以在系统设置里允许「照片和视频」",
                        icon = { tint -> MochiLucideIcon("lock", tint = tint) },
                        durationMillis = 4000,
                    )
                }
            }

            // 这一个是不是我们主动把用户送去系统 WLAN 面板的那一趟。
            // false = 普通回前台（比如从别的 App 切回来）：只读状态，绝不自动连、自动弹东西。
            var pendingScanAfterPanel by remember { mutableStateOf(false) }

            // 送用户去系统网络面板，并记下「回来要接着扫码」。
            val openWifiPanel: () -> Unit = {
                pendingScanAfterPanel = true
                openWifiSettings(context)
            }

            // 扫码风险提示的可见性。放在这一层是因为扫码有两个入口（按钮、WLAN 开后自动弹面板），
            // 两个入口都必须先过这道关 —— 之前在页面里判断，自动弹面板那条路就漏了提醒。
            var scanRisk by rememberSaveable { mutableStateOf<ScanRisk?>(null) }

            // 「其他」分类的说明弹窗。放在宿主这一层而不是图库页里：标签栏画在页面内容之上，
            // 弹窗留在页面里盖不住它（扫码风险提示也是同样的理由放在这里）。
            // 只有「切进这一组」才弹：停在这一组时关掉后不再反复打扰；切走再回来会再弹一次。
            var otherTipDialog by remember { mutableStateOf(false) }
            // 展示架可能在后台刷新时自动选中仅剩的「其他」，说明只在图库可见时弹出。
            LaunchedEffect(tabState.selectedIndex, gallery.filterKey, settings.galleryOtherTipVisible) {
                otherTipDialog = tabState.selectedIndex == 1 &&
                    gallery.filterKey == OTHER_KEY && settings.galleryOtherTipVisible
            }

            // 本轮扫码已经点过「仍然扫码」的那一颗雷。热点和 VPN 都不会因为我们跳去系统 WLAN
            // 面板就自己关掉，回来重走一遍 requestScan 时若还弹同一句，就成了复读机。
            // 两条各记一份 —— 同时开着的时候会连着问两遍，用一个标记会互相顶掉：
            // 点完热点的「仍然扫码」再去点 VPN 的，残留的标记就得让位，然后又绕回热点。
            // 真正把扫码面板叫起来（或用户点了取消）就全部清掉，下一轮从干净状态开始问。
            var hotspotAcknowledged by rememberSaveable { mutableStateOf(false) }
            var vpnAcknowledged by rememberSaveable { mutableStateOf(false) }

            // MochiDialog 的约定：按钮 onClick 跑完**还会补一次** onDismissRequest。
            // 「仍然扫码」当场就可能把下一条提醒挂进 scanRisk，那次补发的 dismiss 必须让路 ——
            // 不挡的话 VPN 弹窗刚设好就被它清掉，表现就是「点继续之后什么都没了」。
            var actionRan by remember { mutableStateOf(false) }

            // WLAN 关闭时立即请求系统面板，无需等待提示条的入场动画。
            // 仍通过 openWifiPanel 记录扫码意图，方便用户开启 WLAN 后回来继续扫码。
            val openWifiPanelForScan: () -> Unit = {
                toast.show(
                    title = "需要使用 WLAN",
                    subtitle = "以连接到 Nintendo Switch",
                    icon = { tint -> MochiLucideIcon("wifi", tint = tint) },
                    // 比默认的 2.2s 长不少：面板一弹出来就把它挡住了，
                    // 留得久一点，从设置回来时还能瞥见一眼
                    durationMillis = 6000,
                )
                openWifiPanel()
            }

            // 扫码的唯一入口：四道关按顺序过 ——
            // ① 手机自己开着热点：发热点多半会把 Wi-Fi 关掉，双频并发的机器上两者也抢同一块射频，
            //    这种情况连 Wi-Fi 都没得开，所以它排在最前面；
            // ② WLAN 没开先送系统面板；③ VPN 在跑先问一句；④ 都没问题才弹面板。
            // 所有触发扫码的路径都要走这里，别再各自判断一遍。
            // 扫码的唯一入口：三道关按顺序过 ——
            // ① 影响传输的开关（手机自己的热点 / VPN）：两个都开着就合成一条提醒，
            //    只开一个就各说各的；② WLAN 没开就送系统面板；③ 都没问题才弹扫码面板。
            // 提醒排在「送系统面板」前面：面板一跳走就是另一个界面，
            // 回来还得接着问，不如在这里一次问完，跳过去就能直接扫。
            // 所有触发扫码的路径都要走这里，别再各自判断一遍。
            val requestScan: () -> Unit = {
                // 先对一次现状再判断：热点 / VPN 可能是刚在通知栏里拨开的，
                // 拿回前台那一刻的旧值判断会漏提醒。这一步不发任何网络包。
                transfer.syncLocalState()
                // 这一轮还没被确认过、也没被设置关掉的那几条
                val hotspotDue = transfer.state.hotspotActive &&
                    !settings.hotspotHintDismissed && !hotspotAcknowledged
                val vpnDue = transfer.state.vpnActive &&
                    !settings.vpnHintDismissed && !vpnAcknowledged

                when {
                    hotspotDue && vpnDue -> scanRisk = ScanRisk.Both
                    hotspotDue -> scanRisk = ScanRisk.Hotspot
                    vpnDue -> scanRisk = ScanRisk.Vpn
                    !transfer.state.wifiEnabled -> openWifiPanelForScan()
                    else -> {
                        // 走到这一步说明这一轮已经没什么要问的了，把「已确认」的记忆清掉
                        hotspotAcknowledged = false
                        vpnAcknowledged = false
                        transferSheet.show()
                    }
                }
            }

            // 「仍然扫码」：记下这颗（或这两颗）雷已经确认过，然后把剩下的关走完 ——
            // 提醒排在 WLAN 之前，所以继续之后可能还得去一趟系统面板。
            val continueScan: () -> Unit = {
                when (scanRisk) {
                    ScanRisk.Hotspot -> hotspotAcknowledged = true
                    ScanRisk.Vpn -> vpnAcknowledged = true
                    ScanRisk.Both -> {
                        hotspotAcknowledged = true
                        vpnAcknowledged = true
                    }
                    null -> Unit
                }
                scanRisk = null
                actionRan = true
                requestScan()
            }

            // 回到前台只做「看一眼现状」：WLAN 开关、VPN，一个网络包都不发。
            // 连不连 Switch、什么时候连，全由用户点「扫码连接」决定 ——
            // 以前这里无条件 probe()，等于打开 App 就去戳 192.168.0.1，没权限时还立刻弹失败框。
            // 唯一的例外是我们刚把用户送去系统 WLAN 面板，见 [pendingScanAfterPanel]。
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                // 为了扫码才去的面板：WLAN 打开了就接着走一次扫码（照样过 VPN 那道关），
                // 省掉「回来再点一次扫码连接」这一步；没打开就安静地留在传输页。
                // 等系统面板的退场动画收完再弹，否则 VPN 弹窗会被压在动画底下
                if (pendingScanAfterPanel && transfer.syncLocalState()) {
                    scope.launch {
                        delay(PANEL_RETURN_SETTLE_MS)
                        requestScan()
                    }
                } else {
                    // 普通回前台：只看一眼现状，不连、不弹面板
                    transfer.syncLocalState()
                }
                pendingScanAfterPanel = false

                // 用户可能在系统设置里把相册权限收走了：设置里的开关跟着回落成关，
                // 否则图库会停在一个「以为能看到全部、实际什么都读不到」的假状态
                if (settings.showHistoricalMedia && !hasMediaReadPermission(context)) {
                    scope.launch { settingsRepo.setShowHistoricalMedia(false) }
                }

                gallery.refresh()
                // 从系统设置回来时，组件的 enabled 状态可能被改过，重新对一次
                currentIcon = IconManager.current(context)
            }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                transfer.onLeftForeground()
            }

            val lastResult = transfer.state.result
            val connectionFailed = transfer.state.phase == LinkPhase.Failed
            LaunchedEffect(lastResult, connectionFailed) {
                // 部分下载失败时优先显示可点击的帮助，避免保存提示覆盖它。
                // 已保存的内容仍需立即刷新，具体成功和失败数量由传输面板展示。
                val saved = lastResult?.succeeded ?: 0
                val failed = connectionFailed || (lastResult?.failed ?: 0) > 0
                if (failed && transfer.consumeFailureHelpHint()) {
                    toast.show("需要帮助？点我查看", onClick = { helpSheet.show() })
                } else if (saved > 0 && !connectionFailed) {
                    toast.show("已保存 $saved 项到相册")
                }
                if (saved > 0) gallery.refresh()
            }

            // 已经连上 Switch 了也不收面板：面板本身就从取景框换成状态和本次内容。
            // 唯一要主动把面板叫起来的情况是「失败」，而失败可能发生在面板关着的时候
            // （下载到一半热点断了）—— 失败原因现在只在面板的状态行里说，
            // 不叫起来就只剩一行日志，用户以为传输还在跑。
            LaunchedEffect(transfer.state.phase) {
                if (transfer.state.phase == LinkPhase.Failed) transferSheet.show()
            }

            val tabs = remember {
                persistentListOf(
                    MochiTabItem(
                        label = "传输",
                        selectedIcon = { tint ->
                            MochiLucideIcon("arrow-left-right", style = MochiIconStyle.Filled, tint = tint)
                        },
                        icon = { tint -> MochiLucideIcon("arrow-left-right", tint = tint) },
                    ),
                    MochiTabItem(
                        label = "图库",
                        selectedIcon = { tint ->
                            MochiLucideIcon("inbox", style = MochiIconStyle.Filled, tint = tint)
                        },
                        icon = { tint -> MochiLucideIcon("inbox", tint = tint) },
                    ),
                )
            }

            MochiNavHost(
                nav,
                Modifier
                    .fillMaxSize()
                    // 面板拉起来时，后面的页面按 iOS 的卡片堆叠缩小退后
                    .mochiSheetBackdrop(transferSheet)
                    .mochiSheetBackdrop(settingsSheet)
                    // 帮助面板也是全屏 sheet，漏掉这一行后面那页就不缩、也没有压暗
                    .mochiSheetBackdrop(helpSheet)
                    .mochiSheetBackdrop(helpCenterSheet),
            ) {
                // 仍由 MochiNavHost 提供菜单的玻璃取样，预览直接覆盖在标签页上，避免叠加整页转场。
                Box(Modifier.fillMaxSize()) {
                    // 顶部按钮组和跨标签栏显示的多选操作栏共用图库内容，避免采到栏本身。
                    val galleryBackdrop = rememberMochiBarBackdrop()
                    val previewVisible = preview.index >= 0
                    Box(
                        Modifier
                            .fillMaxSize()
                            // 预览期间不让无障碍焦点落到背后的缩略图和标签栏。
                            .then(if (previewVisible) Modifier.clearAndSetSemantics { } else Modifier)
                            // 骨架整体下移时，屏幕最上面会露出这一层：垫上和页面一样的底色，
                            // 滑动途中不会闪出别的颜色（正常状态下被页面盖住，看不见）
                            .background(MochiDefaults.groupedBackground()),
                    ) {
                        // 编辑态（长按多选）：标签栏整条往屏幕下滑出去，就是 iOS `hidesBottomBarWhenPushed`
                        // 那个位移，也是 demo 里推进新页时标签栏的样子。
                        //
                        // 骨架不能摘：一摘图库页就整个重建，缩略图重新解码，全屏会闪一下。
                        // 所以反过来做 —— 骨架（连同它画的标签栏）整体往下挪，再把页面内容原样挪回来，
                        // 画面上只有标签栏在动，网格、顶栏、滚动位置一步都不动
                        val density = LocalDensity.current
                        // 标签栏（连同底部导航栏、上下留白）占的那一条有多高
                        val tabBarArea = tabBarAreaHeight()
                        val barSlide by animateFloatAsState(
                            targetValue = if (gallery.editing) with(density) { tabBarArea.toPx() } else 0f,
                            animationSpec = MochiMotionTokens.Control,
                        )
                        MochiTabScaffold(
                            // 只有「传输 / 图库」两个顶层入口，不常驻窄侧栏占用横向空间：
                            // 宽屏、平板和横屏也始终用底部标签栏（MochiTabScaffold 默认会在 600dp
                            // 以上自动换成 MochiNavigationRail，这里显式关掉）。MochiSidebar /
                            // MochiSidebarStyle.Docked 那套带目录的宽侧栏本应用没有使用。
                            adaptiveNavigation = false,
                            // 骨架连同标签栏一起往下滑（只画不动布局：网格不会重新排版）
                            modifier = Modifier.graphicsLayer { translationY = barSlide },
                            items = tabs,
                            state = tabState,
                            // 未选中项只显示图标，当前页的标签随切页进度在图标右侧展开。
                            behavior = MochiTabBarDefaults.iconOnlyBehavior(selectedLabelOnly = true),
                            collapseOnScroll = false,
                            // 用户点/滑到图库时重读一次
                            // 编辑态（长按多选）时关掉左右滑切标签：手指在网格上横着划是在挑图，
                            // 带着一堆勾滑到传输页去只会让人找不到刚才选的东西
                            swipeBetweenTabs = !gallery.editing,
                            onSelect = { index -> if (index == 1) gallery.refresh() },
                        ) { page ->
                            // 每页内容外面套一层 Box，好把「底栏渐变」垫在页面和标签栏之间：
                            // MochiTabScaffold 里 content 先画、标签栏后画，渐变属于 content，所以自然在标签栏下面。
                            //
                            // 上面把骨架整个往下挪了 barSlide，这里原样挪回来：页面这一刻还在原来的位置，
                            // 动的只有标签栏。只是画面上平移（graphicsLayer），布局、触摸、滚动都不受影响
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { translationY = -barSlide }
                                    // Mochi 转场时两页短暂重叠，目标页空白处或缩放后的边缘
                                    // 仍可能命中旧页。在子控件之前拦下旧页的新按下事件，
                                    // 避免误开图片，同时保留已经开始的横滑手势和后续移动事件。
                                    .pointerInput(page, tabState) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                if (page != tabState.selectedIndex) {
                                                    event.changes.forEach { change ->
                                                        if (change.pressed && !change.previousPressed) {
                                                            change.consume()
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                            ) {
                                when (page) {
                                    0 -> TransferPage(
                                    state = transfer.state,
                                    // 三道前置判断（WLAN、VPN）都在 requestScan 里，页面只管按下去
                                    onScan = requestScan,
                                    // 「看进度」不再过前置判断：面板里已经有内容了，直接开
                                    onOpenSheet = { transferSheet.show() },
                                    onOpenSettings = { openSettings(inGallery = false) },
                                    showSettingsBadge = !settings.analyticsSeen,
                                    // 首页「帮助」打开帮助中心，关掉就落回这里。
                                    // 和传输面板顶栏那颗「帮助」不同：那条路仍直达四步发送流程
                                    onOpenHelp = { helpCenterSheet.show() },
                                    onRefresh = { transfer.probe() },
                                )

                                else -> CompositionLocalProvider(LocalMochiBackdrop provides galleryBackdrop) {
                                    GalleryPage(
                                        // visibleItems：已按顶栏筛选过滤过的列表，网格和预览都跟它走
                                        items = gallery.visibleItems,
                                        filters = gallery.filters,
                                        shelfMode = gallery.shelfMode,
                                        activeFilter = gallery.filterKey,
                                        onSelectFilter = gallery::setFilter,
                                        mediaFilter = gallery.mediaFilter,
                                        onSelectMediaFilter = gallery::chooseMediaFilter,
                                        grouping = gallery.grouping,
                                        onSelectGrouping = gallery::chooseGrouping,
                                        // 排序：默认按拍摄时间，三点菜单里可切成按加入时间
                                        sortOrder = gallery.sortOrder,
                                        onSelectSort = gallery::chooseSort,
                                        // 时间分组在筛选单个游戏后也会按当前可见列表生成段首。
                                        groups = gallery.groups,
                                        loading = gallery.loading,
                                        preferredColumns = gallery.columns,
                                        onColumnsChange = gallery::setColumnCount,
                                        preview = preview,
                                        showHistoricalMedia = settings.showHistoricalMedia,
                                        // ---------- 编辑态（长按多选）----------
                                        editing = gallery.editing,
                                        selectedUris = gallery.selectedUris,
                                        onEnterEdit = gallery::enterEdit,
                                        onToggleSelect = gallery::toggleSelect,
                                        onExitEdit = gallery::exitEdit,
                                    )
                                }
                            }

                            // 只有图库会滚到标签栏背后。传输页已避开标签栏，再叠渐变会淡化横屏插图和按钮下沿。
                            if (page == 1) {
                                val bottomFade = MochiDefaults.groupedBackground()
                                Box(
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        // 高度覆盖标签栏那一条，并往上多延伸一截专门做渐隐
                                        .height(MochiTabScaffoldDefaults.contentBottomPadding() + 16.dp)
                                        .drawBehind {
                                            drawRect(
                                                Brush.verticalGradient(
                                                    colors = listOf(bottomFade.copy(alpha = 0f), bottomFade),
                                                    startY = 0f,
                                                    endY = size.height,
                                                ),
                                            )
                                        }
                                )
                            }
                        }
                        }

                        // 编辑态（长按多选）的底栏：和图片详情页共用同一个组件（GalleryActionBar）。
                        // 画在标签页骨架之后 = 盖在标签栏上面；进出走 mochi 的模糊显隐
                        //（demo 的 ListEditPage 就是这么摆底部工具栏的）
                        MochiBlurVisibility(
                            visible = gallery.editing,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        ) {
                            // 标签栏只是「画」到屏幕外去了，它的点击区还留在原地（布局没动）。
                            // 这一层按标签栏那一条的高来，把落在那儿的点击吃掉 ——
                            // 不然手指戳到看不见的标签栏，页面会莫名其妙地切走。
                            // 操作栏贴在它底部，胶囊里的按钮照常先拿到事件
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(tabBarArea)
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent(PointerEventPass.Main)
                                                    .changes.forEach { it.consume() }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                CompositionLocalProvider(LocalMochiBackdrop provides galleryBackdrop) {
                                    GalleryEditBar(
                                        selectedItems = gallery.selectedItems,
                                        onToast = { toast.show(it) },
                                        onTrashed = {
                                            // 删完就退出编辑态，再重读一遍相册
                                            gallery.exitEdit()
                                            gallery.refresh()
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // 保留下面的网格及滚动位置，让背景淡入期间还能看到原来的图库。
                    if (previewVisible) {
                        PreviewPage(
                            // 和网格同一份列表：筛选到某个游戏后，预览里翻页也只在这个游戏里翻
                            items = gallery.visibleItems,
                            preview = preview,
                            // 删除已经在预览页里由系统确认过了：这里只负责重读相册，
                            // 列表缩小时 pager 会自己挪到合法的那一页
                            onDeleted = { gallery.refresh() },
                            // 预览页在导航里，够不到宿主的 toast state，用回调递出来
                            onToast = { toast.show(it) },
                            // 录像的三个播放习惯。点开录像那一刻读一次，见 VideoPlayer
                            loopVideo = settings.loopVideo,
                            autoPlayVideo = settings.autoPlayVideo,
                            mutedVideo = settings.muteVideo,
                            // 上滑叫哪块面板：分享（默认）或信息。手势发生时才读，改完回来就生效
                            swipeUpPanel = settings.previewSwipeUpPanel,
                            // 分享走应用内面板还是系统分享。按分享（或上滑）那一刻读，改完回来就生效
                            shareMode = settings.shareMode,
                        )
                    }
                }
            }

            TransferSheet(
                sheet = transferSheet,
                state = transfer.state,
                // 扫到码不再收面板：同一块面板就地换成状态行和本次内容
                onScanned = transfer::connect,
                onOpenHelp = { helpSheet.show() },
                onCancelDownload = transfer::cancelDownload,
                onReconnect = transfer::reconnect,
                // 分享走应用内图标墙还是直接拉起系统分享。和图片详情共用设置里那一个开关
                shareMode = settings.shareMode,
                // 取景框缩放档位：设置里换成 TV 模式后，下次扫码从 1.5× 起步
                zoomPreset = settings.viewfinderZoomPreset,
                // 面板一关，这一轮就算收尾了：下次「扫码连接」回到取景框，
                // 而不是停在上一轮的「已保存 / 连接失败」上。
                //
                // 关之前先看一眼这一轮有没有东西落进相册：有就顺手刷一次图库 ——
                // 以前靠「去图库」那一跳带着刷新，那个按钮换成分享之后，
                // 不在这里刷的话用户关掉面板切过去，看到的还是传之前那一屏
                onDismissed = {
                    if (transfer.state.result?.saved?.isNotEmpty() == true) gallery.refresh()
                    transfer.clearFinished()
                },
                // 「再传一批」：先让模型忘掉「这批传过了」，否则扫到同样几个文件会直接被跳过
                onAnotherShare = transfer::forgetLastShare,
            )

            // 扫码风险提示（VPN / 热点共用一套）：不硬拦，用户明知有风险也可以继续，所以留「仍然扫码」
            ScanRiskDialog(
                risk = scanRisk,
                onDismiss = {
                    // 这里有两种来路：① 用户点「取消」/ 返回 / 点外面（动作里已经清过一次，
                    // 库随后又补的这一下是空转）；② 「仍然扫码」之后库补的那一下 —— 必须让路，
                    // 否则会把刚挂上去的下一条提醒一起清掉。
                    if (actionRan) {
                        actionRan = false
                    } else {
                        scanRisk = null
                        hotspotAcknowledged = false
                        vpnAcknowledged = false
                    }
                },
                onContinueScan = continueScan,
                onDontShowAgain = {
                    // 勾了「不再提示」：写这条提醒对应的那个开关。两个都开着时是一句话讲完的，
                    // 就两个一起关。写完后 settings 流推新值，requestScan 下次就放行。
                    // 先把 risk 取出来：这个回调紧接着还会跑「仍然扫码」，
                    // 那边会把 scanRisk 清空，协程里再读就是 null 了
                    val risk = scanRisk ?: return@ScanRiskDialog
                    scope.launch {
                        when (risk) {
                            ScanRisk.Vpn -> settingsRepo.setVpnHintDismissed(true)
                            ScanRisk.Hotspot -> settingsRepo.setHotspotHintDismissed(true)
                            // 合成一条的时候是「一句话说清两件事」，那关掉也该一起关：
                            // 只记一边的话，下次开着同样的组合还会弹同一条
                            ScanRisk.Both -> {
                                settingsRepo.setHotspotHintDismissed(true)
                                settingsRepo.setVpnHintDismissed(true)
                            }
                            null -> Unit
                        }
                    }
                },
            )

            // 「其他」说明：勾选「不再提示」时把设置写成 false，和设置页里那个开关是同一个值
            OtherCategoryTipDialog(
                visible = otherTipDialog,
                onDismiss = { otherTipDialog = false },
                onDontShowAgain = {
                    scope.launch { settingsRepo.setGalleryOtherTipVisible(false) }
                },
            )

            SettingsSheet(
                onAnalyticsSeen = { scope.launch { settingsRepo.markAnalyticsSeen() } },
                onUnlockDebug = { scope.launch { settingsRepo.unlockDebug() } },
                onResetAnalytics = {
                    // 重置后直接收起面板。回到设置目录会立刻消费刚恢复的未读角标。
                    scope.launch {
                        settingsRepo.resetAnalytics()
                        settingsSheet.hide()
                    }
                },
                onAnalyticsChange = { enabled -> scope.launch { settingsRepo.setAnalyticsEnabled(enabled) } },
                sheet = settingsSheet,
                startInGallery = startInGallerySettings,
                settings = settings,
                // 仅在进入图库设置时读取，排序、游戏名语言和媒体增删都跟随现有图库。
                galleryItems = { gallery.sortedItems },
                currentIcon = currentIcon,
                // 换外观：写进 DataStore，settings 流推回来之后整棵树按新外观重装
                onAppearance = { appearance -> scope.launch { settingsRepo.setAppearance(appearance) } },
                onLiquidGlass = { enabled -> scope.launch { settingsRepo.setLiquidGlass(enabled) } },
                onColorSchemeMode = { mode -> scope.launch { settingsRepo.setColorSchemeMode(mode) } },
                onKeyColor = { color ->
                    scope.launch {
                        settingsRepo.setKeyColor(color.toArgb())
                        // 挑了自己的种子色就不再跟壁纸取色：保持当前明暗，换成静态配色
                        val staticMode = when (settings.colorSchemeMode) {
                            ColorSchemeMode.MonetSystem -> ColorSchemeMode.System
                            ColorSchemeMode.MonetLight -> ColorSchemeMode.Light
                            ColorSchemeMode.MonetDark -> ColorSchemeMode.Dark
                            else -> null
                        }
                        if (staticMode != null) settingsRepo.setColorSchemeMode(staticMode)
                    }
                },
                onPaletteStyle = { style -> scope.launch { settingsRepo.setPaletteStyle(style) } },
                onGalleryOtherTipVisible = { visible ->
                    scope.launch { settingsRepo.setGalleryOtherTipVisible(visible) }
                },
                onVpnHintDismissed = { dismissed -> scope.launch { settingsRepo.setVpnHintDismissed(dismissed) } },
                onHotspotHintDismissed = { dismissed -> scope.launch { settingsRepo.setHotspotHintDismissed(dismissed) } },
                onDownloadThrottle = { rate -> scope.launch { settingsRepo.setDownloadThrottle(rate) } },
                // 缩放预设写进 DataStore：设置流推回来后，扫码页立刻按新档位起步
                onViewfinderZoomPreset = { preset ->
                    scope.launch { settingsRepo.setViewfinderZoomPreset(preset) }
                },
                onLoopVideo = { enabled -> scope.launch { settingsRepo.setLoopVideo(enabled) } },
                onAutoPlayVideo = { enabled -> scope.launch { settingsRepo.setAutoPlayVideo(enabled) } },
                onMuteVideo = { enabled -> scope.launch { settingsRepo.setMuteVideo(enabled) } },
                // 浏览模式由图库订阅，列数沿用双指缩放的写入入口，切回图库即可生效。
                onGalleryShelfMode = { enabled -> scope.launch { settingsRepo.setGalleryShelfMode(enabled) } },
                onGalleryColumns = gallery::setColumnCount,
                // 改完图库会自己重新算一遍名字（ViewModel 订阅了语言这一项）
                onGameNameLanguage = { language ->
                    scope.launch { settingsRepo.setGameNameLanguage(language) }
                },
                // 图片详情上滑开哪块面板。预览页每次手势都读最新设置，写完立刻生效
                onPreviewSwipeUpPanel = { panel ->
                    scope.launch { settingsRepo.setPreviewSwipeUpPanel(panel) }
                },
                // 分享走应用内面板还是系统分享。预览页按分享 / 上滑那一刻读最新设置
                onShareMode = { mode -> scope.launch { settingsRepo.setShareMode(mode) } },
                // 直接交给设置页自己的协程去等（suspend），转圈、结果文案都由它管。
                // 真删掉了东西就顺手刷一次图库：不然回到图库那几张副本还挂在网格里
                onCleanDuplicates = {
                    val result = duplicateCleaner.clean()
                    if (result.removed > 0) gallery.refresh()
                    result
                },
                // 数据管理页进页面时读一次占用。查询已经在自己内部切到 IO，这里直接给挂起函数
                onLoadUsage = { mediaUsageReader.read() },
                // 清理结束后由页面重新读快照，图例、合计和本机可用空间一起更新。
                onClearIconCache = { GameIconLoader.clearCache(context) },
                // 使用统计 → 删除记录：只清本机累计的次数，相册里已经存下的内容一动不动。
                // 页面订阅着 settings 流，删完数字自己滚回 0，不用在这里通知它刷新
                onClearUsage = { scope.launch { settingsRepo.clearTransferCount() } },
                onAppIcon = { icon ->
                    // setComponentEnabledSetting 是毫秒级的同步操作，不用开协程；
                    // 放协程里反而会让用户点完之后界面卡一下才变
                    IconManager.apply(context, icon)
                    currentIcon = icon
                    // 桌面刷新有延迟，先把预期说清楚，免得用户以为没生效
                    toast.show("图标已更换，即将重启应用")
                },
                onShowHistoricalMedia = { enabled ->
                    when {
                        // 关掉只是「不再显示」，不去撤销系统权限：
                        // 反正是同一份数据，留着权限下次再打开就不用重新弹框
                        !enabled -> {
                            scope.launch { settingsRepo.setShowHistoricalMedia(false) }
                            gallery.refresh()
                        }

                        // 之前授过权（比如关掉过一次又打开）：不用再问系统，直接读
                        hasMediaReadPermission(context) -> {
                            scope.launch { settingsRepo.setShowHistoricalMedia(true) }
                            gallery.refreshWithRescan()
                        }

                        // 第一次打开：先要权限。授予之后在 launcher 的回调里才真正写设置，
                        // 所以「中途取消」不会留下一个开着却看不到东西的开关
                        else -> mediaPermissionLauncher.launch(MEDIA_READ_PERMISSIONS)
                    }
                },
            )

            // 放在设置之后组合，才会画在它上面
            // 传输面板顶栏那颗「帮助」打开的「如何发送截图」面板，保持原样
            HelpSheet(
                helpSheet,
                // 「扫码连接」走和传输页同一个入口：WLAN 没开、VPN 在跑这些前置判断都在 requestScan 里
                onStartScan = { requestScan() },
            )

            // 首页「帮助」打开的帮助中心。面板内部点「扫码连接」会先收起自己再调这里，
            // 前置判断仍统一走 requestScan
            HelpCenterSheet(
                sheet = helpCenterSheet,
                onStartScan = { requestScan() },
                onOpenGallerySettings = { openSettings(inGallery = true) },
            )

            // 提示宿主挂在导航之外，切页时不会重建
            MochiToastHost(toast)
        }
    }
}

/**
 * 标签栏那一条占多高：胶囊 + 上下留白 + 系统底部导航栏。
 *
 * 标签栏是 `MochiTabScaffold` 画在底边的那一块：默认胶囊 64dp，上下各 12dp 留白，
 * 再往下是系统的底部导航栏，三样加起来就是它实际占的区域。编辑态要把它整条滑出屏幕，
 * 滑这么远刚好彻底出屏；顺带也用这个高度去挡掉它留在原地的点击区。
 *
 * 这么算是没办法的办法：`MochiTabScaffold` 没有把标签栏高度、也没有把「手动滑出」暴露出来
 * （它自带的位移只跟着「从格子打开新页」的转场走）。库里的数值变了的话改 [TAB_BAR_HEIGHT]。
 */
@Composable
private fun tabBarAreaHeight(): Dp {
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return navigationBar + TAB_BAR_HEIGHT
}

/** 标签栏那一块（不含导航栏）的高度：胶囊 64dp + 上下留白 2 × 12dp，再多给几 dp 余量。 */
private val TAB_BAR_HEIGHT = 96.dp

/**
 * 按用户选的外观装主题。
 *
 * 两套都是 mochi 的布局、动效和手势，差别只在配色从哪来。
 *
 * **这里刻意只保留一个 [MochiTheme] 调用点，用参数区分外观**，而不是 `when` 里分别调
 * `MochiTheme` / `MochiIosTheme`：调两个不同的组合函数时，切换外观会把整棵子树的结构换掉，
 * 于是这棵子树里所有 `remember`（面板状态、标签选择、导航栈）都会被丢弃重建 ——
 * 表现就是点一下「iOS」，设置面板自己收起来了。保持同一个调用点、只换参数，
 * Compose 会复用同一棵子树，切完面板还开着、滚动位置也在。
 *
 * @param appearance 当前外观
 * @param controller Mochi 外观的配色控制器（种子色 / 算法 / 明暗）
 * @param isDark iOS 外观用的明暗；它不收 controller，这里由调用方按同一份设置算好
 */
@Composable
private fun AppTheme(
    appearance: AppAppearance,
    liquidGlass: Boolean,
    controller: ThemeController,
    isDark: Boolean,
    content: @Composable () -> Unit,
) {
    val ios = appearance == AppAppearance.Ios

    // 配色：Mochi 走控制器（和 MochiTheme(controller = …) 内部做的事完全一致，
    // 420ms 的配色过渡也在这里），iOS 用系统语义色
    val colors = if (ios) {
        iosColorScheme(isDark)
    } else {
        animateMochiColorScheme(controller.currentColorScheme())
    }

    // MochiTabScaffold 会在栏启用玻璃时自动采样底部内容，无需整页重复采样。
    // 只切换材质，保留原有顶栏渐隐，避免引入滚动边缘的分隔线。
    val materials = when {
        ios -> iosMaterials(glass = liquidGlass, blur = false)
        liquidGlass -> mochiGlassMaterials(scrollEdge = null)
        else -> MochiMaterials(scrollEdge = null)
    }

    // iOS 的控件色（开关、分段选中、选择标记）是单独一套；Mochi 外观下沿用外层的值，
    // 所以这里「提供当前值」对 Mochi 等于什么都没变
    val controlPalette = if (ios) iosControlPalette(isDark) else LocalMochiControlPalette.current
    val iosPalette = if (ios) IosPalette.of(isDark) else LocalIosPalette.current

    CompositionLocalProvider(
        LocalMochiControlPalette provides controlPalette,
        LocalIosPalette provides iosPalette,
        // 面板呈现方式：窄屏手机保持底部抽屉；当前窗口宽度达到 600dp（平板、折叠屏展开、
        // 横屏宽窗）时四个面板自动切成居中模态面板（最大约 624×680dp、32dp 圆角），
        // 背后页面只加遮罩、不再整页缩退。旧版 MochiSheet 调用默认固定 Bottom，所以统一
        // 在这里提供 Adaptive，不用逐个改四个面板的调用点，也避免以后再漏。
        LocalMochiSheetPresentation provides MochiSheetPresentation.Adaptive,
    ) {
        MochiTheme(
            colors = colors,
            materials = materials,
            content = content,
        )
    }
}
