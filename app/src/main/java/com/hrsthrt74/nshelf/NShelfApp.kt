package com.hrsthrt74.nshelf

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hrsthrt74.nshelf.data.AppSettings
import com.hrsthrt74.nshelf.data.IconManager
import com.hrsthrt74.nshelf.data.SettingsRepository
import com.hrsthrt74.nshelf.data.openWifiSettings
import com.hrsthrt74.nshelf.ui.gallery.GalleryPage
import com.hrsthrt74.nshelf.ui.gallery.GalleryViewModel
import com.hrsthrt74.nshelf.ui.gallery.PreviewPage
import com.hrsthrt74.nshelf.ui.scan.ScanSheet
import com.hrsthrt74.nshelf.ui.settings.SettingsSheet
import com.hrsthrt74.nshelf.ui.transfer.TransferPage
import com.hrsthrt74.nshelf.ui.transfer.TransferViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.mochiSheetBackdrop
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiTabScaffold
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.navigation.rememberMochiTabScaffoldState
import ui.feice.mochi.theme.ColorSchemeMode
import ui.feice.mochi.theme.MochiHdr
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.ThemeController

private const val RouteRoot = "root"
private const val RoutePreview = "preview"

@Composable
fun NShelfApp() {
    val context = LocalContext.current
    // 设置：DataStore 进程单例，仓库 remember 一下；订阅后写设置会自动把新值推回来
    val settingsRepo = remember(context) { SettingsRepository(context) }
    val settings by settingsRepo.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val scope = rememberCoroutineScope()

    // 当前用的桌面图标。真相在系统里（哪个 activity-alias 是 enabled），这里只是快照，
    // 不进 DataStore——两处都存的话，系统重置 component 状态时会对不上，UI 显示的和桌面上的不一致。
    var currentIcon by remember { mutableStateOf(IconManager.current(context)) }

    // 主题控制器是可变状态，把设置里的配色同步进去就行，改了界面自己重组
    val controller = remember { ThemeController(ColorSchemeMode.MonetSystem) }
    LaunchedEffect(settings.colorSchemeMode, settings.keyColor, settings.paletteStyle) {
        controller.colorSchemeMode = settings.colorSchemeMode
        controller.paletteStyle = settings.paletteStyle
        // 还没挑过种子色就留着控制器的默认值（mochi 的青绿）
        settings.keyColor?.let { controller.keyColor = Color(it) }
    }
    // HDR 是库里的全局开关，得在主题之外翻
    LaunchedEffect(settings.hdrHighlight) { MochiHdr.enabled = settings.hdrHighlight }

    MochiTheme(controller = controller) {
        ProvideMochiOverscroll {
            val nav = rememberMochiNavigator(RouteRoot)
            val toast = rememberMochiToastState()
            val tabState = rememberMochiTabScaffoldState()
            // 扫码用半屏 sheet：一次短动作，扫完就关
            val scanSheet = rememberMochiSheetState(
//                detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
                initial = MochiSheetDetent.Medium,
            )
            // 设置用全屏 sheet：只有 Large 一档，拉起来就是整页，不用再往上滑一次
            val settingsSheet = rememberMochiSheetState(
                detents = listOf(MochiSheetDetent.Large),
                initial = MochiSheetDetent.Large,
            )
            val transfer: TransferViewModel = viewModel()
            val gallery: GalleryViewModel = viewModel()
            var previewIndex by rememberSaveable { mutableIntStateOf(0) }

            // 「下一次回到前台时探一次 Switch」的标记。只有我们把用户送去系统 WLAN 面板时才置位：
            // 那种场景下他回来基本已经手动连好热点了，主动探一次是合理的；
            // 其他时候回前台一律只读本机状态，绝不自动发起连接。
            var probeOnResume by remember { mutableStateOf(false) }

            // 送用户去系统网络面板。两个入口（传输页的「扫码连接」和扫码面板的「手动连接」）共用，
            // 因为「去了设置」这件事只在这里记一次，别让两处各写一遍。
            val openWifiPanel: () -> Unit = {
                probeOnResume = true
                openWifiSettings(context)
            }

            // 回到前台只做「看一眼现状」：WLAN 开关、VPN，一个网络包都不发。
            // 连不连 Switch、什么时候连，全由用户点「扫码连接」决定 ——
            // 以前这里无条件 probe()，等于打开 App 就去戳 192.168.0.1，没权限时还立刻弹失败框。
            // 唯一的例外：用户刚被我们送去系统 WLAN 面板（[openWifiPanel]），
            // 回来时他多半已经手动连好了热点，这时候探一次才有意义。
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                if (probeOnResume) {
                    probeOnResume = false
                    transfer.probe()
                } else {
                    transfer.syncLocalState()
                }
                gallery.refresh()
                // 从系统设置回来时，组件的 enabled 状态可能被改过，重新对一次
                currentIcon = IconManager.current(context)
            }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                transfer.onLeftForeground()
            }

            val lastResult = transfer.state.result
            LaunchedEffect(lastResult) {
                if (lastResult != null && lastResult.succeeded > 0) {
                    toast.show("已保存 ${lastResult.succeeded} 项到相册")
                    // 下完立刻重读相册，不用等下一次 ON_RESUME
                    gallery.refresh()
                }
            }

            val tabs = remember {
                persistentListOf(
                    MochiTabItem(
                        label = "传输",
                        selectedIcon = { tint ->
                            MochiIonicon("swap-horizontal", style = MochiIconStyle.Filled, tint = tint)
                        },
                        icon = { tint -> MochiIonicon("swap-horizontal", tint = tint) },
                    ),
                    MochiTabItem(
                        label = "图库",
                        selectedIcon = { tint ->
                            MochiIonicon("file-tray", style = MochiIconStyle.Filled, tint = tint)
                        },
                        icon = { tint -> MochiIonicon("file-tray", tint = tint) },
                    ),
                )
            }

            MochiNavHost(
                nav,
                Modifier
                    .fillMaxSize()
                    // 面板拉起来时，后面的页面按 iOS 的卡片堆叠缩小退后
                    .mochiSheetBackdrop(scanSheet)
                    .mochiSheetBackdrop(settingsSheet),
            ) { route ->
                when (route) {
                    RouteRoot -> MochiTabScaffold(
                        items = tabs,
                        state = tabState,
                        collapseOnScroll = false,
                        // 用户点/滑到图库时重读一次
                        onSelect = { index -> if (index == 1) gallery.refresh() },
                    ) { page ->
                        when (page) {
                            0 -> TransferPage(
                                state = transfer.state,
                                onScan = { scanSheet.show() },
                                onOpenSettings = { settingsSheet.show() },
                                onRefresh = { transfer.probe() },
                                // WLAN 关着时点「扫码连接」会走到这里：不再弹窗问，直接把人送到系统网络面板，
                                // 顺手用提示条说一句为什么。提示条画在应用窗口里，而系统面板会盖在它上面，
                                // 所以先让提示显形，再延迟一点点跳转，不然提示刚出来就被面板压住了
                                onOpenWifiSettings = {
                                    toast.show(
                                        title = "需要使用 WLAN",
                                        subtitle = "以连接到 Nintendo Switch",
                                        icon = { tint -> MochiIonicon("wifi", tint = tint) },
                                        // 比默认的 2.2s 长不少：面板一弹出来就把它挡住了，
                                        // 留得久一点，从设置回来时还能瞥见一眼
                                        durationMillis = 6000,
                                    )
                                    scope.launch {
                                        // 进场弹簧约 0.4s 落位，多等一会儿让它彻底站稳再跳，
                                        // 不然用户只看到半个胶囊就被面板盖住
                                        delay(900)
                                        openWifiPanel()
                                    }
                                },
                                onReconnect = transfer::reconnect,
                                onCancelDownload = transfer::cancelDownload,
                                onGoGallery = {
                                    gallery.refresh()
                                    tabState.select(1)
                                },
                            )

                            else -> GalleryPage(
                                items = gallery.items,
                                loading = gallery.loading,
                                columns = gallery.columns,
                                onStepColumns = gallery::stepColumns,
                                onSetColumns = gallery::setColumnCount,
                                // 双指切完一档弹个提示，确认手势生效了
                                onColumnsCommitted = { count -> toast.show("$count 列") },
                                onOpen = { index ->
                                    previewIndex = index
                                    nav.push(RoutePreview)
                                },
                            )
                        }
                    }

                    RoutePreview -> PreviewPage(
                        items = gallery.items,
                        startIndex = previewIndex,
                    )
                }
            }

            ScanSheet(
                sheet = scanSheet,
                onScanned = { credentials ->
                    scanSheet.hide()
                    transfer.connect(credentials)
                },
                onOpenWifiSettings = { openWifiPanel() },
            )

            SettingsSheet(
                sheet = settingsSheet,
                settings = settings,
                currentIcon = currentIcon,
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
                onHdrHighlight = { enabled -> scope.launch { settingsRepo.setHdrHighlight(enabled) } },
                onVpnHintDismissed = { dismissed -> scope.launch { settingsRepo.setVpnHintDismissed(dismissed) } },
                onAppIcon = { icon ->
                    // setComponentEnabledSetting 是毫秒级的同步操作，不用开协程；
                    // 放协程里反而会让用户点完之后界面卡一下才变
                    IconManager.apply(context, icon)
                    currentIcon = icon
                    // 桌面刷新有延迟，先把预期说清楚，免得用户以为没生效
                    toast.show("图标已更换，即将重启应用")
                },
            )

            // 提示宿主挂在导航之外，切页时不会重建
            MochiToastHost(toast)
        }
    }
}
