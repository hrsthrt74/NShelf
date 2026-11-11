package com.hrsthrt74.nshelf.ui.transfer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.SwitchMediaItem
import com.hrsthrt74.nshelf.data.ThumbnailLoader
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.navigation.MochiLargeTitleScaffold
import ui.feice.mochi.theme.MochiTheme

/** Switch 的截图和录像都是 16:9。 */
private const val SCREENSHOT_ASPECT = 16f / 9f

@Composable
fun TransferPage(
    state: TransferUiState,
    onScan: () -> Unit,
    onRefresh: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onReconnect: () -> Unit,
    onRetryDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onGoGallery: () -> Unit,
) {
    val session = state.session
    MochiLargeTitleScaffold(
        title = "传输",
        actions = {
            MochiBarIconButton(onClick = onRefresh, contentKey = "transfer.refresh") {
                MochiIonicon("refresh", contentDescription = "重新检查连接")
            }
        },
    ) {
        StatusCard(state)
        if (!state.wifiEnabled) {
            WifiOffCard(onOpenWifiSettings)
        }
        if (state.vpnActive) {
            VpnWarningCard()
        }
        if (state.pendingSsid != null) {
            ManualWifiCard(
                ssid = state.pendingSsid,
                onReconnect = onReconnect,
                onOpenWifiSettings = onOpenWifiSettings,
            )
        }
        ActionCard(state = state, onScan = onScan, onRefresh = onRefresh)
        if (session == null) {
//            HowToCard()
        }
        if (session != null && session.count > 0) {
            // 这批内容在 Switch 上就已经挑好了，这里只当预览用，不再让用户勾选
            MediaCard(items = session.items)
            // 下载是连上之后自动开始的：这张卡片只在「正在下载 / 有结果 / 被取消」时才需要出现
            if (state.downloading || state.result != null || state.cancelled) {
                DownloadCard(
                    state = state,
                    onRetryDownload = onRetryDownload,
                    onCancelDownload = onCancelDownload,
                    onGoGallery = onGoGallery,
                )
            }
        }
    }
}

@Composable
private fun StatusCard(state: TransferUiState) {
    val session = state.session
    MochiListCard {
        when {
            !state.wifiEnabled -> MochiListRow(
                title = "Wi-Fi 已关闭",
                subtitle = "打开 Wi-Fi 才能连上 Switch 的热点",
                leading = { MochiIonicon("wifi", size = 22.dp) },
                status = {
                    MochiListStatusChip(
                        text = "已关闭",
                        containerColor = MochiTheme.colorScheme.errorContainer,
                        contentColor = MochiTheme.colorScheme.onErrorContainer,
                    )
                },
            )

            state.phase == LinkPhase.Connecting -> MochiListRow(
                title = "正在连接热点",
                subtitle = state.message ?: "在系统弹窗里点「连接」",
                leading = { MochiActivityIndicator(size = 20.dp) },
            )

            state.phase == LinkPhase.Reading -> MochiListRow(
                title = "已连上 Switch 热点",
                subtitle = state.message ?: "正在读取分享列表",
                leading = { MochiActivityIndicator(size = 20.dp) },
            )

            state.busy && session == null -> MochiListRow(
                title = "正在查找 Switch",
                subtitle = "检查 192.168.0.1 有没有响应",
                leading = { MochiActivityIndicator(size = 20.dp) },
            )

            session != null -> MochiListRow(
                title = session.consoleName,
                subtitle = "本次分享 ${session.count} 项 · ${session.fileType.label}",
                leading = { MochiIonicon("wifi", style = MochiIconStyle.Filled, size = 22.dp) },
                status = { MochiListStatusChip("已连接") },
            )

            else -> MochiListRow(
                title = if (state.phase == LinkPhase.Failed) "没连上 Switch" else "未连接",
                subtitle = state.message ?: "在 Switch 相册里选「发送到智能设备」",
                leading = { MochiIonicon("wifi", size = 22.dp) },
            )
        }
    }
}

@Composable
private fun WifiOffCard(onOpenWifiSettings: () -> Unit) {
    val scheme = MochiTheme.colorScheme
    MochiListCard {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiIonicon("warning", size = 18.dp, tint = scheme.error)
                Text("先打开 Wi-Fi", style = MochiTheme.textStyles.titleSmall)
            }
            Text(
                "连 Switch 的热点必须有 Wi-Fi。打开之后回到这里，会自动重新检查。",
                style = MochiTheme.textStyles.footnote,
                color = scheme.onSurfaceVariant,
            )
            MochiButton(onClick = onOpenWifiSettings, modifier = Modifier.fillMaxWidth()) {
                Text("打开 Wi-Fi")
            }
        }
    }
}

@Composable
private fun VpnWarningCard() {
    val scheme = MochiTheme.colorScheme
    MochiListCard {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiIonicon("warning", size = 18.dp, tint = scheme.error)
                Text("VPN 正在运行", style = MochiTheme.textStyles.titleSmall)
            }
            Text(
                "全局 VPN 会把发往 192.168.0.1 的请求也带进隧道，结果是热点连上了却读不到列表。" +
                    "传输前先关掉 VPN / 代理。",
                style = MochiTheme.textStyles.footnote,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ManualWifiCard(ssid: String, onReconnect: () -> Unit, onOpenWifiSettings: () -> Unit) {
    MochiListCard {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("连不上热点", style = MochiTheme.textStyles.titleSmall)
            Text(
                "如果刚才在 Switch 上退出了「发送到智能设备」再重新进，热点会换一张新网络，旧的那张已经作废。" +
                    "直接重新连一次，不用再扫一遍码。",
                style = MochiTheme.textStyles.subhead,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
            MochiButton(onClick = onReconnect, modifier = Modifier.fillMaxWidth()) {
                Text("重新连接 $ssid")
            }
            MochiButton(
                onClick = onOpenWifiSettings,
                modifier = Modifier.fillMaxWidth(),
                style = MochiButtonStyle.Tonal,
            ) {
                Text("打开 Wi-Fi 设置手动连")
            }
            Text(
                "手动连的话记得先把 Wi-Fi 里存过的这个热点「忘记」——Switch 每次导出的密码都不一样，" +
                    "旧记录会让系统拿错密码反复重试，把它拉进临时黑名单。",
                style = MochiTheme.textStyles.footnote,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HowToCard() {
    val styles = MochiTheme.textStyles
    val scheme = MochiTheme.colorScheme
    val steps = listOf(
        "在 Switch 上打开相册，选中要传的内容，再选「发送到智能设备」",
        "点「扫码连接 Switch」，扫 Switch 屏幕上的第一张二维码",
        "回到这里勾选需要的项目，下载后文件会进系统相册的 NShelf 文件夹",
    )
    MochiListCard {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("怎么用", style = styles.titleSmall)
            steps.forEachIndexed { index, step ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(scheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${index + 1}",
                            style = styles.footnote,
                            color = scheme.onSecondaryContainer,
                        )
                    }
                    Text(
                        step,
                        style = styles.subhead,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionCard(state: TransferUiState, onScan: () -> Unit, onRefresh: () -> Unit) {
    MochiListCard {
        MochiListRow(
            title = "扫码连接",
            leading = { MochiIonicon("qr-code", size = 22.dp) },
            chevron = true,
            enabled = !state.downloading,
            onClick = onScan,
        )
//        MochiListRow(
//            title = "重新检查连接",
//            leading = { MochiIonicon("refresh", size = 22.dp) },
//            loading = state.busy,
//            enabled = !state.busy && !state.downloading,
//            onClick = onRefresh,
//        )
    }
}

@Composable
private fun MediaCard(items: List<SwitchMediaItem>) {
    val styles = MochiTheme.textStyles
    MochiListCard {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 只报一下这次传了多少项，挑拣的事在 Switch 上已经做完了
            Text("本次 ${items.size} 项", style = styles.titleSmall)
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
    }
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

@Composable
private fun DownloadCard(
    state: TransferUiState,
    onRetryDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onGoGallery: () -> Unit,
) {
    val styles = MochiTheme.textStyles
    val scheme = MochiTheme.colorScheme
    val download = state.download
    val result = state.result
    MochiListCard {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (download != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "正在下载 ${download.index + 1}/${download.total}",
                        style = styles.titleSmall,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${(download.overall * 100).toInt()}%",
                        style = styles.subhead,
                        color = scheme.onSurfaceVariant,
                    )
                }
                MochiProgressBar(progress = download.overall)
                Text(
                    download.fileName,
                    style = styles.footnote,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                MochiButton(
                    onClick = onCancelDownload,
                    modifier = Modifier.fillMaxWidth(),
                    style = MochiButtonStyle.Tonal,
                ) {
                    Text("取消")
                }
            } else {
                // 走到这里只有两种结局：传完了，或者用户自己点了取消
                Text(
                    when {
                        result == null -> "已停止下载"
                        result.failed == 0 -> "已保存 ${result.succeeded} 项到相册"
                        else -> "成功 ${result.succeeded} 项 · 失败 ${result.failed} 项"
                    },
                    style = styles.titleSmall,
                )
                val failure = result?.failures?.firstOrNull()
                if (failure != null) {
                    Text(
                        failure,
                        style = styles.footnote,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MochiButton(
                        onClick = onGoGallery,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("去图库")
                    }
                    // 传失败或者中途取消时补一次，不用重新扫码
                    MochiButton(
                        onClick = onRetryDownload,
                        modifier = Modifier.weight(1f),
                        enabled = (state.session?.count ?: 0) > 0,
                        style = MochiButtonStyle.Tonal,
                    ) {
                        Text("再传一次")
                    }
                }
            }
        }
    }
}
