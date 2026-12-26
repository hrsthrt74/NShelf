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

package com.hrsthrt74.nshelf.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import kotlinx.collections.immutable.persistentListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.AppAppearance
import com.hrsthrt74.nshelf.data.AppIcon
import com.hrsthrt74.nshelf.data.AppSettings
import com.hrsthrt74.nshelf.data.DuplicateCleaner
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.GameNameLanguage
import com.hrsthrt74.nshelf.data.MediaUsage
import com.hrsthrt74.nshelf.data.PreviewSwipeUpPanel
import com.hrsthrt74.nshelf.data.ShareMode
import com.hrsthrt74.nshelf.data.ViewfinderZoomPreset
import com.hrsthrt74.nshelf.ui.sheetContentWidth
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.navigation.MochiNavDefaults
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.ColorSchemeMode
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.PaletteStyle

/**
 * 设置面板的外壳：导航、顶栏、目录页，以及三页共用的页面骨架。
 *
 * 具体每一页的内容按「一页一个文件」拆开了：
 * - 传输 → `SettingsTransferPage.kt`（下载限速 + 取景框缩放预设 + 扫码前的 VPN/热点提醒）
 * - 图库 → `SettingsGalleryPage.kt`（游戏名语言 / 分享方式 / 上滑手势 / 显示以前的图片 /
 *   录像播放 / 清理重复文件）
 * - 个性化 → `SettingsAppearancePage.kt`（配色）+ `SettingsIconSection.kt`（图标色卡）
 * - 使用统计 → `SettingsUsagePage.kt`（「省下的时间」卡片 + 带确认弹窗的「删除记录」）
 * - 数据管理 → `SettingsStoragePage.kt`（媒体与全部数据的占用统计、游戏图标缓存清理）
 * - 关于 → `SettingsAboutPage.kt`（顶部是当前图标 + 应用名 + 版本，不留分组标题；
 *   原先的帮助三条已整体搬到首页「帮助」打开的 `HelpCenterSheet.kt`，这里只留
 *   QQ 群、打赏和开源许可。「支持作者」推进 `SettingsDonatePage.kt`，展示赞赏码）
 * - 打赏 → `SettingsDonatePage.kt`（一张微信赞赏码，内容自己居中）
 * - 公共件 → `SettingsCommon.kt`（分组容器、行尾分段控件）
 *
 * 这里只留「不管哪一页都要走一遍」的东西，所以改一页内容时基本不用打开这个文件。
 *
 * 分页方式是「目录 + 二级页」，和 iOS 的设置一样：打开面板先看到几个入口
 * （传输 / 图库 / 个性化 / 使用统计 / 数据管理 / 关于），点进去从右侧推进一页，顶栏左边的关闭按钮就地变成返回。
 * 面板内的返回栈由 [MochiNavigator] 管：系统返回、右滑返回都先退页，退到起始页才关面板。
 *
 * 面板本身是全屏 sheet（只有 Large 一档），不是半屏：设置要一屏一屏地读，半屏会一直要你往上拉。
 */
@Composable
fun SettingsSheet(
    sheet: MochiSheetState,
    /** 从帮助页打开时直接显示图库设置。 */
    startInGallery: Boolean,
    settings: AppSettings,
    onAnalyticsSeen: () -> Unit,
    onUnlockDebug: () -> Unit,
    onResetAnalytics: () -> Unit,
    onAnalyticsChange: (Boolean) -> Unit,
    /** 图库已加载的媒体，预览无需再查询相册或申请权限。 */
    galleryItems: () -> List<GalleryItem>,
    /** 当前正在用的桌面图标，由调用方从 PackageManager 读出来传进来 */
    currentIcon: AppIcon,
    /** 整体外观：Mochi / iOS */
    onAppearance: (AppAppearance) -> Unit,
    onLiquidGlass: (Boolean) -> Unit,
    onColorSchemeMode: (ColorSchemeMode) -> Unit,
    onKeyColor: (Color) -> Unit,
    onPaletteStyle: (PaletteStyle) -> Unit,
    onVpnHintDismissed: (Boolean) -> Unit,
    /** 扫码前的热点提醒：和 VPN 那条各存各的 */
    onHotspotHintDismissed: (Boolean) -> Unit,
    onAppIcon: (AppIcon) -> Unit,
    /** 「显示以前的图片」：打开时会去申请相册权限，真正写设置由调用方在拿到权限后做 */
    onShowHistoricalMedia: (Boolean) -> Unit,
    /** 图库「其他」分类的说明弹窗要不要弹；弹窗里的「不再提示」也写同一个设置 */
    onGalleryOtherTipVisible: (Boolean) -> Unit,
    /** 下载限速（字节/秒），0 = 不限速。调试用。 */
    onDownloadThrottle: (Long) -> Unit,
    /** 取景框缩放预设：便携 1/2/5，TV 1.5/3/6 */
    onViewfinderZoomPreset: (ViewfinderZoomPreset) -> Unit,
    /** 录像循环播放 */
    onLoopVideo: (Boolean) -> Unit,
    /** 打开录像就自动播 */
    onAutoPlayVideo: (Boolean) -> Unit,
    /** 录像默认静音播放 */
    onMuteVideo: (Boolean) -> Unit,
    /** 图库展示方式与两种模式共用的网格列数。 */
    onGalleryShelfMode: (Boolean) -> Unit,
    onGalleryColumns: (Int) -> Unit,
    /** 游戏名优先显示哪门语言（繁中 / 日文 / 英文） */
    onGameNameLanguage: (GameNameLanguage) -> Unit,
    /** 图片详情里上滑叫哪块面板（分享 / 信息） */
    onPreviewSwipeUpPanel: (PreviewSwipeUpPanel) -> Unit,
    /** 分享走应用内面板还是直接拉起系统分享 */
    onShareMode: (ShareMode) -> Unit,
    /**
     * 手动清一次 NShelf 目录里的重复文件，返回这次的结果。
     *
     * suspend：要查 MediaStore、逐条删，全在 IO 上跑；调用方（这里）负责在协程里等它。
     */
    onCleanDuplicates: suspend () -> DuplicateCleaner.Result,
    /**
     * 读取媒体、应用私有数据和本机容量的快照。
     *
     * 和 [onCleanDuplicates] 一样是挂起函数：查 MediaStore 游标 + StatFs 在 IO 上跑，
     * 由数据管理页自己的协程等它，宿主只把 reader 递进来。
     */
    onLoadUsage: suspend () -> MediaUsage,
    /** 仅清理游戏图标，返回是否全部清理成功。 */
    onClearIconCache: suspend () -> Boolean,
    /**
     * 使用统计页的「删除记录」：把本机累计的传输次数清零。
     *
     * 普通函数而不是挂起：只是往 DataStore 里删一个键，页面不用等它、也不用转圈；
     * 写完 settings 流推回 0，这一页的数字自己滚回「0 秒」。
     */
    onClearUsage: () -> Unit,
) {
    // 面板每次关掉都换一份新的导航器：下次打开从目录页开始，而不是停在上次看的那一页。
    // key(session) 把「导航器 + 面板内容」整块重建，跟 mochi demo 的 NetworkSheet 一个路子：
    // 在原栈上 pop 会带转场、还得等它跑完，重建最省心。
    var session by rememberSaveable { mutableIntStateOf(0) }
    key(session) {
        // 从帮助进入时直接以图库为根页，关闭后回到首页，不再额外经过设置目录。
        val startRoute = if (startInGallery) SettingsRoute.Gallery else SettingsRoute.Root
        val nav = rememberMochiNavigator(startRoute)
        MochiSheet(
            sheet,
            // 面板内的返回栈交给 MochiSheet：有子页时系统返回先退页，退回目录页才关面板
            navigator = nav,
            onDismiss = { session++ },
        ) {
            // 面板底色（浮起一层的分组底）。每一页都得自己铺一层：侧推途中下一页从右边进来，
            // 不铺就会透出下面那页的卡片
            val surface = MochiDefaults.sheetBackground()
            // 两个入口共享待确认状态。展示说明时不写入授权，返回或点框外也不会启动 SDK。
            var confirmingAnalytics by rememberSaveable { mutableStateOf(false) }
            MochiDialog(
                visible = confirmingAnalytics,
                onDismissRequest = { confirmingAnalytics = false },
                dismissOnOutsideTap = true,
                title = "开启使用情况分析？",
                icon = {
                    // 沿用 Mochi 照片权限示例的 64dp 图标底板、16dp 圆角和 60% 字形比例。
                    val colors = MochiTheme.colorScheme
                    Box(
                        Modifier.size(64.dp).background(
                            colors.primaryContainer,
                            remember { MochiRoundedRectangle(16.dp) },
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        MochiLucideIcon(
                            "chart-column", style = MochiIconStyle.Filled,
                            size = 38.dp, tint = colors.onPrimaryContainer,
                        )
                    }
                },
                message = "Microsoft Clarity 会收集设备型号、系统和应用版本、屏幕信息、所在国家或地区、应用异常、界面布局和触控手势，用于分析使用情况和重建操作回放。\n\n" +
                    "NShelf 不向 Clarity 提供姓名、账号、相册原文件、二维码内容或 Wi-Fi 密码。Clarity 不直接截屏或录屏，但会使用标识符关联使用记录。\n\n" +
                    "你可以随时在「设置 → 关于」关闭分析。",
                actions = persistentListOf(
                    MochiDialogAction(label = "确认开启", role = MochiDialogActionRole.Primary) {
                        onAnalyticsChange(true)
                    },
                    MochiDialogAction(label = "取消", role = MochiDialogActionRole.Cancel) { },
                ),
            )
            MochiNavHost(
                nav,
                // 新页推进来时下面那页露出的衬底用面板自己的底色，不用默认的分组底
                spec = MochiNavDefaults.spec(pushBackdrop = surface),
            ) { route ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(surface),
                ) {
                    SettingsHeader(
                        route = route,
                            root = route == startRoute,
                        onLeading = { if (nav.canPop) nav.pop() else sheet.hide() },
                    )
                    when (route) {
                        SettingsRoute.Transfer -> TransferPage(
                            settings = settings,
                            onDownloadThrottle = onDownloadThrottle,
                            onViewfinderZoomPreset = onViewfinderZoomPreset,
                            onVpnHintDismissed = onVpnHintDismissed,
                            onHotspotHintDismissed = onHotspotHintDismissed,
                        )

                        SettingsRoute.Gallery -> GalleryPage(
                            settings = settings,
                            items = galleryItems(),
                            onGalleryShelfMode = onGalleryShelfMode,
                            onGalleryColumns = onGalleryColumns,
                            onShowHistoricalMedia = onShowHistoricalMedia,
                            onGalleryOtherTipVisible = onGalleryOtherTipVisible,
                            onGameNameLanguage = onGameNameLanguage,
                            onPreviewSwipeUpPanel = onPreviewSwipeUpPanel,
                            onShareMode = onShareMode,
                            onLoopVideo = onLoopVideo,
                            onAutoPlayVideo = onAutoPlayVideo,
                            onMuteVideo = onMuteVideo,
                            onCleanDuplicates = onCleanDuplicates,
                        )

                        SettingsRoute.Appearance -> AppearancePage(
                            settings = settings,
                            currentIcon = currentIcon,
                            onAppearance = onAppearance,
                            onLiquidGlass = onLiquidGlass,
                            onColorSchemeMode = onColorSchemeMode,
                            onPaletteStyle = onPaletteStyle,
                            onKeyColor = onKeyColor,
                            onAppIcon = onAppIcon,
                        )

                        // 使用统计：数据都从 settings 流里来，传完内容、清空记录都不用手动刷新这一页
                        SettingsRoute.Usage -> UsagePage(
                            transferCount = settings.transferCount,
                            onClearUsage = onClearUsage,
                        )

                        SettingsRoute.Storage -> StoragePage(
                            onLoadUsage = onLoadUsage,
                            onClearIconCache = onClearIconCache,
                        )

                        SettingsRoute.About -> AboutPage(
                            analyticsEnabled = settings.analyticsEnabled,
                            // 撤回授权直接生效，重新开启时再次展示采集说明。
                            onAnalyticsChange = { enabled ->
                                if (enabled) confirmingAnalytics = true else onAnalyticsChange(false)
                            },
                            onUnlockDebug = onUnlockDebug,
                            onOpenPermissions = { nav.push(SettingsRoute.Permissions) },
                            // 顶部那颗图标要和「个性化」色卡里选中的一致，
                            // 所以把同一个 currentIcon 传进去（画法也共用 AppIconFace）
                            currentIcon = currentIcon,
                            // 打赏推一页进来（内容在 `SettingsDonatePage.kt`）：
                            // 它只是个展示页，不值得为它单开一层面板，也不占宿主的参数表
                            onOpenDonate = { nav.push(SettingsRoute.Donate) },
                            // 开源许可：第三方组件清单来自构建期生成的 aboutlibraries.json，
                            // 同样走面板内的导航栈，退一步还回到关于页
                            onOpenLicense = { nav.push(SettingsRoute.License) },
                        )

                        // 打赏页：一张赞赏码，内容自己负责居中
                        SettingsRoute.Donate -> DonateContent(Modifier.fillMaxSize().sheetContentWidth())

                        // 开源许可：第三方组件清单（页面结构见 `SettingsLicensePage.kt`）
                        SettingsRoute.License -> LicensePage()
                        SettingsRoute.Permissions -> PermissionsHelpPage()
                        SettingsRoute.Debug -> DebugPage(onResetAnalytics)

                        // 剩下的就是根页：目录
                        else -> SettingsMenu(nav, settings.debugUnlocked) {
                            // 已读仅控制传输页角标，反复进入设置仍可操作这张卡片。
                            if (!settings.analyticsEnabled && !settings.analyticsInviteDismissed) AnalyticsInvite(
                                onSeen = { if (!settings.analyticsSeen) onAnalyticsSeen() },
                                onClose = { onAnalyticsChange(false) },
                                onAllow = { confirmingAnalytics = true },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 面板内的路由。根页是目录，其余就是目录里的几个条目（外加从关于页推出来的打赏和许可）。
 *
 * 直接用字符串常量：MochiNavigator 的返回栈本来就是 String 路由，省一层枚举到路由的映射。
 */
private object SettingsRoute {
    const val Root = "settings"
    /** 传输：下载限速 + 扫码前的网络提醒 */
    const val Transfer = "settings/transfer"
    /** 图库：显示 / 分享 / 播放 / 清理 */
    const val Gallery = "settings/gallery"
    const val Appearance = "settings/appearance"
    /** 使用统计：传输省下的时间等本地累计数据 */
    const val Usage = "settings/usage"
    /** 数据管理：媒体和应用数据的占用统计、游戏图标清理 */
    const val Storage = "settings/storage"
    const val About = "settings/about"
    const val Permissions = "settings/permissions"
    const val Debug = "settings/debug"
    /** 关于页里点进去的「给作者加个鸡腿」 */
    const val Donate = "settings/donate"
    /** 关于页里点进去的「开源许可」：构建期生成的第三方组件清单 */
    const val License = "settings/licenses"
}

/**
 * 面板顶栏：根页左边是「关闭」，子页是「返回」，标题跟着路由换。
 *
 * 按钮挂同一个 navId、用 contentKey 区分图标：推入 / 返回时按钮不重新长出来，
 * 而是就地变形（mochi 的共享顶栏动画），位置和玻璃底都不会跳。
 */
@Composable
private fun SettingsHeader(route: String, root: Boolean, onLeading: () -> Unit) {
    val icon = if (root) "x" else "chevron-left"
    MochiSheetHeader(
        modifier = Modifier.sheetContentWidth(),
        title = when (route) {
            SettingsRoute.Transfer -> "传输"
            SettingsRoute.Gallery -> "图库"
            SettingsRoute.Appearance -> "个性化"
            SettingsRoute.Usage -> "使用统计"
            SettingsRoute.Storage -> "数据管理"
            SettingsRoute.About -> "关于"
            SettingsRoute.Permissions -> "权限说明"
            SettingsRoute.Debug -> "调试"
            // 打赏页的标题就是「支持作者」原来那个分组名，分组小标题去掉后由顶栏接手
            SettingsRoute.Donate -> "支持作者"
            // 开源许可：条目多、要靠顶栏说明这是哪一页，标题不能省
            SettingsRoute.License -> "开源许可"
            else -> "设置"
        },
        navigationIcon = {
            MochiBarIconButton(
                onClick = onLeading,
                navId = "settings.leading",
                contentKey = icon,
            ) {
                MochiLucideIcon(icon, contentDescription = if (root) "关闭" else "返回")
            }
        },
    )
}

/**
 * 目录页：六个入口。
 *
 * 每条各占一张胶囊卡片（不是一个分组里排四行）：条目之间留出明确的缝，指下去不会串行，
 * 视觉上也更像「几个不同的去处」，而不是同一件事的几个选项。
 *
 * 顺序：前面三个是「改行为」的设置（传输、图库、个性化），后面三个是「看信息」的页面
 * （使用统计、数据管理、关于）。两个统计类的排在一起、都在关于前面：它们是用户自己的数据，
 * 比版本号更值得先看到；数据管理接在使用统计后面 —— 一个讲「省了多少」，一个讲「存了多少」，
 * 都是这台手机的账。
 *
 * 「传输」和「图库」原本是同一页「通用」里的两组：两件事只在「文件从哪来、到哪去」上沾边，
 * 里面却各有五六项互不相干的开关，拆成两页后每页都短到一屏放得下，找东西不用再滚过别人的设置。
 *
 * 每多一行，这一组卡片就往下长一截，但目录仍然是「一眼扫完」的量级（六条），
 * 再往上加就该考虑分组了。
 *
 * 图标不带底块，图形的颜色就是主题强调色，再垫一层底色反而脏。
 */
@Composable
private fun SettingsMenu(nav: MochiNavigator, debugUnlocked: Boolean, invitation: @Composable () -> Unit) {
    SettingsPageColumn {
        invitation()
        // 六张卡片算一组，间距比分组之间小一档（和「配色」里那两张卡片同一个节奏）
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsEntry(title = "传输", icon = "arrow-left-right") { nav.push(SettingsRoute.Transfer) }
            SettingsEntry(title = "图库", icon = "images") { nav.push(SettingsRoute.Gallery) }
            SettingsEntry(title = "个性化", icon = "palette") { nav.push(SettingsRoute.Appearance) }
            SettingsEntry(title = "使用统计", icon = "chart-column") { nav.push(SettingsRoute.Usage) }
            SettingsEntry(title = "数据管理", icon = "chart-pie") { nav.push(SettingsRoute.Storage) }
            SettingsEntry(title = "关于", icon = "info") { nav.push(SettingsRoute.About) }
            // 调试入口始终追加在目录末尾，普通用户的六个入口顺序不变。
            if (debugUnlocked) {
                SettingsEntry(title = "调试", icon = "bug") { nav.push(SettingsRoute.Debug) }
            }
        }
    }
}

/**
 * 目录里的一行：裸图标 + 标题 + ›，独占一张胶囊卡片。
 *
 * 没用 `MochiListCard` 也没用 `MochiListRow`，两处都是写死的：
 * - 行高写死在 [MochiListDefaults.RowMinHeight]（52dp，行内上下各 15dp），没有参数可调，
 *   而目录只有三项、每项各占一整张卡片，52dp 撑不住卡片，看着像三片薄纸；
 * - 卡片圆角写死在 [MochiListDefaults.SectionCorner]（26dp），想要整条圆头的胶囊只能自己铺底。
 *
 * 所以这里照它们的骨架抄一份：胶囊形底 + 自己算的行高（[EntryVerticalPadding]），
 * 图标槽宽、文字样式、按下高亮、› 的画法都对齐库里，免得和别的列表行拉开风格差。
 */
@Composable
private fun SettingsEntry(title: String, icon: String, onClick: () -> Unit) {
    val cs = MochiTheme.colorScheme
    // 列表配色：卡片底、按下高亮和 › 的颜色都从这里取，和库里的卡片 / 行保持一致
    val colors = MochiListDefaults.colors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 按下时整行铺一层淡色。和 MochiListRow 一样不用涟漪：默认水波纹在深色卡片上会糊成一块黑框
    val highlight by animateColorAsState(
        targetValue = if (pressed) colors.highlight else Color.Transparent,
        animationSpec = tween(120),
        label = "settingsEntryHighlight",
    )

    Row(
        Modifier
            .fillMaxWidth()
            // 胶囊形：高 62dp 的行，圆角取一半就是两头全圆。
            // clip 放在最前面：底色、按下高亮、水波纹（已经关掉）都被它裁在里面
            .clip(MochiCapsule)
            // 卡片底色，和 MochiListCard 用的是同一份（列表容器的分组底）
            .background(colors.container)
            // 按下高亮叠在底色上面；不按时是透明的
            .background(highlight)
            .clickable(
                interactionSource = interaction,
                // 关掉涟漪，反馈交给上面那层高亮
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            // 卡片内的左右留白用自己的一档（比库里的 16dp 宽一点），文字和图标不贴卡片边
            .padding(horizontal = EntryHorizontalPadding, vertical = EntryVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 仅目录左侧的分类图标固定用填充样式，保留主题强调色和原有图标尺寸。
        MochiLucideIcon(icon, style = MochiIconStyle.Filled, size = 22.dp, tint = cs.primary)
        // 图标到文字的距离和 MochiListRow 的符号样式一致
        Spacer(Modifier.width(MochiListDefaults.SymbolGap))
        Text(
            text = title,
            style = MochiTheme.textStyles.body,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // › 的高度按正文大写字母高来取，和列表行里的观感一致
        ChevronForward(tint = colors.chevron, height = 13.dp)
    }
}

/** 目录行的上下留白：库里是 15dp（行高 52），这里加到 20dp，行高约 62dp。 */
private val EntryVerticalPadding = 20.dp

/** 重置按钮只出现在解锁后的调试子页。先说明会关闭分析，避免误以为仅清除角标。 */
@Composable
private fun DebugPage(onResetAnalytics: () -> Unit) {
    SettingsPageColumn {
        SettingsSection(
            title = "使用情况分析",
            footer = "关闭分析，恢复邀请卡片和未读角标，并返回传输页。本地传输记录不受影响。",
        ) {
            MochiListRow(title = "重置使用情况分析状态", onClick = onResetAnalytics)
        }
    }
}

// 「关于」本身已有开关，只有帮助页需要额外标明开关位置。
internal const val AnalyticsDescription =
    "开启后，Microsoft Clarity 会收集设备信息、应用版本、界面布局和点击手势，用于分析使用情况和回放操作。"

@Composable
private fun AnalyticsInvite(onSeen: () -> Unit, onClose: () -> Unit, onAllow: () -> Unit) {
    var reported by remember { mutableStateOf(false) }
    SettingsSection(title = null) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp).onGloballyPositioned { coordinates ->
                // 面板可能提前组合，等卡片进入窗口才消费提醒，不要求用户点击。
                if (!reported && !coordinates.boundsInWindow().isEmpty) {
                    reported = true
                    onSeen()
                }
            },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 图标与标题对齐，正文在标题下方换行，按钮使用整张卡片的宽度。
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MochiLucideIcon(
                    "chart-column", style = MochiIconStyle.Filled, size = 28.dp, tint = MochiTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("帮助改进 NShelf", modifier = Modifier.weight(1f), style = MochiTheme.textStyles.body)
                        // 收紧标题行，保留 Compose 为可点击元素自动扩展的触控范围。
                        Box(
                            Modifier.size(26.dp).clip(MochiCapsule)
                                .clickable(onClickLabel = "关闭邀请", role = Role.Button, onClick = onClose),
                            contentAlignment = Alignment.Center,
                        ) { MochiLucideIcon("x", size = 15.dp, tint = MochiTheme.colorScheme.onSurfaceVariant) }
                    }
                    HelpBody("本应用可选启用 Microsoft Clarity 匿名统计，以助于我们改进应用。这是可选的，且默认关闭。")
                }
            }
            // 两个选项同宽同色。拒绝与叉号都收起邀请，保持统计关闭。
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MochiButton(onClick = onClose, style = MochiButtonStyle.Outlined, modifier = Modifier.weight(1f)) { Text("拒绝") }
                MochiButton(onClick = onAllow, style = MochiButtonStyle.Outlined, modifier = Modifier.weight(1f)) { Text("允许") }
            }
        }
    }
}

/**
 * 目录行的左右留白：库里 [MochiListDefaults.RowPadding] 是 16dp，
 * 这五张卡片是整条胶囊、没有相邻行做参照，16dp 显着内容往边上贴，所以单独放宽一点。
 */
private val EntryHorizontalPadding = 20.dp

/**
 * 行尾的 ›。
 *
 * 库里画箭头的 `ChevronGlyph`、`MochiGlyphs` 都是 internal，外面用不了，所以按同一套几何自己画：
 * 宽约 0.6 倍高、1.8dp 圆头折线，颜色用列表的三级文字色（`MochiListColors.chevron`）。
 */
@Composable
private fun ChevronForward(tint: Color, height: Dp) {
    Canvas(Modifier.size(width = height * 0.6f, height = height)) {
        val stroke = 1.8.dp.toPx()
        val path = Path().apply {
            moveTo(stroke / 2f, stroke / 2f)
            lineTo(size.width - stroke / 2f, size.height / 2f)
            lineTo(stroke / 2f, size.height - stroke / 2f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * 一页的骨架：自己滚、自己渐隐、自己排间距。目录页和三个子页共用，翻页时边距才不会跳。
 *
 * 每页各滚各的；mochi 的 NavHost 用 SaveableStateHolder 按路由保存每页状态，
 * 所以返回目录再进来，滚动位置还在原处。
 *
 * 这里没用 MochiSheetContent：它内部自己 remember 一个 ScrollState，外面拿不到，
 * 上下渐变就没办法跟着滚动位置走。自己滚一个，才能用 mochiScrollFadeMask：
 * 还能往下滚时底边渐隐、滚到底变实，顶边同理。
 */
@Composable
internal fun SettingsPageColumn(content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(
        Modifier
            .fillMaxSize()
            // 渐隐的那一层要包在滚动容器外面，遮的是「这个视口画出来的东西」
            .mochiScrollFadeMask(scroll),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .sheetContentWidth()
                // 左右比面板内缩一点，和列表卡片在页面上的边距一致
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
            content = content,
        )
    }
}
