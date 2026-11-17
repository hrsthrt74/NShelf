package com.hrsthrt74.nshelf.ui.transfer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.SwitchMediaItem
import com.hrsthrt74.nshelf.data.ThumbnailLoader
import com.hrsthrt74.nshelf.data.WifiCredentials
import com.hrsthrt74.nshelf.ui.scan.ScanBody
import kotlin.math.abs
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.MochiSkeleton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransition
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

/** Switch 的截图和录像都是 16:9。 */
private const val SCREENSHOT_ASPECT = 16f / 9f

/** 相片堆最多摊开这么多张，再多就只靠「+N」报数 —— 摊满一整排反而看不出谁是谁。 */
private const val FAN_MAX = 4

/**
 * 每一张的倾角。第一张逆时针歪出去，后面依次顺时针多一点，
 * 像一只手捏着一沓刚洗出来的照片，越靠后越往右倒。
 */
private val FAN_ANGLES = floatArrayOf(-11f, 3f, 9f, 15f)

/** 每张横向错开多少（相对卡片宽度）。错得够开，每张才都露出一条边。 */
private val FAN_SHIFTS = floatArrayOf(-0.30f, -0.10f, 0.10f, 0.30f)

/**
 * 取景框 ↔ 状态内容的过渡：只淡、不糊、不缩。
 *
 * mochi 默认的模糊替换在这里用不了 —— 相机是 `AndroidView`，Compose 的模糊对子 View 不生效，
 * 结果会是「旧的那一屏糊着、相机却清清楚楚地淡出」。所以这条路上只做透明度，尺寸仍然由
 * [MochiBlurCrossfade] 按进度插值（相机那屏和状态那屏高度不一样，硬换会跳）。
 */
private val SheetFade = MochiBlurTransition(blur = 0.dp, scale = 1f)

/**
 * 传输面板：整个传输过程只开这一个半屏 sheet。
 *
 * 以前是两块地方各说一半：页面上一行状态卡，扫码是另一张 sheet，扫码成功就把它收掉。
 * 现在收成一块 —— 面板里先给取景框，扫到码**不收起**，相机让位给状态行和本次内容的相片堆，
 * 传完 / 失败也还是这块面板。首页那边因此只剩一个按钮（状态只在面板里说一遍）。
 *
 * 面板显示什么完全由 [state] 推出来，不记「用户是从哪个入口进来的」：
 * - 还没拿到分享列表（没连上、正在连、刚失败）→ 状态行 + 取景框；
 * - 拿到了 → 状态行 + 相片堆 + 这一批能给的操作。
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
    onGoGallery: () -> Unit,
    /** 面板要收起来了：调用方在这里把这一轮的状态收干净，下次打开才是「可以再扫一次」。 */
    onDismissed: () -> Unit,
    /** 「再传一批」：调用方要清掉「这批传过了」的记忆，否则同样几个文件会被当成传过了跳过。 */
    onAnotherShare: () -> Unit,
) {
    val session = state.session
    val scheme = MochiTheme.colorScheme

    // 本次内容还在，但用户点了「继续传输」：把取景框放回来，让他扫下一批。
    // 面板每次重新打开都会忘掉（这是 remember），所以关掉再开不会停在相机上。
    var rescan by remember { mutableStateOf(false) }
    // 一旦连上了（不管是重新扫码还是走去系统设置手动连的），就收起相机改看状态
    LaunchedEffect(state.phase) {
        if (state.phase != LinkPhase.Idle) rescan = false
    }

    // 相机只在「还没开始连」的时候出现：扫到码的那一两秒不该还挂着一个没人看的取景框
    val scanning = rescan ||
        (session == null && state.phase == LinkPhase.Idle && !state.busy)

    // 顶栏右侧那个按钮随状态换人：下载中是「取消下载」（染成警示色，见下），扫码时是「帮助」。
    // 取消下载放这儿而不是塞在相片堆下面：顶栏是这一屏唯一不会随内容长高的地方，
    // 传大文件时相片堆会把下面的按钮推出面板，取消就没地方站了。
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
    val headerAction: (@Composable () -> Unit)? = when {
        state.downloading -> cancelAction
        scanning -> helpAction
        else -> null
    }

    MochiSheet(sheet, onDismiss = onDismissed) {
        MochiSheetHeader(
            title = if (scanning) "扫码连接" else "传输",
            navigationIcon = {
                MochiBarIconButton(onClick = { sheet.hide() }) {
                    MochiIonicon("close", contentDescription = "关闭")
                }
            },
            actions = headerAction,
        )
        MochiSheetContent {
            // 取景框和状态内容是两块完全不同的东西，硬切太突然。
            // 这里用纯淡入淡出（blur = 0、scale = 1）：相机是 AndroidView，Compose 的模糊对它不生效，
            // 半糊半清楚比不糊更难看；尺寸还是由 MochiBlurCrossfade 平滑过渡 —— 两屏高度不同，硬换会跳一下。
            MochiBlurCrossfade(
                targetState = scanning,
                transition = SheetFade,
                modifier = Modifier.fillMaxWidth(),
            ) { scan ->
                if (scan) {
                    // 取景框自己不带容器（原来直接摆在面板的 Column 里），这里给它垫一个
                    Column(Modifier.fillMaxWidth()) {
                        // 取景框自己带留白（方框居中），不再额外缩进
                        ScanBody(onScanned = onScanned)
                    }
                } else {
                    // 状态、相片堆、按钮共用一个缩进过的容器：
                    // 这几块紧贴在 header 下面会显得挤，往上让一点呼吸空隙
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        StatusBlock(state)

                        if (session != null) {
                            MediaFan(session.items)
                        }

                        SheetActions(
                            state = state,
                            onReconnect = onReconnect,
                            onGoGallery = onGoGallery,
                            onContinue = {
                                // 再扫一批之前先让模型忘掉「这批传过了」，
                                // 然后才把取景框放回来
                                onAnotherShare()
                                rescan = true
                            },
                        )
                    }
                }
            }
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
        modifier = Modifier.fillMaxWidth(),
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

            // 其余各给一个形状：状态的区别不用只靠一行字
            else -> MochiIonicon(
                name = when (kind) {
                    StatusKind.Failed -> "alert-circle"
                    StatusKind.Done -> "checkmark-circle"
                    StatusKind.Stopped -> "pause-circle"
                    else -> "wifi"
                },
                style = if (kind == StatusKind.Idle && state.session != null) {
                    MochiIconStyle.Filled
                } else {
                    MochiIconStyle.Outline
                },
                size = 30.dp,
                tint = when (kind) {
                    StatusKind.Failed, StatusKind.WifiOff -> scheme.error
                    StatusKind.Done -> scheme.primary
                    else -> scheme.onSurface
                },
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
 * 按「有没有、值不值一提」依次拼，别让「成功 0 项 · 失败 0 项」这种半成品口径露出来：
 * - 全部重复 → 「这 3 项之前都存过了」比「已保存 0 项」更像人话
 * - 有失败 → 失败永远要说出来，跳过的重复跟在后面
 * - 什么都没有 → 老老实实报存了几项
 */
private fun resultTitle(result: DownloadResult?): String {
    val succeeded = result?.succeeded ?: 0
    val failed = result?.failed ?: 0
    val skipped = result?.skipped ?: 0

    if (failed > 0) {
        return buildString {
            append("成功 $succeeded 项 · 失败 $failed 项")
            if (skipped > 0) append(" · 跳过 $skipped 项重复")
        }
    }
    if (succeeded == 0 && skipped > 0) return "这 $skipped 项之前都存过了"
    if (skipped > 0) return "已保存 $succeeded 项 · 跳过 $skipped 项重复"
    return "已保存 $succeeded 项到相册"
}

/**
 * 这一批能给的操作。
 *
 * 一次只给「此刻最该点的那一两个」，不给一长串按钮让用户挑：
 * 下载中什么都不给（取消在顶栏），传完是「去图库 / 继续传输」，失败是「重新连接 / 继续传输」。
 */
@Composable
private fun SheetActions(
    state: TransferUiState,
    onReconnect: () -> Unit,
    onGoGallery: () -> Unit,
    onContinue: () -> Unit,
) {
    // 下载中唯一的出口是顶栏那个「取消下载」，面板里不再重复一个
    if (state.downloading) return

    // 「去图库」出现的条件得把跳过的重复也算进来：整批都是重复时成功数是 0，
    // 但那几张图确实在相册里，用户该有的两条路不能一起消失
    val handled = (state.result?.succeeded ?: 0) + (state.result?.skipped ?: 0)
    val failed = state.phase == LinkPhase.Failed
    // 有本次内容、或者刚失败：都给一条「再扫一张码」的路，不然传完就走进死胡同
    val canContinue = state.session != null || failed

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (failed && state.pendingSsid != null) {
            MochiButton(onClick = onReconnect, modifier = Modifier.fillMaxWidth()) {
                MochiIonicon("refresh", size = 20.dp)
                Text("重新连接")
            }
        }

        // 传完了：两颗按钮并排 —— 「去图库」和「再传一批」是同一件事的两条出路，
        // 上下摞着会像两个步骤，并排才是一道选择
        if (handled > 0 && canContinue) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MochiButton(onClick = onGoGallery, modifier = Modifier.weight(1f)) {
                    MochiIonicon("images", size = 20.dp)
                    Text("去图库")
                }
                MochiButton(
                    onClick = onContinue,
                    style = MochiButtonStyle.Outlined,
                    modifier = Modifier.weight(1f),
                ) {
                    MochiIonicon("qr-code", size = 20.dp)
                    Text("继续传输")
                }
            }
        } else {
            // 其余情况一次只有一颗按钮（比如刚失败：先重连，别让它和别的挤）
            if (handled > 0) {
                MochiButton(onClick = onGoGallery, modifier = Modifier.fillMaxWidth()) {
                    MochiIonicon("images", size = 20.dp)
                    Text("去图库")
                }
            }

            if (canContinue) {
                MochiButton(
                    onClick = onContinue,
                    style = MochiButtonStyle.Outlined,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MochiIonicon("qr-code", size = 20.dp)
                    Text("继续传输")
                }
            }
        }
    }
}

/**
 * 本次内容的扇形相片堆。
 *
 * 一眼就能看出「这一批有几张、都长什么样」，比一行行缩略图格子更有「刚传完一沓照片」的感觉。
 * 最多摊 [FAN_MAX] 张，多出来的在最后一张上挂一个「+N」。
 */
@Composable
private fun MediaFan(items: List<SwitchMediaItem>) {
    if (items.isEmpty()) return
    val shown = items.take(FAN_MAX)
    val shape = RoundedCornerShape(14.dp)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 卡片别太大：半屏面板里它上面是状态、下面是按钮，都要留得住
        val cardWidth = maxWidth * 0.52f
        val cardHeight = cardWidth / SCREENSHOT_ASPECT
        // 转起来之后外接高度比卡片本身高：按最大倾角补一条斜边，别让照片压到下面的按钮上
        val fanHeight = cardHeight + cardWidth * 0.26f

        Box(
            Modifier
                .fillMaxWidth()
                .height(fanHeight),
            contentAlignment = Alignment.Center,
        ) {
            // 只有一张时摆正居中：扇形是给多张用的，一张还歪着反而像手抖
            val single = shown.size == 1
            shown.forEachIndexed { index, item ->
                // 单张不倾斜（0 度），多张才按扇形依次歪开
                val angle = if (single) 0f else FAN_ANGLES[index]
                Box(
                    Modifier
                        .size(cardWidth, cardHeight)
                        // 先排版，再整体旋转位移：投影跟着照片一起倒，不会留在原地
                        .graphicsLayer {
                            rotationZ = angle
                            // 单张不做横向错位，保持居中；多张才依次错开露出每条边
                            translationX = if (single) 0f else cardWidth.toPx() * FAN_SHIFTS[index]
                            // 越歪的越往下压一点，像被手指捏着一角提起来；摆正时不下压
                            translationY = (abs(angle) / FAN_ANGLES.last()) * 7.dp.toPx()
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
 * 一张照片的内容：视频给个摄像机，截图给缩略图。
 *
 * 缩略图还没到的时候不空着，用 [MochiSkeleton] 在原位画一块同形状的灰底、让一道柔光扫过去；
 * 图到了骨架淡出、照片淡入（两个动作都由 MochiSkeleton 自己做，尺寸完全一样，不会跳）。
 * Switch 一次只吃一个请求，四张照片的缩略图是一张一张来的，这道闪光正好把等待说清楚。
 */
@Composable
private fun PhotoContent(item: SwitchMediaItem, shape: Shape) {
    val scheme = MochiTheme.colorScheme

    if (item.isVideo) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MochiIonicon(
                "videocam",
                style = MochiIconStyle.Filled,
                size = 28.dp,
                tint = scheme.onSurfaceVariant,
            )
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
