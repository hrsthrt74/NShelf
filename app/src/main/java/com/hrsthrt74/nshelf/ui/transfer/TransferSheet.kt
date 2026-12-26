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

package com.hrsthrt74.nshelf.ui.transfer

import android.net.Uri
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.GalleryImageCache
import com.hrsthrt74.nshelf.data.ShareMode
import com.hrsthrt74.nshelf.data.SwitchMediaItem
import com.hrsthrt74.nshelf.data.ThumbnailLoader
import com.hrsthrt74.nshelf.data.VideoPoster
import com.hrsthrt74.nshelf.data.ViewfinderZoomPreset
import com.hrsthrt74.nshelf.data.WifiCredentials
import com.hrsthrt74.nshelf.data.decodeUri
import com.hrsthrt74.nshelf.ui.rememberIsTablet
import com.hrsthrt74.nshelf.ui.scan.ScanBody
import com.hrsthrt74.nshelf.ui.sheetContentWidth
import com.hrsthrt74.nshelf.ui.share.ShareApp
import com.hrsthrt74.nshelf.ui.share.ShareEntry
import com.hrsthrt74.nshelf.ui.share.ShareTargetsRow
import com.hrsthrt74.nshelf.ui.share.shareMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import ui.feice.mochi.basic.LocalMochiSheetPresentation
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiCheckboxDefaults
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDefaults
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetPresentation
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.MochiSkeleton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransition
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.content.MochiDrawIcon
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.icons.rememberMochiLucideIcon
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.utils.rememberMochiHaptics

/** Switch 的截图和录像都是 16:9。 */
private const val SCREENSHOT_ASPECT = 16f / 9f

/** 相片堆最多摊开这么多张，再多就只靠「+N」报数 —— 摊满一整排反而看不出谁是谁。 */
private const val FAN_MAX = 4

/**
 * 扇形里第 [index] 张的倾角（这一撮共 [count] 张）。
 *
 * 张数不同，摊开的形状也该不一样：四张那套是「越靠后越往右倒」的一沓照片；
 * 两三张时要是还沿用四张的前几项（−11°、3°），两张就会一颗歪在左边、一颗几乎摆正，
 * 看着像整堆被推到了左边。所以张数少的几档各给一套对称的角度：中间那张摆正，两边对称张开。
 */
private fun fanAngle(index: Int, count: Int): Float = when (count) {
    2 -> FAN_ANGLES_TWO[index]
    3 -> FAN_ANGLES_THREE[index]
    else -> FAN_ANGLES_FOUR[index]
}

private val FAN_ANGLES_TWO = floatArrayOf(-7f, 7f)
private val FAN_ANGLES_THREE = floatArrayOf(-10f, 0f, 10f)
private val FAN_ANGLES_FOUR = floatArrayOf(-11f, 3f, 9f, 15f)

/** 相邻两张横向错开多少（相对卡片宽度）：错得够开，每张才都露出一条边。 */
private const val FAN_SHIFT_STEP = 0.20f

/**
 * 扇形里第 [index] 张的横向错位（相对卡片宽度），按这一撮的张数整体居中。
 *
 * 以前是固定取 [−0.30, −0.10, 0.10, 0.30] 的前几项，于是两张只剩 −0.30 / −0.10 —— 两张照片
 * 全都落在中线左边。现在按「张数 − 1」平分：两张 ±0.10、三张 −0.20 / 0 / 0.20、四张 ±0.30，
 * 四张的结果和原来那套完全一致。
 */
private fun fanShift(index: Int, count: Int): Float = (index - (count - 1) / 2f) * FAN_SHIFT_STEP

/**
 * 取景框 ↔ 状态内容的过渡：只淡、不糊、不缩。
 *
 * mochi 默认的模糊替换在这里用不了 —— 相机是 `AndroidView`，Compose 的模糊对子 View 不生效，
 * 结果会是「旧的那一屏糊着、相机却清清楚楚地淡出」。所以这条路上只做透明度，尺寸仍然由
 * [MochiBlurCrossfade] 按进度插值（相机那屏和状态那屏高度不一样，硬换会跳）。
 */
private val SheetFade = MochiBlurTransition(blur = 0.dp, scale = 1f)

/**
 * 录像封面的出现方式：只淡、不糊、不缩。
 *
 * 它是一张已经定好的静帧，没必要「从糊里清晰起来」那么强调（那是给状态切换用的）；
 * 但直接硬切又太生硬，所以只要一次干净的淡入。
 */
private val PosterFade = MochiBlurTransition(blur = 0.dp, scale = 1f)

/**
 * 面板正文左右的留白。
 *
 * 以前这块由 [MochiSheetContent] 按「面板圆角 − 半个按钮」算出来（为了和顶栏按钮同心），
 * 副作用是正文被整块测成「面板宽 − 两侧内缩」，横滑列表的滚动视口也跟着缩在里头 ——
 * 滑到边上会停在一块留白上，两端的渐隐也落在半空。
 *
 * 传输面板的正文要摆两条横滑列表，视口必须贴着正文两边，所以这里不用 MochiSheetContent，
 * 自己排：左右留白由每块内容自己加，横滑列表那两块不加（它们自己把留白写进滚动区里）。
 * 20dp 是这类面板正文的常规留白，和顶栏那两颗按钮的视觉重心对得上。
 */
private val SHEET_CONTENT_INSET = 20.dp

/** 扫码和状态页共用的顶栏下方间距。 */
private val SHEET_CONTENT_TOP = 16.dp

/**
 * Mochi 按 Large 档测量正文，Medium 档只显示窗口下半段，滚动容器里的高度不能用来定取景框大小。
 * 手机和平板都按当前窗口高度限宽，旋转或调整分屏比例后同步更新。
 */
@Composable
private fun scanFrameLimit(): Dp {
    val windowHeight = LocalWindowInfo.current.containerDpSize.height
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val lineHeight = with(LocalDensity.current) { MochiTheme.textStyles.footnote.lineHeight.toDp() }
    return scanFrameLimit(windowHeight, navigation, lineHeight)
}

/** 扫码和传输预览共用 Medium 档的正文高度，避免把面板下方被裁掉的空间算进去。 */
private fun mediumBodyHeight(windowHeight: Dp, navigation: Dp): Dp {
    // 顶栏按 Mochi 最大顶边内缩 26dp 和 44dp 按钮预留。底部 8dp 是半屏面板的外缝，
    // 平板任务栏更高时以任务栏为准。
    val header = 26.dp + MochiButtonDefaults.BarItemSize
    val bottom = maxOf(8.dp + SHEET_CONTENT_INSET, navigation)
    return windowHeight / 2 - header - SHEET_CONTENT_TOP - bottom
}

/** 取景框是正方形，半屏扣掉上下内容后的剩余高度也就是允许的最大宽度。 */
internal fun scanFrameLimit(windowHeight: Dp, navigation: Dp, lineHeight: Dp): Dp {
    val caption = 16.dp + lineHeight
    // 手机横屏或极矮分屏下仍给镜头留出画面，提示文字可以随面板上拉查看。
    return (mediumBodyHeight(windowHeight, navigation) - caption).coerceAtLeast(64.dp)
}

/**
 * 宽屏居中面板（平板、折叠屏展开、横屏宽窗）的取景框上限。
 *
 * 居中面板由 MochiSheet 按面板自身的固定高度测量，不再是「窗口的一半」：外层 [BoxWithConstraints]
 * 量到的 [bodyHeight] 已经扣掉了标题栏，这里再扣上下留白就是可见正文高度。再减去取景框底下
 * 那行提示（16dp 间距 + 行高），剩下的高度可以全部给正方形取景框；宽度上限仍由 ScanBody 的
 * `maxWidth * 0.75` 限制，所以不会顶到面板两侧。
 */
internal fun centeredScanFrameLimit(bodyHeight: Dp, lineHeight: Dp): Dp {
    val caption = 16.dp + lineHeight
    return (bodyHeight - caption).coerceAtLeast(64.dp)
}

/**
 * 当前传输面板是不是宽屏居中形态。判断口径与 MochiSheet 的 Adaptive 一致：
 * 宿主通过 LocalMochiSheetPresentation 提供呈现方式时以宿主为准，否则旧重载固定是 Bottom。
 */
@Composable
private fun isCenteredTransferSheet(): Boolean {
    val presentation = LocalMochiSheetPresentation.current ?: MochiSheetPresentation.Bottom
    val windowWidth = LocalWindowInfo.current.containerDpSize.width
    return when (presentation) {
        MochiSheetPresentation.Centered -> true
        MochiSheetPresentation.Bottom -> false
        MochiSheetPresentation.Adaptive -> windowWidth >= MochiSheetDefaults.CenteredBreakpoint
    }
}

/**
 * 传输面板：整个传输过程只开这一个半屏 sheet。
 *
 * 以前是两块地方各说一半：页面上一行状态卡，扫码是另一张 sheet，扫码成功就把它收掉。
 * 现在收成一块 —— 面板里先给取景框，扫到码**不收起**，相机让位给状态行和本次内容，
 * 传完 / 失败也还是这块面板。首页那边因此只剩一个按钮（状态只在面板里说一遍）。
 *
 * 传完之后这一屏干的事是「挑几张发出去」：那沓扇形照片展开成一排横滑的卡片、
 * 每张右上角一颗勾选圈；下面按设置里选的分享方式给一排应用图标，或者一颗「确定」。
 * 发完了接着可以「继续传输」，不用退出去重新扫码。
 *
 * 面板显示什么完全由 [state] 推出来，不记「用户是从哪个入口进来的」：
 * - 还没拿到分享列表（没连上、正在连、刚失败）→ 状态行 + 取景框；
 * - 拿到了、还在传 → 状态行 + 扇形相片堆；
 * - 传完了 → 状态行 + 可勾选的横滑列表 + 分享区。
 * 唯一的例外是「继续传输」：本次内容还在，但用户想扫下一批，用 [rescan] 把相机临时叫回来。
 */
@Composable
fun TransferSheet(
    sheet: MochiSheetState,
    state: TransferUiState,
    onScanned: (WifiCredentials) -> Unit,
    /** 取景框旁边那颗「帮助」：打开「如何发送截图」帮助面板 */
    onOpenHelp: () -> Unit,
    onCancelDownload: () -> Unit,
    onReconnect: () -> Unit,
    /** 分享走应用内的图标墙，还是直接拉起系统分享。和图片详情共用同一个设置项 */
    shareMode: ShareMode = ShareMode.InApp,
    /** 取景框缩放档位：便携 1/2/5，TV 1.5/3/6。设置 → 传输里换完，下次扫码就按新的起步 */
    zoomPreset: ViewfinderZoomPreset = ViewfinderZoomPreset.Portable,
    /** 面板要收起来了：调用方在这里把这一轮的状态收干净，下次打开才是「可以再扫一次」。 */
    onDismissed: () -> Unit,
    /** 「再传一批」：调用方要清掉「这批传过了」的记忆，否则同样几个文件会被当成传过了跳过。 */
    onAnotherShare: () -> Unit,
) {
    val session = state.session
    val scheme = MochiTheme.colorScheme
    val context = LocalContext.current

    // 本次内容还在，但用户点了「继续传输」：把取景框放回来，让他扫下一批。
    // 面板每次重新打开都会忘掉（这是 remember），所以关掉再开不会停在相机上。
    var rescan by remember { mutableStateOf(false) }
    // 一旦连上了（不管是重新扫码还是走去系统设置手动连的），就收起相机改看状态
    LaunchedEffect(state.phase) {
        if (state.phase != LinkPhase.Idle) rescan = false
    }

    // 这一批里**已经在相册里躺着、能分享**的那些，顺序就是 Switch 给的那批的顺序
    val savedItems = state.result?.saved.orEmpty()
    // 只有一张时不摆复选框：没什么可挑的，那张就是全部。图片保持居中
    val single = savedItems.size == 1

    /**
     * 是不是已经点了「分享」、进入「挑要发给谁」这一步。
     *
     * 平板空间不足时预览也会横排，但只有点过「分享」才允许勾选。
     * 单张没有可挑的，这一步只用来决定下面出不出那排应用图标。
     */
    var expanded by remember(savedItems) { mutableStateOf(false) }
    // 勾了哪几张。存地址而不是文件名：分享要的就是地址，而且同一批里文件名还可能撞。
    //
    // 换了内容（传了新的一批 / 结果被清掉）就重置成空 —— 默认一个都不选：
    // 这一批刚落地，用户往往是挑几张发给某个人，全选反而要一个个取消。
    var selected by remember(savedItems) { mutableStateOf(emptySet<Uri>()) }

    // 真正要发出去的那几张：
    // - 单张：就是它自己，不需要勾（界面上也没有复选框）
    // - 多张：按列表顺序把勾上的挑出来。用户勾的先后不重要，
    //   发出去的照片顺序跟着屏幕上的顺序才不突兀
    val picked = if (single) savedItems else savedItems.filter { it.uri in selected }

    /**
     * 把挑出来的那几张交出去。`packageName = null` = 走系统分享。
     *
     * 类型按第一张定：Switch 一批只发一类（要么截图要么录像），不存在混着的批。
     */
    fun sharePicked(packageName: String?, component: String? = null) {
        val first = picked.firstOrNull() ?: return
        shareMedia(
            context = context,
            uris = picked.map { it.uri },
            isVideo = first.isVideo,
            packageName = packageName,
            component = component,
        )
    }

    /**
     * 按下「分享」那一刻：多张先摊开列表让人挑；单张走系统分享就直接发 ——
     * 只有一张，系统选择器本身就是「发给谁」那一步，再让用户点一次「确定」纯属多一层。
     * 单张走应用内则要展开，好让下面那排图标露出来。
     */
    fun startShare() {
        val only = savedItems.singleOrNull()
        if (only != null && shareMode == ShareMode.System) {
            sharePicked(packageName = null)
        } else {
            expanded = true
        }
    }

    // 相机只在「还没开始连」的时候出现：扫到码的那一两秒不该还挂着一个没人看的取景框
    val scanning = rescan ||
        (session == null && state.phase == LinkPhase.Idle && !state.busy)

    // 顶栏右侧那个按钮随状态换人：下载中是「取消」（染成警示色，见下），扫码时是「帮助」，
    // 传完之后是「继续传输」。三颗都放这儿，是因为顶栏是这一屏唯一不会随内容长高的地方 ——
    // 相片堆、摊开的选图列表都会往下顶，塞在正文里的按钮随时可能被推出面板
    val barColors = MochiButtonDefaults.barColors()
    val cancelAction: @Composable () -> Unit = {
        // 顶栏按钮默认是正文色，这一颗染成警示色：它是这一屏唯一会丢东西的按钮
        MochiBarButton(
            text = "取消",
            onClick = onCancelDownload,
            colors = barColors.copy(content = scheme.error),
        )
    }
    // 举着手机对着 Switch 却不知道该怎么点的人，问题都出在这一屏：
    val helpAction: @Composable () -> Unit = {
        MochiBarButton("帮助", onClick = onOpenHelp)
    }
    // 传完之后的第二条出路：不关面板、直接扫下一批。
    // 以前它是正下方一颗按钮，和「去图库」并排；那个位置现在让给分享了
    val continueAction: @Composable () -> Unit = {
        MochiBarButton(
            text = "继续传输",
            onClick = {
                // 再扫一批之前先让模型忘掉「这批传过了」，否则同样几个文件会被当成传过而跳过
                onAnotherShare()
                rescan = true
            },
        )
    }
    val headerAction: (@Composable () -> Unit)? = when {
        state.downloading -> cancelAction
        scanning -> helpAction
        // 有本次内容、或者刚失败（还没连上）：都留一条「再扫一张码」的路，不然就是死胡同
        session != null || state.phase == LinkPhase.Failed -> continueAction
        else -> null
    }

    MochiSheet(sheet, onDismiss = onDismissed) {
        MochiSheetHeader(
            modifier = Modifier.sheetContentWidth(),
            title = if (scanning) "扫码连接" else "传输",
            navigationIcon = {
                MochiBarIconButton(onClick = { sheet.hide() }) {
                    MochiLucideIcon("x", contentDescription = "关闭")
                }
            },
            actions = headerAction,
        )
        // 正文自己排，不用 MochiSheetContent：它会把整块内容测成「面板宽 − 两侧内缩」，
        // 横滑列表的滚动视口跟着缩在里头，滑到边上会停在一块留白上（见 [SHEET_CONTENT_INSET]）。
        // 平板上把横滑视口和顶栏一起居中，列表自己的留白仍放在横滑区里。
        //
        // 外层 BoxWithConstraints 带 weight：MochiSheet 用固定高度测量整块面板内容
        // （底部抽屉按最高一档，居中模态按居中面板高度），标题栏量完后剩下的就是这里的 maxHeight。
        // 居中面板的可见高度就是这块高度，取景框和预览区直接按它算；
        // 底部抽屉半屏时只能看到窗口下半截，仍用 [scanFrameLimit] / [previewBodyHeight] 的窗口公式。
        val centeredSheet = isCenteredTransferSheet()
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val centeredBodyHeight: Dp? = if (centeredSheet && maxHeight != Dp.Infinity) {
                // 正文 Column 的上下 padding 在滚动容器里面，对一屏能放下的内容也要先扣掉。
                (maxHeight - SHEET_CONTENT_TOP - SHEET_CONTENT_INSET).coerceAtLeast(0.dp)
            } else {
                null
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 放不下时能竖着滚：滚到顶再往下拖、往上推还没到最高一档时，拖的是面板（见 MochiSheet）
                    .verticalScroll(rememberScrollState())
                    .sheetContentWidth()
                    // 顶部留白统一由这一层给：header 下沿到状态区总共 16dp，里面不再叠第二层 padding
                    .padding(top = SHEET_CONTENT_TOP, bottom = SHEET_CONTENT_INSET),
            ) {
                // 取景框和状态内容是两块完全不同的东西，硬切太突然。
                // 这里用纯淡入淡出（blur = 0、scale = 1）：相机是 AndroidView，Compose 的模糊对它不生效，
                // 半糊半清楚比不糊更难看；尺寸还是由 MochiBlurCrossfade 平滑过渡 —— 两屏高度不同，硬换会跳一下。
                MochiBlurCrossfade(
                    targetState = scanning,
                    transition = SheetFade,
                    modifier = Modifier.fillMaxWidth(),
                ) { scan ->
                    if (scan) {
                        val lineHeight = with(LocalDensity.current) { MochiTheme.textStyles.footnote.lineHeight.toDp() }
                        val frameLimit = if (centeredBodyHeight != null) {
                            centeredScanFrameLimit(centeredBodyHeight, lineHeight)
                        } else {
                            scanFrameLimit()
                        }
                        // 取景框自己不带容器（原来直接摆在面板的 Column 里），这里给它垫一个
                        Column(Modifier.fillMaxWidth()) {
                            // 只给方框限宽，提示和错误文案继续使用整行。
                            ScanBody(
                                maxFrameSide = frameLimit,
                                onScanned = onScanned,
                                zoomPreset = zoomPreset,
                            )
                        }
                    } else {
                        TransferDetails(
                            state = state,
                            bodyHeight = centeredBodyHeight ?: previewBodyHeight(),
                            selecting = expanded && !single,
                            selection = {
                                MediaStrip(
                                    items = savedItems,
                                    selected = selected,
                                    onToggle = { item ->
                                        selected = if (item.uri in selected) {
                                            selected - item.uri
                                        } else {
                                            selected + item.uri
                                        }
                                    },
                                )
                            },
                        ) {
                            SheetActions(
                                state = state,
                                shareMode = shareMode,
                                expanded = expanded,
                                picked = picked,
                                onReconnect = onReconnect,
                                onShareStart = ::startShare,
                                onShare = { app, entry ->
                                    sharePicked(app.packageName, entry?.component)
                                },
                                onSystemShare = { sharePicked(packageName = null) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 用最大窗口的短边识别平板，分屏只改变可用高度，不把平板误判为手机。 */
@Composable
private fun previewBodyHeight(): Dp {
    if (!rememberIsTablet()) return Dp.Infinity
    val window = LocalWindowInfo.current.containerDpSize
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return mediumBodyHeight(window.height, navigation)
}

/** 预览使用远端内容，只有主动进入分享选图时才换成可勾选的本地文件。 */
@Composable
internal fun TransferDetails(
    state: TransferUiState,
    bodyHeight: Dp,
    selecting: Boolean,
    selection: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    val session = state.session
    val preview: @Composable () -> Unit = {
        if (session != null) {
            MochiBlurCrossfade(targetState = selecting, modifier = Modifier.fillMaxWidth()) { picking ->
                if (picking) selection() else MediaPreview(session.items, allowRow = bodyHeight != Dp.Infinity)
            }
        }
    }

    val gap = 16.dp
    if (bodyHeight == Dp.Infinity || session == null) {
        // 手机继续按原来的自然高度排版，不限制扇形预览。
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            StatusBlock(state)
            preview()
            actions()
        }
        return
    }

    // 先量状态和操作区，进度圈、换行的错误说明和分享按钮都按实际高度扣除。
    // 外层可以滚动，只有中间的预览需要知道半屏剩多少空间。一次测量完成，避免先画扇形再跳成横排。
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            Box { StatusBlock(state) }
            Box { preview() }
            Box { actions() }
        },
    ) { children, constraints ->
        val status = children[0].measure(constraints)
        val buttons = children[2].measure(constraints)
        val spacing = gap.roundToPx()
        val bottomGap = if (buttons.height > 0) spacing else 0
        val remaining = bodyHeight.roundToPx() - status.height - buttons.height - spacing - bottomGap
        // 即使极矮分屏也保留一行卡片，放不下的操作仍可随面板上拉查看。
        val rowHeight = (STRIP_CARD_WIDTH / SCREENSHOT_ASPECT).roundToPx()
        val media = children[1].measure(constraints.copy(maxHeight = maxOf(remaining, rowHeight)))
        val mediaTop = status.height + spacing
        val buttonsTop = mediaTop + media.height + bottomGap
        layout(constraints.maxWidth, buttonsTop + buttons.height) {
            status.placeRelative(0, 0)
            media.placeRelative(0, mediaTop)
            buttons.placeRelative(0, buttonsTop)
        }
    }
}

/**
 * 状态区：一个「此刻的形状」+ 一行标题 + 需要时的一句说明，整体水平居中。
 *
 * 不再是一行左对齐的图标加文字：这一块是面板正中间的眼睛落点，
 * 居中之后下载圈、状态图标和下面的相片堆在一条轴线上，看着才像一件事。
 *
 * 状态之间用 [MochiBlurCrossfade] 换：旧的那一块糊掉淡出、新的从糊里清晰起来，叠在原位。
 * 传到 2/5 → 3/5 这种「同一个形状里数字在动」不会触发它 —— 参与过渡的只有 [StatusKind]。
 *
 * 标题和说明只有这里一份口径：同一件事不再在页面和面板里各写一遍。
 * 下载中**不报文件名**：文件名又长又带编号，看一眼也用不上，进度由圆圈自己说。
 */
@Composable
private fun StatusBlock(state: TransferUiState) {
    MochiBlurCrossfade(
        targetState = statusKind(state),
        modifier = Modifier.fillMaxWidth(),
    ) { kind ->
        StatusContent(state, kind)
    }
}

/**
 * 状态区有哪几种「样子」。
 *
 * 它是 [MochiBlurCrossfade] 的 key，所以只描述形状、不带数字：
 * 「正在下载 2/5」和「正在下载 3/5」是同一个 [Downloading]，不该为了一帧数字做一次模糊替换。
 */
private enum class StatusKind {
    /** WLAN 关着，什么都干不了 */
    WifiOff,

    /** 正在连热点 / 读分享列表 / 找 Switch */
    Working,

    Downloading,
    Done,
    Stopped,
    Failed,

    /** 连上了、也没在传（或者是面板刚打开时还没开始） */
    Idle,
}

private fun statusKind(state: TransferUiState): StatusKind = when {
    !state.wifiEnabled -> StatusKind.WifiOff
    state.phase == LinkPhase.Failed -> StatusKind.Failed
    state.phase == LinkPhase.Connecting || state.phase == LinkPhase.Reading || state.busy -> StatusKind.Working
    state.download != null -> StatusKind.Downloading
    state.result != null -> StatusKind.Done
    state.cancelled -> StatusKind.Stopped
    else -> StatusKind.Idle
}

@Composable
private fun StatusContent(state: TransferUiState, kind: StatusKind) {
    val scheme = MochiTheme.colorScheme
    val download = state.download

    val title = when (kind) {
        StatusKind.WifiOff -> "WLAN 已关闭"
        StatusKind.Working -> when (state.phase) {
            LinkPhase.Connecting -> "正在连接热点"
            LinkPhase.Reading -> "正在读取分享列表"
            else -> "正在查找 Switch"
        }
        // 正在下载 → 已保存 那一刻 download 已经是 null 了，而正在淡出的那一份还在按老形状重画：
        // 这时候给个不带数字的「正在下载」，别让退场的那一帧变成空标题
        StatusKind.Downloading -> download?.let { "正在下载 ${it.index + 1}/${it.total}" } ?: "正在下载"
        StatusKind.Done -> resultTitle(state.result)
        StatusKind.Stopped -> "已停止下载"
        StatusKind.Failed -> "连接失败"
        StatusKind.Idle -> state.session?.consoleName ?: "未连接 Switch"
    }

    // 说明只留给失败：那一段是用户唯一需要读完的话
    val subtitle = state.message?.takeIf { kind == StatusKind.Failed }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // 正文容器不再统一内缩（见 [SHEET_CONTENT_INSET]），所以这一块自己补左右留白：
            // 失败说明是一长段话，没有留白会直接顶到面板边上
            .padding(horizontal = SHEET_CONTENT_INSET),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (kind) {
            // 下载中：圆圈进度，百分比就在圈里。比一条细进度条更像「正在往里灌东西」
            StatusKind.Downloading -> MochiProgressRing(
                progress = download?.overall ?: 0f,
                size = 72.dp,
                strokeWidth = 6.dp,
            ) {
                Text(
                    "${((download?.overall ?: 0f) * 100).toInt()}%",
                    style = MochiTheme.textStyles.footnote,
                    color = scheme.onSurfaceVariant,
                )
            }

            // 连接中 / 读列表中 / 找 Switch：还没轮到百分比，转圈就够
            StatusKind.Working -> MochiActivityIndicator(size = 26.dp)

            // 结果出现时用 Mochi 默认弹簧描绘一次。只按状态重建动画，错误说明更新时不会重播。
            StatusKind.Done, StatusKind.Failed -> key(kind) {
                val failed = kind == StatusKind.Failed
                val vector = rememberMochiLucideIcon(
                    name = if (failed) "circle-exclamation-point" else "circle-check",
                    style = MochiIconStyle.Outline,
                )
                if (vector == null) {
                    // 图标加载期间保留原有高度，避免下方标题跳动。
                    Box(Modifier.size(30.dp))
                } else {
                    MochiDrawIcon(
                        icon = vector,
                        drawn = true,
                        initiallyDrawn = false,
                        size = 30.dp,
                        tint = if (failed) scheme.error else scheme.primary,
                    )
                }
            }

            // 暂停和无线网络状态保持静态。
            else -> MochiLucideIcon(
                name = if (kind == StatusKind.Stopped) "circle-pause" else "wifi",
                style = if (kind == StatusKind.Idle && state.session != null) {
                    MochiIconStyle.Filled
                } else {
                    MochiIconStyle.Outline
                },
                size = 30.dp,
                tint = if (kind == StatusKind.WifiOff) scheme.error else scheme.onSurface,
            )
        }

        Text(
            title,
            // mochi 的 Text 没有 textAlign 参数，居中靠样式里带
            style = MochiTheme.textStyles.titleMedium.copy(textAlign = TextAlign.Center),
        )

        if (subtitle != null) {
            Text(
                subtitle,
                style = MochiTheme.textStyles.subhead.copy(textAlign = TextAlign.Center),
                color = scheme.error,
            )
        }
    }
}

/**
 * 传完之后那一行标题。
 *
 * 三种信息都可能同时出现（存了几项 / 跳过几项重复 / 失败几项），
 * 按「有没有、值不值一提」依次拼，别让「成功 0 项、失败 0 项」这种半成品口径露出来：
 * - 全部重复 → 「N 项已在相册中」，比「已保存 0 项」说得清楚，也不像口语
 * - 有失败 → 失败永远要说出来，跳过的重复跟在后面
 * - 什么都没有 → 老老实实报存了几项
 */
private fun resultTitle(result: DownloadResult?): String {
    val succeeded = result?.succeeded ?: 0
    val failed = result?.failed ?: 0
    val skipped = result?.skipped ?: 0

    if (failed > 0) {
        return buildString {
            append("成功 $succeeded 项、失败 $failed 项")
            if (skipped > 0) append("、跳过 $skipped 项重复")
        }
    }
    if (succeeded == 0 && skipped > 0) return "$skipped 项已在相册中，未重复保存"
    if (skipped > 0) return "已保存 $succeeded 项 · 跳过 $skipped 项重复"
    return "已保存 $succeeded 项到相册"
}

/**
 * 这一批能给的操作。
 *
 * 传完之后只有一颗「分享」（它替掉的是原先的「去图库」）；按下它才进入挑发送对象这一步：
 * - 应用内：换成和图片详情同一排的应用图标，点谁发谁；
 * - 系统：换成一颗「确定」，点了才拉起系统选择器（单张时没有这一步，直接发）。
 *
 * 「继续传输」不在这里 —— 已经搬到顶栏了，那颗按钮不该被相片堆和列表往下挤。
 */
@Composable
private fun SheetActions(
    state: TransferUiState,
    shareMode: ShareMode,
    /** 已经点过「分享」、进入了「挑要发给谁」这一步 */
    expanded: Boolean,
    /** 现在能发出去的那几张（单张时就是那唯一一张） */
    picked: List<SavedMedia>,
    onReconnect: () -> Unit,
    /** 按下「分享」那一下：多张去摊列表，单张走系统分享则直接发 */
    onShareStart: () -> Unit,
    onShare: (app: ShareApp, entry: ShareEntry?) -> Unit,
    onSystemShare: () -> Unit,
) {
    // 下载中唯一的出口是顶栏那个「取消」，面板里不再重复一个
    if (state.downloading) return

    // 有东西真的落进相册了才谈得上分享。整批都是跳过时也算 —— 那几张确实在相册里
    val canShare = state.result?.saved.orEmpty().isNotEmpty()
    // 分享出去的永远是挑出来的那几张：多张时一张没勾就点不动，单张时永远是它自己
    val ready = picked.isNotEmpty()
    val failed = state.phase == LinkPhase.Failed

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (failed && state.pendingSsid != null) {
            TransferActionButton(
                icon = "refresh-cw",
                label = "重新连接",
                onClick = onReconnect,
                // 正文容器是铺满的，这一颗自己把留白让回来
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SHEET_CONTENT_INSET),
            )
        }

        if (canShare) {
            // 从「一颗分享按钮」变成「一排应用图标 / 一颗确定」时走模糊替换：
            // 两边的形状和高度都不一样（整宽的一条按钮 vs 一排带字的图标），
            // 硬切像界面抖了一下。换过去的那一下从糊里清晰起来，是 mochi 一贯的手感。
            MochiBlurCrossfade(
                targetState = expanded,
                modifier = Modifier.fillMaxWidth(),
                // 两边都从左边起，切换时不会左右平移一下
                contentAlignment = Alignment.CenterStart,
            ) { open ->
                if (!open) {
                    TransferActionButton(
                        icon = "share",
                        label = "分享",
                        onClick = onShareStart,
                        // 正文容器是铺满的，按钮自己把留白让回来，和上下那些文字对齐
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SHEET_CONTENT_INSET),
                    )
                } else {
                    when (shareMode) {
                        // 应用内：和图片详情那张面板同一排去处，点谁发谁。
                        // 整行铺满面板宽 —— 图标多了要能一直滑到屏幕边，
                        // 停在内缩线上会像少装了一个
                        ShareMode.InApp -> ShareTargetsRow(
                            onShare = onShare,
                            onMore = onSystemShare,
                            // 和上面那排缩略图拉开一点：图标行自带文字，
                            // 紧贴着图片会看成同一块东西
                            modifier = Modifier.padding(top = 10.dp),
                            // 第一个图标从留白处开始，和上面的文字对齐
                            horizontalPadding = SHEET_CONTENT_INSET,
                            enabled = ready,
                        )

                        // 系统分享：只有一颗「确定」，点了才拉起系统选择器
                        ShareMode.System -> TransferActionButton(
                            icon = "share",
                            label = "确定",
                            onClick = onSystemShare,
                            enabled = ready,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SHEET_CONTENT_INSET),
                        )
                    }
                }
            }
        }
    }
}

/** 选图列表里一张卡片的宽度：16:9 的 Switch 截图横着摆，一屏能露出两张多 */
private val STRIP_CARD_WIDTH = 132.dp

/** 卡片之间的缝 */
private val STRIP_CARD_GAP = 10.dp

/** 列表两端渐隐的长度：图滑到面板边就淡掉，不会有半张卡片被生硬切断 */
private val STRIP_FADE_EDGE = 20.dp

/**
 * 传完之后的可勾选列表：扇形展开成一排横滑的卡片。
 *
 * 扇形是「一沓照片」，一眼看出有几张；真要挑哪几张发出去时，扇形就没法点了 ——
 * 叠在一起的那几张，手指根本碰不到下面那些。所以传完就摊平：一张一格，横着滑。
 *
 * 整行铺满面板宽（正文容器不再内缩），左右留白写在滚动区**里面**：
 * 第一张卡片从内缩线开始、和上面的文字对齐，滑到头时又能一直滑到面板边缘。
 * 勾选圈压在右上角、卡片整块可点：手指不用去瞄那个小圈。
 */
@Composable
private fun MediaStrip(
    items: List<SavedMedia>,
    /** 目前勾上的地址 */
    selected: Set<Uri>,
    onToggle: (SavedMedia) -> Unit,
) {
    MediaRow(centered = false) {
        items.forEach { item ->
            MediaStripCard(
                item = item,
                checked = item.uri in selected,
                onClick = { onToggle(item) },
            )
        }
    }
}

/** 平板预览和分享选图共用滚动、边缘渐隐与间距。预览不足一行时居中，选图保持靠左。 */
@Composable
private fun MediaRow(centered: Boolean, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    Row(
        Modifier
            .fillMaxWidth()
            // 两端跟着滚动位置渐隐：滚到头的那一边是实的，只有确实还有内容的那边才遮
            .mochiScrollFadeMask(state = scroll, extent = STRIP_FADE_EDGE, vertical = false)
            // 留白写在滚动区里面：滑到头时卡片能一直滑到面板边缘，不会在留白处被硬切一刀
            .horizontalScroll(scroll)
            .padding(horizontal = SHEET_CONTENT_INSET),
        horizontalArrangement = Arrangement.spacedBy(
            STRIP_CARD_GAP,
            if (centered) Alignment.CenterHorizontally else Alignment.Start,
        ),
    ) {
        content()
    }
}

/** 列表里的一张：缩略图 + 右上角勾选圈，整张都是点击区。 */
@Composable
private fun MediaStripCard(item: SavedMedia, checked: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    // 勾上一张、取消一张都给一声轻 click：眼睛盯着图，手指需要一点「点到了」的实感。
    // 和设置页开关、操作栏那些按钮同一个手感
    val haptics = rememberMochiHaptics()
    Box(
        Modifier
            .size(STRIP_CARD_WIDTH, STRIP_CARD_WIDTH / SCREENSHOT_ASPECT)
            .clip(shape)
            .background(MochiTheme.colorScheme.surfaceContainerHigh)
            .clickable {
                haptics.confirm()
                onClick()
            },
    ) {
        SavedMediaThumb(item, shape)

        // 圈压在图上面，未勾时的细线得换成白色：默认那圈是主题前景色，
        // 压在深色截图上几乎看不见。这里只要白圈本身，不加阴影 ——
        // 勾选圈是贴在照片上的一个小标记，带投影反而像浮在图片上面的一块贴纸
        MochiCheckbox(
            checked = checked,
            // 点击交给整张卡片，这里只负责画
            onCheckedChange = null,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp),
            colors = MochiCheckboxDefaults.colors(
                ring = Color.White.copy(alpha = 0.92f),
            ),
        )
    }
}

/**
 * 相册里那张图的缩略图。
 *
 * 走图库那份内存缓存：传输面板和图库看的是同一批文件，刚从图库过来时多半已经解好了。
 * 没命中就现解一张小的（卡片只有一百多 dp 宽，解大了纯属浪费）。
 * 录像交给系统缩略图服务抽首帧，和网格里一个路子；图还没到的这一两帧用骨架顶着。
 */
@Composable
private fun SavedMediaThumb(item: SavedMedia, shape: Shape) {
    val context = LocalContext.current
    val targetPx = with(LocalDensity.current) { STRIP_CARD_WIDTH.roundToPx() }
    var thumbnail by remember(item.uri) { mutableStateOf(GalleryImageCache.get(item.uri)) }

    LaunchedEffect(item.uri, targetPx) {
        // 内存里已经是这个尺寸了（典型情况：列表重排导致卡片被重建），不用再解一遍
        if (GalleryImageCache.isDecodedAt(item.uri, targetPx)) return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                if (item.isVideo) {
                    // 录像不是位图，解不出来：让系统抽首帧。它返回的是补成方图的版本，
                    // 但卡片是 Crop 着画的，16:9 的画面补边后正好被裁回去
                    context.contentResolver
                        .loadThumbnail(item.uri, Size(targetPx, targetPx), null)
                        .asImageBitmap()
                } else {
                    decodeUri(context.contentResolver, item.uri, targetPx)?.asImageBitmap()
                }
            }.getOrNull()
        }
        if (decoded != null) {
            thumbnail = decoded
            // 顺手留一份给图库网格，来回切页不闪白
            GalleryImageCache.put(item.uri, decoded, targetPx)
        }
    }

    MochiSkeleton(
        loading = thumbnail == null,
        // 和卡片同形状：骨架的圆角、大小都跟着走，换过来才对得上
        shape = shape,
        modifier = Modifier.fillMaxSize(),
    ) {
        val image = thumbnail
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 录像角标：右下角一小块半透明黑底 + 摄像机。
 *
 * 抄的是图库网格格子里那一枚（`GalleryPage` 的 `GalleryCell`）：尺寸、圆角、底色透明度都一样，
 * 同一段录像在图库和传输面板里出现时应该长得一模一样。
 *
 * 只给已经出画面的封面用。还在转摄像机图标的时候不加 —— 中间一个大摄像机、
 * 右下角再挂一个小的，纯属重复。
 */
@Composable
private fun VideoBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(6.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(3.dp),
    ) {
        // optical = false：角标要的是实打实的 12dp，光学对齐那套微调只会让它显得更小
        MochiLucideIcon("video", size = 12.dp, tint = Color.White, optical = false)
    }
}

/**
 * 本次内容的预览。手机传入的高度不受限，平板则在半屏装不下扇形时改成可横滑的一行。
 *
 * 一眼就能看出「这一批有几张、都长什么样」，比一行行缩略图格子更有「刚传完一沓照片」的感觉。
 * 最多摊 [FAN_MAX] 张，多出来的在最后一张上挂一个「+N」。
 */
@Composable
private fun MediaPreview(items: List<SwitchMediaItem>, allowRow: Boolean) {
    if (items.isEmpty()) return
    val shown = items.take(FAN_MAX)
    // 用 mochi 的连续曲率圆角（G2）而不是 RoundedCornerShape：圆弧和直边相接的地方曲率是跳变的，
    // 小尺寸卡片上那四个角会显得「有点方」；连续曲率是顺着过去的，缩略图看着更软
    val shape = MochiRoundedRectangle(14.dp)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 扇形按扣掉两侧边距后的宽度计算，横排则保留整行滚动范围。
        val cardWidth = (maxWidth - SHEET_CONTENT_INSET * 2) * 0.52f
        val cardHeight = cardWidth / SCREENSHOT_ASPECT
        // 只有一张时摆正居中：扇形是给多张用的，一张还歪着反而像手抖
        val single = shown.size == 1
        // 多张要按最大倾角补一条斜边，外接高度比卡片本身高，不然照片会压到下面的按钮上；
        // 单张不旋转，就没有这条斜边要补 —— 以前两种情况统一加，单张便凭空多出上下各一截空白，
        // 图片区比实际照片高出一大块，把下面的分享栏往下顶，看着就像要出屏
        val fanHeight = if (single) cardHeight else cardHeight + cardWidth * 0.26f

        if (allowRow && fanHeight > maxHeight) {
            // 下载过程中还没有本地文件，沿用扇形里的远端缩略图和视频封面，不显示勾选框。
            // 横排可以滑到后面的图片，不再截断为前四张或叠加「+N」。
            MediaRow(centered = true) {
                items.forEach { item ->
                    Box(
                        Modifier
                            .size(STRIP_CARD_WIDTH, STRIP_CARD_WIDTH / SCREENSHOT_ASPECT)
                            .clip(shape)
                            .background(MochiTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        PhotoContent(item, shape)
                    }
                }
            }
            return@BoxWithConstraints
        }

        val count = shown.size
        // 这一撮里最大的倾角：换算「越歪越往下压」时当分母。
        // 以前固定拿四张那套的 15° 当分母，两张（±7°）就几乎压不下去，看着像没摆好
        val maxAngle = shown.indices.maxOf { abs(fanAngle(it, count)) }

        Box(
            Modifier
                .fillMaxWidth()
                .height(fanHeight),
            contentAlignment = Alignment.Center,
        ) {
            shown.forEachIndexed { index, item ->
                // 单张不倾斜（0 度），多张才按这一撮的张数摊开
                val angle = if (single) 0f else fanAngle(index, count)
                Box(
                    Modifier
                        .size(cardWidth, cardHeight)
                        // 先排版，再整体旋转位移：投影跟着照片一起倒，不会留在原地
                        .graphicsLayer {
                            rotationZ = angle
                            // 单张不做横向错位，保持居中；多张按张数平分，整撮始终居中
                            translationX = if (single) 0f else cardWidth.toPx() * fanShift(index, count)
                            // 越歪的越往下压一点，像被手指捏着一角提起来；摆正时不下压
                            translationY = (abs(angle) / maxAngle) * 7.dp.toPx()
                        }
                        .shadow(elevation = 6.dp, shape = shape)
                        .clip(shape)
                        .background(MochiTheme.colorScheme.surfaceContainerHigh),
                ) {
                    PhotoContent(item, shape)

                    // 还有没摊开的：在最后一张上挂个数字，别让用户以为这一批只有四张
                    if (index == shown.lastIndex && items.size > shown.size) {
                        Text(
                            "+${items.size - shown.size}",
                            style = MochiTheme.textStyles.footnote,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 一张照片的内容：截图给缩略图，录像给封面（封面还没抽到时给一台摄像机）。
 *
 * 缩略图还没到的时候不空着，用 [MochiSkeleton] 在原位画一块同形状的灰底、让一道柔光扫过去；
 * 图到了骨架淡出、照片淡入（两个动作都由 MochiSkeleton 自己做，尺寸完全一样，不会跳）。
 * Switch 一次只吃一个请求，四张照片的缩略图是一张一张来的，这道闪光正好把等待说清楚。
 *
 * 录像为什么不走 [ThumbnailLoader]：Switch 的 `/img/` 对录像只会吐 mp4 本体，没有一张现成的小图。
 * 首帧得从视频文件里解，而这件事由 [VideoPoster] 负责 —— 下载过程中就开始试，
 * 抽到的那一刻它会通知到这里（那是一份 Compose 状态），这张卡片自己换成封面，不用等整批传完。
 * 封面出现时淡入，右下角再压一枚和图库网格同款的摄像机角标（见 [VideoBadge]）：
 * 静止的画面分不出是录像还是截图，角标一句话说完，又不像播放键那样骗人去点。
 */
@Composable
private fun PhotoContent(item: SwitchMediaItem, shape: Shape) {
    val scheme = MochiTheme.colorScheme

    if (item.isVideo) {
        // 读到的是 Compose 状态：VideoPoster 抽到首帧的瞬间这里会自动重组
        val poster = VideoPoster.get(item.fileName)
        // 摄像机 → 封面只是一次淡入：硬切太生硬，糊着清晰起来又太强调，
        // 这是一张已经定好的静帧，安安静静出现就够了
        MochiBlurCrossfade(
            targetState = poster,
            transition = PosterFade,
            modifier = Modifier.fillMaxSize(),
        ) { image ->
            if (image != null) {
                Box(Modifier.fillMaxSize()) {
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    VideoBadge(Modifier.align(Alignment.BottomEnd))
                }
            } else {
                // 还没抽到：卡片底色上摆一台摄像机，至少能看出这一格是录像而不是图没加载出来
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MochiLucideIcon(
                        "video",
                        style = MochiIconStyle.Filled,
                        size = 28.dp,
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }

    var thumbnail by remember(item.fileName) { mutableStateOf<ImageBitmap?>(null) }
    // Switch 一次只吃一个请求，缩略图走自己的串行加载器，这里只管显示
    LaunchedEffect(item.fileName) {
        thumbnail = ThumbnailLoader.load(item.fileName)
    }

    MochiSkeleton(
        loading = thumbnail == null,
        // 和照片同形状：骨架的圆角、大小都跟着卡片走，换过来才对得上
        shape = shape,
        modifier = Modifier.fillMaxSize(),
    ) {
        val image = thumbnail
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
