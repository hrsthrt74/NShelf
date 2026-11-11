package com.hrsthrt74.nshelf

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hrsthrt74.nshelf.data.openWifiSettings
import com.hrsthrt74.nshelf.ui.gallery.GalleryPage
import com.hrsthrt74.nshelf.ui.gallery.GalleryViewModel
import com.hrsthrt74.nshelf.ui.gallery.PreviewPage
import com.hrsthrt74.nshelf.ui.scan.ScanSheet
import com.hrsthrt74.nshelf.ui.transfer.TransferPage
import com.hrsthrt74.nshelf.ui.transfer.TransferViewModel
import kotlinx.collections.immutable.persistentListOf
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
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.ThemeController

private const val RouteRoot = "root"
private const val RoutePreview = "preview"

@Composable
fun NShelfApp() {
    val controller = remember { ThemeController(ColorSchemeMode.MonetSystem) }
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
            val transfer: TransferViewModel = viewModel()
            val gallery: GalleryViewModel = viewModel()
            val context = LocalContext.current
            var previewIndex by rememberSaveable { mutableIntStateOf(0) }

            // 回到前台（包括从系统 Wi-Fi 设置回来）自动再看一眼 Switch 还在不在
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                transfer.probe(silent = true)
                gallery.refresh()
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
                    .mochiSheetBackdrop(scanSheet),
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
                                onRefresh = { transfer.probe(silent = false) },
                                onOpenWifiSettings = { openWifiSettings(context) },
                                onReconnect = transfer::reconnect,
                                onToggle = transfer::toggleSelection,
                                onSelectAll = transfer::selectAll,
                                onClearSelection = transfer::clearSelection,
                                onDownload = transfer::download,
                                onCancelDownload = transfer::cancelDownload,
                                onGoGallery = {
                                    gallery.refresh()
                                    tabState.select(1)
                                },
                            )

                            else -> GalleryPage(
                                items = gallery.items,
                                loading = gallery.loading,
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
                onOpenWifiSettings = { openWifiSettings(context) },
            )

            // 提示宿主挂在导航之外，切页时不会重建
            MochiToastHost(toast)
        }
    }
}
