package com.hrsthrt74.nshelf.ui.transfer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hrsthrt74.nshelf.data.AppSettings
import com.hrsthrt74.nshelf.data.SettingsRepository
import com.hrsthrt74.nshelf.data.SwitchMediaItem
import com.hrsthrt74.nshelf.data.ThumbnailLoader
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListButton
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.list.mochiListDivider
import ui.feice.mochi.navigation.MochiLargeTitleScaffold
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.utils.rememberMochiHaptics

/** Switch 的截图和录像都是 16:9。 */
private const val SCREENSHOT_ASPECT = 16f / 9f

/**
 * 连接失败时的说法。状态卡和失败弹窗共用这一句 ——
 * 同一个状态在两处写两种说法，用户会以为是两件不同的事。
 */
private const val CONNECTION_FAILED_TITLE = "连接失败"

/**
 * 点「扫码连接」时挡在前面的环境问题。
 *
 * 这两种情况下扫了也连不上（Wi-Fi 没开根本发不出请求，VPN 会把 192.168.0.1 一起带走），
 * 所以不直接开扫码，先在弹窗里说一句 —— 而不是像以前那样在页面上常驻两张警示卡。
 */
private enum class ScanBlocker { WifiOff, Vpn }

/**
 * 传输页。
 *
 * 页面结构：一行状态卡 + 一个「扫码连接」按钮 + 本次内容卡。所有「为什么连不上 / 要去哪儿改」
 * 都走弹窗，靠点击扫码、连接失败这两个时机触发 —— 常驻的说明看第二遍就是废话，
 * 而它们以前会把真正要点的「扫码连接」挤到屏幕外。
 */
@Composable
fun TransferPage(
    state: TransferUiState,
    onScan: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onReconnect: () -> Unit,
    onCancelDownload: () -> Unit,
    onGoGallery: () -> Unit,
) {
    // 当前挡在扫码前面的环境问题，null 表示没有弹窗
    var blocker by rememberSaveable { mutableStateOf<ScanBlocker?>(null) }

    // 用户设置（目前只有 VPN 提示的「不再提示」）。DataStore 是进程单例，仓库 remember 一下就够了；
    // 写完之后流会自己推新值回来，所以这里不再另存一份布尔状态
    val context = LocalContext.current
    val settingsRepo = remember(context) { SettingsRepository(context) }
    val settings by settingsRepo.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val scope = rememberCoroutineScope()

    // 用户已经关掉的那条失败说明（内容就是 message 本身）。
    // phase 一旦离开 Failed —— 正在重试、或者已经连上 —— 就清空，
    // 这样下次用同样的原因再失败时，这条说明还会重新弹一次。
    var dismissed by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.phase) {
        if (state.phase != LinkPhase.Failed) dismissed = null
    }

    val haptic = LocalHapticFeedback.current

    MochiLargeTitleScaffold(
        title = "传输",
        actions = {
            MochiBarIconButton(onClick = onRefresh, contentKey = "transfer.refresh") {
                MochiIonicon("refresh", contentDescription = "重新检查连接")
            }
        },
    ) {
        // 状态行自己一张卡：只陈述事实，解释全部留给弹窗
        StatusCard(state)

        // 这一批已经存进相册了：同一个入口改叫「继续传输」，回 Switch 上再挑下一批
        val saved = (state.result?.succeeded ?: 0) > 0

        // 扫码是整页唯一的主操作，独立成卡外的 Filled 按钮
        MochiButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                // Wi-Fi 关着 / VPN 开着时扫了也白扫，先在弹窗里把话说清楚，别浪费一次扫码
                when {
                    !state.wifiEnabled -> blocker = ScanBlocker.WifiOff
                    state.vpnActive && !settings.vpnHintDismissed -> blocker = ScanBlocker.Vpn
                    else -> onScan()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            // 下载中 ViewModel 会直接拒掉这次连接，置灰比让按钮凭空消失更诚实
            enabled = !state.downloading,
        ) {
            MochiIonicon("qr-code", size = 20.dp)
            Text(if (saved) "继续传输" else "扫码连接")
        }

        // 设置入口
        MochiButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onOpenSettings()
            },
            style = MochiButtonStyle.Outlined,
            modifier = Modifier.fillMaxWidth(),
        ) {
            MochiIonicon("settings", size = 20.dp)
            Text("设置")
        }

        val session = state.session
        if (session != null && session.count > 0) {
            SessionCard(
                state = state,
                items = session.items,
                onCancelDownload = onCancelDownload,
                onGoGallery = onGoGallery,
            )
        }

        // 弹窗是独立窗口的浮层，不占页面布局，所以直接跟在内容后面即可
        ScanBlockerDialogs(
            blocker = blocker,
            onDismiss = { blocker = null },
            onOpenWifiSettings = {
                blocker = null
                onOpenWifiSettings()
            },
            onContinueScan = {
                blocker = null
                onScan()
            },
            onDontShowVpnAgain = {
                // 勾了「不再提示」：写进设置。写完后 settings 流推新值，按钮那边下次就放行了
                scope.launch { settingsRepo.setVpnHintDismissed(true) }
            },
        )
        FailureDialog(
            state = state,
            dismissed = dismissed,
            onDismiss = { dismissed = state.message },
            onReconnect = onReconnect,
        )
    }
}

/**
 * 连接状态卡：一行状态 + 扫码入口。
 *
 * 以前这里是 StatusCard + WifiOffCard + VpnWarningCard + ManualWifiCard + ActionCard 五张卡，
 * 现在只留一行：图标 + 状态标题，连上时右边挂一个「已连接」。解释和操作都搬去弹窗和卡外的按钮了。
 */
@Composable
private fun StatusCard(state: TransferUiState) {
    val session = state.session
    val scheme = MochiTheme.colorScheme

    // 只有连上才挂 badge：其余状态的标题本身已经说清楚了
    val connectedBadge: (@Composable () -> Unit)? = if (session != null) {
        { MochiListStatusChip("已连接") }
    } else {
        null
    }

    MochiListCard {
        MochiListRow(
            title = when {
                !state.wifiEnabled -> "WLAN 已关闭"
                state.phase == LinkPhase.Connecting -> "正在连接热点"
                state.phase == LinkPhase.Reading -> "正在读取分享列表"
                session != null -> session.consoleName
                state.busy -> "正在查找 Switch"
                state.phase == LinkPhase.Failed -> CONNECTION_FAILED_TITLE
                else -> "未连接 Switch"
            },
            leading = {
                if (state.busy) {
                    MochiActivityIndicator(size = 20.dp)
                } else {
                    MochiIonicon(
                        "wifi",
                        // 连上了用实心，Wi-Fi 没开时染成警示色：状态的差别不用再写成文字
                        style = if (session != null) MochiIconStyle.Filled else MochiIconStyle.Outline,
                        size = 22.dp,
                        tint = if (state.wifiEnabled) scheme.onSurface else scheme.error,
                    )
                }
            },
            // 走 trailing 而不是 status：status 在没有副标题时会独占标题下面一行，放不到右侧
            trailing = connectedBadge,
        )
    }
}

/**
 * 本次内容：一行汇总 + 进度条 + 缩略图 + 一两个操作。
 *
 * 「本次 N 项」和「正在下载 2/5 / 已保存 N 项」以前是上下两张卡，各说一遍这批有多少；
 * 现在共用同一行标题，数字只说一遍，进度条也不会被缩略图挤到屏幕外。
 */
@Composable
private fun SessionCard(
    state: TransferUiState,
    items: List<SwitchMediaItem>,
    onCancelDownload: () -> Unit,
    onGoGallery: () -> Unit,
) {
    val download = state.download
    val result = state.result

    MochiListCard {
        MochiListRow(
            title = when {
                download != null -> "正在下载 ${download.index + 1}/${download.total}"
                result == null -> if (state.cancelled) "已停止下载" else "本次 ${items.size} 项"
                result.failed > 0 -> "成功 ${result.succeeded} 项 · 失败 ${result.failed} 项"
                else -> "已保存 ${result.succeeded} 项到相册"
            },
            // 副标题同一个位置轮流用：下载时报正在传哪个文件，结束后报第一条失败原因
            subtitle = download?.fileName ?: result?.failures?.firstOrNull(),
            value = download?.let { "${(it.overall * 100).toInt()}%" },
        )

        // 进度条和缩略图同属一个子项：卡里只画一条分隔线，不再切成好几段
        Column(
            Modifier
                .mochiListDivider(MochiListDefaults.TextRowPadding)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (download != null) {
                MochiProgressBar(progress = download.overall)
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val spacing = 10.dp
                val columns = 2
                val tileWidth = (maxWidth - spacing * (columns - 1)) / columns
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    items.forEach { item ->
                        MediaTile(item = item, width = tileWidth)
                    }
                }
            }
        }

        when {
            // 下载中只留一个出口
            download != null -> MochiListButton(
                text = "取消下载",
                onClick = onCancelDownload,
                destructive = true,
            )

            // 存进相册了才给「去图库」；一行都没成功（比如中途取消）就什么操作都不给，
            // 想重来直接点上面的「继续传输」重新扫码
            (result?.succeeded ?: 0) > 0 -> MochiListButton(
                text = "去图库",
                onClick = onGoGallery,
            )
        }
    }
}

/**
 * 点扫码之前的环境检查弹窗。
 *
 * 只在真的挡路时出现一次，关掉就回到页面，不像以前那样一直压在扫码入口上面。
 */
@Composable
private fun ScanBlockerDialogs(
    blocker: ScanBlocker?,
    onDismiss: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onContinueScan: () -> Unit,
    onDontShowVpnAgain: () -> Unit,
) {
    MochiDialog(
        visible = blocker == ScanBlocker.WifiOff,
        onDismissRequest = onDismiss,
        title = "请打开 WLAN",
        message = "需要使用 WLAN 以连接到 Nintendo Switch。",
        actions = persistentListOf(
            MochiDialogAction(
                label = "打开设置",
                role = MochiDialogActionRole.Primary,
                onClick = onOpenWifiSettings,
            ),
            MochiDialogAction(
                label = "取消",
                role = MochiDialogActionRole.Cancel,
                onClick = onDismiss,
            ),
        ),
    )

    VpnDialog(
        visible = blocker == ScanBlocker.Vpn,
        onDismiss = onDismiss,
        onContinueScan = onContinueScan,
        onDontShowAgain = onDontShowVpnAgain,
    )
}

/**
 * VPN 提示。不硬拦 —— 用户可能明知如此也想试一次，所以留「仍然扫码」；
 * 每次都问也烦，所以给一个「不再提示」。
 *
 * 勾选框整行都能点，圈只负责显示，和 mochi demo 的「这是一个演示应用」是同一个做法
 * （那边还要求按住才能关，这里不要）。
 */
@Composable
private fun VpnDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onContinueScan: () -> Unit,
    onDontShowAgain: () -> Unit,
) {
    var dontShow by remember { mutableStateOf(false) }
    val haptics = rememberMochiHaptics()

    // 每次重新弹出来都从「没勾」开始，免得上一轮的勾选跟着回来
    LaunchedEffect(visible) {
        if (visible) dontShow = false
    }

    // 两条出路都要处理这个勾：勾了就一直记住，以后不再弹
    fun close(action: () -> Unit) {
        if (dontShow) onDontShowAgain()
        action()
    }

    MochiDialog(
        visible = visible,
        onDismissRequest = { close(onDismiss) },
        title = "VPN 正在运行",
        message = "可能会影响连接与传输。",
        actions = persistentListOf(
            MochiDialogAction(
                label = "仍然扫码",
                role = MochiDialogActionRole.Primary,
                onClick = { close(onContinueScan) },
            ),
            MochiDialogAction(
                label = "取消",
                role = MochiDialogActionRole.Cancel,
                onClick = { close(onDismiss) },
            ),
        ),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                // 点行即勾选：勾选圈自己不带点击，省得点两下
                .toggleable(
                    dontShow,
                    role = Role.Checkbox,
                    interactionSource = null,
                    indication = null
                ) {
                    haptics.confirm()
                    dontShow = it
                },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MochiCheckbox(dontShow, onCheckedChange = null)
            Text(
                "不再提示",
                style = MochiTheme.textStyles.body,
                color = MochiTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * 连接失败时的说明弹窗。
 *
 * 以前这里是 ManualWifiCard：一张常驻卡片写着「热点会换一张新网络，旧的那张已经作废，
 * 直接重新连一次，不用再扫一遍码」—— 那是一次性说明，正常状态下白占一屏，
 * 而它要讲的道理，「重新连接」这个按钮本身已经说完了。
 */
@Composable
private fun FailureDialog(
    state: TransferUiState,
    dismissed: String?,
    onDismiss: () -> Unit,
    onReconnect: () -> Unit,
) {
    val failure = state.message?.takeIf { state.phase == LinkPhase.Failed && it != dismissed }

    // 关闭动画期间 visible 已经是 false，内容还得留在原地，所以把最后一条说明缓存下来
    var lastMessage by remember { mutableStateOf("") }
    if (failure != null) lastMessage = failure
    val shown = failure ?: lastMessage
    if (shown.isEmpty()) return

    val acknowledge = MochiDialogAction(
        label = "知道了",
        role = MochiDialogActionRole.Cancel,
        onClick = onDismiss,
    )
    MochiDialog(
        visible = failure != null,
        onDismissRequest = onDismiss,
        title = CONNECTION_FAILED_TITLE,
        message = shown,
        actions = if (state.pendingSsid != null) {
            // 扫码拿到的账号密码还在手里，一键重连就行
            persistentListOf(
                MochiDialogAction(
                    label = "重新连接",
                    role = MochiDialogActionRole.Primary,
                    onClick = onReconnect,
                ),
                acknowledge,
            )
        } else {
            persistentListOf(acknowledge)
        },
    )
}

@Composable
private fun MediaTile(item: SwitchMediaItem, width: Dp) {
    val scheme = MochiTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .width(width)
            .aspectRatio(SCREENSHOT_ASPECT)
            .clip(shape)
            .background(scheme.surfaceContainerHigh),
    ) {
        if (item.isVideo) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MochiIonicon(
                    "videocam",
                    style = MochiIconStyle.Filled,
                    size = 30.dp,
                    tint = scheme.onSurfaceVariant,
                )
            }
        } else {
            var thumbnail by remember(item.fileName) { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(item.fileName) {
                thumbnail = ThumbnailLoader.load(item.fileName)
            }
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

        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.5f),
                    ),
                ),
        )
        Text(
            item.caption,
            style = MochiTheme.textStyles.footnote,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}
