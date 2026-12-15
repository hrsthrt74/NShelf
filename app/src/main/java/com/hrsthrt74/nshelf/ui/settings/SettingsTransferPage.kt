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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hrsthrt74.nshelf.data.AppSettings
import com.hrsthrt74.nshelf.data.DOWNLOAD_THROTTLE_STEPS
import com.hrsthrt74.nshelf.data.ViewfinderZoomPreset
import kotlin.math.roundToInt
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSliderRow

/**
 * 设置 → 传输页。
 *
 * 从原来的「通用」里拆出来：这一页只回答「文件和网络怎么走」——
 * 一头是本机下载限速，中间是扫码取景框的缩放档位，另一头是扫码接收前那两条网络提醒。
 *
 * 图库那边的事（游戏名、分享、播放、清理）都在 `SettingsGalleryPage.kt`，
 * 两页各自独立，改一边不用读另一边的代码。
 */

/**
 * 传输：本机下载限速 + 取景框缩放档位 + 扫码前的网络提醒。
 *
 * 顺序仍然按「多久用一次」排：限速在前（调试时天天动），缩放档位居中（扫码前偶尔换一次），
 * 提醒在后（更像一句补充说明，平时不碰）。限速不带分组小标题 —— 它排第一，
 * 行标题「下载限速」已经说清楚，再顶一行「传输」就是和页面名重复。
 */
@Composable
internal fun TransferPage(
    settings: AppSettings,
    onDownloadThrottle: (Long) -> Unit,
    onViewfinderZoomPreset: (ViewfinderZoomPreset) -> Unit,
    onVpnHintDismissed: (Boolean) -> Unit,
    onHotspotHintDismissed: (Boolean) -> Unit,
) {
    SettingsPageColumn {
        ThrottleSection(settings.downloadThrottleBytesPerSecond, onDownloadThrottle)
        ZoomSection(settings.viewfinderZoomPreset, onViewfinderZoomPreset)
        OtherSection(settings, onVpnHintDismissed, onHotspotHintDismissed)
    }
}

/**
 * 扫码的取景框缩放预设。
 *
 * 单独占一个「扫码」分组，不塞进下面的「其他」：这两件事一个是扫码时的手感设置，
 * 一个是扫码前的网络提醒，混在一张卡片里会让「其他」变成什么都往里扔的抽屉。
 *
 * footer 把两套具体档位写出来：只写「便携 / TV」用户得自己猜差在哪，
 * 双击取景框换档又是藏起来的手势，不写清楚就没人会发现 6× 那一档。
 * 档位单独占一行：和上面那句挤一行太长，窄屏上会被截掉。
 */
@Composable
private fun ZoomSection(
    preset: ViewfinderZoomPreset,
    onPresetChange: (ViewfinderZoomPreset) -> Unit,
) {
    SettingsSection(
        title = "扫码",
        footer = "设置双击取景框时，快速缩放的档位。\n便携 1× / 2× / 5×，TV 1.5× / 3× / 6×",
    ) {
        SettingToggles(
            ToggleRow(
                label = "取景框缩放预设",
                options = listOf(
                    "便携模式" to ViewfinderZoomPreset.Portable,
                    "TV模式" to ViewfinderZoomPreset.Tv,
                ),
                value = preset,
                onChange = onPresetChange,
            ),
        )
    }
}

/**
 * 下载限速：拨到哪一档就把 [com.hrsthrt74.nshelf.data.SwitchApi] 的下载速率压到那里，
 * 用来重现慢网下的进度条、取消、中断这些平时一闪而过的路径。最左是「不限速」，也就是默认行为。
 *
 * 拖动中只改本地状态、**松手才落盘**：滑块一秒要回调几十次，每次都写 DataStore 既费 IO，
 * 又会让 settings 流不停推新值、整页跟着重组（配色/图标那些分组也会跟着白算一遍）。
 */
@Composable
private fun ThrottleSection(throttle: Long, onThrottleChange: (Long) -> Unit) {
    // 存的字节数换算成档位下标。读设置时已经过滤过非法值，这里还是兜一下，免得以后改档位炸在 UI 上
    val savedIndex = DOWNLOAD_THROTTLE_STEPS.indexOf(throttle).takeIf { it >= 0 } ?: 0
    // 以「已保存的档位」为 key：外面把值改了（比如以后从别处改），滑块位置也跟着对齐
    var index by remember(savedIndex) { mutableFloatStateOf(savedIndex.toFloat()) }
    val rounded = index.roundToInt().coerceIn(DOWNLOAD_THROTTLE_STEPS.indices)

    SettingsSection(title = "传输") {
        MochiListSliderRow(
            title = "下载限速",
            // 显示的是吸附后的档位，拖动时跟着走，不会出现「3.7 KB/s」这种拨不到的数
            valueText = formatThrottle(DOWNLOAD_THROTTLE_STEPS[rounded]),
            value = index,
            onValueChange = { index = it },
            valueRange = 0f..DOWNLOAD_THROTTLE_STEPS.lastIndex.toFloat(),
            // 刻度数 = 档位数 − 2：两端本身不算「两端之间」的刻度
            steps = DOWNLOAD_THROTTLE_STEPS.size - 2,
            onValueChangeFinished = {
                val settled = index.roundToInt().coerceIn(DOWNLOAD_THROTTLE_STEPS.indices)
                onThrottleChange(DOWNLOAD_THROTTLE_STEPS[settled])
            },
        )
    }
}

/**
 * 其他：扫码前的两条提醒（VPN / 热点）。
 *
 * 它和扫码接收有关，但不算「设置」本身（更像一句行为说明），所以收进「其他」放到传输页末尾。
 * 标题用「其他」而不是「扫码」：这页以后要是再添网络相关的杂项，直接往这张卡片里放，不用改标题。
 *
 * 两条各占一个开关而不是合成一个：它们对应两个完全不同的系统开关，
 * 用户可能常年挂 VPN、从来不开热点，分开才能只关掉自己嫌烦的那条。
 */
@Composable
private fun OtherSection(
    settings: AppSettings,
    onVpnHintDismissed: (Boolean) -> Unit,
    onHotspotHintDismissed: (Boolean) -> Unit,
) {
    SettingsSection(
        "其他",
        footer = "扫码前提醒热点或 VPN 可能影响传输。",
    ) {
        MochiListRow(
            title = "VPN 提醒",
            trailing = {
                // 开关表示「还会提醒」，所以存的是它的反
                MochiSwitch(
                    checked = !settings.vpnHintDismissed,
                    onCheckedChange = { onVpnHintDismissed(!it) },
                )
            },
        )
        MochiListRow(
            title = "热点提醒",
            trailing = {
                MochiSwitch(
                    checked = !settings.hotspotHintDismissed,
                    onCheckedChange = { onHotspotHintDismissed(!it) },
                )
            },
        )
    }
}

/** 限速档位转成人看的文字。 */
private fun formatThrottle(bytesPerSecond: Long): String = when {
    bytesPerSecond <= 0L -> "不限速"
    bytesPerSecond >= 1024 * 1024 -> "${bytesPerSecond / (1024 * 1024)} MB/s"
    else -> "${bytesPerSecond / 1024} KB/s"
}
